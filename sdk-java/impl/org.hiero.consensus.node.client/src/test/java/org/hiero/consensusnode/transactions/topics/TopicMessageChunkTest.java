package org.hiero.consensusnode.transactions.topics;

import static org.hiero.sdk.testing.Testing.assertValue;
import static org.junit.jupiter.api.Assertions.*;

import org.hiero.ledger.Address;
import org.hiero.ledger.TransactionId;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of `TopicMessageChunk`, generated from the specs.
@DisplayName("TopicMessageChunk")
class TopicMessageChunkTest {

    @Test
    @DisplayName("creates a TopicMessageChunk and returns the values")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageChunk/create")
    void shouldCreateAndReturnTheValues() {
        final int number = numberValue();
        final int total = totalValue();
        final @Nullable TransactionId initialTransactionId = initialTransactionIdValue();
        final TopicMessageChunk subject = new TopicMessageChunk(number, total, initialTransactionId);
        assertValue(number, subject.number());
        assertValue(total, subject.total());
        assertValue(initialTransactionId, subject.initialTransactionId());
    }

    @Test
    @DisplayName("number: accepts the minimum (1)")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageChunk/number/accepts-at-minimum")
    void shouldAcceptNumberAtMinimum() {
        final int value = 1;
        final TopicMessageChunk subject = new TopicMessageChunk(value, totalValue(), initialTransactionIdValue());
        assertValue(value, subject.number());
    }

    @Test
    @DisplayName("number: accepts the maximum (2147483647)")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageChunk/number/accepts-at-maximum")
    void shouldAcceptNumberAtMaximum() {
        final int value = 2147483647;
        final TopicMessageChunk subject = new TopicMessageChunk(value, totalValue(), initialTransactionIdValue());
        assertValue(value, subject.number());
    }

    @Test
    @DisplayName("number: rejects a value below the minimum (0)")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageChunk/number/rejects-below-minimum")
    void shouldRejectNumberBelowMinimum() {
        assertThrows(IllegalArgumentException.class, () -> new TopicMessageChunk(0, totalValue(), initialTransactionIdValue()));
    }

    @Test
    @DisplayName("total: accepts the minimum (1)")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageChunk/total/accepts-at-minimum")
    void shouldAcceptTotalAtMinimum() {
        final int value = 1;
        final TopicMessageChunk subject = new TopicMessageChunk(numberValue(), value, initialTransactionIdValue());
        assertValue(value, subject.total());
    }

    @Test
    @DisplayName("total: accepts the maximum (2147483647)")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageChunk/total/accepts-at-maximum")
    void shouldAcceptTotalAtMaximum() {
        final int value = 2147483647;
        final TopicMessageChunk subject = new TopicMessageChunk(numberValue(), value, initialTransactionIdValue());
        assertValue(value, subject.total());
    }

    @Test
    @DisplayName("total: rejects a value below the minimum (0)")
    @Tag("testId:consensusnode.transactions.topics.TopicMessageChunk/total/rejects-below-minimum")
    void shouldRejectTotalBelowMinimum() {
        assertThrows(IllegalArgumentException.class, () -> new TopicMessageChunk(numberValue(), 0, initialTransactionIdValue()));
    }

    private static int numberValue() {
        return 1;
    }

    private static int totalValue() {
        return 1;
    }

    private static TransactionId initialTransactionIdValue() {
        return TransactionId.generateTransactionId(new Address(0L, 0L, "", 1001L));
    }

    private static TopicMessageChunk create() {
        return new TopicMessageChunk(numberValue(), totalValue(), initialTransactionIdValue());
    }
}
