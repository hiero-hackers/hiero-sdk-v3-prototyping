package org.hiero.enterprise.service.topic;

import java.util.Objects;

/// The settings of a TopicService.
///
/// @param maxChunkBytes The largest number of message bytes that one transaction carries; a longer message is submitted in chunks of
///   this size. The default is the limit of a Hiero consensus node; set it if the network has another limit.
/// @param consensusTimestampSource Where submitMessage takes the consensus timestamp of the submitted message from.
public record TopicServiceConfig(int maxChunkBytes, ConsensusTimestampSource consensusTimestampSource) {

    /// Creates a new `TopicServiceConfig`.
    ///
    /// @throws NullPointerException if a required value is `null`
    /// @throws IllegalArgumentException if a value violates its constraints
    public TopicServiceConfig {
        if (maxChunkBytes < 1) {
            throw new IllegalArgumentException("maxChunkBytes must be at least 1");
        }
        Objects.requireNonNull(consensusTimestampSource, "consensusTimestampSource must not be null");
    }

    /// Creates a new `TopicServiceConfig` with the default value of `maxChunkBytes`, `consensusTimestampSource`.
    public TopicServiceConfig() {
        this(1024, ConsensusTimestampSource.MIRROR_NODE);
    }

    /// Returns a builder for a new `TopicServiceConfig`.
    ///
    /// @return the builder
    public static Builder builder() {
        return new Builder();
    }

    /// The builder of `TopicServiceConfig`.
    ///
    /// `build()` creates the `TopicServiceConfig` of the values set one by one.
    ///
    /// A value that is not set is `null`, or has its default value.
    public static final class Builder {

        private int maxChunkBytes = 1024;
        private ConsensusTimestampSource consensusTimestampSource = ConsensusTimestampSource.MIRROR_NODE;

        private Builder() {
            // created by TopicServiceConfig.builder()
        }

        /// Sets the `maxChunkBytes`.
        ///
        /// The largest number of message bytes that one transaction carries; a longer message is submitted in chunks of
        /// this size. The default is the limit of a Hiero consensus node; set it if the network has another limit.
        ///
        /// @param maxChunkBytes the value
        /// @return this builder
        public Builder maxChunkBytes(final int maxChunkBytes) {
            this.maxChunkBytes = maxChunkBytes;
            return this;
        }

        /// Sets the `consensusTimestampSource`.
        ///
        /// Where submitMessage takes the consensus timestamp of the submitted message from.
        ///
        /// @param consensusTimestampSource the value
        /// @return this builder
        public Builder consensusTimestampSource(final ConsensusTimestampSource consensusTimestampSource) {
            this.consensusTimestampSource = consensusTimestampSource;
            return this;
        }

        /// Creates the `TopicServiceConfig` of the values set.
        ///
        /// @return the new `TopicServiceConfig`
        /// @throws IllegalArgumentException if a value violates its constraints
        public TopicServiceConfig build() {
            return new TopicServiceConfig(maxChunkBytes, consensusTimestampSource);
        }
    }
}
