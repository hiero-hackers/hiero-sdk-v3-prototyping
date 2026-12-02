package org.hiero.ledger.config.internal;

import java.util.List;
import org.hiero.ledger.config.DerivationPath;
import org.hiero.ledger.config.DerivationPathLevel;

/// The derivation paths of a network setting with a SLIP-44 coin type (rule derivation-path-structure of
/// `ledger-config.md`): `m/44'/{coin type}'/0'/0'/{index}'` for Ed25519 and `m/44'/{coin type}'/0'/0/{index}` for
/// ECDSA (secp256k1).
public final class DerivationPaths {

    /// The purpose level of BIP-44.
    private static final int PURPOSE = 44;

    private DerivationPaths() {
    }

    /// Returns the Ed25519 path of the index: every level hardened, as SLIP-10 requires for Ed25519.
    ///
    /// @param coinType the SLIP-44 coin type of the network
    /// @param index    the index of the key
    /// @return the path
    /// @throws IllegalArgumentException if the index is negative
    public static DerivationPath ed25519(final int coinType, final int index) {
        checkIndex(index);
        return new DerivationPath(List.of(hardened(PURPOSE), hardened(coinType), hardened(0), hardened(0),
                hardened(index)));
    }

    /// Returns the ECDSA (secp256k1) path of the index: the last two levels not hardened.
    ///
    /// @param coinType the SLIP-44 coin type of the network
    /// @param index    the index of the key
    /// @return the path
    /// @throws IllegalArgumentException if the index is negative
    public static DerivationPath ecdsa(final int coinType, final int index) {
        checkIndex(index);
        return new DerivationPath(List.of(hardened(PURPOSE), hardened(coinType), hardened(0), normal(0),
                normal(index)));
    }

    /// Rejects a negative index (the `@@min(0)` of the parameter); the upper half of the 32-bit numbers is reserved for
    /// hardened levels.
    ///
    /// @param index the index
    /// @throws IllegalArgumentException if the index is negative
    public static void checkIndex(final int index) {
        if (index < 0) {
            throw new IllegalArgumentException("index must be at least 0");
        }
    }

    private static DerivationPathLevel hardened(final int index) {
        return new DerivationPathLevel(index, true);
    }

    private static DerivationPathLevel normal(final int index) {
        return new DerivationPathLevel(index, false);
    }
}
