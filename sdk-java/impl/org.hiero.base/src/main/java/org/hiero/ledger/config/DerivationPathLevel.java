package org.hiero.ledger.config;


/// One level of a derivation path: an index and whether the key of the level is derived hardened.
///
/// @param index the index, 0 to 2^31 - 1
/// @param hardened true if the level is hardened (written with ' in the notation)
public record DerivationPathLevel(int index, boolean hardened) {

    /// The bit that BIP-32 adds to the index of a hardened level (2^31).
    private static final long HARDENED_BIT = 0x8000_0000L;

    /// Creates a new `DerivationPathLevel`.
    ///
    /// @throws IllegalArgumentException if a value violates its constraints
    public DerivationPathLevel {
        if (index < 0) {
            throw new IllegalArgumentException("index must be at least 0");
        }
    }

    /// The number of the level as BIP-32 defines it: the index, plus 2^31 if the level is hardened.
    public long toNumber() {
        return hardened ? index + HARDENED_BIT : index;
    }
}
