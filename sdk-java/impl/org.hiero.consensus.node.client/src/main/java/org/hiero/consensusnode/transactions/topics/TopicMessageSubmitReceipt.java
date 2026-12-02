package org.hiero.consensusnode.transactions.topics;

import java.util.Arrays;
import java.util.Objects;
import org.hiero.consensusnode.status.TransactionStatus;
import org.hiero.consensusnode.transactions.Receipt;
import org.hiero.ledger.TransactionId;
import org.hiero.nativeToken.ExchangeRate;
import org.jspecify.annotations.Nullable;

public final class TopicMessageSubmitReceipt extends Receipt {

    private final long sequenceNumber;
    private final byte[] runningHash;
    private final long runningHashVersion;

    /// Creates a new `TopicMessageSubmitReceipt`.
    ///
    /// @throws NullPointerException if a required value is `null`
    public TopicMessageSubmitReceipt(
            final TransactionId transactionId,
            final TransactionStatus status,
            final ExchangeRate exchangeRate,
            final ExchangeRate nextExchangeRate,
            final long sequenceNumber,
            final byte[] runningHash,
            final long runningHashVersion) {
        super(transactionId, status, exchangeRate, nextExchangeRate);
        this.sequenceNumber = sequenceNumber;
        Objects.requireNonNull(runningHash, "runningHash must not be null");
        this.runningHash = runningHash.clone();
        this.runningHashVersion = runningHashVersion;
    }

    /// the number of the message in the topic: 1 for the first message
    public long sequenceNumber() {
        return sequenceNumber;
    }

    /// the running hash (SHA-384) of the topic after this message
    public byte[] runningHash() {
        return runningHash.clone();
    }

    /// the version of the running hash algorithm; 3 for new messages
    public long runningHashVersion() {
        return runningHashVersion;
    }

    /// Returns a builder for a new `TopicMessageSubmitReceipt`.
    ///
    /// @return the builder
    public static Builder builder() {
        return new Builder();
    }

    /// The builder of `TopicMessageSubmitReceipt`.
    ///
    /// `build()` creates the `TopicMessageSubmitReceipt` of the values set one by one.
    ///
    /// A value that is not set is `null`, or has its default value.
    public static final class Builder {

        private @Nullable TransactionId transactionId;
        private @Nullable TransactionStatus status;
        private @Nullable ExchangeRate exchangeRate;
        private @Nullable ExchangeRate nextExchangeRate;
        private @Nullable Long sequenceNumber;
        private byte @Nullable [] runningHash;
        private @Nullable Long runningHashVersion;

        private Builder() {
            // created by TopicMessageSubmitReceipt.builder()
        }

        /// Sets the `transactionId`.
        ///
        /// the id of the transaction
        ///
        /// @param transactionId the value
        /// @return this builder
        public Builder transactionId(final TransactionId transactionId) {
            this.transactionId = transactionId;
            return this;
        }

        /// Sets the `status`.
        ///
        /// the status of the transaction
        ///
        /// @param status the value
        /// @return this builder
        public Builder status(final TransactionStatus status) {
            this.status = status;
            return this;
        }

        /// Sets the `exchangeRate`.
        ///
        /// the exchange rate at the time of the transaction
        ///
        /// @param exchangeRate the value
        /// @return this builder
        public Builder exchangeRate(final ExchangeRate exchangeRate) {
            this.exchangeRate = exchangeRate;
            return this;
        }

        /// Sets the `nextExchangeRate`.
        ///
        /// the next exchange rate
        ///
        /// @param nextExchangeRate the value
        /// @return this builder
        public Builder nextExchangeRate(final ExchangeRate nextExchangeRate) {
            this.nextExchangeRate = nextExchangeRate;
            return this;
        }

        /// Sets the `sequenceNumber`.
        ///
        /// the number of the message in the topic: 1 for the first message
        ///
        /// @param sequenceNumber the value
        /// @return this builder
        public Builder sequenceNumber(final long sequenceNumber) {
            this.sequenceNumber = sequenceNumber;
            return this;
        }

        /// Sets the `runningHash`.
        ///
        /// the running hash (SHA-384) of the topic after this message
        ///
        /// @param runningHash the value
        /// @return this builder
        public Builder runningHash(final byte[] runningHash) {
            this.runningHash = runningHash;
            return this;
        }

        /// Sets the `runningHashVersion`.
        ///
        /// the version of the running hash algorithm; 3 for new messages
        ///
        /// @param runningHashVersion the value
        /// @return this builder
        public Builder runningHashVersion(final long runningHashVersion) {
            this.runningHashVersion = runningHashVersion;
            return this;
        }

        /// Creates the `TopicMessageSubmitReceipt` of the values set.
        ///
        /// @return the new `TopicMessageSubmitReceipt`
        /// @throws NullPointerException if a required value is not set
        public TopicMessageSubmitReceipt build() {
            return new TopicMessageSubmitReceipt(
                    Objects.requireNonNull(transactionId, "transactionId must not be null"),
                    Objects.requireNonNull(status, "status must not be null"),
                    Objects.requireNonNull(exchangeRate, "exchangeRate must not be null"),
                    Objects.requireNonNull(nextExchangeRate, "nextExchangeRate must not be null"),
                    Objects.requireNonNull(sequenceNumber, "sequenceNumber must not be null"),
                    Objects.requireNonNull(runningHash, "runningHash must not be null"),
                    Objects.requireNonNull(runningHashVersion, "runningHashVersion must not be null"));
        }
    }

    @Override
    public boolean equals(final @Nullable Object obj) {
        if (this == obj) {
            return true;
        }
        return obj instanceof TopicMessageSubmitReceipt other
            && Objects.equals(transactionId(), other.transactionId())
            && Objects.equals(status(), other.status())
            && Objects.equals(exchangeRate(), other.exchangeRate())
            && Objects.equals(nextExchangeRate(), other.nextExchangeRate())
            && sequenceNumber() == other.sequenceNumber()
            && Arrays.equals(runningHash(), other.runningHash())
            && runningHashVersion() == other.runningHashVersion();
    }

    @Override
    public int hashCode() {
        return Objects.hash(transactionId(), status(), exchangeRate(), nextExchangeRate(), sequenceNumber(), Arrays.hashCode(runningHash()), runningHashVersion());
    }

    @Override
    public String toString() {
        return "TopicMessageSubmitReceipt[transactionId=" + transactionId()
                + ", status=" + status()
                + ", exchangeRate=" + exchangeRate()
                + ", nextExchangeRate=" + nextExchangeRate()
                + ", sequenceNumber=" + sequenceNumber()
                + ", runningHash=" + "byte[" + runningHash().length + "]"
                + ", runningHashVersion=" + runningHashVersion()
                + "]";
    }
}
