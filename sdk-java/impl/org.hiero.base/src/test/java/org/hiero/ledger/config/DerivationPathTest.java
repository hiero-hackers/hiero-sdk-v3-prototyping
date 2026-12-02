package org.hiero.ledger.config;

import static org.hiero.sdk.testing.Testing.assertValue;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of `DerivationPath`, generated from the specs.
@DisplayName("DerivationPath")
class DerivationPathTest {

    @Test
    @DisplayName("creates a DerivationPath and returns the values")
    @Tag("testId:ledger.config.DerivationPath/create")
    void shouldCreateAndReturnTheValues() {
        final List<DerivationPathLevel> levels = levelsValue();
        final DerivationPath subject = new DerivationPath(levels);
        assertValue(levels, subject.levels());
    }

    @Test
    @DisplayName("rejects null for levels")
    @Tag("testId:ledger.config.DerivationPath/levels/rejects-null")
    void shouldRejectNullLevels() {
        assertThrows(NullPointerException.class, () -> new DerivationPath((List<DerivationPathLevel>) null));
    }

    @Test
    @DisplayName("the constructor copies levels; the accessor returns an unmodifiable collection")
    @Tag("testId:ledger.config.DerivationPath/levels/copies-in")
    void shouldCopyLevelsIn() {
        final List<DerivationPathLevel> value = new ArrayList<>(levelsValue());
        final List<DerivationPathLevel> expected = List.copyOf(value);
        final DerivationPath subject = new DerivationPath(value);
        value.clear();
        assertValue(expected, subject.levels());
        assertThrows(UnsupportedOperationException.class, () -> Objects.requireNonNull(subject.levels()).clear());
    }

    @Test
    @DisplayName("equal values give equal objects and hash codes")
    @Tag("testId:ledger.config.DerivationPath/value-semantics")
    void shouldCompareByValue() {
        final DerivationPath subject = create();
        final DerivationPath other = create();
        assertEquals(subject, other);
        assertEquals(subject.hashCode(), other.hashCode());
    }

    @Test
    @DisplayName("toString() can be called and returns a value")
    @Tag("testId:ledger.config.DerivationPath/toString/call")
    void shouldCallToString() {
        assertNotNull(defaultSubject().toString());
    }

    @Test
    @DisplayName("toNumbers() can be called and returns a value")
    @Tag("testId:ledger.config.DerivationPath/toNumbers/call")
    void shouldCallToNumbers() {
        assertNotNull(defaultSubject().toNumbers());
    }

    private static List<DerivationPathLevel> levelsValue() {
        return List.of(new DerivationPathLevel(44, true));
    }

    private static DerivationPath create() {
        return new DerivationPath(levelsValue());
    }

    private static DerivationPath defaultSubject() {
        return new DerivationPath(List.of(new DerivationPathLevel(44, true), new DerivationPathLevel(3030, true), new DerivationPathLevel(0, true), new DerivationPathLevel(0, false), new DerivationPathLevel(5, false)));
    }
}
