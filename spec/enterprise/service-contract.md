# Contract Service API

## Description

`SmartContractService` deploys smart contracts and calls their functions. A contract is created either from bytecode
stored in a file or directly from bytecode, optionally with constructor arguments; `ContractCreateParams` holds the
further options of a new contract. Staking is not part of the service: to create a contract that is staked to an
account or to a node, use `ContractCreateTransaction` of the consensus node client.

A function is described by an `AbiFunction` of the namespace `evm`: its name and the types of its arguments and
results, read from a signature (`AbiFunction.parse("transfer(address,uint256) returns (bool)")`) or built from the
types. Arguments are `AbiValue`s, which know their type (`AbiUint{value: 1000, bits: 256}`,
`AbiAddress{value: address}`); constructor arguments are given the same way.

- `executeFunction` calls a function in a transaction: it can change the state of the contract, and the operator of
  the session pays for it. The result holds the decoded values and the gas the call used.
- `callFunction` calls a function without a transaction, on the Mirror Node: it reads the state of the contract, and
  nothing is changed or paid for. Use it for `view` and `pure` functions.
- `estimateGas` returns the gas a call of the function needs, also computed by the Mirror Node.

`rule:decoded-result` `executeFunction` and `callFunction` return the values of a function decoded with the result types
of its `AbiFunction` (`AbiFunction.decodeResult`), never the encoded data. A function described without result types
returns no values. Data that is no valid encoding of the result types fails the call with a `service-error`; the
transaction of `executeFunction` has executed nevertheless.

`updateContract` changes a contract and `deleteContract` deletes it; both need its admin authority. A deleted
contract's remaining balance of the native token goes to the operator account or to the given account.

`executeEthereumTransaction` submits a signed Ethereum transaction (EIP-155, EIP-2930 or EIP-1559, RLP-encoded), as an
Ethereum wallet creates it. The operator of the session pays the fee of the consensus node; the signer of the
Ethereum transaction pays its gas, up to `maxGasAllowance` paid by the operator if the signer's balance is not enough.

`rule:large-ethereum-data` An Ethereum transaction of at most `SmartContractServiceConfig.maxEthereumDataBytes` bytes is
submitted as it is. For a larger one, the service stores its call data in a file, as hexadecimal text, and submits
the Ethereum transaction without call data and with the id of that file. The file is created as `FileService` creates
files, so call data larger than one transaction is written in several.

`rule:default-gas` `executeFunction`, and `createContract` without a `gas` in its `ContractCreateParams`, let the
transaction use `SmartContractServiceConfig.defaultGas` (by default 5,000,000). Set it with
`createService(session, config)` if your contracts need more or less.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class ContractCallResult {
        +values: list~AbiValue~
    }

    class ContractExecuteResult {
        +values: list~AbiValue~
        +gasUsed: uint64
    }

    class Contract {
        +contractId: ContractId
    }

    class ContractCreateParams {
        +constructorArguments: list~AbiValue~
        +gas: int64?
        +initialBalance: NativeToken~ANY, ANY~?
        +adminAuthority: Authority?
        +contractMemo: string?
        +autoRenewPeriod: seconds?
        +autoRenewAccount: AccountId?
        +maxAutomaticTokenAssociations: int32?
    }

    class ContractUpdateParams {
        +adminAuthority: Authority?
        +contractMemo: string?
        +expirationTime: zonedDateTime?
        +autoRenewPeriod: seconds?
        +autoRenewAccount: AccountId?
        +maxAutomaticTokenAssociations: int32?
    }

    class SmartContractService {
        +createContract(fileId: Address, constructorArguments: AbiValue...) Contract
        +createContract(contents: bytes, constructorArguments: AbiValue...) Contract
        +createContract(fileId: Address, params: ContractCreateParams) Contract
        +createContract(contents: bytes, params: ContractCreateParams) Contract
        +executeFunction(contractId: ContractId, function: AbiFunction, arguments: AbiValue...) ContractExecuteResult
        +callFunction(contractId: ContractId, function: AbiFunction, arguments: AbiValue...) ContractCallResult
        +estimateGas(contractId: ContractId, function: AbiFunction, arguments: AbiValue...) int64
        +updateContract(contractId: ContractId, params: ContractUpdateParams) void
        +deleteContract(contractId: ContractId) void
        +deleteContract(contractId: ContractId, transferAccountId: AccountId) void
        +executeEthereumTransaction(ethereumData: bytes) ContractId?
        +executeEthereumTransaction(ethereumData: bytes, maxGasAllowance: NativeToken~ANY, ANY~) ContractId?
        +findById(contractId: ContractId) Contract?
        +findAll() Page~Contract~
    }

    class SmartContractServiceConfig {
        +defaultGas: int64
        +maxEthereumDataBytes: int32
    }
```

## Design Notes

- **The ABI model is the one of `evm`.** Arguments, results and the description of a function are the types of
  [`evm.md`](../base/evm.md); the service has no ABI model of its own (no parameter wrappers, factory functions or
  untyped result getters). This carries out the consequence recorded in
  [ADR-0015](../../docs/adr/0015-evm-generic-types-in-a-namespace-without-imports.md).
- **Results are decoded with the result types.** ABI-encoded return data carries no type information, so the values
  can only be decoded if the result types are known; they come from `AbiFunction.outputs`, not from the result.
- **No encoded result data.** The ABI model of `evm` describes every result type (tuples and arrays included), so a
  caller who knows what a function returns gets it decoded, and one who does not could not use the bytes either. The
  results therefore hold no encoded data, which leaves one way to read a result. The encoded data is available from
  the lower-level APIs: the contract call of the Mirror Node client and the record of a `ContractExecuteTransaction`.
- **The default gas is a setting of the service.** Like the chunk size of `TopicServiceConfig`, it belongs to the
  service, which a framework integration creates once and configures from the application's properties. The default
  of 5,000,000 is the `DEFAULT_GAS` of Hiero Enterprise Java (`ProtocolLayerClientImpl`), which uses it for contract
  creations and calls alike.
- **Ethereum transactions come signed.** The service does not build or sign Ethereum transactions; an Ethereum wallet
  or library does. Moving large call data into a file is the part the V2 SDKs offer as `EthereumFlow`. Since jumbo
  Ethereum transactions (HIP-1086) the network accepts an Ethereum transaction far above the normal size limit, so the
  file is needed only above about 128 KB: the default of `maxEthereumDataBytes` is the 128,000 bytes of the V2 Java, JS
  and Go SDKs (`MAX_ETHEREUM_DATA_SIZE`; the Rust, C++ and Swift SDKs still use 5120).
- **No `@@oneOf` in the parameters.** Where the bytecode comes from is chosen by the overload of `createContract`, not
  by two exclusive fields of `ContractCreateParams`.

## API Schema

```
namespace enterprise.service.contract
requires {Page} from common
requires {Address, AccountId, ContractId} from ledger
requires {AbiFunction, AbiValue} from evm
requires {Authority} from authority
requires {NativeToken} from nativeToken
requires {Session} from enterprise.service

// The result of a call of a function without a transaction.
@@finalType
ContractCallResult {
    @@immutable @@default([]) values: list<AbiValue>   // the returned values, decoded with the result types of the function
}

// The result of a call of a function in a transaction.
@@finalType
ContractExecuteResult {
    @@immutable @@default([]) values: list<AbiValue>   // the returned values, decoded with the result types of the function
    @@immutable gasUsed: uint64                        // the gas the call used
}

@@finalType
Contract {
    @@immutable contractId: ContractId
}

// The options of a new smart contract. Where its bytecode comes from is chosen by the method that creates it.
@@finalType
ContractCreateParams {
    // The arguments of the constructor, in order.
    @@immutable @@default([]) constructorArguments: list<AbiValue>
    // The gas for running the constructor; a default of the service if absent.
    @@immutable @@nullable @@min(1) gas: int64
    // Amount transferred from the payer to the new contract.
    @@immutable @@nullable initialBalance: NativeToken<ANY, ANY>
    // Allows to update and delete the contract; without it the contract cannot be changed.
    @@immutable @@nullable adminAuthority: Authority
    @@immutable @@nullable @@configuredByNetwork(100, "hedera.transaction.maxMemoUtf8Bytes") contractMemo: string
    // The renewal period applied when the expiration approaches; the network default if absent.
    @@immutable @@nullable autoRenewPeriod: seconds
    // The account that pays for the renewal.
    @@immutable @@nullable autoRenewAccount: AccountId
    @@immutable @@nullable maxAutomaticTokenAssociations: int32
}

// The changes of a contract: every value that is set replaces the current one, every value that is absent stays as
// it is. Requires the admin authority of the contract; a contract without one can only be extended (expirationTime).
@@finalType
ContractUpdateParams {
    // The new admin authority; the old and the new one must sign.
    @@immutable @@nullable adminAuthority: Authority
    @@immutable @@nullable @@configuredByNetwork(100, "hedera.transaction.maxMemoUtf8Bytes") contractMemo: string
    // A later expiration time; it cannot be earlier than the current one.
    @@immutable @@nullable expirationTime: zonedDateTime
    @@immutable @@nullable autoRenewPeriod: seconds
    // The new account that pays for the renewal; it must sign.
    @@immutable @@nullable autoRenewAccount: AccountId
    @@immutable @@nullable maxAutomaticTokenAssociations: int32
}

SmartContractService {

    // Create a contract from the bytecode in a file or from the bytecode itself. The same as createContract with
    // ContractCreateParams that have only these arguments.
    @@throws(service-error) Contract createContract(fileId: Address, constructorArguments: AbiValue...)

    @@throws(service-error) Contract createContract(contents: bytes, constructorArguments: AbiValue...)

    // Create a contract from the bytecode in a file or from the bytecode itself, with every option of a new contract:
    // the general form of the methods above.
    @@throws(service-error) Contract createContract(fileId: Address, params: ContractCreateParams)

    @@throws(service-error) Contract createContract(contents: bytes, params: ContractCreateParams)

    // Calls a function of a contract in a transaction, paid by the operator of the session. Throws if the arguments
    // do not have the argument types of the function.
    @@throws(service-error) ContractExecuteResult executeFunction(contractId: ContractId, function: AbiFunction,
            arguments: AbiValue...)

    // Calls a function of a contract without a transaction, on the Mirror Node; the state of the contract is not
    // changed. Throws if the arguments do not have the argument types of the function.
    @@throws(service-error) ContractCallResult callFunction(contractId: ContractId, function: AbiFunction,
            arguments: AbiValue...)

    // The gas a call of the function with the arguments needs, estimated by the Mirror Node.
    @@throws(service-error) int64 estimateGas(contractId: ContractId, function: AbiFunction, arguments: AbiValue...)

    // Change the contract (requires the admin authority)
    @@throws(service-error) void updateContract(contractId: ContractId, params: ContractUpdateParams)

    // Delete the contract (requires the admin authority); its remaining balance goes to the operator account
    @@throws(service-error) void deleteContract(contractId: ContractId)

    // Delete the contract (requires the admin authority); its remaining balance goes to the given account
    @@throws(service-error) void deleteContract(contractId: ContractId, transferAccountId: AccountId)

    // Submit a signed, RLP-encoded Ethereum transaction; returns the contract that was created or called, if any
    @@throws(service-error) @@nullable ContractId executeEthereumTransaction(@@minSize(1) ethereumData: bytes)

    // The same, with the most the operator pays for the gas if the balance of the signer is not enough
    @@throws(service-error) @@nullable ContractId executeEthereumTransaction(@@minSize(1) ethereumData: bytes,
            maxGasAllowance: NativeToken<ANY, ANY>)

    // Return the contract information for the given contract id
    @@throws(service-error) @@nullable Contract findById(contractId: ContractId)

    // Return all known contracts
    @@throws(service-error) Page<Contract> findAll()
}

// The settings of a SmartContractService.
@@finalType
SmartContractServiceConfig {
    // The gas of executeFunction, and of createContract when its ContractCreateParams set none.
    @@immutable @@default(5_000_000) @@min(1) defaultGas: int64

    // The largest Ethereum transaction that executeEthereumTransaction submits as it is; the call data of a larger
    // one is stored in a file.
    @@immutable @@default(128_000) @@min(1) maxEthereumDataBytes: int32
}

// Creates the service for the given session, with the default settings. With a framework integration the service is
// usually obtained via dependency injection instead.
@@static
SmartContractService createService(session: Session)

// Creates the service for the given session with the given settings.
@@static
SmartContractService createService(session: Session, config: SmartContractServiceConfig)

```

## Default Instances for Testing

```
// The options of a contract that sets none of them.
instance ContractCreateParams = ContractCreateParams{}

// A contract addressed by the default contract id.
instance Contract = Contract{contractId: DEFAULT}

// The default settings of the contract service.
instance SmartContractServiceConfig = SmartContractServiceConfig{}

// The changes of a contract that change nothing.
instance ContractUpdateParams = ContractUpdateParams{}
```

## Testing

Tests of `ContractCreateParams`, `ContractUpdateParams`, `Contract` and `SmartContractServiceConfig`. The methods of `SmartContractService` talk to the network and are not
unit-tested here; the encoding of the arguments and the decoding of the results are tested with the types of `evm`. A
violation of `@@min` is rejected with `invalid-argument-error`; the length of the memo is limited by the network, not by
the SDK (`@@configuredByNetwork`).

```tests
// Source: this spec (@@default and @@nullable of ContractCreateParams); the Python SDK (contract_create_transaction_test.py,
// test_constructor_default_values: no gas, admin key or memo).
@@testId("contract-parameters-without-values-have-the-defaults-of-the-spec")
test "contract parameters without values have the defaults of the spec" {
    // when
    let params = DEFAULT(ContractCreateParams)

    // then
    assertEquals(expected: 0, actual: length(value: params.constructorArguments))
    assertNull(actual: params.gas)
    assertNull(actual: params.initialBalance)
    assertNull(actual: params.adminAuthority)
    assertNull(actual: params.contractMemo)
    assertNull(actual: params.autoRenewPeriod)
    assertNull(actual: params.autoRenewAccount)
    assertNull(actual: params.maxAutomaticTokenAssociations)
}

// Source: the ContractCreateTransaction unit tests of the Java (ContractCreateTransactionTest), Go
// (contract_create_transaction_unit_test.go), C++ (ContractCreateTransactionUnitTests), Swift
// (ContractCreateTransactionUnitTests) and Python (contract_create_transaction_test.py, test_constructor_with_parameters)
// SDKs; hiero-enterprise-java (ProtocolLayerDataCreationTests, testContractCreateRequestCreation: gas, an admin key and
// constructor parameters): every value that is set is read back unchanged. The auto-renew period is the
// one of the Java test (Duration.ofHours(10), which is exactly 36000 seconds).
@@testId("contract-parameters-keep-the-values-they-are-created-with")
test "contract parameters keep the values they are created with" {
    // given
    let authority = DEFAULT(Authority)
    let autoRenewPeriod = toSeconds(value: 36000)
    let account = DEFAULT(AccountId)
    let constructorArgument: AbiValue = evm.AbiString{value: "Hello from Hiero."}

    // when
    let params = ContractCreateParams{constructorArguments: [constructorArgument], gas: 1_000_000, adminAuthority: authority,
            contractMemo: "memo", autoRenewPeriod: autoRenewPeriod, autoRenewAccount: account,
            maxAutomaticTokenAssociations: 10}

    // then
    assertEquals(expected: [constructorArgument], actual: params.constructorArguments)
    assertEquals(expected: 1_000_000, actual: params.gas)
    assertEquals(expected: authority, actual: params.adminAuthority)
    assertEquals(expected: "memo", actual: params.contractMemo)
    assertEquals(expected: autoRenewPeriod, actual: params.autoRenewPeriod)
    assertEquals(expected: account, actual: params.autoRenewAccount)
    assertEquals(expected: 10, actual: params.maxAutomaticTokenAssociations)
}

// Source: this spec (@@min(1) of gas and @@configuredByNetwork(100) of contractMemo); HAPI limits a memo to 100 bytes, which
// ASCII text of 100 characters is.
@@testId("contract-parameters-accept-a-gas-of-1-and-a-memo-of-100-characters")
test "contract parameters accept a gas of 1 and a memo of 100 characters" {
    // given
    let memo = repeat(value: "a", count: 100)

    // when
    let params = ContractCreateParams{gas: 1, contractMemo: memo}

    // then
    assertEquals(expected: 1, actual: params.gas)
    assertEquals(expected: memo, actual: params.contractMemo)
}

// Source: this spec (@@min(1) of gas); the Python SDK (contract_create_transaction_test.py,
// test_set_gas_rejects_negative_values and test_constructor_rejects_negative_gas reject a negative gas).
@@testId("contract-parameters-reject-a-gas-of-0")
test "contract parameters reject a gas of 0" {
    // when / then
    @@expectThrows(invalid-argument-error)
    ContractCreateParams{gas: 0}
}

// Source: this spec (Contract is a value of its contract id).
@@testId("contracts-with-the-same-contract-id-are-equal")
test "contracts with the same contract id are equal" {
    // given
    let contractId = DEFAULT(ContractId)

    // when
    let contract = Contract{contractId: contractId}

    // then
    assertEquals(expected: contractId, actual: contract.contractId)
    assertEquals(expected: DEFAULT(Contract), actual: contract)
    assertNotEquals(unexpected: Contract{contractId: ContractId{shard: 0, realm: 0, num: 1002, checksum: "",
            evmAddress: null}}, actual: contract)
}

// Source: this spec (`rule:default-gas`); hiero-enterprise-java (ProtocolLayerClientImpl.DEFAULT_GAS = 5_000_000).
@@testId("the-contract-service-uses-a-gas-of-5000000-by-default")
@@rule("default-gas")
test "the contract service uses a gas of 5,000,000 by default" {
    // when
    let config = SmartContractServiceConfig{}

    // then
    assertEquals(expected: 5_000_000, actual: config.defaultGas)
    assertEquals(expected: config, actual: DEFAULT(SmartContractServiceConfig))
    assertEquals(expected: 300_000, actual: SmartContractServiceConfig{defaultGas: 300_000}.defaultGas)
}

// Source: this spec (@@min(1) of defaultGas, as of ContractCreateParams.gas).
@@testId("a-default-gas-below-1-is-rejected")
test "a default gas below 1 is rejected" {
    // when / then
    @@expectThrows(invalid-argument-error)
    SmartContractServiceConfig{defaultGas: 0}
}

// Source: this spec (`rule:large-ethereum-data`); the V2 Java SDK (EthereumFlow.MAX_ETHEREUM_DATA_SIZE = 128_000 since
// the jumbo transactions of HIP-1086), the same in the JS and Go SDKs.
@@testId("the-contract-service-submits-ethereum-transactions-up-to-128000-bytes-as-they-are-by-default")
@@rule("large-ethereum-data")
test "the contract service submits Ethereum transactions up to 128,000 bytes as they are by default" {
    // when
    let config = SmartContractServiceConfig{}

    // then
    assertEquals(expected: 128_000, actual: config.maxEthereumDataBytes)
    assertEquals(expected: 1, actual: SmartContractServiceConfig{maxEthereumDataBytes: 1}.maxEthereumDataBytes)
}

// Source: this spec (@@min(1) of maxEthereumDataBytes).
@@testId("a-maximum-ethereum-data-size-below-1-is-rejected")
test "a maximum Ethereum data size below 1 is rejected" {
    // when / then
    @@expectThrows(invalid-argument-error)
    SmartContractServiceConfig{maxEthereumDataBytes: 0}
}

// Source: this spec (ContractUpdateParams: "every value that is absent stays as it is").
@@testId("contract-update-parameters-without-values-change-nothing")
test "contract update parameters without values change nothing" {
    // when
    let params = DEFAULT(ContractUpdateParams)

    // then
    assertNull(actual: params.adminAuthority)
    assertNull(actual: params.contractMemo)
    assertNull(actual: params.expirationTime)
    assertNull(actual: params.autoRenewPeriod)
    assertNull(actual: params.autoRenewAccount)
    assertNull(actual: params.maxAutomaticTokenAssociations)
}

// Source: the ContractUpdateTransaction unit tests of the Java (ContractUpdateTransactionTest) and Python
// (contract_update_transaction_test.py) SDKs: every value that is set is read back unchanged. The expiration time is
// Instant.ofEpochSecond(1554158542) of the Java tests, converted exactly to 2019-04-01T22:42:22Z, the auto-renew period
// the one of the contract creation test above (36000 seconds).
@@testId("contract-update-parameters-keep-the-values-they-are-created-with")
test "contract update parameters keep the values they are created with" {
    // given
    let authority = DEFAULT(Authority)
    let account = DEFAULT(AccountId)
    let expirationTime = toZonedDateTime(text: "2019-04-01T22:42:22Z")
    let autoRenewPeriod = toSeconds(value: 36000)

    // when
    let params = ContractUpdateParams{adminAuthority: authority, contractMemo: "memo", expirationTime: expirationTime,
            autoRenewPeriod: autoRenewPeriod, autoRenewAccount: account, maxAutomaticTokenAssociations: 10}

    // then
    assertEquals(expected: authority, actual: params.adminAuthority)
    assertEquals(expected: "memo", actual: params.contractMemo)
    assertEquals(expected: expirationTime, actual: params.expirationTime)
    assertEquals(expected: autoRenewPeriod, actual: params.autoRenewPeriod)
    assertEquals(expected: account, actual: params.autoRenewAccount)
    assertEquals(expected: 10, actual: params.maxAutomaticTokenAssociations)
}
```

## Questions & Comments

- **An `AbiAddress` of an account or contract without an EVM address.** An argument of type `address` is an
  `EvmAddress`. For an `AccountId` or `ContractId` that has only a number, its address is the long-zero form (shard,
  realm and number in 20 bytes), but no type offers this conversion. Should `ledger` offer it (e.g.
  `ContractId.toEvmAddress()`), or should the enterprise layer accept ids as arguments?

- **`ContractCreateParams` is not yet aligned with `ContractCreateTransaction`**
  ([`transactions-contracts.md`](../consensus-node-client/transactions-contracts.md)): `gas` is optional with
  `@@min(1)` (the service's `defaultGas` if absent) while the transaction requires it with `@@min(0)`. Should the
  transaction also reject a gas of 0? — open

- **The maximum transaction fee of contract transactions.** The service sends its transactions with the SDK's default
  maximum fee (2 ℏ on Hedera, `rule:default-max-transaction-fee`). The fee of a contract transaction grows with its
  gas; Hiero Enterprise Java creates contracts with a maximum fee of 100 ℏ (`DEFAULT_CONTRACT_CREATE_TRANSACTION_FEE`).
  With 5,000,000 gas a creation may exceed 2 ℏ and fail with `INSUFFICIENT_TX_FEE`. Should
  `SmartContractServiceConfig` also hold a maximum fee? — open

- **`executeFunction` has no gas, no payable amount and no logs.** The service uses its `defaultGas` and sends no native
  tokens, and `ContractExecuteResult` holds neither the logs nor an error message of a reverted call. Should there be
  an `executeFunction` with options (gas, payable amount), and should the result carry the logs (`ContractLog` of
  `consensusnode.transactions`, decoded with `AbiEvent`)?

- **Who is the sender of `callFunction`?** The Mirror Node simulates the call without a sender unless one is given, so a
  function that depends on `msg.sender` returns another result than in a transaction. Should the operator of the
  session be the sender?

- **The call data file of a large Ethereum transaction stays.** `rule:large-ethereum-data` creates a file that is no
  longer needed once the transaction has executed, and the operator pays for it until it expires. Should the service
  delete it afterwards (as the V2 `ContractCreateFlow` does with its bytecode file)? — open
- **`executeEthereumTransaction` returns only the contract id.** The result data, the gas used and the hash of the
  Ethereum transaction are in the record, not in the receipt. Should the method return a result like
  `ContractExecuteResult`, at the cost of a paid record query or a Mirror Node read? — open
