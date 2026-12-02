/// `SmartContractService` deploys smart contracts and calls their functions. A contract is created either from bytecode
/// stored in a file or directly from bytecode, optionally with constructor arguments; `ContractCreateParams` holds the
/// further options of a new contract. Staking is not part of the service: to create a contract that is staked to an
/// account or to a node, use `ContractCreateTransaction` of the consensus node client.
///
/// A function is described by an `AbiFunction` of the namespace `evm`: its name and the types of its arguments and
/// results, read from a signature (`AbiFunction.parse("transfer(address,uint256) returns (bool)")`) or built from the
/// types. Arguments are `AbiValue`s, which know their type (`AbiUint{value: 1000, bits: 256}`,
/// `AbiAddress{value: address}`); constructor arguments are given the same way.
///
/// - `executeFunction` calls a function in a transaction: it can change the state of the contract, and the operator of
///   the session pays for it. The result holds the decoded values and the gas the call used.
/// - `callFunction` calls a function without a transaction, on the Mirror Node: it reads the state of the contract, and
///   nothing is changed or paid for. Use it for `view` and `pure` functions.
/// - `estimateGas` returns the gas a call of the function needs, also computed by the Mirror Node.
///
/// The values a function returned are decoded with the result types of its `AbiFunction`; a function described without
/// result types returns only the raw result.
///
/// `rule:default-gas` `executeFunction`, and `createContract` without a `gas` in its `ContractCreateParams`, let the
/// transaction use `SmartContractServiceConfig.defaultGas` (by default 5,000,000). Set it with
/// `createService(session, config)` if your contracts need more or less.
package org.hiero.enterprise.service.contract;
