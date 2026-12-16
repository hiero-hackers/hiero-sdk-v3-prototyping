# Architecture Decision Records

This directory collects the Architecture Decision Records (ADRs) for the V3 SDK
specification. Each ADR captures **one** architecturally significant decision
with its motivation, the alternatives considered, and the trade-offs accepted.

ADRs are sequentially numbered (`NNNN-kebab-case-title.md`) and are never
deleted — superseded ADRs link forward to the decision that replaces them.

## Index

| # | Title | Status |
|---|---|---|
| [0001](0001-transaction-and-packed-transaction-split.md) | Split the transaction API into `Transaction` and `PackedTransaction` | Accepted |
| [0002](0002-defer-paid-query-payer-customization.md) | Defer payer customization for paid queries | Accepted |
| [0003](0003-three-level-address-hierarchy-with-nullability-narrowing.md) | Three-level address hierarchy with nullability narrowing | Accepted |
| [0004](0004-authority-authorization-sum-type.md) | Model HAPI authorization keys as an `Authority` sum type | Proposed |
| [0005](0005-schedule-service-reuses-transaction-model.md) | Model the schedule service on the existing transaction model, without schedule-specific types | Accepted |
| [0006](0006-generic-methods-final-or-static.md) | Generic methods are allowed only as `@@finalMethod` instance methods or as `@@static` methods | Proposed |
| [0007](0007-separate-generated-and-hand-written-modules.md) | Every module is either completely generated or completely hand-written | Accepted |
| [0008](0008-one-folder-per-target-language.md) | One folder per target language: configuration, hand-written and generated modules together | Accepted |
| [0009](0009-protobuf-messages-in-the-spi.md) | The SPI exposes protobuf messages; a namespace maps to the generated protobuf code | Accepted |
| [0010](0010-collections-are-never-nullable.md) | A collection is never nullable | Proposed |
| [0011](0011-model-a-choice-as-a-sealed-type.md) | Model a choice between variants as a sealed type | Proposed |
| [0012](0012-open-test-reporting-as-common-test-result-format.md) | Open Test Reporting is the common format of all test results | Accepted |
| [0013](0013-untyped-receipts-for-the-receipt-query-by-id.md) | Untyped receipts for the receipt query by id; `Response` is a value | Accepted |
| [0014](0014-specified-and-exchangeable-retry-and-node-selection.md) | Retry and node selection are specified and exchangeable public API | Accepted |
| [0015](0015-evm-generic-types-in-a-namespace-without-imports.md) | EVM-generic types live in a namespace `evm` that imports nothing | Accepted |
| [0016](0016-typed-queries-for-system-files.md) | System files are read by typed queries without a file id | Accepted |
| [0017](0017-request-types-registered-through-the-spi.md) | Request types are an open type registered through the SPI | Accepted |
| [0018](0018-account-signs-through-a-transaction-signer.md) | An account signs through a `TransactionSigner`, not a `PrivateKey` | Accepted |
| [0019](0019-derivation-paths-in-the-network-setting.md) | The network setting provides the derivation paths of mnemonic keys; the SDK derives nothing | Proposed |
| [0020](0020-values-configured-by-the-network.md) | Values configured by the network: limits are only documented, used values are typed property keys | Accepted |
| [0021](0021-client-holds-its-typed-network-setting.md) | A `HieroClient` is an abstraction that holds its typed `NetworkSetting` | Accepted |
| [0022](0022-clients-are-closed.md) | Every client of a node is closed with `close()` | Accepted |
