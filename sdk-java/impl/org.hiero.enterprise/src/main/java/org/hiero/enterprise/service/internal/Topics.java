package org.hiero.enterprise.service.internal;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import org.hiero.enterprise.service.topic.Topic;
import org.hiero.enterprise.service.topic.TopicMessage;
import org.hiero.ledger.TransactionId;
import org.hiero.mirrornode.topic.ChunkInfo;
import org.hiero.mirrornode.topic.TopicRepository;
import org.jspecify.annotations.Nullable;

/// Conversions of the topic data of the Mirror Node into the types of the topic service.
public final class Topics {

    private Topics() {
    }

    /// Converts a topic of the Mirror Node. A topic without a creation time is taken as created at the start of its
    /// current state.
    ///
    /// @param topic the topic of the Mirror Node
    /// @return the topic
    public static Topic toTopic(final org.hiero.mirrornode.topic.Topic topic) {
        final var created = topic.createdTimestamp();
        return new Topic(topic.topicId(), topic.adminAuthority(), topic.submitAuthority(),
                created != null ? created : topic.timestamp().from(), topic.memo());
    }

    /// Converts a topic message of the Mirror Node into the whole message it ends (rule whole-messages-are-read of
    /// `service-topic.md`). A message in one transaction is converted as it is. The last chunk of a message in
    /// several chunks is put together with the chunks before it, which are read from the Mirror Node by their
    /// sequence numbers, going back no further than the valid start of the first chunk. Any other chunk, and a last
    /// chunk whose earlier chunks are not all found, ends no whole message.
    ///
    /// The Mirror Node client returns a message as UTF-8 text; it is converted back into its UTF-8 bytes.
    ///
    /// @param topics  the topic repository of the Mirror Node, which reads the earlier chunks
    /// @param message the message (or chunk) of the Mirror Node
    /// @return the whole message, `null` if the message ends none
    public static @Nullable TopicMessage toWholeMessage(final TopicRepository topics,
                                                        final org.hiero.mirrornode.topic.TopicMessage message) {
        final ChunkInfo chunk = message.chunkInfo();
        if (chunk == null || chunk.total() <= 1) {
            return toMessage(message, bytes(message));
        }
        if (chunk.number() != chunk.total()) {
            return null;
        }
        final byte[][] parts = new byte[chunk.total()][];
        parts[chunk.total() - 1] = bytes(message);
        int missing = chunk.total() - 1;
        final ZonedDateTime firstValidStart = chunk.initialTransactionId().validStart();
        for (long sequenceNumber = message.sequenceNumber() - 1; missing > 0 && sequenceNumber >= 1;
             sequenceNumber--) {
            final org.hiero.mirrornode.topic.TopicMessage earlier = DefaultSession.await(
                    topics.getMessageBySequenceNumber(message.topicId(), sequenceNumber));
            if (earlier == null) {
                continue;
            }
            if (earlier.consensusTimestamp().isBefore(firstValidStart)) {
                break;
            }
            final ChunkInfo info = earlier.chunkInfo();
            if (info != null && info.total() == chunk.total() && info.number() >= 1 && info.number() < chunk.total()
                    && parts[info.number() - 1] == null
                    && sameTransaction(info.initialTransactionId(), chunk.initialTransactionId())) {
                parts[info.number() - 1] = bytes(earlier);
                missing--;
            }
        }
        if (missing > 0) {
            return null;
        }
        final ByteArrayOutputStream whole = new ByteArrayOutputStream();
        for (final byte[] part : parts) {
            whole.writeBytes(part);
        }
        return toMessage(message, whole.toByteArray());
    }

    private static TopicMessage toMessage(final org.hiero.mirrornode.topic.TopicMessage message, final byte[] bytes) {
        return new TopicMessage(message.consensusTimestamp(), bytes, message.payerAccountId(),
                message.sequenceNumber(), message.topicId());
    }

    private static byte[] bytes(final org.hiero.mirrornode.topic.TopicMessage message) {
        return message.message().getBytes(StandardCharsets.UTF_8);
    }

    private static boolean sameTransaction(final TransactionId a, final TransactionId b) {
        return a.accountId().equals(b.accountId()) && a.validStart().toInstant().equals(b.validStart().toInstant());
    }
}
