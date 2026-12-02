package org.hiero.ledger.config;

import static org.hiero.sdk.testing.Testing.assertValue;
import static org.junit.jupiter.api.Assertions.*;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import org.hiero.hedera.HbarUnit;
import org.hiero.ledger.AccountId;
import org.hiero.ledger.ConsensusNode;
import org.hiero.ledger.IpAddress;
import org.hiero.ledger.MirrorNode;
import org.hiero.ledger.Network;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of `NetworkSetting`, generated from the specs.
@DisplayName("NetworkSetting")
class NetworkSettingTest {

    @Test
    @DisplayName("creates a NetworkSetting and returns the values")
    @Tag("testId:ledger.config.NetworkSetting/create")
    void shouldCreateAndReturnTheValues() {
        final Network<?> network = networkValue();
        final Set<ConsensusNode> getConsensusNodes = getConsensusNodesValue();
        final Set<MirrorNode> getMirrorNodes = getMirrorNodesValue();
        final NetworkSetting subject = new NetworkSetting(network, getConsensusNodes, getMirrorNodes);
        assertValue(network, subject.network());
        assertValue(getConsensusNodes, subject.getConsensusNodes());
        assertValue(getMirrorNodes, subject.getMirrorNodes());
    }

    @Test
    @DisplayName("rejects null for network")
    @Tag("testId:ledger.config.NetworkSetting/network/rejects-null")
    void shouldRejectNullNetwork() {
        assertThrows(NullPointerException.class, () -> new NetworkSetting((Network<?>) null, getConsensusNodesValue(), getMirrorNodesValue()));
    }

    @Test
    @DisplayName("rejects null for getConsensusNodes")
    @Tag("testId:ledger.config.NetworkSetting/getConsensusNodes/rejects-null")
    void shouldRejectNullGetConsensusNodes() {
        assertThrows(NullPointerException.class, () -> new NetworkSetting(networkValue(), (Set<ConsensusNode>) null, getMirrorNodesValue()));
    }

    @Test
    @DisplayName("the constructor copies getConsensusNodes; the accessor returns an unmodifiable collection")
    @Tag("testId:ledger.config.NetworkSetting/getConsensusNodes/copies-in")
    void shouldCopyGetConsensusNodesIn() {
        final Set<ConsensusNode> value = new LinkedHashSet<>(getConsensusNodesValue());
        final Set<ConsensusNode> expected = Set.copyOf(value);
        final NetworkSetting subject = new NetworkSetting(networkValue(), value, getMirrorNodesValue());
        value.clear();
        assertValue(expected, subject.getConsensusNodes());
        assertThrows(UnsupportedOperationException.class, () -> Objects.requireNonNull(subject.getConsensusNodes()).clear());
    }

    @Test
    @DisplayName("rejects null for getMirrorNodes")
    @Tag("testId:ledger.config.NetworkSetting/getMirrorNodes/rejects-null")
    void shouldRejectNullGetMirrorNodes() {
        assertThrows(NullPointerException.class, () -> new NetworkSetting(networkValue(), getConsensusNodesValue(), (Set<MirrorNode>) null));
    }

    @Test
    @DisplayName("the constructor copies getMirrorNodes; the accessor returns an unmodifiable collection")
    @Tag("testId:ledger.config.NetworkSetting/getMirrorNodes/copies-in")
    void shouldCopyGetMirrorNodesIn() {
        final Set<MirrorNode> value = new LinkedHashSet<>(getMirrorNodesValue());
        final Set<MirrorNode> expected = Set.copyOf(value);
        final NetworkSetting subject = new NetworkSetting(networkValue(), getConsensusNodesValue(), value);
        value.clear();
        assertValue(expected, subject.getMirrorNodes());
        assertThrows(UnsupportedOperationException.class, () -> Objects.requireNonNull(subject.getMirrorNodes()).clear());
    }

    @Test
    @DisplayName("supportsDerivationPaths() can be called")
    @Tag("testId:ledger.config.NetworkSetting/supportsDerivationPaths/call")
    void shouldCallSupportsDerivationPaths() {
        defaultSubject().supportsDerivationPaths();
    }

    @Test
    @DisplayName("ed25519DerivationPath(index) can be called and returns a value (only UnsupportedOperationException may occur)")
    @Tag("testId:ledger.config.NetworkSetting/ed25519DerivationPath/call")
    void shouldCallEd25519DerivationPath() throws Exception {
        try {
            assertNotNull(defaultSubject().ed25519DerivationPath(indexValue()));
        } catch (final Exception e) {
            if (!(e instanceof UnsupportedOperationException)) {
                throw e;
            }
        }
    }

    @Test
    @DisplayName("ecdsaDerivationPath(index) can be called and returns a value (only UnsupportedOperationException may occur)")
    @Tag("testId:ledger.config.NetworkSetting/ecdsaDerivationPath/call")
    void shouldCallEcdsaDerivationPath() throws Exception {
        try {
            assertNotNull(defaultSubject().ecdsaDerivationPath(indexValue()));
        } catch (final Exception e) {
            if (!(e instanceof UnsupportedOperationException)) {
                throw e;
            }
        }
    }

    private static Network<?> networkValue() {
        return new Network<>(new byte[] {(byte) 3}, "local", HbarUnit.HBAR);
    }

    private static Set<ConsensusNode> getConsensusNodesValue() {
        return Set.of(new ConsensusNode(new IpAddress(new byte[] {(byte) 127, (byte) 0, (byte) 0, (byte) 1}), 35211, new AccountId(0L, 0L, "", 3L, null, null)));
    }

    private static Set<MirrorNode> getMirrorNodesValue() {
        return Set.of(new MirrorNode("http://127.0.0.1:38081"));
    }

    private static NetworkSetting create() {
        return new NetworkSetting(networkValue(), getConsensusNodesValue(), getMirrorNodesValue());
    }

    private static NetworkSetting defaultSubject() {
        return new NetworkSetting(new Network<>(new byte[] {(byte) 3}, "local", HbarUnit.HBAR), Set.of(new ConsensusNode(new IpAddress(new byte[] {(byte) 127, (byte) 0, (byte) 0, (byte) 1}), 35211, new AccountId(0L, 0L, "", 3L, null, null))), Set.of(new MirrorNode("http://127.0.0.1:38081")));
    }

    private static int indexValue() {
        return 1;
    }
}
