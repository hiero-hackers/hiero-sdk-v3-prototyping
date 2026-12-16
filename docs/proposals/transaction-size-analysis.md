# Transaction Size: Jumbo Transactions (HIP-1086, HIP-1300): Analysis of the V2 SDKs and a First V3 API Proposal

Status: **draft proposal** (2026-12-16). Not part of `spec/`. Closes the analysis part of
[`missing-features.md`](../missing-features.md) §1.9 ("Jumbo transactions (HIP-1300): `bodySize`,
`bodySizeAllChunks`").

"Jumbo transactions" are two HIPs. HIP-1086 makes `EthereumTransaction` larger than the normal limit for every payer;
HIP-1300 makes every transaction type larger, but only for governance payers. Neither adds a field to the protocol,
so the SDK work is about sizes, limits and the Ethereum flow, not about new transaction types.

## 1. The protocol in short

Sources: [HIP-1086](https://hips.hedera.com/hip/hip-1086) (Final, v0.62.0), [HIP-1300](https://hips.hedera.com/hip/hip-1300)
(Final, v0.69.0, requires 1086), the vendored protobufs (`tooling/protobuf/consensus-node`, v0.78.2), and the
consensus node at `v0.78.2`: `hedera-config/.../JumboTransactionsConfig.java`, `GovernanceTransactionsConfig.java`,
`HederaConfig.java`, `hedera-node/docs/governance-transactions.md`.

- **The normal limit.** The serialized `Transaction` a node receives may have at most `hedera.transaction.maxBytes`
  bytes (6144). Larger transactions are rejected at precheck with `TRANSACTION_OVERSIZE` (64). The protobuf comments
  still say "6144 bytes" (`transaction.proto`, `file_append.proto`, `consensus_submit_message.proto`).
- **HIP-1086: jumbo Ethereum transactions.**
  - Only the types in `jumboTransactions.allowedHederaFunctionalities` (a node property, default
    `EthereumTransaction`) may exceed the normal limit, up to `jumboTransactions.maxTxnSize` (133,120 bytes = 130 KiB).
  - The call data inside `ethereum_data` may have up to `jumboTransactions.ethereumMaxCallDataSize` (131,072 bytes).
  - The bytes above 6 KiB count against a network-wide throttle of `jumboTransactions.maxBytesPerSec` (133,120), split
    over the nodes. The feature can be switched off (`jumboTransactions.isEnabled`, default `true`).
  - A jumbo transaction is not allowed inside an atomic batch; the normal limit applies there.
  - The SDK section of the HIP: SDKs **should send a jumbo Ethereum transaction by default** when `ethereum_data` makes
    it larger than 6 KiB, and keep the file (`call_data` as a `FileID`) as an option.
  - Since v0.78 the node meters a file-referenced Ethereum transaction by the size of its hydrated call data
    (`jumboTransactions.chargeHydratedCallDataSize`, default `true`), so moving call data into a file no longer saves
    throttle or the per-byte fee.
- **HIP-1300: governance payers.**
  - If the payer is in `governanceTransactions.accountsRange` (default `2,42-799`), **any** transaction type may have up
    to `governanceTransactions.maxTxnSize` (133,120 bytes). Switch: `governanceTransactions.isEnabled` (default `true`).
  - The node checks in two phases: by type before the payer is known, by payer afterwards.
  - The HIP text is inconsistent (abstract: 130 KB, specification: 128 KB); the node implements 130 KiB. Its "Impact on
    SDK" section is a copy of the mirror node section ("No impact to mirror node").
- **No new HAPI fields, messages or status codes.** Oversize is `TRANSACTION_OVERSIZE`; a full jumbo throttle is a
  throttle status. Fees: the simple-fee schedule (HIP-1261) charges per byte and per signature through the generic
  extras (`PROCESSING_BYTES`, `SIGNATURES`); there is no jumbo-specific fee.
- **gRPC.** The node sizes its marshaller buffers to the largest enabled limit. Client libraries accept 4 MiB by
  default, far more than 130 KiB.

## 2. How the V2 SDKs implement it

Checkouts analysed:

| SDK | Commit | Date |
|---|---|---|
| Java | `f917e67b3` | 2026-08-17 |
| JS | `83dd15c` | 2026-04-02 |
| Go | `eb2a9bd` | 2026-04-06 |
| Rust | `9ae3b3f` | 2026-04-06 |
| C++ | `f1537cc` | 2026-04-07 |
| Swift | `f8e0a10` | 2026-04-02 |
| Python | `56c884a` | 2026-02-13 (old) |

### 2.1 Common shape (reference: Java)

No SDK has anything specific to HIP-1300: the node decides by payer, so a governance payer simply sends a larger
transaction. What the SDKs added are **size accessors** (Java issue #2330: "size calculation before submission ... fee
estimation, validation, batching") and a new threshold in `EthereumFlow`:

- `Transaction.getTransactionSize()` (`Transaction.java:1755`): the serialized outer `Transaction` of the current
  request, i.e. of one node and one chunk, signatures included. Requires a frozen transaction.
- `Transaction.getTransactionBodySize()` (`:1768`): the serialized `TransactionBody`, without signatures.
- `ChunkedTransaction.bodySizeAllChunks()` (`ChunkedTransaction.java:540`): one body size per chunk.
- `EthereumFlow` (`EthereumFlow.java:15-26`) is `@Deprecated` ("use EthereumTransaction"); its
  `MAX_ETHEREUM_DATA_SIZE` went from 5120 to `128_000` (PR #2402 "jumbo transaction"): only above it is the call data
  moved into a file.

### 2.2 Differences between the SDKs

| | Java | JS | Go | C++ | Rust | Swift | Python |
|---|---|---|---|---|---|---|---|
| size of one transaction | `getTransactionSize()` | `size` (a `Promise`) | `GetTransactionSize()` | `getTransactionSize()` | – | – | – |
| body size | body only | body with node `0.0.0` | `SignedTransaction` incl. signatures | body parsed from the first signed transaction | – | – | – |
| body size per chunk | `bodySizeAllChunks()` | `bodySizeAllChunks` | `GetTransactionBodySizeAllChunks()` | – | – | – | – |
| `EthereumFlow` threshold | 128,000 (deprecated) | 128,000 (deprecated) | 128,000 (deprecated) | 5120 | 5120 | 5120 | no flow |
| HIP-1300 integration test | yes | yes | yes | yes | yes | yes | – |

"Body size" means three different things, and only Java requires a frozen transaction for it consistently.

### 2.3 Gaps common to all SDKs

- **No limit is known to the SDK.** No SDK checks 6 KiB or 130 KiB, knows the governance payers or the jumbo types.
  Oversize is learned from `TRANSACTION_OVERSIZE`. The values in code and tests are hard-coded and differ: 128,000,
  5120, 130,000, 6144, 7168, 8000, 130 × 1024.
- **Chunk sizes ignore the payer.** File appends and topic messages are chunked with fixed sizes (FileAppend 2048 in
  Java, Go and C++, 4096 in JS, Rust, Swift and Python; topic messages 1024), also for a governance payer that could
  send 130 KiB in one transaction.
- **No batch check.** Nothing stops a jumbo Ethereum transaction from being put into a batch, which the network
  rejects.
- **No gRPC size settings**, which is fine: the library defaults are larger than any limit.

### 2.4 Bugs found

- **Java `bodySizeAllChunks()` returns the same value for every chunk.** It moves the index of the transaction ids
  and calls `getTransactionBodySize()`, but `frozenBodyBuilder` is not rebuilt per chunk (`ChunkedTransaction.java`
  `wipeTransactionLists`, `:474-506`), so every entry is the size of the last chunk. The tests only check the length
  of the list (`TransactionTest.java:221-270`).
- **Go `GetTransactionBodySizeAllChunks()` reads the wrong entries with more than one node.** The loop
  `for i := 0; i < chunks; i += nodes` uses `i` as index into a list laid out chunk-major (`nodes * chunk + node`,
  `transaction.go:1427`); with several nodes it reads bodies of other chunks and leaves zeros at the end. The unit
  tests use one node only.
- **Go `GetTransactionBodySize()` includes the signatures**, contrary to its documentation: it marshals the whole
  `SignedTransaction` (`transaction.go:1170`).
- **Java `EthereumFlow` async path** does not clear the call data before `toBytes()` on the file branch (the sync path
  does, `:203-204`), and the direct branch ignores `timeoutPerTransaction` (`:246-254`).
- **JS `EthereumFlow`** throws "call data file ID provided, but ethereum data already contains call data" when the
  call data is **empty** — the check is inverted (`EthereumFlow.js:174-179`).
- **The HIP-1300 integration tests measure `toBytes()`**, the list of the transaction for all nodes and chunks, not
  the transaction one node receives (Java `LargeTransactionSystemAccountIntegrationTest`, Go `hip_1300_e2e_test.go`,
  Rust `hip_1300.rs`). The Java `FileAppend` variant is chunked and never sends a transaction above 6 KiB.
- **C++ `HIP1300IntegrationTests.cc`** catches a precheck exception but its failure message names a receipt
  exception.

## 3. Where V3 stands today

- **A transaction is one transaction.** V3 has no chunking in the consensus node client: `FileAppendTransaction` and
  `TopicMessageSubmitTransaction` carry what fits into one transaction (`transactions-files.md`,
  `transactions-topics.md`); splitting is the job of the enterprise layer (`FileService`, `TopicService`). So
  **`bodySizeAllChunks` has nothing to measure in V3.**
- **The body is already accessible.** `PackedTransaction.signableBodies()` returns the serialized `TransactionBody`
  per target node (`NodeBody.bytes`); its length is the body size. What is missing is the size of the transaction a
  node receives — body plus the signatures collected so far.
- **Limits are documented, never checked** ([ADR-0020](../adr/0020-values-configured-by-the-network.md)). The
  transaction size limit is exactly such a limit; and a value the client uses itself (a chunk size, the Ethereum
  threshold) is a typed `NetworkProperty` key — a follow-up of ADR-0020 that does not exist in `spec/` yet.
- **The enterprise layer copied the V2 Ethereum flow.** `SmartContractService.executeEthereumTransaction`
  (`rule:large-ethereum-data`) moves the call data into a file above `SmartContractServiceConfig.maxEthereumDataBytes`
  (default 128,000, the value of the V2 Java SDK). That matches V2, but not the default HIP-1086 asks for, and since
  `chargeHydratedCallDataSize` the file saves nothing.
- `TRANSACTION_OVERSIZE` (64) is in `status.md`; `queries-fee.md` has the fee extras.

## 4. First V3 API proposal

The proposal keeps the protocol's split: the **SDK measures**, the **network decides**.

### 4.1 Sizes on `PackedTransaction` (`spec/consensus-node-client/transactions.md`)

A size is only defined once a transaction is packed: before, it has no node, no transaction id and no signatures.
`PackedTransaction` is therefore the place, next to `signableBodies()`:

```
// The sizes of the transaction for one target node.
@@finalType
NodeTransactionSize {
    @@immutable node: AccountId
    @@immutable @@min(0) bodyBytes: int32          // the serialized TransactionBody
    @@immutable @@min(0) transactionBytes: int32   // the serialized Transaction the node receives, with the signatures collected so far
}

abstraction PackedTransaction<...> {
    // ...
    // The sizes of the transaction for every target node, in the order of signableBodies(). A signature added later
    // makes transactionBytes larger; the network compares transactionBytes with its size limit.
    list<NodeTransactionSize> sizes()
}
```

- **One entry per node**, because the body contains the node account id: the sizes may differ by a byte or two
  between nodes. A caller that wants one number takes the largest.
- **No `bodySizeAllChunks`.** A V3 transaction has no chunks. The enterprise services that split (topic messages,
  file contents) document their chunk sizes instead.
- **No `totalSize` of `toBytes()`.** The bytes of `toBytes()` are a storage format for all nodes; their length is what
  the V2 HIP-1300 tests measured by mistake.

### 4.2 The limits as documentation (`transactions.md`, `transactions-contracts.md`, `transactions-batch.md`)

Following ADR-0020, the SDK checks no size. The specs document the limits in their descriptions, with the property
names, as behavior rules where every SDK must say the same:

- `rule:transaction-size-limit` in `transactions.md`: a transaction may have at most `hedera.transaction.maxBytes`
  bytes (6144) per node; the network rejects a larger one with `TRANSACTION_OVERSIZE`. Two exceptions:
  - the jumbo types (`jumboTransactions.allowedHederaFunctionalities`, by default `EthereumTransaction`) up to
    `jumboTransactions.maxTxnSize` (133,120);
  - transactions of a governance payer (`governanceTransactions.accountsRange`, by default 0.0.2 and 0.0.42 to
    0.0.799) up to `governanceTransactions.maxTxnSize` (133,120), for every type.
- `EthereumTransaction`: `ethereumData` may be a jumbo transaction; its call data up to
  `jumboTransactions.ethereumMaxCallDataSize` (131,072). `callDataFileId` stays for call data above that.
- `BatchTransaction`: every inner transaction and the batch keep the normal limit; a jumbo Ethereum transaction cannot
  be an inner transaction.

### 4.3 The enterprise Ethereum flow (`spec/enterprise/service-contract.md`)

HIP-1086 reverses the V2 default: a large Ethereum transaction is sent as it is, and the file is the exception.

- `rule:large-ethereum-data` becomes: `executeEthereumTransaction` submits the Ethereum transaction as it is. It
  stores the call data in a file only if the transaction would exceed the jumbo limit, or if the service is configured
  to always use a file.
- `SmartContractServiceConfig.maxEthereumDataBytes` is replaced, per ADR-0020, by a key and an override:

```
namespace enterprise.service.contract
requires {NetworkProperty} from ledger

// The largest transaction the network accepts for a jumbo type (HIP-1086).
constant JUMBO_MAX_TRANSACTION_BYTES: NetworkProperty<int32> =
        NetworkProperty{name: "jumboTransactions.maxTxnSize", defaultValue: 133120}

@@finalType
SmartContractServiceConfig {
    @@immutable @@default(5_000_000) @@min(1) defaultGas: int64
    // When true, the call data of every Ethereum transaction is stored in a file first, as the SDKs did before
    // HIP-1086. Costs more transactions; no longer saves throttle or fees.
    @@immutable @@default(false) ethereumCallDataInFile: bool
    // Overrides JUMBO_MAX_TRANSACTION_BYTES of the network setting; absent means the network's value.
    @@immutable @@nullable @@min(1) maxEthereumTransactionBytes: int32
}
```

### 4.4 Chunk sizes of the enterprise layer

`FileService` and `TopicService` split with chunk sizes that fit a normal payer. A governance payer could use one
transaction of up to 130 KiB instead. The proposal leaves the chunk sizes as they are (they are values the client
uses, so they become `NetworkProperty` keys with ADR-0020) and does not make them depend on the payer: the governance
accounts are system accounts that applications do not use as operators.

### 4.5 Design decisions in the proposal

- **Measure, do not check.** A check needs the payer, the type and three network properties, two of which only the
  node knows reliably (a node property for the jumbo types, an account range). ADR-0020 already decided that the
  network is the authority on its limits.
- **Sizes on `PackedTransaction`, not on `Transaction`.** The builder has no nodes and no signatures; V2 solved this
  by "requires frozen", V3 by the type.
- **Per node, not per chunk.** V3 moved chunking up into the enterprise layer; per-node sizes are what the network
  checks.
- **The jumbo default of HIP-1086 is adopted** in the enterprise layer; the V2 SDKs that still split at 5120 (Rust,
  C++, Swift) or deprecated their flow (Java, JS, Go) show that the flow as it was has no future.

## 5. Open questions

- **Is `sizes()` worth the API?** Its use cases are fee estimation (the mirror node estimates from the bytes anyway,
  `NetworkRepository.estimateFees(transaction: bytes)`) and a pre-check by the caller. Alternatively the SDK documents
  how to compute it from `signableBodies()` and `nodeSignatures`. — open
- **Should `rule:transaction-size-limit` name the governance range?** It is a Hedera governance choice configured per
  network; other Hiero networks may use another range. — open
- **Does the enterprise layer need `ethereumCallDataInFile` at all?** HIP-1086 asks for the option; with metering by
  hydrated call data there is no cost reason left, only call data above 131,072 bytes. — open
- **Retry on `TRANSACTION_OVERSIZE`?** It is final today (no retry). Should the classification of answers
  (`client.md`) say so explicitly? — open
- **The pending migration of ADR-0020.** `SmartContractServiceConfig.maxEthereumDataBytes`,
  `TopicServiceConfig.maxChunkBytes` and the new `AirdropServiceConfig.maxAirdropsPerTransaction` all still carry a
  default of their own; they become overrides of keys when `NetworkProperty` lands in `ledger`.
