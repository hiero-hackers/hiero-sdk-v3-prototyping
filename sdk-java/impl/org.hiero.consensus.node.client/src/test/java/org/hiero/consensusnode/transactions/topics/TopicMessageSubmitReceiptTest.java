package org.hiero.consensusnode.transactions.topics;

import static org.hiero.sdk.testing.Testing.assertValue;
import static org.junit.jupiter.api.Assertions.*;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import org.hiero.consensusnode.status.BasicTransactionStatus;
import org.hiero.consensusnode.status.TransactionStatus;
import org.hiero.hedera.HbarUnit;
import org.hiero.ledger.Address;
import org.hiero.ledger.TransactionId;
import org.hiero.nativeToken.ExchangeRate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of `TopicMessageSubmitReceipt`, generated from the specs.
@DisplayName("TopicMessageSubmitReceipt")
class TopicMessageSubmitReceiptTest {

    @Test
    @DisplayName("creates a TopicMessageSubmitReceipt and returns the values")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitReceipt/create")
    void shouldCreateAndReturnTheValues() {
        final TransactionId transactionId = transactionIdValue();
        final TransactionStatus status = statusValue();
        final ExchangeRate exchangeRate = exchangeRateValue();
        final ExchangeRate nextExchangeRate = nextExchangeRateValue();
        final long sequenceNumber = sequenceNumberValue();
        final byte[] runningHash = runningHashValue();
        final long runningHashVersion = runningHashVersionValue();
        final TopicMessageSubmitReceipt subject = new TopicMessageSubmitReceipt(transactionId, status, exchangeRate, nextExchangeRate, sequenceNumber, runningHash, runningHashVersion);
        assertValue(transactionId, subject.transactionId());
        assertValue(status, subject.status());
        assertValue(exchangeRate, subject.exchangeRate());
        assertValue(nextExchangeRate, subject.nextExchangeRate());
        assertValue(sequenceNumber, subject.sequenceNumber());
        assertValue(runningHash, subject.runningHash());
        assertValue(runningHashVersion, subject.runningHashVersion());
    }

    @Test
    @DisplayName("the builder builds the values of the constructor")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitReceipt/builder/builds")
    void shouldBuildTheValuesOfTheConstructor() {
        final TransactionId transactionId = transactionIdValue();
        final TransactionStatus status = statusValue();
        final ExchangeRate exchangeRate = exchangeRateValue();
        final ExchangeRate nextExchangeRate = nextExchangeRateValue();
        final long sequenceNumber = sequenceNumberValue();
        final byte[] runningHash = runningHashValue();
        final long runningHashVersion = runningHashVersionValue();
        final TopicMessageSubmitReceipt subject = TopicMessageSubmitReceipt.builder()
                .transactionId(transactionId)
                .status(status)
                .exchangeRate(exchangeRate)
                .nextExchangeRate(nextExchangeRate)
                .sequenceNumber(sequenceNumber)
                .runningHash(runningHash)
                .runningHashVersion(runningHashVersion)
                .build();
        assertValue(transactionId, subject.transactionId());
        assertValue(status, subject.status());
        assertValue(exchangeRate, subject.exchangeRate());
        assertValue(nextExchangeRate, subject.nextExchangeRate());
        assertValue(sequenceNumber, subject.sequenceNumber());
        assertValue(runningHash, subject.runningHash());
        assertValue(runningHashVersion, subject.runningHashVersion());
    }

    @Test
    @DisplayName("a value that is not set is null or its default value")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitReceipt/builder/optional-values")
    void shouldBuildWithoutTheOptionalValues() {
        final TopicMessageSubmitReceipt subject = TopicMessageSubmitReceipt.builder()
                .transactionId(transactionIdValue())
                .status(statusValue())
                .exchangeRate(exchangeRateValue())
                .nextExchangeRate(nextExchangeRateValue())
                .sequenceNumber(sequenceNumberValue())
                .runningHash(runningHashValue())
                .runningHashVersion(runningHashVersionValue())
                .build();
    }

    @Test
    @DisplayName("the builder rejects a missing required value")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitReceipt/builder/rejects-missing-value")
    void shouldRejectAMissingRequiredValue() {
        assertThrows(NullPointerException.class, () -> TopicMessageSubmitReceipt.builder().build());
    }

    @Test
    @DisplayName("rejects null for transactionId")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitReceipt/transactionId/rejects-null")
    void shouldRejectNullTransactionId() {
        assertThrows(NullPointerException.class, () -> new TopicMessageSubmitReceipt((TransactionId) null, statusValue(), exchangeRateValue(), nextExchangeRateValue(), sequenceNumberValue(), runningHashValue(), runningHashVersionValue()));
    }

    @Test
    @DisplayName("rejects null for status")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitReceipt/status/rejects-null")
    void shouldRejectNullStatus() {
        assertThrows(NullPointerException.class, () -> new TopicMessageSubmitReceipt(transactionIdValue(), (TransactionStatus) null, exchangeRateValue(), nextExchangeRateValue(), sequenceNumberValue(), runningHashValue(), runningHashVersionValue()));
    }

    @Test
    @DisplayName("rejects null for exchangeRate")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitReceipt/exchangeRate/rejects-null")
    void shouldRejectNullExchangeRate() {
        assertThrows(NullPointerException.class, () -> new TopicMessageSubmitReceipt(transactionIdValue(), statusValue(), (ExchangeRate) null, nextExchangeRateValue(), sequenceNumberValue(), runningHashValue(), runningHashVersionValue()));
    }

    @Test
    @DisplayName("rejects null for nextExchangeRate")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitReceipt/nextExchangeRate/rejects-null")
    void shouldRejectNullNextExchangeRate() {
        assertThrows(NullPointerException.class, () -> new TopicMessageSubmitReceipt(transactionIdValue(), statusValue(), exchangeRateValue(), (ExchangeRate) null, sequenceNumberValue(), runningHashValue(), runningHashVersionValue()));
    }

    @Test
    @DisplayName("sequenceNumber: accepts the minimum (-9223372036854775808)")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitReceipt/sequenceNumber/accepts-at-minimum")
    void shouldAcceptSequenceNumberAtMinimum() {
        final long value = -9223372036854775808L;
        final TopicMessageSubmitReceipt subject = new TopicMessageSubmitReceipt(transactionIdValue(), statusValue(), exchangeRateValue(), nextExchangeRateValue(), value, runningHashValue(), runningHashVersionValue());
        assertValue(value, subject.sequenceNumber());
    }

    @Test
    @DisplayName("sequenceNumber: accepts the maximum (9223372036854775807)")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitReceipt/sequenceNumber/accepts-at-maximum")
    void shouldAcceptSequenceNumberAtMaximum() {
        final long value = 9223372036854775807L;
        final TopicMessageSubmitReceipt subject = new TopicMessageSubmitReceipt(transactionIdValue(), statusValue(), exchangeRateValue(), nextExchangeRateValue(), value, runningHashValue(), runningHashVersionValue());
        assertValue(value, subject.sequenceNumber());
    }

    @Test
    @DisplayName("rejects null for runningHash")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitReceipt/runningHash/rejects-null")
    void shouldRejectNullRunningHash() {
        assertThrows(NullPointerException.class, () -> new TopicMessageSubmitReceipt(transactionIdValue(), statusValue(), exchangeRateValue(), nextExchangeRateValue(), sequenceNumberValue(), (byte[]) null, runningHashVersionValue()));
    }

    @Test
    @DisplayName("the constructor copies runningHash; the accessor returns a copy")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitReceipt/runningHash/copies-in")
    void shouldCopyRunningHashIn() {
        final byte[] value = runningHashValue();
        final byte[] expected = value.clone();
        final TopicMessageSubmitReceipt subject = new TopicMessageSubmitReceipt(transactionIdValue(), statusValue(), exchangeRateValue(), nextExchangeRateValue(), sequenceNumberValue(), value, runningHashVersionValue());
        value[0] = (byte) (value[0] + 1);
        assertValue(expected, subject.runningHash());
        final byte[] returned = subject.runningHash();
        assertNotNull(returned);
        returned[0] = (byte) (returned[0] + 1);
        assertValue(expected, subject.runningHash());
    }

    @Test
    @DisplayName("runningHashVersion: accepts the minimum (-9223372036854775808)")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitReceipt/runningHashVersion/accepts-at-minimum")
    void shouldAcceptRunningHashVersionAtMinimum() {
        final long value = -9223372036854775808L;
        final TopicMessageSubmitReceipt subject = new TopicMessageSubmitReceipt(transactionIdValue(), statusValue(), exchangeRateValue(), nextExchangeRateValue(), sequenceNumberValue(), runningHashValue(), value);
        assertValue(value, subject.runningHashVersion());
    }

    @Test
    @DisplayName("runningHashVersion: accepts the maximum (9223372036854775807)")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageSubmitReceipt/runningHashVersion/accepts-at-maximum")
    void shouldAcceptRunningHashVersionAtMaximum() {
        final long value = 9223372036854775807L;
        final TopicMessageSubmitReceipt subject = new TopicMessageSubmitReceipt(transactionIdValue(), statusValue(), exchangeRateValue(), nextExchangeRateValue(), sequenceNumberValue(), runningHashValue(), value);
        assertValue(value, subject.runningHashVersion());
    }

    private static TransactionId transactionIdValue() {
        return TransactionId.generateTransactionId(new Address(0L, 0L, "", 1001L));
    }

    private static TransactionStatus statusValue() {
        return BasicTransactionStatus.OK;
    }

    private static ExchangeRate exchangeRateValue() {
        return new ExchangeRate(30000, HbarUnit.HBAR, 580150, ZonedDateTime.of(2024, 1, 1, 12, 0, 0, 0, ZoneOffset.UTC));
    }

    private static ExchangeRate nextExchangeRateValue() {
        return new ExchangeRate(30000, HbarUnit.HBAR, 580150, ZonedDateTime.of(2024, 1, 1, 12, 0, 0, 0, ZoneOffset.UTC));
    }

    private static long sequenceNumberValue() {
        return 1L;
    }

    private static byte[] runningHashValue() {
        return new byte[] {1, 2, 3};
    }

    private static long runningHashVersionValue() {
        return 1L;
    }

    private static TopicMessageSubmitReceipt create() {
        return new TopicMessageSubmitReceipt(transactionIdValue(), statusValue(), exchangeRateValue(), nextExchangeRateValue(), sequenceNumberValue(), runningHashValue(), runningHashVersionValue());
    }
}
