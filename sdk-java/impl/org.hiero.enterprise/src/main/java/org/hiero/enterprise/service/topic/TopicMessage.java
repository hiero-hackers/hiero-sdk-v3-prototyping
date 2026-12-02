package org.hiero.enterprise.service.topic;

import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Objects;
import org.hiero.ledger.AccountId;
import org.hiero.ledger.Address;
import org.jspecify.annotations.Nullable;

/// A message of a topic. For a message submitted in several chunks, the sequence number and the consensus timestamp are
/// those of the last chunk.
///
/// @param consensusTimestamp when the (last chunk of the) message reached consensus
/// @param message the message
/// @param sequenceNumber the place of the (last chunk of the) message in the topic
public record TopicMessage(
        ZonedDateTime consensusTimestamp,
        byte[] message,
        AccountId payerAccountId,
        long sequenceNumber,
        Address topicId) {

    /// Creates a new `TopicMessage`.
    ///
    /// @throws NullPointerException if a required value is `null`
    public TopicMessage {
        Objects.requireNonNull(consensusTimestamp, "consensusTimestamp must not be null");
        Objects.requireNonNull(message, "message must not be null");
        message = message.clone();
        Objects.requireNonNull(payerAccountId, "payerAccountId must not be null");
        Objects.requireNonNull(topicId, "topicId must not be null");
    }

    /// the message
    ///
    /// Returns a copy of the `message` array.
    @Override
    public byte[] message() {
        return message.clone();
    }

    /// Compares `message` by content: the implicit `equals` of a record compares
    /// an array by reference, so two instances with the same values would never be equal (each holds its
    /// own copy of the array).
    @Override
    public boolean equals(final @Nullable Object obj) {
        return obj instanceof TopicMessage other
            && Objects.equals(consensusTimestamp, other.consensusTimestamp)
            && Arrays.equals(message, other.message)
            && Objects.equals(payerAccountId, other.payerAccountId)
            && sequenceNumber == other.sequenceNumber
            && Objects.equals(topicId, other.topicId);
    }

    /// Hashes `message` by content, consistent with [#equals(Object)].
    @Override
    public int hashCode() {
        return Objects.hash(consensusTimestamp, Arrays.hashCode(message), payerAccountId, sequenceNumber, topicId);
    }

    /// Shows only the length of `message` instead of the identity of the array object.
    @Override
    public String toString() {
        return "TopicMessage[consensusTimestamp=" + consensusTimestamp + ", message=" + "byte[" + message.length + "]" + ", payerAccountId=" + payerAccountId + ", sequenceNumber=" + sequenceNumber + ", topicId=" + topicId + "]";
    }

    /// Returns a builder for a new `TopicMessage`.
    ///
    /// @return the builder
    public static Builder builder() {
        return new Builder();
    }

    /// The builder of `TopicMessage`.
    ///
    /// `build()` creates the `TopicMessage` of the values set one by one.
    ///
    /// A value that is not set is `null`, or has its default value.
    public static final class Builder {

        private @Nullable ZonedDateTime consensusTimestamp;
        private byte @Nullable [] message;
        private @Nullable AccountId payerAccountId;
        private @Nullable Long sequenceNumber;
        private @Nullable Address topicId;

        private Builder() {
            // created by TopicMessage.builder()
        }

        /// Sets the `consensusTimestamp`.
        ///
        /// when the (last chunk of the) message reached consensus
        ///
        /// @param consensusTimestamp the value
        /// @return this builder
        public Builder consensusTimestamp(final ZonedDateTime consensusTimestamp) {
            this.consensusTimestamp = consensusTimestamp;
            return this;
        }

        /// Sets the `message`.
        ///
        /// the message
        ///
        /// @param message the value
        /// @return this builder
        public Builder message(final byte[] message) {
            this.message = message;
            return this;
        }

        /// Sets the `payerAccountId`.
        ///
        /// @param payerAccountId the value
        /// @return this builder
        public Builder payerAccountId(final AccountId payerAccountId) {
            this.payerAccountId = payerAccountId;
            return this;
        }

        /// Sets the `sequenceNumber`.
        ///
        /// the place of the (last chunk of the) message in the topic
        ///
        /// @param sequenceNumber the value
        /// @return this builder
        public Builder sequenceNumber(final long sequenceNumber) {
            this.sequenceNumber = sequenceNumber;
            return this;
        }

        /// Sets the `topicId`.
        ///
        /// @param topicId the value
        /// @return this builder
        public Builder topicId(final Address topicId) {
            this.topicId = topicId;
            return this;
        }

        /// Creates the `TopicMessage` of the values set.
        ///
        /// @return the new `TopicMessage`
        /// @throws NullPointerException if a required value is not set
        public TopicMessage build() {
            return new TopicMessage(
                    Objects.requireNonNull(consensusTimestamp, "consensusTimestamp must not be null"),
                    Objects.requireNonNull(message, "message must not be null"),
                    Objects.requireNonNull(payerAccountId, "payerAccountId must not be null"),
                    Objects.requireNonNull(sequenceNumber, "sequenceNumber must not be null"),
                    Objects.requireNonNull(topicId, "topicId must not be null"));
        }
    }
}
