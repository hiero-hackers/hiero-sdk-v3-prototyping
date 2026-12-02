package org.hiero.enterprise.service.topic;

import static org.hiero.sdk.testing.Testing.assertValue;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of `TopicServiceConfig`, generated from the specs.
@DisplayName("TopicServiceConfig")
class TopicServiceConfigTest {

    @Test
    @DisplayName("creates a TopicServiceConfig and returns the values")
    @Tag("testId:enterprise.service.topic.TopicServiceConfig/create")
    void shouldCreateAndReturnTheValues() {
        final int maxChunkBytes = maxChunkBytesValue();
        final ConsensusTimestampSource consensusTimestampSource = consensusTimestampSourceValue();
        final TopicServiceConfig subject = new TopicServiceConfig(maxChunkBytes, consensusTimestampSource);
        assertValue(maxChunkBytes, subject.maxChunkBytes());
        assertValue(consensusTimestampSource, subject.consensusTimestampSource());
    }

    @Test
    @DisplayName("creates a TopicServiceConfig with the default values")
    @Tag("testId:enterprise.service.topic.TopicServiceConfig/create-with-defaults")
    void shouldCreateWithTheDefaultValues() {
        final TopicServiceConfig subject = new TopicServiceConfig();
        assertValue(1024, subject.maxChunkBytes());
        assertValue(ConsensusTimestampSource.MIRROR_NODE, subject.consensusTimestampSource());
    }

    @Test
    @DisplayName("the builder builds the values of the constructor")
    @Tag("testId:enterprise.service.topic.TopicServiceConfig/builder/builds")
    void shouldBuildTheValuesOfTheConstructor() {
        final int maxChunkBytes = maxChunkBytesValue();
        final ConsensusTimestampSource consensusTimestampSource = consensusTimestampSourceValue();
        final TopicServiceConfig subject = TopicServiceConfig.builder()
                .maxChunkBytes(maxChunkBytes)
                .consensusTimestampSource(consensusTimestampSource)
                .build();
        assertValue(maxChunkBytes, subject.maxChunkBytes());
        assertValue(consensusTimestampSource, subject.consensusTimestampSource());
    }

    @Test
    @DisplayName("a value that is not set is null or its default value")
    @Tag("testId:enterprise.service.topic.TopicServiceConfig/builder/optional-values")
    void shouldBuildWithoutTheOptionalValues() {
        final TopicServiceConfig subject = TopicServiceConfig.builder()
                .build();
        assertValue(1024, subject.maxChunkBytes());
        assertValue(ConsensusTimestampSource.MIRROR_NODE, subject.consensusTimestampSource());
    }

    @Test
    @DisplayName("maxChunkBytes: accepts the minimum (1)")
    @Tag("testId:enterprise.service.topic.TopicServiceConfig/maxChunkBytes/accepts-at-minimum")
    void shouldAcceptMaxChunkBytesAtMinimum() {
        final int value = 1;
        final TopicServiceConfig subject = new TopicServiceConfig(value, consensusTimestampSourceValue());
        assertValue(value, subject.maxChunkBytes());
    }

    @Test
    @DisplayName("maxChunkBytes: accepts the maximum (2147483647)")
    @Tag("testId:enterprise.service.topic.TopicServiceConfig/maxChunkBytes/accepts-at-maximum")
    void shouldAcceptMaxChunkBytesAtMaximum() {
        final int value = 2147483647;
        final TopicServiceConfig subject = new TopicServiceConfig(value, consensusTimestampSourceValue());
        assertValue(value, subject.maxChunkBytes());
    }

    @Test
    @DisplayName("maxChunkBytes: rejects a value below the minimum (0)")
    @Tag("testId:enterprise.service.topic.TopicServiceConfig/maxChunkBytes/rejects-below-minimum")
    void shouldRejectMaxChunkBytesBelowMinimum() {
        assertThrows(IllegalArgumentException.class, () -> new TopicServiceConfig(0, consensusTimestampSourceValue()));
    }

    @Test
    @DisplayName("rejects null for consensusTimestampSource")
    @Tag("testId:enterprise.service.topic.TopicServiceConfig/consensusTimestampSource/rejects-null")
    void shouldRejectNullConsensusTimestampSource() {
        assertThrows(NullPointerException.class, () -> new TopicServiceConfig(maxChunkBytesValue(), (ConsensusTimestampSource) null));
    }

    @Test
    @DisplayName("equal values give equal objects and hash codes")
    @Tag("testId:enterprise.service.topic.TopicServiceConfig/value-semantics")
    void shouldCompareByValue() {
        final TopicServiceConfig subject = create();
        final TopicServiceConfig other = create();
        assertEquals(subject, other);
        assertEquals(subject.hashCode(), other.hashCode());
    }

    private static int maxChunkBytesValue() {
        return 1;
    }

    private static ConsensusTimestampSource consensusTimestampSourceValue() {
        return ConsensusTimestampSource.MIRROR_NODE;
    }

    private static TopicServiceConfig create() {
        return new TopicServiceConfig(maxChunkBytesValue(), consensusTimestampSourceValue());
    }

    private static TopicServiceConfig defaultSubject() {
        return new TopicServiceConfig(1024, ConsensusTimestampSource.MIRROR_NODE);
    }
}
