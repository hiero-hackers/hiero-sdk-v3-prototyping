package org.hiero.mirrornode.topic;

import static org.hiero.sdk.testing.Testing.assertValue;
import static org.junit.jupiter.api.Assertions.*;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import org.hiero.ledger.AccountId;
import org.hiero.ledger.Address;
import org.hiero.ledger.TransactionId;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of `TopicMessage`, generated from the specs.
@DisplayName("TopicMessage")
class TopicMessageTest {

    @Test
    @DisplayName("creates a TopicMessage and returns the values")
    @Tag("testId:mirrornode.topic.TopicMessage/create")
    void shouldCreateAndReturnTheValues() {
        final @Nullable ChunkInfo chunkInfo = chunkInfoValue();
        final ZonedDateTime consensusTimestamp = consensusTimestampValue();
        final byte[] message = messageValue();
        final AccountId payerAccountId = payerAccountIdValue();
        final byte[] runningHash = runningHashValue();
        final int runningHashVersion = runningHashVersionValue();
        final long sequenceNumber = sequenceNumberValue();
        final Address topicId = topicIdValue();
        final TopicMessage subject = new TopicMessage(chunkInfo, consensusTimestamp, message, payerAccountId, runningHash, runningHashVersion, sequenceNumber, topicId);
        assertValue(chunkInfo, subject.chunkInfo());
        assertValue(consensusTimestamp, subject.consensusTimestamp());
        assertValue(message, subject.message());
        assertValue(payerAccountId, subject.payerAccountId());
        assertValue(runningHash, subject.runningHash());
        assertValue(runningHashVersion, subject.runningHashVersion());
        assertValue(sequenceNumber, subject.sequenceNumber());
        assertValue(topicId, subject.topicId());
    }

    @Test
    @DisplayName("the builder builds the values of the constructor")
    @Tag("testId:mirrornode.topic.TopicMessage/builder/builds")
    void shouldBuildTheValuesOfTheConstructor() {
        final @Nullable ChunkInfo chunkInfo = chunkInfoValue();
        final ZonedDateTime consensusTimestamp = consensusTimestampValue();
        final byte[] message = messageValue();
        final AccountId payerAccountId = payerAccountIdValue();
        final byte[] runningHash = runningHashValue();
        final int runningHashVersion = runningHashVersionValue();
        final long sequenceNumber = sequenceNumberValue();
        final Address topicId = topicIdValue();
        final TopicMessage subject = TopicMessage.builder()
                .chunkInfo(chunkInfo)
                .consensusTimestamp(consensusTimestamp)
                .message(message)
                .payerAccountId(payerAccountId)
                .runningHash(runningHash)
                .runningHashVersion(runningHashVersion)
                .sequenceNumber(sequenceNumber)
                .topicId(topicId)
                .build();
        assertValue(chunkInfo, subject.chunkInfo());
        assertValue(consensusTimestamp, subject.consensusTimestamp());
        assertValue(message, subject.message());
        assertValue(payerAccountId, subject.payerAccountId());
        assertValue(runningHash, subject.runningHash());
        assertValue(runningHashVersion, subject.runningHashVersion());
        assertValue(sequenceNumber, subject.sequenceNumber());
        assertValue(topicId, subject.topicId());
    }

    @Test
    @DisplayName("a value that is not set is null or its default value")
    @Tag("testId:mirrornode.topic.TopicMessage/builder/optional-values")
    void shouldBuildWithoutTheOptionalValues() {
        final TopicMessage subject = TopicMessage.builder()
                .consensusTimestamp(consensusTimestampValue())
                .message(messageValue())
                .payerAccountId(payerAccountIdValue())
                .runningHash(runningHashValue())
                .runningHashVersion(runningHashVersionValue())
                .sequenceNumber(sequenceNumberValue())
                .topicId(topicIdValue())
                .build();
        assertNull(subject.chunkInfo());
    }

    @Test
    @DisplayName("the builder rejects a missing required value")
    @Tag("testId:mirrornode.topic.TopicMessage/builder/rejects-missing-value")
    void shouldRejectAMissingRequiredValue() {
        assertThrows(NullPointerException.class, () -> TopicMessage.builder().build());
    }

    @Test
    @DisplayName("rejects null for consensusTimestamp")
    @Tag("testId:mirrornode.topic.TopicMessage/consensusTimestamp/rejects-null")
    void shouldRejectNullConsensusTimestamp() {
        assertThrows(NullPointerException.class, () -> new TopicMessage(chunkInfoValue(), (ZonedDateTime) null, messageValue(), payerAccountIdValue(), runningHashValue(), runningHashVersionValue(), sequenceNumberValue(), topicIdValue()));
    }

    @Test
    @DisplayName("rejects null for message")
    @Tag("testId:mirrornode.topic.TopicMessage/message/rejects-null")
    void shouldRejectNullMessage() {
        assertThrows(NullPointerException.class, () -> new TopicMessage(chunkInfoValue(), consensusTimestampValue(), (byte[]) null, payerAccountIdValue(), runningHashValue(), runningHashVersionValue(), sequenceNumberValue(), topicIdValue()));
    }

    @Test
    @DisplayName("the constructor copies message; the accessor returns a copy")
    @Tag("testId:mirrornode.topic.TopicMessage/message/copies-in")
    void shouldCopyMessageIn() {
        final byte[] value = messageValue();
        final byte[] expected = value.clone();
        final TopicMessage subject = new TopicMessage(chunkInfoValue(), consensusTimestampValue(), value, payerAccountIdValue(), runningHashValue(), runningHashVersionValue(), sequenceNumberValue(), topicIdValue());
        value[0] = (byte) (value[0] + 1);
        assertValue(expected, subject.message());
        final byte[] returned = subject.message();
        assertNotNull(returned);
        returned[0] = (byte) (returned[0] + 1);
        assertValue(expected, subject.message());
    }

    @Test
    @DisplayName("rejects null for payerAccountId")
    @Tag("testId:mirrornode.topic.TopicMessage/payerAccountId/rejects-null")
    void shouldRejectNullPayerAccountId() {
        assertThrows(NullPointerException.class, () -> new TopicMessage(chunkInfoValue(), consensusTimestampValue(), messageValue(), (AccountId) null, runningHashValue(), runningHashVersionValue(), sequenceNumberValue(), topicIdValue()));
    }

    @Test
    @DisplayName("rejects null for runningHash")
    @Tag("testId:mirrornode.topic.TopicMessage/runningHash/rejects-null")
    void shouldRejectNullRunningHash() {
        assertThrows(NullPointerException.class, () -> new TopicMessage(chunkInfoValue(), consensusTimestampValue(), messageValue(), payerAccountIdValue(), (byte[]) null, runningHashVersionValue(), sequenceNumberValue(), topicIdValue()));
    }

    @Test
    @DisplayName("the constructor copies runningHash; the accessor returns a copy")
    @Tag("testId:mirrornode.topic.TopicMessage/runningHash/copies-in")
    void shouldCopyRunningHashIn() {
        final byte[] value = runningHashValue();
        final byte[] expected = value.clone();
        final TopicMessage subject = new TopicMessage(chunkInfoValue(), consensusTimestampValue(), messageValue(), payerAccountIdValue(), value, runningHashVersionValue(), sequenceNumberValue(), topicIdValue());
        value[0] = (byte) (value[0] + 1);
        assertValue(expected, subject.runningHash());
        final byte[] returned = subject.runningHash();
        assertNotNull(returned);
        returned[0] = (byte) (returned[0] + 1);
        assertValue(expected, subject.runningHash());
    }

    @Test
    @DisplayName("runningHashVersion: accepts the minimum (-2147483648)")
    @Tag("testId:mirrornode.topic.TopicMessage/runningHashVersion/accepts-at-minimum")
    void shouldAcceptRunningHashVersionAtMinimum() {
        final int value = Integer.MIN_VALUE;
        final TopicMessage subject = new TopicMessage(chunkInfoValue(), consensusTimestampValue(), messageValue(), payerAccountIdValue(), runningHashValue(), value, sequenceNumberValue(), topicIdValue());
        assertValue(value, subject.runningHashVersion());
    }

    @Test
    @DisplayName("runningHashVersion: accepts the maximum (2147483647)")
    @Tag("testId:mirrornode.topic.TopicMessage/runningHashVersion/accepts-at-maximum")
    void shouldAcceptRunningHashVersionAtMaximum() {
        final int value = 2147483647;
        final TopicMessage subject = new TopicMessage(chunkInfoValue(), consensusTimestampValue(), messageValue(), payerAccountIdValue(), runningHashValue(), value, sequenceNumberValue(), topicIdValue());
        assertValue(value, subject.runningHashVersion());
    }

    @Test
    @DisplayName("sequenceNumber: accepts the minimum (-9223372036854775808)")
    @Tag("testId:mirrornode.topic.TopicMessage/sequenceNumber/accepts-at-minimum")
    void shouldAcceptSequenceNumberAtMinimum() {
        final long value = -9223372036854775808L;
        final TopicMessage subject = new TopicMessage(chunkInfoValue(), consensusTimestampValue(), messageValue(), payerAccountIdValue(), runningHashValue(), runningHashVersionValue(), value, topicIdValue());
        assertValue(value, subject.sequenceNumber());
    }

    @Test
    @DisplayName("sequenceNumber: accepts the maximum (9223372036854775807)")
    @Tag("testId:mirrornode.topic.TopicMessage/sequenceNumber/accepts-at-maximum")
    void shouldAcceptSequenceNumberAtMaximum() {
        final long value = 9223372036854775807L;
        final TopicMessage subject = new TopicMessage(chunkInfoValue(), consensusTimestampValue(), messageValue(), payerAccountIdValue(), runningHashValue(), runningHashVersionValue(), value, topicIdValue());
        assertValue(value, subject.sequenceNumber());
    }

    @Test
    @DisplayName("rejects null for topicId")
    @Tag("testId:mirrornode.topic.TopicMessage/topicId/rejects-null")
    void shouldRejectNullTopicId() {
        assertThrows(NullPointerException.class, () -> new TopicMessage(chunkInfoValue(), consensusTimestampValue(), messageValue(), payerAccountIdValue(), runningHashValue(), runningHashVersionValue(), sequenceNumberValue(), (Address) null));
    }

    private static ChunkInfo chunkInfoValue() {
        return new ChunkInfo(TransactionId.generateTransactionId(new Address(0L, 0L, "", 1001L)), 1, 1, 1, true);
    }

    private static ZonedDateTime consensusTimestampValue() {
        return ZonedDateTime.of(2024, 1, 1, 12, 0, 0, 0, ZoneOffset.UTC);
    }

    private static byte[] messageValue() {
        return new byte[] {1, 2, 3};
    }

    private static AccountId payerAccountIdValue() {
        return new AccountId(0L, 0L, "", 1001L, null, null);
    }

    private static byte[] runningHashValue() {
        return new byte[] {1, 2, 3};
    }

    private static int runningHashVersionValue() {
        return 1;
    }

    private static long sequenceNumberValue() {
        return 1L;
    }

    private static Address topicIdValue() {
        return new Address(0L, 0L, "", 1001L);
    }

    private static TopicMessage create() {
        return new TopicMessage(chunkInfoValue(), consensusTimestampValue(), messageValue(), payerAccountIdValue(), runningHashValue(), runningHashVersionValue(), sequenceNumberValue(), topicIdValue());
    }
}
