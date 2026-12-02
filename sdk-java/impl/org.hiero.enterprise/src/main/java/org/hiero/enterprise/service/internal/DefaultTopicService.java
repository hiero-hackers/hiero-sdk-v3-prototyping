package org.hiero.enterprise.service.internal;

import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Objects;
import org.hiero.authority.Authority;
import org.hiero.common.Page;
import org.hiero.consensusnode.transactions.Record;
import org.hiero.consensusnode.transactions.topics.TopicCreateReceipt;
import org.hiero.consensusnode.transactions.topics.TopicCreateTransaction;
import org.hiero.consensusnode.transactions.topics.TopicDeleteTransaction;
import org.hiero.consensusnode.transactions.topics.TopicMessageChunk;
import org.hiero.consensusnode.transactions.topics.TopicMessageSubmitReceipt;
import org.hiero.consensusnode.transactions.topics.TopicMessageSubmitTransaction;
import org.hiero.enterprise.service.ServiceException;
import org.hiero.enterprise.service.topic.Topic;
import org.hiero.enterprise.service.topic.TopicCreateParams;
import org.hiero.enterprise.service.topic.TopicMessage;
import org.hiero.enterprise.service.topic.TopicService;
import org.hiero.enterprise.service.topic.TopicServiceConfig;
import org.hiero.enterprise.service.topic.ConsensusTimestampSource;
import org.hiero.ledger.TransactionId;
import org.hiero.ledger.Address;
import org.hiero.sdk.common.HieroStream;
import org.jspecify.annotations.Nullable;

/// The `TopicService` of a session.
public final class DefaultTopicService extends TopicService {

    private final DefaultSession session;

    private final TopicServiceConfig config;

    /// Creates the service of a session.
    ///
    /// @param session the session
    /// @param config  the settings of the service
    public DefaultTopicService(final DefaultSession session, final TopicServiceConfig config) {
        this.session = Objects.requireNonNull(session, "session must not be null");
        this.config = Objects.requireNonNull(config, "config must not be null");
    }

    @Override
    public Topic createTopic() {
        return createTopic(TopicCreateParams.builder().build());
    }

    @Override
    public Topic createTopic(final String memo) {
        checkMemo(memo);
        return createTopic(TopicCreateParams.builder().topicMemo(memo).build());
    }

    @Override
    public Topic createTopic(final Authority adminAuthority, final String memo) {
        Objects.requireNonNull(adminAuthority, "adminAuthority must not be null");
        checkMemo(memo);
        return createTopic(TopicCreateParams.builder().adminAuthority(adminAuthority).topicMemo(memo).build());
    }

    @Override
    public Topic createTopic(final TopicCreateParams params) {
        Objects.requireNonNull(params, "params must not be null");
        final Record<TopicCreateReceipt> record = session.executeWithRecord(new TopicCreateTransaction(
                params.adminAuthority(), params.submitAuthority(), params.topicMemo(), params.autoRenewPeriod(),
                params.autoRenewAccount()));
        final String memo = params.topicMemo();
        return new Topic(record.receipt().topicId(), params.adminAuthority(), params.submitAuthority(),
                record.consensusTimestamp(), memo == null ? "" : memo);
    }

    @Override
    public @Nullable Topic findById(final Address topicId) {
        Objects.requireNonNull(topicId, "topicId must not be null");
        final org.hiero.mirrornode.topic.Topic topic = session.read(mirror -> mirror.topic().findById(topicId));
        return topic == null ? null : Topics.toTopic(topic);
    }

    @Override
    public Page<Topic> getAll() {
        throw new ServiceException("The Mirror Node client offers no query for all topics", null);
    }

    @Override
    public void deleteTopic(final Address topicId) {
        Objects.requireNonNull(topicId, "topicId must not be null");
        session.execute(new TopicDeleteTransaction(topicId));
    }

    /// Submits the message in chunks of at most `maxChunkBytes` bytes, one after the other, and returns the whole
    /// message with the sequence number and the consensus timestamp of its last chunk (rules message-chunk-size,
    /// message-chunks-in-order and submitted-message of `service-topic.md`).
    @Override
    public TopicMessage submitMessage(final Address topicId, final byte[] message) {
        Objects.requireNonNull(topicId, "topicId must not be null");
        Objects.requireNonNull(message, "message must not be null");
        if (message.length < 1) {
            throw new IllegalArgumentException("message must contain at least 1 element(s)");
        }
        final int chunkSize = config.maxChunkBytes();
        final int total = (message.length + chunkSize - 1) / chunkSize;
        TransactionId initial = null;
        TopicMessageSubmitReceipt last = null;
        ZonedDateTime recordTimestamp = null;
        for (int number = 1; number <= total; number++) {
            final byte[] part = Arrays.copyOfRange(message, (number - 1) * chunkSize,
                    Math.min(message.length, number * chunkSize));
            final TopicMessageChunk chunk = total == 1 ? null : new TopicMessageChunk(number, total, initial);
            final TopicMessageSubmitTransaction transaction = new TopicMessageSubmitTransaction(topicId, part, chunk);
            if (number == total && config.consensusTimestampSource() == ConsensusTimestampSource.RECORD) {
                final Record<TopicMessageSubmitReceipt> record = session.executeWithRecord(transaction);
                last = record.receipt();
                recordTimestamp = record.consensusTimestamp();
            } else {
                last = session.execute(transaction);
            }
            if (number == 1) {
                initial = last.transactionId();
            }
        }
        final long sequenceNumber = last.sequenceNumber();
        final ZonedDateTime consensusTimestamp = recordTimestamp != null ? recordTimestamp
                : mirrorNodeTimestamp(topicId, sequenceNumber);
        return new TopicMessage(consensusTimestamp, message, session.operatorAccountId(), sequenceNumber, topicId);
    }

    /// The consensus timestamp of a message as the Mirror Node has it, once it has caught up to the writes of the
    /// session.
    private ZonedDateTime mirrorNodeTimestamp(final Address topicId, final long sequenceNumber) {
        final org.hiero.mirrornode.topic.TopicMessage message =
                session.read(mirror -> mirror.topic().getMessageBySequenceNumber(topicId, sequenceNumber));
        if (message == null) {
            throw new ServiceException("The Mirror Node does not know message " + sequenceNumber + " of topic "
                    + topicId, null);
        }
        return message.consensusTimestamp();
    }

    @Override
    public Page<TopicMessage> getMessages(final Address topicId) {
        Objects.requireNonNull(topicId, "topicId must not be null");
        return MappedPage.of(session.read(mirror -> mirror.topic().getMessages(topicId)),
                message -> Topics.toWholeMessage(session.mirrorNode().topic(), message));
    }

    @Override
    public @Nullable TopicMessage getMessageBySequenceNumber(final Address topicId, final long sequenceNumber) {
        Objects.requireNonNull(topicId, "topicId must not be null");
        final org.hiero.mirrornode.topic.TopicMessage message =
                session.read(mirror -> mirror.topic().getMessageBySequenceNumber(topicId, sequenceNumber));
        if (message == null) {
            return null;
        }
        try {
            return Topics.toWholeMessage(session.mirrorNode().topic(), message);
        } catch (final RuntimeException e) {
            throw new ServiceException("Reading the chunks of message " + sequenceNumber + " of topic " + topicId
                    + " failed: " + e.getMessage(), e);
        }
    }

    @Override
    public HieroStream<TopicMessage> subscribe(final Address topicId) {
        Objects.requireNonNull(topicId, "topicId must not be null");
        return new TopicMessageStream(session, topicId);
    }

    private static void checkMemo(final String memo) {
        Objects.requireNonNull(memo, "memo must not be null");
        if (memo.getBytes(StandardCharsets.UTF_8).length > 100) {
            throw new IllegalArgumentException("memo must be at most 100 bytes long in UTF-8");
        }
    }
}
