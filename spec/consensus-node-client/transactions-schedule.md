# Schedule Transactions API


## Description

Provides the schedule-service transactions: `ScheduleCreateTransaction` (store a transaction on the
ledger to be executed later, once its required signatures are collected),
`ScheduleSignTransaction` (contribute a signature toward a stored transaction), and
`ScheduleDeleteTransaction` (remove a stored transaction before it executes).

A *scheduled transaction* is an ordinary transaction whose execution is deferred.
`ScheduleCreateTransaction` captures an **inner transaction** and persists its body on the network
under a new `scheduleId`. The inner transaction executes automatically once the network has
collected every signature its own authorization requires (or, for HIP-423 long-term schedules, when
the schedule expires — see `waitForExpiry`).

### The inner transaction

The inner transaction is a plain `Transaction` builder — the *same* type used everywhere else.
`ScheduleCreateTransaction` only captures its body; the inner transaction is **never packed or
signed itself**. Do not call `pack()` / `sign()` on the inner instance — doing so produces an
unrelated `PackedTransaction` that the schedule ignores; the inner builder is left untouched.

The SDK does not check whether the inner transaction can be scheduled. Some transactions cannot
(e.g. a `ScheduleCreate`, `ScheduleSign`, `ScheduleDelete`, or `freeze`); such an inner transaction
is rejected by the network with a `TransactionStatus` on the receipt.

### Signing model

Signatures that authorize the inner transaction are **ordinary signatures on the outer schedule
transaction** — there is no separate "schedule signature" payload:

- Any signature placed on a `ScheduleCreateTransaction` (beyond the payer) whose public key belongs
  to the inner transaction's required key set is credited to the schedule immediately on creation.
- `ScheduleSignTransaction` carries only the `scheduleId`. Each required key signs the
  `ScheduleSignTransaction` through the normal `pack()` / `sign(...)` multi-signature flow; the
  network extracts the public keys from the signature set, verifies them against the
  `ScheduleSign` body, and credits those that match the inner transaction's required keys.

### Lifecycle and deletion

`ScheduleDeleteTransaction` removes a stored schedule **before** it executes; it requires a
signature from the schedule's `adminKey`. A schedule created without an `adminKey` is immutable and
cannot be deleted — it can only execute or expire. Deleting an already-executed (or already-deleted)
schedule is rejected by the network with a `TransactionStatus`.

The `scheduled` flag of the inner transaction's `TransactionId` is set by the consensus node when
it materializes the inner transaction; it is never set by the SDK.

To read the outcome of the executed inner transaction, pass the `scheduledTransactionId` from the
receipt together with the inner transaction's type to a `Response` and query its receipt.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class ScheduleCreateTransaction {
        +scheduledTransaction: Transaction~ANY, ANY~
        +adminKey: Authority?
        +payerAccountId: AccountId?
        +scheduleMemo: string?
        +expirationTime: zonedDateTime?
        +waitForExpiry: bool
    }

    class ScheduleCreateReceipt {
        +scheduleId: Address
        +scheduledTransactionId: TransactionId
    }

    class ScheduleSignTransaction {
        +scheduleId: Address
    }

    class ScheduleSignReceipt {
        +scheduledTransactionId: TransactionId
    }

    class ScheduleDeleteTransaction {
        +scheduleId: Address
    }

    class ScheduleDeleteReceipt

    Transaction <|-- ScheduleCreateTransaction
    Receipt <|-- ScheduleCreateReceipt
    Transaction <|-- ScheduleSignTransaction
    Receipt <|-- ScheduleSignReceipt
    Transaction <|-- ScheduleDeleteTransaction
    Receipt <|-- ScheduleDeleteReceipt
```

## Design Notes

- **No SDK-side schedulability check.** Because the consensus node is service-oriented and supports
  *custom* services and transaction types (see `consensusnode.transactions.spi`), the SDK cannot know
  whether a future custom transaction type is schedulable.
- **Signing model — no new concept.** Schedule signing needs nothing on top of the existing
  `Transaction` → `PackedTransaction` lifecycle: a schedule signature *is* a normal `NodeSignature`
  over the outer transaction (key-presence accounting). The per-node body fan-out (one body per
  target node, one submitted, the rest spare) is exactly the standard model from
  [`transactions.md`](transactions.md).
- The `scheduled` flag handling is described under *TransactionId generation* in
  [`transactions.md`](transactions.md).

## API Schema

```
namespace consensusnode.transactions.schedule
requires {Address, AccountId, TransactionId} from ledger
requires {Authority} from authority
requires {Receipt, Transaction} from consensusnode.transactions

// Stores an inner transaction on the ledger for deferred execution. The inner transaction is a
// regular Transaction builder; only its body is captured — it is never packed or signed itself.
// Additional signatures placed on this ScheduleCreate (beyond the payer) that match the inner
// transaction's required keys are credited to the schedule on creation.
@@finalType
ScheduleCreateTransaction extends Transaction<ScheduleCreateReceipt, ScheduleCreateTransaction> {
    @@immutable scheduledTransaction: Transaction<ANY, ANY>     // the inner transaction to execute later; only its body is captured (never packed/signed)
    @@immutable @@nullable adminKey: Authority             // may delete the schedule before execution; unset → schedule is immutable and cannot be deleted
    @@immutable @@nullable payerAccountId: AccountId       // pays the fee of the inner transaction when it executes; null → the payer of this ScheduleCreate pays it
    @@immutable @@nullable @@configuredByNetwork(100, "hedera.transaction.maxMemoUtf8Bytes") scheduleMemo: string   // free-form memo on the schedule entity
    @@immutable @@nullable expirationTime: zonedDateTime   // HIP-423 long-term: when the schedule expires
    @@immutable @@default(false) waitForExpiry: bool       // HIP-423 long-term: when true, execute only at expirationTime even if the required signatures are collected earlier
}

@@finalType
ScheduleCreateReceipt extends Receipt {
    @@immutable scheduleId: Address                        // the id of the newly created schedule
    @@immutable scheduledTransactionId: TransactionId      // the id the inner transaction carries when it executes (the scheduled flag is set on it)
}

// Contributes one or more signatures toward a stored schedule. The transaction carries only the
// scheduleId; the actual authorization comes from signing this transaction with the required keys
// through the normal multi-signature flow.
@@finalType
ScheduleSignTransaction extends Transaction<ScheduleSignReceipt, ScheduleSignTransaction> {
    @@immutable scheduleId: Address                        // the schedule to add signatures to
}

@@finalType
ScheduleSignReceipt extends Receipt {
    @@immutable scheduledTransactionId: TransactionId      // the id of the inner transaction (populated whether or not this signature triggered execution)
}

// Deletes a stored schedule before it executes. Requires a signature from the schedule's adminKey;
// a schedule created without an adminKey cannot be deleted.
@@finalType
ScheduleDeleteTransaction extends Transaction<ScheduleDeleteReceipt, ScheduleDeleteTransaction> {
    @@immutable scheduleId: Address                        // the schedule to delete; only valid before execution
}

@@finalType
ScheduleDeleteReceipt extends Receipt {
}
```

## Default Instances for Testing

```
// The expiration time of the schedule create tests of the Java SDK (ScheduleCreateTransactionTest: validStart =
// Instant.ofEpochSecond(1554158542)), the Swift SDK (ScheduleCreateTransactionUnitTests: TestConstants.validStart =
// Timestamp(seconds: 1_554_158_542, subSecondNanos: 0)) and the Rust SDK (schedule_create_transaction.rs:
// EXPIRATION_TIME = VALID_START), whole seconds.
values SDK_TEST_EXPIRATION_TIME: zonedDateTime = toZonedDateTime(text: "2019-04-01T22:42:22Z")
```

## Examples

### Schedule a transfer and contribute the operator's signature

The operator stores a transfer that moves value out of Alice's account. The operator signs the
`ScheduleCreate` as payer; because Alice's signature is still missing, the inner transfer does not
execute yet. The receipt yields the `scheduleId` (to collect more signatures) and the
`scheduledTransactionId` (the id the transfer will carry once it executes).

```
HieroClient client = ...;     // operator pays for the ScheduleCreate
AccountId alice = ...;
AccountId bob = ...;

TransferTransaction inner = new TransferTransaction()
    .hbarTransfers([
        new HbarTransfer(alice, NativeToken.of(-10, HBAR_UNIT)),
        new HbarTransfer(bob,   NativeToken.of(+10, HBAR_UNIT)),
    ]);

Response<ScheduleCreateReceipt> response = new ScheduleCreateTransaction()
    .scheduledTransaction(inner)
    .adminKey(operatorAuthority)        // optional: lets the operator delete it later
    .signWithOperatorAndSubmit(client);

ScheduleCreateReceipt receipt = response.queryReceipt(client);
Address scheduleId = receipt.scheduleId;
TransactionId scheduledTransactionId = receipt.scheduledTransactionId;
```

### Add a missing signature via ScheduleSign

Alice contributes her signature to the pending schedule. `ScheduleSign` carries only the
`scheduleId`; Alice's authorization is the ordinary signature on the `ScheduleSign` transaction.
The operator pays the fee, Alice co-signs — the same multi-signature flow as any other transaction
(see [`transactions.md`](transactions.md)). Once Alice's key satisfies the inner transfer's
requirements, the network executes it automatically.

```
HieroClient client = ...;     // operator pays the ScheduleSign fee
Account alice = ...;          // the account whose debit the inner transfer needs

PackedTransaction<...> packed = new ScheduleSignTransaction()
    .scheduleId(scheduleId)
    .signWithOperator(client)   // operator signs as payer
    .sign(alice);               // Alice's signature is credited to the schedule

Response<ScheduleSignReceipt> response = packed.submit(client);
TransactionId executed = response.queryReceipt(client).scheduledTransactionId;
```

### Read the executed inner transaction's receipt

Once the schedule has executed, the caller only holds `scheduledTransactionId` — never a
`Response` for the inner transaction. Create one from that id plus the inner transaction's type
token, so the inner receipt comes back typed (here `TransferReceipt`).

```
TransactionId scheduledTransactionId = ...;   // from ScheduleCreateReceipt / ScheduleSignReceipt

Response<TransferReceipt> innerResponse = new Response<>(scheduledTransactionId, TransferTransaction);

TransferReceipt innerReceipt = innerResponse.queryReceipt(client);
```

### Delete a schedule before it executes

The holder of the schedule's `adminKey` removes it before the remaining signatures arrive.

```
new ScheduleDeleteTransaction()
    .scheduleId(scheduleId)
    .signWithOperatorAndSubmit(client);   // operator holds the adminKey
```

## Testing

Offline tests of the schedule transactions, written as given / when / then: the attributes a transaction keeps, the
defaults of the attributes it leaves out, and the packed form of each transaction. The inner transaction is a
`PrngTransaction` or a transfer of 1 HBAR from 0.0.1001 to 0.0.1002. Collecting signatures and executing the
schedule happen on the network and are tested by the TCK, not here.

```tests
// Source: this spec (@@nullable, @@default(false) of waitForExpiry); the Python SDK (test_constructor_default_values
// of ScheduleCreateTransaction).
@@testId("a-schedule-create-transaction-leaves-out-what-is-not-given")
test "a schedule create transaction leaves out what is not given" {
    // given
    let inner = consensusnode.transactions.utility.PrngTransaction{}

    // when
    let transaction = ScheduleCreateTransaction{scheduledTransaction: inner}

    // then
    assertNull(actual: transaction.adminKey)
    assertNull(actual: transaction.payerAccountId)
    assertNull(actual: transaction.scheduleMemo)
    assertNull(actual: transaction.expirationTime)
    assertFalse(condition: transaction.waitForExpiry)
}

// Source: the Python SDK (test_constructor_with_parameters of ScheduleCreateTransaction: payer 0.0.123, "test memo",
// waitForExpiry true, a transfer as inner transaction) and the Swift SDK (ScheduleCreateTransactionUnitTests
// .test_GetSetPayerAccountId, test_GetSetAdminKey and test_GetSetExpirationTime: TestConstants.validStart =
// 2019-04-01T22:42:22Z).
@@testId("a-schedule-create-transaction-keeps-its-inner-transaction-and-attributes")
test "a schedule create transaction keeps its inner transaction and attributes" {
    // given
    let inner: Transaction<ANY, ANY> = consensusnode.transactions.accounts.TransferTransaction{hbarTransfers: [
            consensusnode.transactions.accounts.HbarTransfer{accountId: AccountId.fromString(value: "0.0.1001"),
                    amount: hedera.Hbar{amount: -1, unit: hedera.HbarUnit.HBAR}},
            consensusnode.transactions.accounts.HbarTransfer{accountId: AccountId.fromString(value: "0.0.1002"),
                    amount: hedera.Hbar{amount: 1, unit: hedera.HbarUnit.HBAR}}]}

    // when
    let transaction = ScheduleCreateTransaction{scheduledTransaction: inner, adminKey: DEFAULT(Authority),
            payerAccountId: AccountId.fromString(value: "0.0.123"), scheduleMemo: "test memo",
            expirationTime: SDK_TEST_EXPIRATION_TIME, waitForExpiry: true}

    // then
    assertEquals(expected: inner, actual: transaction.scheduledTransaction)
    assertEquals(expected: DEFAULT(Authority), actual: transaction.adminKey)
    assertEquals(expected: AccountId.fromString(value: "0.0.123"), actual: transaction.payerAccountId)
    assertEquals(expected: "test memo", actual: transaction.scheduleMemo)
    assertEquals(expected: SDK_TEST_EXPIRATION_TIME, actual: transaction.expirationTime)
    assertTrue(condition: transaction.waitForExpiry)
}

// Source: the Java SDK (ScheduleCreateTransactionTest.shouldBytes and shouldBytesNoSetters; expiration time validStart
// = Instant.ofEpochSecond(1554158542) = 2019-04-01T22:42:22Z) and the Swift SDK
// (ScheduleCreateTransactionUnitTests.test_ToFromBytes).
@@testId("a-schedule-create-transaction-survives-tobytes-and-frombytes")
test "a schedule create transaction survives toBytes and fromBytes" {
    // given
    let inner: Transaction<ANY, ANY> = consensusnode.transactions.accounts.TransferTransaction{hbarTransfers: [
            consensusnode.transactions.accounts.HbarTransfer{accountId: AccountId.fromString(value: "0.0.1001"),
                    amount: hedera.Hbar{amount: -1, unit: hedera.HbarUnit.HBAR}},
            consensusnode.transactions.accounts.HbarTransfer{accountId: AccountId.fromString(value: "0.0.1002"),
                    amount: hedera.Hbar{amount: 1, unit: hedera.HbarUnit.HBAR}}]}
    let packed = ScheduleCreateTransaction{scheduledTransaction: inner, adminKey: DEFAULT(Authority),
            payerAccountId: AccountId.fromString(value: "0.0.123"), scheduleMemo: "test memo",
            expirationTime: SDK_TEST_EXPIRATION_TIME, waitForExpiry: true}
            .pack(payer: DEFAULT(consensusnode.client.Account), nodes: [AccountId.fromString(value: "0.0.3"),
                    AccountId.fromString(value: "0.0.4")])

    // when
    let restored = consensusnode.transactions.PackedTransaction.fromBytes(bytes: packed.toBytes())

    // then
    assertEquals(expected: packed.toBytes(), actual: restored.toBytes())
    assertEquals(expected: packed.signableBodies(), actual: restored.signableBodies())
}

// Source: the Python SDK (test_constructor_with_schedule_id of ScheduleSignTransaction), the Java SDK
// (ScheduleSignTransactionTest.shouldBytes) and the Swift SDK (ScheduleSignTransactionUnitTests.test_GetSetScheduleId
// and test_ToFromBytes).
@@testId("a-schedule-sign-transaction-keeps-its-schedule-and-survives-tobytes-and-frombytes")
test "a schedule sign transaction keeps its schedule and survives toBytes and fromBytes" {
    // given
    let scheduleId = Address.fromString(address: "0.0.5005")
    let transaction = ScheduleSignTransaction{scheduleId: scheduleId}

    // when
    let packed = transaction.pack(payer: DEFAULT(consensusnode.client.Account), nodes: [AccountId.fromString(value: "0.0.3")])
    let restored = consensusnode.transactions.PackedTransaction.fromBytes(bytes: packed.toBytes())

    // then
    assertEquals(expected: scheduleId, actual: transaction.scheduleId)
    assertEquals(expected: packed.signableBodies(), actual: restored.signableBodies())
}

// Source: this spec (a ScheduleSign carries only the scheduleId; the signatures on it are credited to the schedule);
// the Python SDK (test_sign_transaction of ScheduleSignTransaction). The second key is the secp256k1 key of the tests
// of keys.md.
@@testId("every-key-that-signs-a-schedule-sign-transaction-signs-each-body")
test "every key that signs a schedule sign transaction signs each body" {
    // given
    let payer = DEFAULT(consensusnode.client.Account)
    let second = consensusnode.client.TransactionSigner.of(privateKey: keys.createPrivateKey(
            algorithm: keys.KeyAlgorithm.ECDSA, encoding: keys.ByteImportEncoding.HEX,
            value: "8776c6b831a1b61ac10dac0304a2843de4716f54b1919bb91a2685d0fe3f3048"))
    let packed = ScheduleSignTransaction{scheduleId: Address.fromString(address: "0.0.5005")}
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

// Source: the Python SDK (test_constructor_with_parameters of ScheduleDeleteTransaction), the Java SDK
// (ScheduleDeleteTransactionTest.shouldBytes) and the Swift SDK (ScheduleDeleteTransactionUnitTests
// .test_GetSetScheduleId and test_ToFromBytes).
@@testId("a-schedule-delete-transaction-keeps-its-schedule-and-survives-tobytes-and-frombytes")
test "a schedule delete transaction keeps its schedule and survives toBytes and fromBytes" {
    // given
    let scheduleId = Address.fromString(address: "0.0.5005")
    let transaction = ScheduleDeleteTransaction{scheduleId: scheduleId}

    // when
    let packed = transaction.pack(payer: DEFAULT(consensusnode.client.Account), nodes: [AccountId.fromString(value: "0.0.3")])
    let restored = consensusnode.transactions.PackedTransaction.fromBytes(bytes: packed.toBytes())

    // then
    assertEquals(expected: scheduleId, actual: transaction.scheduleId)
    assertEquals(expected: packed.signableBodies(), actual: restored.signableBodies())
}
```

## Questions & Comments

- **`customFeeLimits` (HIP-991) is intentionally absent.** It bounds the custom fees the payer is
  willing to pay for the inner transaction, and its payload depends on the **write-side custom-fee
  model, which is not yet specified in V3** (§3.3 in [`missing-features.md`](../../docs/missing-features.md)).
  This is the same reason `TokenFeeScheduleUpdate` is deferred (see
  [`transactions-tokens-management.md`](transactions-tokens-management.md)). It will be added once
  the write-side `CustomFee` hierarchy exists.

- **Reading the scheduled execution's outcome** creates a `Response` from `scheduledTransactionId` and
  the inner transaction's type (see [`transactions.md`](transactions.md)). Because the inner transaction
  is captured as `Transaction<ANY, ANY>`, `scheduledTransactionId` carries no compile-time link to the
  inner receipt type; the caller re-supplies the inner transaction's type token and gets a typed
  `Response<$$Receipt>` (the SDK resolves the matching `TransactionSupport`). See the
  *Read the executed inner transaction's receipt* example above. This does not work today: `TransactionId` has no
  `scheduled` flag, so `scheduledTransactionId` equals the id of the schedule transaction and the query finds
  the receipt of the `ScheduleCreate` instead of the inner transaction — see the open item in
  [`ledger.md`](../base/ledger.md).

- **`ScheduleInfoQuery` is not specified here** — read-side schedule state belongs with the other
  consensus-node queries, specified in [`queries-schedule.md`](queries-schedule.md).

- **The Java implementation does check schedulability, against the Design Notes.** A scheduled transaction is sent
  as a `SchedulableTransactionBody`, which has one field per schedulable HAPI transaction type; a transaction type
  without such a field cannot be written into it at all. The Java implementation therefore rejects these inner types
  in `ScheduleCreateTransaction` on the client side, although the Design Notes say that the SDK does no schedulability
  check. How does a custom transaction type (via `TransactionSupport`) declare that it is schedulable and which body
  field it uses, and should the spec name the client-side rejection (e.g. as a `@@throws`)?
