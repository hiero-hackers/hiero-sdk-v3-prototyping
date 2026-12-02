package org.hiero.ledger.config;

import java.util.List;
import java.util.Objects;

/// A derivation path (BIP-32, SLIP-10) that selects one key in the tree of keys derived from a mnemonic, such as
/// m/44'/3030'/0'/0'/5'. Pass it to the library that derives the key, as text or as numbers.
///
/// @param levels the levels below the master key, in order
public record DerivationPath(List<DerivationPathLevel> levels) {

    /// Creates a new `DerivationPath`.
    ///
    /// @throws NullPointerException if a required value is `null`
    public DerivationPath {
        Objects.requireNonNull(levels, "levels must not be null");
        levels = List.copyOf(levels);
    }

    /// The path in its usual notation, e.g. "m/44'/3030'/0'/0'/5'"; "m" for a path without levels.
    @Override
    public String toString() {
        final StringBuilder notation = new StringBuilder("m");
        for (final DerivationPathLevel level : levels) {
            notation.append('/').append(level.index());
            if (level.hardened()) {
                notation.append('\'');
            }
        }
        return notation.toString();
    }

    /// The numbers of the levels in order, a hardened level with 2^31 added (see DerivationPathLevel.toNumber()).
    public List<Long> toNumbers() {
        return levels.stream().map(DerivationPathLevel::toNumber).toList();
    }
}
