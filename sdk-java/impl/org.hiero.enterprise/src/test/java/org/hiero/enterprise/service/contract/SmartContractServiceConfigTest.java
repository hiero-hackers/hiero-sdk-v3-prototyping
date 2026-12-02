package org.hiero.enterprise.service.contract;

import static org.hiero.sdk.testing.Testing.assertValue;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/// Tests of `SmartContractServiceConfig`, generated from the specs.
@DisplayName("SmartContractServiceConfig")
class SmartContractServiceConfigTest {

    @Test
    @DisplayName("creates a SmartContractServiceConfig and returns the values")
    @Tag("testId:enterprise.service.contract.SmartContractServiceConfig/create")
    void shouldCreateAndReturnTheValues() {
        final long defaultGas = defaultGasValue();
        final SmartContractServiceConfig subject = new SmartContractServiceConfig(defaultGas);
        assertValue(defaultGas, subject.defaultGas());
    }

    @Test
    @DisplayName("creates a SmartContractServiceConfig with the default values")
    @Tag("testId:enterprise.service.contract.SmartContractServiceConfig/create-with-defaults")
    void shouldCreateWithTheDefaultValues() {
        final SmartContractServiceConfig subject = new SmartContractServiceConfig();
        assertValue(5_000_000L, subject.defaultGas());
    }

    @Test
    @DisplayName("defaultGas: accepts the minimum (1)")
    @Tag("testId:enterprise.service.contract.SmartContractServiceConfig/defaultGas/accepts-at-minimum")
    void shouldAcceptDefaultGasAtMinimum() {
        final long value = 1L;
        final SmartContractServiceConfig subject = new SmartContractServiceConfig(value);
        assertValue(value, subject.defaultGas());
    }

    @Test
    @DisplayName("defaultGas: accepts the maximum (9223372036854775807)")
    @Tag("testId:enterprise.service.contract.SmartContractServiceConfig/defaultGas/accepts-at-maximum")
    void shouldAcceptDefaultGasAtMaximum() {
        final long value = 9223372036854775807L;
        final SmartContractServiceConfig subject = new SmartContractServiceConfig(value);
        assertValue(value, subject.defaultGas());
    }

    @Test
    @DisplayName("defaultGas: rejects a value below the minimum (0)")
    @Tag("testId:enterprise.service.contract.SmartContractServiceConfig/defaultGas/rejects-below-minimum")
    void shouldRejectDefaultGasBelowMinimum() {
        assertThrows(IllegalArgumentException.class, () -> new SmartContractServiceConfig(0L));
    }

    @Test
    @DisplayName("equal values give equal objects and hash codes")
    @Tag("testId:enterprise.service.contract.SmartContractServiceConfig/value-semantics")
    void shouldCompareByValue() {
        final SmartContractServiceConfig subject = create();
        final SmartContractServiceConfig other = create();
        assertEquals(subject, other);
        assertEquals(subject.hashCode(), other.hashCode());
    }

    private static long defaultGasValue() {
        return 1L;
    }

    private static SmartContractServiceConfig create() {
        return new SmartContractServiceConfig(defaultGasValue());
    }

    private static SmartContractServiceConfig defaultSubject() {
        return new SmartContractServiceConfig(5_000_000L);
    }
}
