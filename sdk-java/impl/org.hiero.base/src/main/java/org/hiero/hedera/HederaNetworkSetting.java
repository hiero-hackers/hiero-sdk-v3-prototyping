package org.hiero.hedera;

import java.util.Objects;
import java.util.Set;
import org.hiero.ledger.ConsensusNode;
import org.hiero.ledger.MirrorNode;
import org.hiero.ledger.Network;
import org.hiero.ledger.config.DerivationPath;
import org.hiero.ledger.config.NetworkSetting;
import org.hiero.ledger.config.internal.DerivationPaths;
import org.jspecify.annotations.Nullable;

public class HederaNetworkSetting extends NetworkSetting {

    /// The coin type of Hedera HBAR in SLIP-44 (rule hedera-derivation-paths of `hedera.md`).
    private static final int COIN_TYPE = 3030;

    /// Creates a new `HederaNetworkSetting`.
    public HederaNetworkSetting(
            final Network<?> network,
            final Set<ConsensusNode> getConsensusNodes,
            final Set<MirrorNode> getMirrorNodes) {
        super(network, getConsensusNodes, getMirrorNodes);
    }

    @Override
    public boolean supportsDerivationPaths() {
        return true;
    }

    @Override
    public DerivationPath ed25519DerivationPath(final int index) {
        return DerivationPaths.ed25519(COIN_TYPE, index);
    }

    @Override
    public DerivationPath ecdsaDerivationPath(final int index) {
        return DerivationPaths.ecdsa(COIN_TYPE, index);
    }

    @Override
    public boolean equals(final @Nullable Object obj) {
        if (this == obj) {
            return true;
        }
        return obj instanceof HederaNetworkSetting other
            && Objects.equals(network(), other.network())
            && Objects.equals(getConsensusNodes(), other.getConsensusNodes())
            && Objects.equals(getMirrorNodes(), other.getMirrorNodes());
    }

    @Override
    public int hashCode() {
        return Objects.hash(network(), getConsensusNodes(), getMirrorNodes());
    }

    @Override
    public String toString() {
        return "HederaNetworkSetting[network=" + network()
                + ", getConsensusNodes=" + getConsensusNodes()
                + ", getMirrorNodes=" + getMirrorNodes()
                + "]";
    }
}
