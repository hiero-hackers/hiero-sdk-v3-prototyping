package org.hiero.enterprise.service.internal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import org.hiero.common.Page;
import org.hiero.enterprise.service.topic.TopicMessage;
import org.hiero.ledger.AccountId;
import org.hiero.ledger.Address;
import org.hiero.ledger.TransactionId;
import org.hiero.mirrornode.common.Order;
import org.hiero.mirrornode.topic.ChunkInfo;
import org.hiero.mirrornode.topic.Topic;
import org.hiero.mirrornode.topic.TopicRepository;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of how the topic service puts the chunks of a message read from the Mirror Node together (rule
/// whole-messages-are-read of `service-topic.md`). The Mirror Node is a map of sequence numbers to messages.
@DisplayName("Topics: whole messages")
class TopicsTest {

    private static final Address TOPIC = new Address(0L, 0L, "", 1234L);
    private static final AccountId PAYER = new AccountId(0L, 0L, "", 1001L, null, null);
    private static final ZonedDateTime START = ZonedDateTime.parse("2019-04-01T22:42:22Z");
    private static final TransactionId FIRST = TransactionId.fromString("0.0.1001@1554158542.000000000");
    private static final TransactionId OTHER = TransactionId.fromString("0.0.1001@1554158543.000000000");

    @Test
    @DisplayName("a message in one transaction is read as it is")
    @Tag("testId:impl/topics/a-message-in-one-transaction-is-read-as-it-is")
    @Tag("rule:enterprise.service.topic/whole-messages-are-read")
    void aMessageInOneTransactionIsReadAsItIs() {
        // given
        final FakeTopics topics = new FakeTopics();
        final var single = topics.add(7, null, "hello");

        // when
        final TopicMessage message = Topics.toWholeMessage(topics, single);

        // then
        assertNotNull(message);
        assertArrayEquals("hello".getBytes(StandardCharsets.UTF_8), message.message());
        assertEquals(7L, message.sequenceNumber());
        assertEquals(PAYER, message.payerAccountId());
    }

    @Test
    @DisplayName("the last chunk ends the whole message, put together from its chunks also when others come between")
    @Tag("testId:impl/topics/the-last-chunk-ends-the-whole-message")
    @Tag("rule:enterprise.service.topic/whole-messages-are-read")
    void theLastChunkEndsTheWholeMessage() {
        // given
        final FakeTopics topics = new FakeTopics();
        topics.add(7, chunk(FIRST, 1, 3), "Hel");
        topics.add(8, null, "another message");
        topics.add(9, chunk(OTHER, 1, 2), "a chunk of another message");
        topics.add(10, chunk(FIRST, 2, 3), "lo, ");
        final var last = topics.add(12, chunk(FIRST, 3, 3), "Hiero!");

        // when
        final TopicMessage message = Topics.toWholeMessage(topics, last);

        // then
        assertNotNull(message);
        assertArrayEquals("Hello, Hiero!".getBytes(StandardCharsets.UTF_8), message.message());
        assertEquals(12L, message.sequenceNumber());
        assertEquals(last.consensusTimestamp(), message.consensusTimestamp());
    }

    @Test
    @DisplayName("a chunk that is not the last one ends no message")
    @Tag("testId:impl/topics/a-chunk-that-is-not-the-last-one-ends-no-message")
    @Tag("rule:enterprise.service.topic/whole-messages-are-read")
    void aChunkThatIsNotTheLastOneEndsNoMessage() {
        // given
        final FakeTopics topics = new FakeTopics();
        final var first = topics.add(7, chunk(FIRST, 1, 2), "Hel");

        // when / then
        assertNull(Topics.toWholeMessage(topics, first));
    }

    @Test
    @DisplayName("a last chunk whose earlier chunks are missing ends no message")
    @Tag("testId:impl/topics/an-incomplete-message-is-not-read")
    @Tag("rule:enterprise.service.topic/whole-messages-are-read")
    void anIncompleteMessageIsNotRead() {
        // given
        final FakeTopics topics = new FakeTopics();
        topics.add(7, chunk(FIRST, 1, 3), "Hel");
        final var last = topics.add(8, chunk(FIRST, 3, 3), "Hiero!");

        // when / then
        assertNull(Topics.toWholeMessage(topics, last));
    }

    @Test
    @DisplayName("chunks cut inside a UTF-8 character are put together into the original bytes")
    @Tag("testId:impl/topics/chunks-cut-inside-a-utf-8-character-are-put-together-unchanged")
    @Tag("rule:enterprise.service.topic/whole-messages-are-read")
    void chunksCutInsideAUtf8CharacterArePutTogetherUnchanged() {
        // given: "ä" is C3 A4 in UTF-8, cut between its two bytes
        final FakeTopics topics = new FakeTopics();
        topics.add(7, chunk(FIRST, 1, 2), new byte[] {0x61, (byte) 0xC3});
        final var last = topics.add(8, chunk(FIRST, 2, 2), new byte[] {(byte) 0xA4, 0x62});

        // when
        final TopicMessage message = Topics.toWholeMessage(topics, last);

        // then
        assertNotNull(message);
        assertArrayEquals("aäb".getBytes(StandardCharsets.UTF_8), message.message());
    }

    private static ChunkInfo chunk(final TransactionId initial, final int number, final int total) {
        return new ChunkInfo(initial, 0, number, total, false);
    }

    /// A topic of the Mirror Node: its messages by sequence number.
    private static final class FakeTopics implements TopicRepository {

        private final Map<Long, org.hiero.mirrornode.topic.TopicMessage> messages = new HashMap<>();

        org.hiero.mirrornode.topic.TopicMessage add(final long sequenceNumber, final @Nullable ChunkInfo chunk,
                                                    final String text) {
            return add(sequenceNumber, chunk, text.getBytes(StandardCharsets.UTF_8));
        }

        org.hiero.mirrornode.topic.TopicMessage add(final long sequenceNumber, final @Nullable ChunkInfo chunk,
                                                    final byte[] bytes) {
            final org.hiero.mirrornode.topic.TopicMessage message = new org.hiero.mirrornode.topic.TopicMessage(chunk,
                    START.plusSeconds(sequenceNumber), bytes, PAYER, new byte[48], 3, sequenceNumber, TOPIC);
            messages.put(sequenceNumber, message);
            return message;
        }

        @Override
        public CompletionStage<org.hiero.mirrornode.topic.@Nullable TopicMessage> getMessageBySequenceNumber(
                final Address topicId, final long sequenceNumber) {
            return CompletableFuture.completedFuture(messages.get(sequenceNumber));
        }

        @Override
        public CompletionStage<@Nullable Topic> findById(final Address topicId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public CompletionStage<Page<org.hiero.mirrornode.topic.TopicMessage>> getMessages(final Address topicId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public CompletionStage<Page<org.hiero.mirrornode.topic.TopicMessage>> getMessages(final Address topicId,
                final @Nullable Integer limit, final @Nullable Order order,
                final @Nullable Long sequenceNumber, final List<String> timestamp) {
            throw new UnsupportedOperationException();
        }

        @Override
        public CompletionStage<org.hiero.mirrornode.topic.@Nullable TopicMessage> getMessageByTimestamp(
                final ZonedDateTime timestamp) {
            throw new UnsupportedOperationException();
        }
    }
}
