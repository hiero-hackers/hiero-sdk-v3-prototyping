package org.hiero.enterprise.service.contract;


/// The settings of a SmartContractService.
///
/// @param defaultGas The gas of executeFunction, and of createContract when its ContractCreateParams set none.
public record SmartContractServiceConfig(long defaultGas) {

    /// Creates a new `SmartContractServiceConfig`.
    ///
    /// @throws IllegalArgumentException if a value violates its constraints
    public SmartContractServiceConfig {
        if (defaultGas < 1L) {
            throw new IllegalArgumentException("defaultGas must be at least 1");
        }
    }

    /// Creates a new `SmartContractServiceConfig` with the default value of `defaultGas`.
    public SmartContractServiceConfig() {
        this(5_000_000L);
    }
}
