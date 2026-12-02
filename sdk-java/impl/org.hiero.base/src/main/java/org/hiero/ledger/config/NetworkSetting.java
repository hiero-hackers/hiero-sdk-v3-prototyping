package org.hiero.ledger.config;

import java.util.Objects;
import java.util.Set;
import org.hiero.ledger.ConsensusNode;
import org.hiero.ledger.MirrorNode;
import org.hiero.ledger.Network;
import org.hiero.ledger.config.internal.DerivationPaths;
import org.jspecify.annotations.Nullable;

/// The full configuration to connect to a specific network
public class NetworkSetting {

    private final Network<?> network;
    private final Set<ConsensusNode> getConsensusNodes;
    private final Set<MirrorNode> getMirrorNodes;

    /// Creates a new `NetworkSetting`.
    ///
    /// @throws NullPointerException if a required value is `null`
    public NetworkSetting(
            final Network<?> network,
            final Set<ConsensusNode> getConsensusNodes,
            final Set<MirrorNode> getMirrorNodes) {
        Objects.requireNonNull(network, "network must not be null");
        this.network = network;
        Objects.requireNonNull(getConsensusNodes, "getConsensusNodes must not be null");
        this.getConsensusNodes = Set.copyOf(getConsensusNodes);
        Objects.requireNonNull(getMirrorNodes, "getMirrorNodes must not be null");
        this.getMirrorNodes = Set.copyOf(getMirrorNodes);
    }

    /// Returns the `network`.
    public Network<?> network() {
        return network;
    }

    /// Returns the `getConsensusNodes`.
    public Set<ConsensusNode> getConsensusNodes() {
        return getConsensusNodes;
    }

    /// Returns the `getMirrorNodes`.
    public Set<MirrorNode> getMirrorNodes() {
        return getMirrorNodes;
    }

    /// Returns true if the network defines the derivation paths of keys derived from a mnemonic; false by default.
    public boolean supportsDerivationPaths() {
        return false;
    }

    /// The derivation path of the Ed25519 key with the given index: m/44'/{coin type}'/0'/0'/{index}', every level
    /// hardened. Fails if the network defines no derivation paths (see supportsDerivationPaths()).
    ///
    /// @throws UnsupportedOperationException if an unsupported error occurs
    public DerivationPath ed25519DerivationPath(final int index) {
        DerivationPaths.checkIndex(index);
        throw new UnsupportedOperationException("The network setting defines no derivation paths");
    }

    /// The derivation path of the ECDSA (secp256k1) key with the given index: m/44'/{coin type}'/0'/0/{index}, the last
    /// two levels not hardened. Fails if the network defines no derivation paths (see supportsDerivationPaths()).
    ///
    /// @throws UnsupportedOperationException if an unsupported error occurs
    public DerivationPath ecdsaDerivationPath(final int index) {
        DerivationPaths.checkIndex(index);
        throw new UnsupportedOperationException("The network setting defines no derivation paths");
    }

    @Override
    public boolean equals(final @Nullable Object obj) {
        if (this == obj) {
            return true;
        }
        return obj instanceof NetworkSetting other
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
        return "NetworkSetting[network=" + network()
                + ", getConsensusNodes=" + getConsensusNodes()
                + ", getMirrorNodes=" + getMirrorNodes()
                + "]";
    }
}
