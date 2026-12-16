# Transactions API

This namespace defines the lifecycle of transactions submitted to the consensus node, from a mutable
builder through a wire-ready, signed payload to an executed response.

## Description

A transaction passes through two clearly separated states, modelled as two distinct types:

1. **`Transaction<$$Receipt, $$Self>`** — a mutable builder. Concrete subtypes such as
   `AccountCreateTransaction` expose service-specific fields; the generic transaction-level fields
   (`maxTransactionFee`, `validDuration`, `memo`) are inherited from `Transaction`. A `Transaction`
   is not yet bound to a payer, target nodes, or a `TransactionId`.

2. **`PackedTransaction<$$Receipt, $$Transaction>`** — a frozen, serializable, wire-ready
   transaction. Packing binds the transaction to a payer, a set of target consensus nodes, and a
   freshly generated `TransactionId`. From this point on the transaction content cannot change;
   only further `NodeSignature` entries can be added (multi-sig).

Signatures are computed over the exact serialized transaction bytes, so a transaction must not
change after it has been signed. `Transaction` is the editable form; `PackedTransaction` is the
form that has been *packed* for the wire, carrying its target nodes, transaction id, and the
signatures collected so far.

### Lifecycle

```
  build              pack              sign               submit
   ──▶ Transaction ──▶ PackedTransaction ──▶ PackedTransaction ──▶ Response
                          (0 signatures)        (n signatures)
```

- **build** — construct a concrete `Transaction` subtype and populate its service-specific fields.
- **pack** — bind to a payer `Account`, a list of target nodes, and generate a `TransactionId`.
  Produces a `PackedTransaction` with an empty `nodeSignatures` list. This is the explicit hand-off
  point between the editable and the immutable world.
- **sign** — append one or more `NodeSignature` entries. Several mechanisms are supported
  (see *Signing mechanisms* below).
- **submit** — hand the packed transaction to one of the target consensus nodes and obtain a
  `Response`. The SDK chooses the node; the caller does not steer it. Actual ledger execution
  happens on the network asynchronously — the `Response` is the submission acknowledgment, not the
  execution result. Use `Response.queryReceipt(client)` / `Response.queryRecord(client)` to read the
  outcome once consensus is reached. `submit(client)` and the retry-tuning fields are inherited from
  `Submittable`.

### Reading the outcome

A `Response` is a plain value: the id of the transaction, its type, and the consensus node it was sent to. It can be
stored and used in another process. `queryReceipt(client)` asks the node the transaction was sent to for the receipt
and waits until the network has reached consensus on it (a receipt is available for about three minutes after
consensus); `queryRecord(client)` reads the record, which the client's operator pays for. Both return the receipt
typed for the transaction, e.g. an `AccountCreateReceipt` for an `AccountCreateTransaction`.

For a transaction you did not submit yourself — the execution of a schedule, the inner transaction of a batch, a
transaction whose id you stored — create the `Response` from its id and type: `Response{transactionId,
transactionType}`. Without a node, the receipt is read from any node of the client. When the type is not known
either, or to read the receipts of duplicate and child transactions, use the `TransactionReceiptQuery`, which
returns untyped receipts that can be turned into typed ones.

A `PackedTransaction` may be serialized via `toBytes()` at any point, shipped to another process or
machine, re-loaded via the static `fromBytes(...)` factory, and have further signatures appended on
the receiving side. The transaction id, the target nodes, and the already-collected signatures all
survive the round-trip.

### Signing mechanisms

There is one convenience method per common case and one data-oriented option for out-of-process
workflows:

| Caller has | Method |
|---|---|
| A configured `HieroClient` with operator | `Transaction.signWithOperator(client)` (or `signWithOperatorAndSubmit(client)` for fire-and-forget) |
| An `Account` that pays *and* signs — with a key in memory or in an HSM, KMS or hardware wallet | `Transaction.sign(payer, nodes)` |
| An already-packed transaction that needs another signature (multi-sig, paymaster) | `PackedTransaction.sign(signer)` |
| Out-of-process signing (async pipeline, multi-party, audit archival, raw HSM bytes) | `PackedTransaction.signableBodies()` + `PackedTransaction.sign(signatures)` |

An `Account` signs through its `TransactionSigner`, whether its key is held in memory (`Account.of(accountId,
privateKey)`) or elsewhere. Every method that signs is therefore asynchronous, because
`TransactionSigner.signTransaction` is (an external signer is I/O: KMS, HSM, Vault, hardware wallet):
`signWithOperator`, `signWithOperatorAndSubmit`, `sign(payer, nodes)`, `signForBatchWithOperator`, `signForBatch(payer, batchKey)` and
`PackedTransaction.sign(signer)`. `pack`, `packForBatch` and `PackedTransaction.sign(signatures)` sign nothing and stay
synchronous. See `consensusnode.client` for the signer contract.

Signature ordering is irrelevant — `NodeSignature` entries form a set; the consensus node accepts
them in any order. The packed transaction can also be built first via `Transaction.pack(...)`
without any signature and shipped to one or more signers downstream.

Any transaction can also be prepared as an inner transaction of a `BatchTransaction` through
`packForBatch(...)`, `signForBatchWithOperator(...)` and `signForBatch(...)`.

### Why one signing key contributes N signatures

Each `TransactionBody` carries a `nodeAccountID` field naming the consensus node it was prepared
for. The network rejects bodies addressed to a different node (`INVALID_NODE_ACCOUNT`) — a
protocol-level replay protection. When a transaction is packed for N target nodes, N distinct
`TransactionBody` byte sequences are produced, differing only in that field. Consequently each
signing key contributes N signatures, one per `(node, body)` pair. This is encapsulated in the
`NodeSignature` type. `signableBodies()` exposes the matched `NodeBody` payloads for external
signers.

### TransactionId generation

The `TransactionId` (payer + `validStart` timestamp + `scheduled` flag + `nonce`) is generated
during `pack(...)`. The fields are set as follows:

- `payer` — the address of the `Account` passed to `pack(...)`.
- `validStart` — set by the SDK:

  `rule:valid-start` The valid start of a generated `TransactionId` is the current time minus 10 seconds plus a random
  number of nanoseconds below 1,000, so that a node whose clock is behind still accepts the transaction. Within a
  process the valid starts of generated ids strictly increase: an id whose valid start would not be later than the one
  generated before gets that one plus 1 nanosecond, so that two transactions of the same payer never share an id.
- `scheduled` — always `false`; the consensus node sets `true` when materializing a
  `ScheduleCreate`.
- `nonce` — always `0`; the consensus node uses non-zero values only for child transactions
  spawned by smart-contract execution.

The `TransactionId` cannot be set by the caller.

### Defaults of a transaction

`maxTransactionFee` and `validDuration` may be left unset; the network requires both, so the SDK fills them in when it
packs the transaction:

- `rule:default-max-transaction-fee` A transaction whose `maxTransactionFee` is not set is packed with a maximum fee
  of 200,000,000 base units of the native token of the network: 2 ℏ on Hedera.
- `rule:default-valid-duration` A transaction whose `validDuration` is not set is packed with a valid duration of
  120 seconds.

A value that is set is packed as it is, also when it is higher than the default.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class Transaction~Receipt, Self~ {
        <<abstraction>>
        +maxTransactionFee: NativeToken~ANY, ANY~?
        +validDuration: seconds?
        +memo: string?
        +pack(payer: Account, nodes: list~AccountId~) PackedTransaction~Receipt, Self~
        +signWithOperator(client: HieroClient~ANY~) PackedTransaction~Receipt, Self~
        +sign(payer: Account, nodes: list~AccountId~) PackedTransaction~Receipt, Self~
        +signWithOperatorAndSubmit(client: HieroClient~ANY~) Response~Receipt~
        +packForBatch(payer: Account, batchKey: Authority) PackedTransaction~Receipt, Self~
        +signForBatchWithOperator(client: HieroClient~ANY~, batchKey: Authority) PackedTransaction~Receipt, Self~
        +signForBatch(payer: Account, batchKey: Authority) PackedTransaction~Receipt, Self~
    }

    class PackedTransaction~Receipt, Transaction~ {
        <<abstraction>>
        +transactionId: TransactionId
        +nodeSignatures: list~NodeSignature~
        +sign(signer: TransactionSigner) PackedTransaction~Receipt, Transaction~
        +signableBodies() list~NodeBody~
        +sign(signatures: list~NodeSignature~) PackedTransaction~Receipt, Transaction~
        +toBytes() bytes
        +fromBytes(bytes: bytes) PackedTransaction~ANY, ANY~$
    }

    class Response~Receipt~ {
        +transactionId: TransactionId
        +transactionType: type~Transaction~Receipt, ANY~~
        +nodeAccountId: AccountId?
        +queryReceipt(client: HieroClient~ANY~) Receipt
        +queryRecord(client: HieroClient~ANY~) Record~Receipt~
    }

    class Receipt {
        <<abstraction>>
        +transactionId: TransactionId
        +status: TransactionStatus
        +exchangeRate: ExchangeRate
        +nextExchangeRate: ExchangeRate
    }

    class Record~Receipt~ {
        +transactionId: TransactionId
        +consensusTimestamp: zonedDateTime
        +receipt: Receipt
        +parentConsensusTimestamp: zonedDateTime?
        +contractResult: ContractFunctionResult?
    }

    class ContractFunctionResult {
        +contractId: ContractId
        +evmAddress: EvmAddress?
        +result: bytes
        +errorMessage: string?
        +bloom: bytes
        +gasUsed: uint64
        +gas: int64
        +amount: NativeToken~ANY, ANY~
        +callData: bytes
        +senderId: AccountId?
        +logs: list~ContractLog~
        +contractNonces: list~ContractNonce~
        +signerNonce: int64?
    }

    class ContractLog {
        +contractId: ContractId
        +bloom: bytes
        +topics: list~bytes~
        +data: bytes
    }

    class ContractNonce {
        +contractId: ContractId
        +nonce: int64
    }

    Submittable <|-- PackedTransaction
    Response --> Transaction : transactionType
    Record --> ContractFunctionResult : contractResult
    ContractFunctionResult --> ContractLog : logs
    ContractFunctionResult --> ContractNonce : contractNonces
```

## Design Notes

- **Why two types.** Signing is a function over **exact byte content**: a signature is computed
  over the serialized `TransactionBody`, which includes the target node's `nodeAccountID`. Allowing
  the body to mutate after signing would silently invalidate every previously collected signature and
  break round-trips through serialization. Modelling the two states as two types makes this constraint
  visible in the type system rather than relying on documentation or runtime checks. See ADR-0001 for
  the full rationale, including why this is preferred over a single mutable type or a `freeze()` step
  on `Transaction`.
- `submit(client)` is inherited from `Submittable` (defined in `consensusnode.client`), which also
  carries the shared retry-tuning fields.
- Concrete transaction subtypes are defined under sub-namespaces such as
  `consensusnode.transactions.accounts`. The `BatchTransaction` container is specified in
  [`transactions-batch.md`](transactions-batch.md).
- **`TransactionId` is never user-settable** through this API. Custom validity windows or
  deterministic ids for testing must be modelled by a different mechanism if needed in the future.
- **`Record.parentConsensusTimestamp` keying.** HAPI keys the child-to-parent link on the consensus
  timestamp rather than a parent `TransactionId` because the consensus timestamp is the canonical,
  always-unique key of the record stream (children sit at nanosecond offsets adjacent to the parent),
  and not every child has an independent id — node-synthesized children share the parent's payer +
  validStart and are disambiguated only by a nonce. Batch inner transactions are specified in
  `consensusnode.transactions.batch`.
- **Typed outcome without a registry.** `Response` carries the transaction type, so the SDK resolves the
  matching `TransactionSupport` (`consensusnode.transactions.spi`) to parse the proto receipt/record into the typed
  `$$Receipt`, and the client to send the query with is a parameter, as for `submit(client)`. `Response` holds no
  client and is therefore a serializable value; it replaces the former `Transaction.getResponse(transactionId,
  transactionType, client)` factory, which only existed to bind a client. `queryReceipt(client)` is the
  `TransactionReceiptQuery` of `consensusnode.queries.receipts` sent to `nodeAccountId`, whose receipt the
  `TransactionSupport` of `transactionType` turns into the typed one. See ADR-0013.
- **The receipt query is pinned to the node the transaction was sent to.** All current Hiero SDKs do so by
  default (Java, JavaScript, Go and C++ offer an opt-in failover to other nodes); neither HAPI nor the SDKs document
  why. `nodeAccountId` is nullable for transactions that were not sent by the caller.
- **`packForBatch(...)` and `batchKey`.** `batchKey` is a `TransactionBody` field that must be fixed
  before signing, so it is taken as a required parameter of the batch-pack entry points rather than a
  free-standing build-phase field: this makes "an inner transaction always has a batchKey" and "a
  non-batch transaction never has one" structural guarantees (illegal states unrepresentable) instead
  of preconditions the network has to reject. Which transaction *types* may be batched remains a
  network-side policy the SDK cannot know; see [`transactions-batch.md`](transactions-batch.md).
  `signForBatchWithOperator(client, batchKey)` is the V3 equivalent of v2's `batchify(client, batchKey)`.

## API Schema

```
namespace consensusnode.transactions
requires {AccountId, ContractId, TransactionId} from ledger
requires {EvmAddress} from evm
requires {NativeToken, ExchangeRate} from nativeToken
requires {Authority} from authority
requires {Account, HieroClient, NodeBody, NodeSignature, Submittable, TransactionSigner} from consensusnode.client
requires {TransactionStatus} from consensusnode.status

// Base type of all transactions: a mutable builder that is packed and signed into a PackedTransaction
// before it is submitted. The first type parameter is the receipt type; the second is the concrete
// transaction type itself (e.g. AccountCreateTransaction extends
// Transaction<AccountCreateReceipt, AccountCreateTransaction>), so that pack and sign return a
// PackedTransaction that knows the concrete transaction type.
abstraction Transaction<$$Receipt extends Receipt, $$Self extends Transaction<$$Receipt, $$Self>> {
  
  @@nullable maxTransactionFee: NativeToken<ANY, ANY>
  @@nullable validDuration: seconds
  @@nullable @@configuredByNetwork(100, "hedera.transaction.maxMemoUtf8Bytes") memo: string

  PackedTransaction<$$Receipt, $$Self> pack(payer: Account, nodes: list<AccountId>)  
    
  @@async PackedTransaction<$$Receipt, $$Self> signWithOperator(client: HieroClient<ANY>)
  
  // Packs this transaction with the given Account as payer and adds the signatures of its signer.
  @@async PackedTransaction<$$Receipt, $$Self> sign(payer: Account, nodes: list<AccountId>)
  
  @@async Response<$$Receipt> signWithOperatorAndSubmit(client: HieroClient<ANY>)

  // Packs this transaction as the *inner* transaction of a BatchTransaction (HIP-551), without
  // signing it. Unlike pack(payer, nodes), this produces a single TransactionBody addressed to no
  // consensus node (nodeAccountID = 0.0.0) instead of one body per target node — an inner batch
  // transaction is never submitted to a node on its own; it is embedded into
  // BatchTransaction.innerTransactions and executed by the network as part of the batch. The
  // returned PackedTransaction still carries its own TransactionId (payer + validStart); further
  // signatures use PackedTransaction.sign(...) / signableBodies().
  //
  // batchKey names the Authority that must sign the *outer* BatchTransaction for this inner
  // transaction to execute — the inner author's controlled opt-in to being batched. Whether a
  // transaction type may be batched at all is decided by the network.
  PackedTransaction<$$Receipt, $$Self> packForBatch(payer: Account, batchKey: Authority)

  // The batch counterparts of the non-batch signing tiers, each mirroring its sign(...) sibling
  // but without a nodes parameter (an inner batch transaction has a single body, nodeAccountID =
  // 0.0.0) and without an ...AndSubmit form (it is never submitted on its own). Each takes the
  // required batchKey, exactly as packForBatch.

  // Packs this transaction for a batch with the client's operator as payer and adds the operator's
  // signature. The batch counterpart of signWithOperator(client).
  @@async PackedTransaction<$$Receipt, $$Self> signForBatchWithOperator(client: HieroClient<ANY>, batchKey: Authority)

  // Packs this transaction for a batch with the given Account as payer and adds the signature of its signer. The
  // batch counterpart of sign(payer, nodes).
  @@async PackedTransaction<$$Receipt, $$Self> signForBatch(payer: Account, batchKey: Authority)

}

// A packed, wire-ready transaction bound to a payer, a set of target nodes and a TransactionId. Its
// content cannot change anymore; signatures can be added. Submitting it yields a Response.
// The execution settings it can override (retryPolicy, attemptTimeout) and the submit(client) method are
// inherited from Submittable.
abstraction PackedTransaction<$$Receipt extends Receipt, $$Transaction extends Transaction<$$Receipt, $$Transaction>>
        extends Submittable<Response<$$Receipt>> {

  @@immutable transactionId: TransactionId
  @@immutable nodeSignatures: list<NodeSignature> 

  // Adds the signatures of the signer for every target node, one signTransaction call each. A key that has already
  // signed this transaction is not added again.
  @@async PackedTransaction<$$Receipt, $$Transaction> sign(signer: TransactionSigner)

  // Returns the serialized TransactionBody bytes for every target node. Used by out-of-process
  // signing flows (raw HSMs, async signing pipelines, multi-party coordination, audit archival)
  // that cannot be wrapped behind a TransactionSigner. The returned list has one
  // NodeBody per target node, in the order in which the nodes were given.
  list<NodeBody> signableBodies()

  // Attaches externally-produced NodeSignatures to this PackedTransaction and returns a new
  // PackedTransaction containing them; this PackedTransaction is not changed. The list must contain one signature
  // per node returned by signableBodies() for each PublicKey. Fails with unknown-node-error if a signature references
  // a node that is not a target node of this transaction, with incomplete-signatures-error if a public key has no
  // signature for a target node, and with invalid-signature-error if a signature does not verify against the body of
  // its node and its public key (checked here, so that a bad signature does not fail later as INVALID_SIGNATURE).
  @@throws(unknown-node-error, incomplete-signatures-error, invalid-signature-error)
  PackedTransaction<$$Receipt, $$Transaction> sign(signatures: list<NodeSignature>)

  bytes toBytes()

  // Loads a PackedTransaction from its serialized form (see toBytes()). The concrete transaction type is only known
  // at runtime, so the result is typed with wildcards; callers check the concrete type themselves.
  @@throws(illegal-format) @@static PackedTransaction<ANY, ANY> fromBytes(bytes: bytes)
}

// The acknowledgment of a submitted transaction: what is needed to read its outcome. A plain value that can be stored
// and used in another process. Create one yourself from a transaction id and the transaction's type to read the
// outcome of a transaction you did not submit, e.g. the execution of a schedule.
Response<$$Receipt extends Receipt> {
  @@immutable transactionId: TransactionId                          // the id of the transaction
  @@immutable transactionType: type<Transaction<$$Receipt, ANY>>    // the type of the transaction; types the receipt
  @@immutable @@nullable @@default(null) nodeAccountId: AccountId   // the node the transaction was sent to; null: any node

  // Waits for the receipt of the transaction and returns it. The receipt is read from `nodeAccountId`, or from any
  // node of the client when it is null; it is available for about three minutes after consensus.
  @@async $$Receipt queryReceipt(client: HieroClient<ANY>)
  // Reads the record of the transaction, once it has reached consensus. The client's operator pays for the query.
  @@async Record<$$Receipt> queryRecord(client: HieroClient<ANY>)
}

abstraction Receipt {
  @@immutable transactionId: TransactionId     // the id of the transaction
  @@immutable status: TransactionStatus        // the status of the transaction
  @@immutable exchangeRate: ExchangeRate     // the exchange rate at the time of the transaction
  @@immutable nextExchangeRate: ExchangeRate // the next exchange rate
}

Record<$$Receipt extends Receipt> {
  @@immutable transactionId: TransactionId          // the id of the transaction
  @@immutable consensusTimestamp: zonedDateTime      // the consensus time of the transaction
  @@immutable receipt: $$Receipt                     // the typed receipt of the transaction

  // For a child/triggered transaction — a batch inner transaction, a scheduled transaction, or a
  // contract-spawned child — the consensusTimestamp of the parent that spawned it; absent for an
  // ordinary top-level transaction. This is the link from a child record back to its parent.
  @@immutable @@nullable parentConsensusTimestamp: zonedDateTime

  // The result of the contract execution of the transaction: of a contract creation, a contract call or an Ethereum
  // transaction, and of the child transactions of a contract call. Absent for every other transaction.
  @@immutable @@nullable contractResult: ContractFunctionResult
}

// The result of executing a contract: what the function or constructor returned, the gas it used and the logs it
// emitted. The result and the logs are encoded in the contract ABI; decode them with `AbiFunction.decodeResult` and
// `AbiEvent.decodeLog` of the namespace `evm`.
@@finalType
ContractFunctionResult {
  @@immutable contractId: ContractId                          // the contract that was called or created
  @@immutable @@nullable evmAddress: EvmAddress               // the EVM address of a created contract; absent for a call
  @@immutable result: bytes                                    // the data the function returned, ABI-encoded
  @@immutable @@nullable errorMessage: string                  // why the execution failed or reverted; absent on success
  @@immutable bloom: bytes                                     // the 256-byte bloom filter of all logs
  @@immutable gasUsed: uint64                                  // the gas the execution used
  @@immutable gas: int64                                       // the gas the execution was allowed to use
  @@immutable amount: NativeToken<ANY, ANY>                    // the amount transferred to the contract
  @@immutable callData: bytes                                  // the call data: the selector and the ABI-encoded arguments
  @@immutable @@nullable senderId: AccountId                   // the account that sent the call; absent if it is the payer
  @@immutable @@default([]) logs: list<ContractLog>            // the logs the execution emitted, in their order
  @@immutable @@default([]) contractNonces: list<ContractNonce> // the nonces of the contracts the execution changed
  @@immutable @@nullable signerNonce: int64                    // the nonce of the signer of an Ethereum transaction
}

// A log emitted by a contract during an execution (an event in Solidity). Decode it with `AbiEvent.decodeLog(topics,
// data)`.
@@finalType
ContractLog {
  @@immutable contractId: ContractId                          // the contract that emitted the log
  @@immutable bloom: bytes                                     // the 256-byte bloom filter of the log
  @@immutable @@default([]) topics: list<bytes>                // the topics, 32 bytes each; the first is the event's topic unless it is anonymous
  @@immutable data: bytes                                      // the non-indexed parameters, ABI-encoded
}

// The nonce of a contract after an execution. The nonce counts the contracts the contract created.
@@finalType
ContractNonce {
  @@immutable contractId: ContractId
  @@immutable nonce: int64
}
```

## Examples

The examples below use a hypothetical `AccountCreateTransaction` (a concrete subtype of
`Transaction`, defined under `consensusnode.transactions.accounts`) to illustrate each flow. The
patterns apply to any concrete transaction type.

### 1. Operator does everything

The most common path. The `HieroClient` provides the operator account, the target nodes, and the
network routing.

```
HieroClient client = ...;

Response<AccountCreateReceipt> response = new AccountCreateTransaction()
    .initialBalance(...)
    .authority(...)
    .signWithOperatorAndSubmit(client);

AccountCreateReceipt receipt = response.queryReceipt(client);
AccountId newAccountId = receipt.accountId;
```

### 2. Distinct payer, single signature

A non-operator `Account` pays for and signs the transaction. The caller supplies the target nodes
explicitly.

```
HieroClient client = ...;
Account payer = ...;            // not necessarily the operator
list<AccountId> nodes = client.ledger.networkSetting().getConsensusNodes()
                            .map(n -> n.address);

PackedTransaction<...> packed = new AccountCreateTransaction()
    .authority(...)
    .sign(payer, nodes);

Response<AccountCreateReceipt> response = packed.submit(client);
```

### 3. Paymaster pattern (sponsor pays, user signs the operation)

The sponsor's `Account` is the payer and signs as payer; the user's `TransactionSigner` (an HSM or
hardware wallet) adds the operation signature on the resulting `PackedTransaction`.

```
Account sponsor = ...;
TransactionSigner userSigner = ...;     // wraps HSM / Ledger / etc.
list<AccountId> nodes = ...;

PackedTransaction<...> packed = new TransferTransaction()
    .addHbarTransfer(...)
    .sign(sponsor, nodes)                            // sponsor's payer signature
    .sign(userSigner);                               // user's operation signature

packed.submit(client);
```

### 4. Multi-sig collected across processes

A treasury account guarded by a `KeyList` is co-signed by three independent custodians. The
`PackedTransaction` is built once, serialized, and shipped to each custodian for signing.

```
// Coordinator builds and packs (no signatures yet):
PackedTransaction<...> packed = new TransferTransaction()
    .addHbarTransfer(treasury, -amount)
    .addHbarTransfer(recipient, +amount)
    .pack(treasuryAccount, nodes);

bytes payload = packed.toBytes();
// payload travels to custodian A (e.g. via signed HTTPS):

// Custodian A:
PackedTransaction<...> received = PackedTransaction.fromBytes(payload);
bytes signedA = received.sign(custodianASigner).toBytes();   // custodian A's TransactionSigner
// signedA travels back; coordinator forwards to custodian B, etc.

// Coordinator finalises:
PackedTransaction<...> finalTx = PackedTransaction.fromBytes(signedC);
finalTx.submit(client);
```

### 5. Out-of-process / async signing (server-side pipeline)

An online server packs and persists the transaction, dispatches the signable bodies to a remote
signing service via a queue, and resumes once signatures return — possibly minutes later, possibly
on a different worker.

```
// Web request handler:
PackedTransaction<...> packed = new ContractCallTransaction()
    .contractId(...)
    .functionParameters(...)
    .pack(userAccount, nodes);

db.store(jobId, packed.toBytes());
queue.publish(SigningJob(jobId, userPublicKey, packed.signableBodies()));
return Accepted(jobId);

// Later, on a worker, after signatures arrive via webhook:
PackedTransaction<...> resumed = PackedTransaction.fromBytes(db.load(jobId));
list<NodeSignature> signatures = ...;      // produced by remote signer
PackedTransaction<...> signed = resumed.sign(signatures);
signed.submit(client);
```

## Testing

Offline tests of packing and signing, written as given / when / then. They use the smallest transaction type,
`PrngTransaction`, and the default account (an Ed25519 key) as payer; nothing is submitted. The behaviour is the
one of the HAPI protocol — one body per target node, signatures over the body bytes — and is tested the same way by
the current SDKs; the comment above each test names where.

```tests
// Source: HAPI (one TransactionBody per target node, each with its nodeAccountID); the Java, Go, JavaScript and
// Python SDKs.
@@testId("packing-gives-one-body-per-target-node-in-the-order-of-the-nodes")
test "packing gives one body per target node, in the order of the nodes" {
    // given
    let payer = DEFAULT(Account)
    let node3 = AccountId.fromString(value: "0.0.3")
    let node4 = AccountId.fromString(value: "0.0.4")

    // when
    let packed = consensusnode.transactions.utility.PrngTransaction{}.pack(payer: payer, nodes: [node3, node4])

    // then
    let bodies = packed.signableBodies()
    assertEquals(expected: 2, actual: length(value: bodies))
    assertEquals(expected: node3, actual: bodies[0].node)
    assertEquals(expected: node4, actual: bodies[1].node)
    assertNotEquals(unexpected: bodies[0].bytes, actual: bodies[1].bytes, message: "each body names its node")
    assertEquals(expected: payer.accountId, actual: packed.transactionId.accountId)
    assertEquals(expected: 0, actual: length(value: packed.nodeSignatures))
}

// Source: HAPI (a signature covers the bodyBytes of its SignedTransaction); the Java, Python, C++ and Go SDKs.
@@testId("signing-adds-one-signature-per-node-that-verifies-over-the-body-of-that-node")
test "signing adds one signature per node that verifies over the body of that node" {
    // given
    let payer = DEFAULT(Account)
    let nodes = [AccountId.fromString(value: "0.0.3"), AccountId.fromString(value: "0.0.4")]

    // when
    let packed = consensusnode.transactions.utility.PrngTransaction{}.sign(payer: payer, nodes: nodes)

    // then
    assertEquals(expected: 2, actual: length(value: packed.nodeSignatures))
    for signature in packed.nodeSignatures {
        assertEquals(expected: payer.signer.publicKey, actual: signature.publicKey)
        assertEquals(expected: 64, actual: length(value: signature.signature))
        for body in packed.signableBodies() {
            if body.node == signature.node {
                assertTrue(condition: signature.publicKey.verify(message: body.bytes, signature: signature.signature))
            }
        }
    }
}

// Source: the Python, Java and Go SDKs (a key in a SignatureMap only once).
@@testId("signing-again-with-the-same-key-adds-no-signature")
test "signing again with the same key adds no signature" {
    // given
    let payer = DEFAULT(Account)
    let packed = consensusnode.transactions.utility.PrngTransaction{}
            .sign(payer: payer, nodes: [AccountId.fromString(value: "0.0.3")])

    // when
    let again = packed.sign(signer: payer.signer)

    // then
    assertEquals(expected: 1, actual: length(value: again.nodeSignatures))
}

// Source: the JavaScript and Python SDKs (Ed25519 and ECDSA signatures on one transaction). The second key is the
// secp256k1 key of the tests of keys.md.
@@testId("an-ed25519-and-a-secp256k1-key-both-sign-every-body")
test "an Ed25519 and a secp256k1 key both sign every body" {
    // given
    let payer = DEFAULT(Account)
    let secondKey = keys.createPrivateKey(algorithm: keys.KeyAlgorithm.ECDSA, encoding: keys.ByteImportEncoding.HEX,
            value: "8776c6b831a1b61ac10dac0304a2843de4716f54b1919bb91a2685d0fe3f3048")
    let second = TransactionSigner.of(privateKey: secondKey)
    let packed = consensusnode.transactions.utility.PrngTransaction{}
            .sign(payer: payer, nodes: [AccountId.fromString(value: "0.0.3"), AccountId.fromString(value: "0.0.4")])

    // when
    let signed = packed.sign(signer: second)

    // then
    assertEquals(expected: 4, actual: length(value: signed.nodeSignatures))
    for signature in signed.nodeSignatures {
        for body in signed.signableBodies() {
            if body.node == signature.node {
                assertTrue(condition: signature.publicKey.verify(message: body.bytes, signature: signature.signature))
            }
        }
    }
}

// Source: the Rust, Python, JavaScript, Go and Swift SDKs (the body bytes stay byte-exact, otherwise the signatures
// break).
@@testId("a-signed-transaction-survives-tobytes-and-frombytes-unchanged")
test "a signed transaction survives toBytes and fromBytes unchanged" {
    // given
    let packed = consensusnode.transactions.utility.PrngTransaction{}
            .sign(payer: DEFAULT(Account), nodes: [AccountId.fromString(value: "0.0.3"), AccountId.fromString(value: "0.0.4")])
    let bytes = packed.toBytes()

    // when
    let restored = PackedTransaction.fromBytes(bytes: bytes)

    // then
    assertEquals(expected: bytes, actual: restored.toBytes())
    assertEquals(expected: packed.transactionId.accountId, actual: restored.transactionId.accountId)
    assertEquals(expected: packed.signableBodies(), actual: restored.signableBodies())
    assertEquals(expected: length(value: packed.nodeSignatures), actual: length(value: restored.nodeSignatures))
}

// Source: the multi-party flow of the Python SDK: a transaction is packed by one party and signed by another.
@@testId("a-restored-transaction-can-be-signed-by-another-party")
test "a restored transaction can be signed by another party" {
    // given
    let payer = DEFAULT(Account)
    let bytes = consensusnode.transactions.utility.PrngTransaction{}
            .sign(payer: payer, nodes: [AccountId.fromString(value: "0.0.3")]).toBytes()
    let otherKey = keys.createPrivateKey(algorithm: keys.KeyAlgorithm.ECDSA, encoding: keys.ByteImportEncoding.HEX,
            value: "8776c6b831a1b61ac10dac0304a2843de4716f54b1919bb91a2685d0fe3f3048")
    let other = TransactionSigner.of(privateKey: otherKey)

    // when
    let signed = PackedTransaction.fromBytes(bytes: bytes).sign(signer: other)

    // then
    assertEquals(expected: 2, actual: length(value: signed.nodeSignatures))
    for signature in signed.nodeSignatures {
        assertTrue(condition: signature.publicKey.verify(message: signed.signableBodies()[0].bytes,
                signature: signature.signature))
    }
}

// Source: the out-of-process signing of the Rust SDK and the JavaScript SDK (sign the body bytes, attach the
// signatures).
@@testId("signatures-made-outside-the-sdk-are-attached-to-their-bodies")
test "signatures made outside the SDK are attached to their bodies" {
    // given
    let payer = DEFAULT(Account)
    let payerKey = DEFAULT(keys.PrivateKey)       // the key of the default account
    let packed = consensusnode.transactions.utility.PrngTransaction{}
            .pack(payer: payer, nodes: [AccountId.fromString(value: "0.0.3")])
    let body = packed.signableBodies()[0]
    let external = NodeSignature{node: body.node, publicKey: payerKey.createPublicKey(),
            signature: payerKey.sign(message: body.bytes)}

    // when
    let signed = packed.sign(signatures: [external])

    // then
    assertEquals(expected: [external], actual: signed.nodeSignatures)
    assertEquals(expected: packed.transactionId.accountId, actual: signed.transactionId.accountId)
}

// Source: HIP-551 (an inner batch transaction is addressed to node 0.0.0); the Python SDK.
@@testId("a-transaction-packed-for-a-batch-has-one-body-for-node-0-0-0")
test "a transaction packed for a batch has one body for node 0.0.0" {
    // given
    let payer = DEFAULT(Account)
    let payerKey = DEFAULT(keys.PrivateKey)       // the key of the default account
    let batchKey = authority.PublicKeyAuthority{publicKey: payerKey.createPublicKey()}

    // when
    let packed = consensusnode.transactions.utility.PrngTransaction{}.packForBatch(payer: payer, batchKey: batchKey)

    // then
    assertEquals(expected: 1, actual: length(value: packed.signableBodies()))
    assertEquals(expected: AccountId.fromString(value: "0.0.0"), actual: packed.signableBodies()[0].node)
    assertEquals(expected: payer.accountId, actual: packed.transactionId.accountId)
}

// Source: a fixture of the JavaScript SDK (a TransactionList with one body for node 0.0.3, payer 0.0.1234, valid
// start 4891363200 = 2125-01-01, memo "Transaction with validStart in 2125"); a regression test for valid starts
// beyond 32-bit seconds.
@@testId("a-transaction-of-another-sdk-is-read-with-a-valid-start-in-2125")
test "a transaction of another SDK is read with a valid start in 2125" {
    // given
    let bytes = hex(text: "0acc012ac9010a5f0a0d0a0608808fb19c12120318d209120218031880c2d72f2202087832235472616e73616374"
            + "696f6e20776974682076616c6964537461727420696e2032313235721c0a1a0a0b0a0318d20910ffa7d6b9070a0b0a0318ae2c1080"
            + "a8d6b90712660a640a205afd59dfc4401b63272c050535457495841ba2d414891cb8609549d3f08ef6671a40a82b1257b5476a98c6"
            + "5fe73e802150e9526eed77c11b377da642893e0004db096c258636a47327d986084a5044409220d68dde2ea34b1b1b097b39129d83d302")

    // when
    let transaction = PackedTransaction.fromBytes(bytes: bytes)

    // then
    assertEquals(expected: AccountId.fromString(value: "0.0.1234"), actual: transaction.transactionId.accountId)
    assertTrue(condition: startsWith(value: transaction.transactionId.toString(), prefix: "0.0.1234@4891363200."))
    assertEquals(expected: 1, actual: length(value: transaction.signableBodies()))
    assertEquals(expected: AccountId.fromString(value: "0.0.3"), actual: transaction.signableBodies()[0].node)
    assertEquals(expected: 1, actual: length(value: transaction.nodeSignatures))
}

// Source: this spec (a Response is a plain value created from a transaction id and the type of the transaction, e.g.
// to read the outcome of a scheduled transaction; nodeAccountId defaults to null: any node); ADR-0013.
@@testId("a-response-is-created-from-a-transaction-id-and-a-transaction-type")
test "a response is created from a transaction id and a transaction type" {
    // given
    let id = TransactionId.fromString(transactionId: "0.0.1001@1554158542.000000000")
    let node = AccountId.fromString(value: "0.0.3")

    // when
    let anyNode = Response<consensusnode.transactions.accounts.AccountCreateReceipt>{transactionId: id,
            transactionType: consensusnode.transactions.accounts.AccountCreateTransaction}
    let oneNode = Response<consensusnode.transactions.accounts.AccountCreateReceipt>{transactionId: id,
            transactionType: consensusnode.transactions.accounts.AccountCreateTransaction, nodeAccountId: node}

    // then
    assertEquals(expected: id, actual: anyNode.transactionId)
    assertNull(actual: anyNode.nodeAccountId)
    assertEquals(expected: node, actual: oneNode.nodeAccountId)
    assertEquals(expected: anyNode.transactionType, actual: oneNode.transactionType)
}

// Source: this spec (fromBytes throws illegal-format for bytes that are no serialized transaction).
@@testId("bytes-that-are-no-transaction-are-rejected")
test "bytes that are no transaction are rejected" {
    // given
    let packed = consensusnode.transactions.utility.PrngTransaction{}.pack(payer: DEFAULT(consensusnode.client.Account),
            nodes: [AccountId.fromString(value: "0.0.3")])
    let complete = packed.toBytes()

    // when / then
    @@expectThrows(illegal-format)
    PackedTransaction.fromBytes(bytes: hex(text: "ff"))
    @@expectThrows(illegal-format)
    PackedTransaction.fromBytes(bytes: utf8(text: "no transaction"))
    @@expectThrows(illegal-format)
    PackedTransaction.fromBytes(bytes: slice(value: complete, start: 0, end: length(value: complete) - 10))
}

// Source: this spec (sign(signatures) checks every signature against the body of its node and fails with
// invalid-signature-error); the remote signer of hiero-remote-signer. The two transactions differ only in their
// transaction id, so the signatures of the second do not verify against the bodies of the first.
@@testId("signatures-over-the-bodies-of-another-transaction-are-rejected")
test "signatures over the bodies of another transaction are rejected" {
    // given
    let payer = DEFAULT(Account)
    let payerKey = DEFAULT(keys.PrivateKey)       // the key of the default account
    let nodes = [AccountId.fromString(value: "0.0.3"), AccountId.fromString(value: "0.0.4")]
    let first = consensusnode.transactions.utility.PrngTransaction{}.pack(payer: payer, nodes: nodes)
    let second = consensusnode.transactions.utility.PrngTransaction{}.pack(payer: payer, nodes: nodes)
    let wrong = [NodeSignature{node: second.signableBodies()[0].node, publicKey: payerKey.createPublicKey(),
                    signature: payerKey.sign(message: second.signableBodies()[0].bytes)},
            NodeSignature{node: second.signableBodies()[1].node, publicKey: payerKey.createPublicKey(),
                    signature: payerKey.sign(message: second.signableBodies()[1].bytes)}]

    // when / then
    @@expectThrows(invalid-signature-error)
    first.sign(signatures: wrong)
    assertEquals(expected: 0, actual: length(value: first.nodeSignatures))
}

// Source: this spec (sign(signatures) fails with unknown-node-error for a signature of a node that is not a target
// node).
@@testId("a-signature-for-a-node-that-is-not-a-target-node-is-rejected")
test "a signature for a node that is not a target node is rejected" {
    // given
    let payer = DEFAULT(Account)
    let payerKey = DEFAULT(keys.PrivateKey)       // the key of the default account
    let packed = consensusnode.transactions.utility.PrngTransaction{}
            .pack(payer: payer, nodes: [AccountId.fromString(value: "0.0.3")])
    let body = packed.signableBodies()[0]
    let foreign = NodeSignature{node: AccountId.fromString(value: "0.0.9"), publicKey: payerKey.createPublicKey(),
            signature: payerKey.sign(message: body.bytes)}

    // when / then
    @@expectThrows(unknown-node-error)
    packed.sign(signatures: [foreign])
}

// Source: this spec (sign(signatures) fails with incomplete-signatures-error if a public key has no signature for a
// target node).
@@testId("signatures-that-miss-a-target-node-are-rejected")
test "signatures that miss a target node are rejected" {
    // given
    let payer = DEFAULT(Account)
    let payerKey = DEFAULT(keys.PrivateKey)       // the key of the default account
    let packed = consensusnode.transactions.utility.PrngTransaction{}
            .pack(payer: payer, nodes: [AccountId.fromString(value: "0.0.3"), AccountId.fromString(value: "0.0.4")])
    let body = packed.signableBodies()[0]
    let only = NodeSignature{node: body.node, publicKey: payerKey.createPublicKey(),
            signature: payerKey.sign(message: body.bytes)}

    // when / then
    @@expectThrows(incomplete-signatures-error)
    packed.sign(signatures: [only])
}

// Source: this spec (a restored transaction can be signed by a TransactionSigner, one signature per target node); the
// remote signer of hiero-remote-signer (multi-party signing over toBytes and fromBytes).
@@testId("a-signer-signs-every-target-node-of-a-restored-transaction")
@@rule("consensusnode.client/signer-identity")
test "a signer signs every target node of a restored transaction" {
    // given
    let payer = Account.of(accountId: AccountId.fromString(value: "0.0.1002"),
            privateKey: keys.createPrivateKey(algorithm: keys.KeyAlgorithm.ECDSA, encoding: keys.ByteImportEncoding.HEX,
                    value: "8776c6b831a1b61ac10dac0304a2843de4716f54b1919bb91a2685d0fe3f3048"))
    let packed = consensusnode.transactions.utility.PrngTransaction{}
            .sign(payer: payer, nodes: [AccountId.fromString(value: "0.0.3"), AccountId.fromString(value: "0.0.4")])
    let signer = DEFAULT(TransactionSigner)

    // when
    let signed = PackedTransaction.fromBytes(bytes: packed.toBytes()).sign(signer: signer)

    // then
    assertEquals(expected: packed.transactionId, actual: signed.transactionId)
    assertEquals(expected: 4, actual: length(value: signed.nodeSignatures))
    for body in signed.signableBodies() {
        for signature in signed.nodeSignatures {
            if signature.node == body.node {
                assertTrue(condition: signature.publicKey.verify(message: body.bytes, signature: signature.signature))
            }
        }
    }
}
```

### Scenarios on a Solo network

The following scenario needs a network and is described as a Given / When / Then scenario on a local Solo network
(see [`guidelines/testing-guideline.md`](../../guidelines/testing-guideline.md) for the platform and the shared
*"`HieroClient` connected to a solo network with a funded operator account"* fixture). The *test signer* is the
in-memory `TransactionSigner` described in the `## Testing` section of [`client.md`](client.md).

#### `transactions/signer-signatures-survive-serialization`

- **Given** a `HieroClient` connected to a solo network with a funded operator account, a test signer over a new
  Ed25519 key, and an account created by the operator with a two-of-two `Authority` of the operator's key and the test
  signer's `publicKey`, with a balance of 1 HBAR.
- **When** a `TransferTransaction` moving 1 tinybar from that account to the operator's account id is packed with the
  operator as payer for two target nodes and signed with the operator account, serialized with `toBytes()`, restored
  with `fromBytes(...)`, signed with `PackedTransaction.sign(testSigner)`, and submitted.
- **Then** the receipt status is `SUCCESS`, the restored transaction has the same `transactionId`, and
  `nodeSignatures` holds exactly one signature per target node for each of the two keys.


## Questions & Comments

- **Does `fromBytes` read the single-transaction form of earlier SDKs?** `fromBytes` reads the form `toBytes()` writes
  (a `TransactionList`). The V2 SDKs also read a single protobuf `Transaction` with the deprecated fields `bodyBytes`
  and `sigMap`, as they wrote it before `TransactionList` - e.g. the fixture of the Java SDK's
  `TransactionTest.transactionFromBytesWorksWithProtobufTransactionBytes` (a transfer of 1 hbar from 0.0.476260 with
  two signatures). The Java implementation rejects it (`illegal-format`). Should V3 read it, so that transactions
  signed with an older SDK can still be submitted, or is the deprecated form out of scope?

- **What is the typed receipt of a failed transaction?** A typed receipt declares the attributes a successful
  transaction yields as required, e.g. `AccountCreateReceipt.accountId`; a failed creation has no account. The Java
  implementation lets `queryReceipt(client)` return such a receipt with a placeholder (account `0.0.0`) so that the
  status can be read, while `UntypedReceipt.typed(...)` fails for the same receipt. Together with the question below on
  how a caller learns the status of a rejected transaction: either the typed attributes become nullable, or
  `queryReceipt(client)` fails for a failed transaction and the untyped receipt carries its status.

- **`TransactionId.generateTransactionId(payer: Address)` takes the wrong type.** A `TransactionId`
  holds an `AccountId` and the payer of a transaction is an account, but the factory takes an `Address`.
  `Address` is the numeric-only form, so an account addressed by EVM address or key alias cannot be a
  payer through this method, and an implementation has to convert.

- **`setRegenerateTransactionId(boolean)` is intentionally NOT part of V3.** In v2 the SDK
  silently regenerates a `TransactionId` (and retries) when the network rejects a transaction
  with `TRANSACTION_EXPIRED` or `INVALID_TRANSACTION_DURATION`. This is **incompatible with the
  V3 transaction model** and will not be re-introduced.

  The fundamental problem: every `NodeSignature` on a `PackedTransaction` signs the serialized
  `TransactionBody` bytes, and the body carries the `TransactionId`. Regenerating the id
  therefore changes the body bytes, which silently invalidates every signature already
  collected. In V3, signing is modelled around exactly this property — the
  `Transaction` → `PackedTransaction` split (ADR-0001) exists so that the byte-stable signing
  surface is visible in the type system, and the offline / multi-party / HSM flows documented
  above (`signableBodies()`, `sign(list<NodeSignature>)`, `fromBytes(...)`) all assume the
  packed bytes do not mutate.

  A "regenerate and retry" toggle on top of those flows would either:
  - silently drop the previously collected signatures (data loss the user did not consent to —
    the custodians who already signed never agreed to a different `TransactionId`), or
  - go behind the type-system guarantee that `PackedTransaction.toBytes()` is the canonical
    payload (every consumer who persisted a `toBytes()` snapshot would now diverge from the
    submitted one).

  Neither is acceptable. The V3 contract for `TRANSACTION_EXPIRED` is therefore explicit:
  callers re-build (`Transaction.pack(...)`) and re-collect signatures. A future high-level
  helper at the `enterprise.service.*` layer **may** wrap "pack + sign with operator + submit;
  on TRANSACTION_EXPIRED repeat the whole pack+sign cycle" for the single-signer case where
  the loss-of-signatures problem is moot — but that lives above this layer, not as a flag on
  `Transaction`. Tracked in
  [`missing-features.md`](../../docs/missing-features.md) section 1.9.

- **`packForBatch(...)` and the `signForBatch(...)` tiers live on the base `Transaction` abstraction
  (not on a `BatchTransaction` subtype) because *any* transaction may be an inner member of a batch
  (HIP-551).** `packForBatch(...)` is a distinct pack entry point rather than an overload of
  `pack(payer, nodes)` because an inner batch transaction produces a *single* body addressed to no
  node (`nodeAccountID = 0.0.0`), so the per-node body fan-out and the `nodes` parameter do not apply.
  The `batchKey` (the `Authority` that must sign the outer batch) is a `TransactionBody` field, so —
  exactly like the `setRegenerateTransactionId` reasoning above — it must be fixed before signing.
  It is taken as a **required parameter** of these batch-pack methods rather than modelled as a
  free-standing build-phase field: doing so makes "an inner transaction always carries a `batchKey`"
  and "a non-batch transaction never carries one" structural guarantees of the type system rather
  than preconditions the network must reject. An earlier draft modelled `batchKey` as a `@@nullable`
  field on `Transaction` with a `missing-batch-key-error` thrown by `packForBatch`; folding it into
  the parameter removes both the nullable field and the error. The `BatchTransaction` container
  itself is specified in [`transactions-batch.md`](transactions-batch.md).

- **How does a caller learn the status of a rejected transaction?** Neither `submit(client)` (the node
  rejects the transaction in precheck) nor `Response.queryReceipt(client)` (the transaction reached consensus
  but failed) declares a `@@throws` with an error that carries the `TransactionStatus`. V2 throws
  `PrecheckStatusException` / `ReceiptStatusException` with the status, and callers need it to tell e.g.
  `INSUFFICIENT_PAYER_BALANCE` from `INVALID_SIGNATURE`; the TCK server
  ([`tck-binding.md`](../../docs/runbooks/tck-binding.md)) must answer such requests with the status name. Does
  `queryReceipt(client)` return the receipt of a failed transaction (status other than `SUCCESS`) and only
  `submit` throw, or do both throw an error with a `status` attribute? Until `BasicTransactionStatus`
  lists `SUCCESS`, the TCK server compares the receipt status with the HAPI code 22.

- **Open points of asynchronous signing.** Surfaced by the remote signer that validated the `TransactionSigner`
  contract (see `client.md`):
  - **`sign(...)` overloads differ in async-ness.** `PackedTransaction.sign(signer)` is asynchronous while
    `sign(signatures)` is not, so the same method name returns a future or not depending on the argument type. Keep
    the overload set, or rename, e.g. `addSignatures(signatures)`? — open
  - **`pack(payer: Account, nodes)` only needs the payer's id.** Packing uses the account only to build the
    `TransactionId`, but an `Account` needs a signer, so an application that packs for an out-of-process signer must
    create one it does not use. Should `pack` (and `packForBatch`) take `payerId: AccountId`? — open

- **Should a transaction name its `RequestType`?** Every transaction type is one request type of the protocol
  (`consensusnode.requestTypes`), e.g. `AccountCreateTransaction` is `CRYPTO_CREATE`. With the request type a caller
  can find the prices of a transaction in the fee schedule (`FeeScheduleQuery`) without a mapping of its own.
  Candidates:
  - `Transaction.requestType` — the type is fixed per transaction class, so it is known while the transaction is
    still being built.
  - `PackedTransaction.requestType` — the form that is signed, serialized and read back with `fromBytes(...)`, where
    the caller does not know the concrete type statically.
  - both, or neither (a caller maps the transaction type itself).

  Wherever it lands, the value would come from the `TransactionSupport` of the transaction type, which then has to
  name its request type (see the related question in [`request-types.md`](request-types.md)). — open
