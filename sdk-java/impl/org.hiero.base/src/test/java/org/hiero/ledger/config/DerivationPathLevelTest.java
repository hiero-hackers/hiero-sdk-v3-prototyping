package org.hiero.ledger.config;

import static org.hiero.sdk.testing.Testing.assertValue;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of `DerivationPathLevel`, generated from the specs.
@DisplayName("DerivationPathLevel")
class DerivationPathLevelTest {

    @Test
    @DisplayName("creates a DerivationPathLevel and returns the values")
    @Tag("testId:ledger.config.DerivationPathLevel/create")
    void shouldCreateAndReturnTheValues() {
        final int index = indexValue();
        final boolean hardened = hardenedValue();
        final DerivationPathLevel subject = new DerivationPathLevel(index, hardened);
        assertValue(index, subject.index());
        assertValue(hardened, subject.hardened());
    }

    @Test
    @DisplayName("index: accepts the minimum (0)")
    @Tag("testId:ledger.config.DerivationPathLevel/index/accepts-at-minimum")
    void shouldAcceptIndexAtMinimum() {
        final int value = 0;
        final DerivationPathLevel subject = new DerivationPathLevel(value, hardenedValue());
        assertValue(value, subject.index());
    }

    @Test
    @DisplayName("index: accepts the maximum (2147483647)")
    @Tag("testId:ledger.config.DerivationPathLevel/index/accepts-at-maximum")
    void shouldAcceptIndexAtMaximum() {
        final int value = 2147483647;
        final DerivationPathLevel subject = new DerivationPathLevel(value, hardenedValue());
        assertValue(value, subject.index());
    }

    @Test
    @DisplayName("index: rejects a value below the minimum (-1)")
    @Tag("testId:ledger.config.DerivationPathLevel/index/rejects-below-minimum")
    void shouldRejectIndexBelowMinimum() {
        assertThrows(IllegalArgumentException.class, () -> new DerivationPathLevel(-1, hardenedValue()));
    }

    @Test
    @DisplayName("equal values give equal objects and hash codes")
    @Tag("testId:ledger.config.DerivationPathLevel/value-semantics")
    void shouldCompareByValue() {
        final DerivationPathLevel subject = create();
        final DerivationPathLevel other = create();
        assertEquals(subject, other);
        assertEquals(subject.hashCode(), other.hashCode());
    }

    @Test
    @DisplayName("toNumber() can be called")
    @Tag("testId:ledger.config.DerivationPathLevel/toNumber/call")
    void shouldCallToNumber() {
        defaultSubject().toNumber();
    }

    private static int indexValue() {
        return 1;
    }

    private static boolean hardenedValue() {
        return true;
    }

    private static DerivationPathLevel create() {
        return new DerivationPathLevel(indexValue(), hardenedValue());
    }

    private static DerivationPathLevel defaultSubject() {
        return new DerivationPathLevel(44, true);
    }
}
