package org.hiero.hedera;

import static org.hiero.sdk.testing.Testing.assertValue;
import static org.junit.jupiter.api.Assertions.*;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import org.hiero.ledger.AccountId;
import org.hiero.ledger.ConsensusNode;
import org.hiero.ledger.IpAddress;
import org.hiero.ledger.MirrorNode;
import org.hiero.ledger.Network;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of `HederaNetworkSetting`, generated from the specs.
@DisplayName("HederaNetworkSetting")
class HederaNetworkSettingTest {

    @Test
    @DisplayName("creates a HederaNetworkSetting and returns the values")
    @Tag("testId:hedera.HederaNetworkSetting/create")
    void shouldCreateAndReturnTheValues() {
        final Network<?> network = networkValue();
        final Set<ConsensusNode> getConsensusNodes = getConsensusNodesValue();
        final Set<MirrorNode> getMirrorNodes = getMirrorNodesValue();
        final HederaNetworkSetting subject = new HederaNetworkSetting(network, getConsensusNodes, getMirrorNodes);
        assertValue(network, subject.network());
        assertValue(getConsensusNodes, subject.getConsensusNodes());
        assertValue(getMirrorNodes, subject.getMirrorNodes());
    }

    @Test
    @DisplayName("rejects null for network")
    @Tag("testId:hedera.HederaNetworkSetting/network/rejects-null")
    void shouldRejectNullNetwork() {
        assertThrows(NullPointerException.class, () -> new HederaNetworkSetting((Network<?>) null, getConsensusNodesValue(), getMirrorNodesValue()));
    }

    @Test
    @DisplayName("rejects null for getConsensusNodes")
    @Tag("testId:hedera.HederaNetworkSetting/getConsensusNodes/rejects-null")
    void shouldRejectNullGetConsensusNodes() {
        assertThrows(NullPointerException.class, () -> new HederaNetworkSetting(networkValue(), (Set<ConsensusNode>) null, getMirrorNodesValue()));
    }

    @Test
    @DisplayName("the constructor copies getConsensusNodes; the accessor returns an unmodifiable collection")
    @Tag("testId:hedera.HederaNetworkSetting/getConsensusNodes/copies-in")
    void shouldCopyGetConsensusNodesIn() {
        final Set<ConsensusNode> value = new LinkedHashSet<>(getConsensusNodesValue());
        final Set<ConsensusNode> expected = Set.copyOf(value);
        final HederaNetworkSetting subject = new HederaNetworkSetting(networkValue(), value, getMirrorNodesValue());
        value.clear();
        assertValue(expected, subject.getConsensusNodes());
        assertThrows(UnsupportedOperationException.class, () -> Objects.requireNonNull(subject.getConsensusNodes()).clear());
    }

    @Test
    @DisplayName("rejects null for getMirrorNodes")
    @Tag("testId:hedera.HederaNetworkSetting/getMirrorNodes/rejects-null")
    void shouldRejectNullGetMirrorNodes() {
        assertThrows(NullPointerException.class, () -> new HederaNetworkSetting(networkValue(), getConsensusNodesValue(), (Set<MirrorNode>) null));
    }

    @Test
    @DisplayName("the constructor copies getMirrorNodes; the accessor returns an unmodifiable collection")
    @Tag("testId:hedera.HederaNetworkSetting/getMirrorNodes/copies-in")
    void shouldCopyGetMirrorNodesIn() {
        final Set<MirrorNode> value = new LinkedHashSet<>(getMirrorNodesValue());
        final Set<MirrorNode> expected = Set.copyOf(value);
        final HederaNetworkSetting subject = new HederaNetworkSetting(networkValue(), getConsensusNodesValue(), value);
        value.clear();
        assertValue(expected, subject.getMirrorNodes());
        assertThrows(UnsupportedOperationException.class, () -> Objects.requireNonNull(subject.getMirrorNodes()).clear());
    }

    @Test
    @DisplayName("supportsDerivationPaths() can be called")
    @Tag("testId:hedera.HederaNetworkSetting/supportsDerivationPaths/call")
    void shouldCallSupportsDerivationPaths() {
        create().supportsDerivationPaths();
    }

    @Test
    @DisplayName("ed25519DerivationPath(index) can be called and returns a value (only UnsupportedOperationException may occur)")
    @Tag("testId:hedera.HederaNetworkSetting/ed25519DerivationPath/call")
    void shouldCallEd25519DerivationPath() throws Exception {
        try {
            assertNotNull(create().ed25519DerivationPath(indexValue()));
        } catch (final Exception e) {
            if (!(e instanceof UnsupportedOperationException)) {
                throw e;
            }
        }
    }

    @Test
    @DisplayName("ecdsaDerivationPath(index) can be called and returns a value (only UnsupportedOperationException may occur)")
    @Tag("testId:hedera.HederaNetworkSetting/ecdsaDerivationPath/call")
    void shouldCallEcdsaDerivationPath() throws Exception {
        try {
            assertNotNull(create().ecdsaDerivationPath(indexValue()));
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

    private static HederaNetworkSetting create() {
        return new HederaNetworkSetting(networkValue(), getConsensusNodesValue(), getMirrorNodesValue());
    }

    private static int indexValue() {
        return 1;
    }
}
