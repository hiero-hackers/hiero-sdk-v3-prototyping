# Topic Transactions API

## Description

The topic service (HCS — Hiero Consensus Service) is an ordered, append-only message log
identified by a topic id. Producers submit messages; consensus order across all producers is
established by the consensus node and republished by mirror nodes for subscribers.

Each topic carries two optional keys that control how it can be modified and used:

- **`adminAuthority`** — required to update or delete the topic. When unset, the topic is
  **immutable**: nobody, not even the original creator, can change its metadata or delete it.
  The topic will then live until its expiration time and be removed by the protocol.
- **`submitAuthority`** — required to submit messages to the topic. When unset, the topic is
  **public**: any account may submit. When set, only callers who sign with this key may post.

Like accounts, topics expire and can be auto-renewed: `autoRenewPeriod` is the renewal window
the protocol applies when expiration approaches, and `autoRenewAccount` (optional) names the
account that pays the renewal fee. If `autoRenewAccount` is unset, renewal is paid by the
topic itself (from any HBAR it received via HIP-991 custom fees).

A topic's lifecycle is:

```
  create ── (update | submit message)* ── delete
```

The HIP-991 custom-fee fields are not covered by these transactions yet.

### Submitting messages

`TopicMessageSubmitTransaction` adds a message to the end of a topic. Once it reaches consensus, the message has its
place in the order of the topic, and its receipt (`TopicMessageSubmitReceipt`) carries the sequence number of the
message and the running hash of the topic after it. Mirror nodes publish the message to everyone who reads or
subscribes to the topic. The message must not be empty.

A transaction, signatures included, must stay below 6 KiB, and a message should be below 4 KiB. A
`TopicMessageSubmitTransaction` is exactly one transaction: it does not split its message. A larger message is
submitted in several transactions, one chunk each, and `chunk` tells which part of the message a transaction
carries; the enterprise `TopicService` does this automatically. Mirror nodes put the chunks back together by the id of
the first transaction.

`rule:message-chunks` For a message of `n` chunks, the transaction of chunk `k` carries a `TopicMessageChunk` with
`number` `k` and `total` `n`, and every chunk has the same payer. The first chunk leaves `initialTransactionId`
unset; every further chunk sets it to the `TransactionId` of the first chunk (`transactionId` of its
`PackedTransaction` or `Response`). A message that fits into one transaction has no `chunk`.

`rule:first-chunk-transaction-id` When a transaction with a `chunk` whose `initialTransactionId` is unset is packed,
the SDK sends the `TransactionId` generated for the transaction itself as the initial transaction id.

The network checks the chunks: a `number` greater than `total` fails with `INVALID_CHUNK_NUMBER`, and an initial
transaction id with another payer, or a first chunk with another id than its own, with
`INVALID_CHUNK_TRANSACTION_ID`.

### Signing requirements (topic lifecycle)

| Transaction      | Signers required                                                                                              |
|------------------|---------------------------------------------------------------------------------------------------------------|
| `TopicCreate`    | the *payer*; **and** the new `adminAuthority` if it is set (anti-spoofing: cannot bind another party's key as admin without their consent); **and** the `autoRenewAccount` if it is set and differs from the payer. The `submitAuthority` does **not** need to sign creation — it gates only future submits, no spoofing risk. |
| `TopicUpdate`    | the *payer*; **and** the topic's *current* `adminAuthority`; **and**, if `adminAuthority` itself is being rotated, the *new* key; **and**, if `autoRenewAccount` is set/changed to a different account, that new account |
| `TopicDelete`    | the *payer*; **and** the topic's current `adminAuthority` (an immutable topic — `adminAuthority` unset — cannot be deleted; the request fails with `UNAUTHORIZED`) |
| `TopicMessageSubmit` | the *payer*; **and** the topic's `submitAuthority` if it is set (a public topic needs only the payer) |

When the operator holds every required key, `signWithOperatorAndSubmit(client)` suffices.
Multi-key flows go through the `signWithOperator(client).sign(...)` pattern.

The general rule: a key field on a create transaction must sign **if** binding it would grant
that key authority over a real asset (admin / auto-renew payer / treasury / ...). A key field
that only gates *future* permissioned operations and confers no liability or authority right
now (here: `submitAuthority`) does not need to sign creation.

### Mutability and "clearing" keys / auto-renew

`TopicUpdate` distinguishes "leave unchanged" from "clear":

- An optional field that is left unset means *leave unchanged*.
- `adminAuthority` / `submitAuthority` are `Authority` values (a single key, a contract, or an
  m-of-n threshold). Clearing an optional key (e.g. removing `adminAuthority` to make the topic
  immutable, or removing `submitAuthority` to make the topic public) is not supported yet.
- `autoRenewAccount` can be removed by setting it to `ZERO_ADDRESS`.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class TopicCreateTransaction {
        +adminAuthority: Authority?
        +submitAuthority: Authority?
        +topicMemo: string?
        +autoRenewPeriod: seconds?
        +autoRenewAccount: AccountId?
    }

    class TopicCreateReceipt {
        +topicId: Address
    }

    class TopicUpdateTransaction {
        +topicId: Address
        +adminAuthority: Authority?
        +submitAuthority: Authority?
        +topicMemo: string?
        +expirationTime: zonedDateTime?
        +autoRenewPeriod: seconds?
        +autoRenewAccount: AccountId?
    }

    class TopicUpdateReceipt

    class TopicDeleteTransaction {
        +topicId: Address
    }

    class TopicDeleteReceipt

    class TopicMessageSubmitTransaction {
        +topicId: Address
        +message: bytes
        +chunk: TopicMessageChunk?
    }

    class TopicMessageChunk {
        +number: int32
        +total: int32
        +initialTransactionId: TransactionId?
    }

    class TopicMessageSubmitReceipt {
        +sequenceNumber: int64
        +runningHash: bytes
        +runningHashVersion: int64
    }

    Transaction <|-- TopicCreateTransaction
    Receipt <|-- TopicCreateReceipt
    Transaction <|-- TopicUpdateTransaction
    Receipt <|-- TopicUpdateReceipt
    Transaction <|-- TopicDeleteTransaction
    Receipt <|-- TopicDeleteReceipt
    Transaction <|-- TopicMessageSubmitTransaction
    Receipt <|-- TopicMessageSubmitReceipt
    TopicMessageSubmitTransaction --> TopicMessageChunk : chunk
```

## Design Notes

- The HIP-991 custom-fee fields (`customFees`, `feeScheduleAuthority`, `feeExemptAuthorities`) and the custom fee
  limits of a message submit (`max_custom_fees` of the transaction body) are out of scope of this file — see
  *Questions & Comments*.
- **One chunk per transaction.** As `FileAppendTransaction` (see the Design Notes of
  [`transactions-files.md`](transactions-files.md)), a `TopicMessageSubmitTransaction` is one transaction, so that it
  maps onto one `PackedTransaction` with one `TransactionId` and offline signing works as for every other
  transaction. Splitting is a convenience of the enterprise layer (`TopicService.submitMessage`). The V2 SDKs split
  inside the transaction (chunk size 1024 bytes, at most 20 chunks). Unlike the appends of a file, the chunks of a
  message are linked in the protocol (`ConsensusMessageChunkInfo`), so the transaction carries the chunk information
  as `chunk`.
- **The id of the first chunk.** The `TransactionId` is generated by `pack(...)` and cannot be set
  (`transactions.md`), so the first chunk cannot name its own id when it is created; it leaves
  `initialTransactionId` unset and `pack(...)` fills in the generated id (`rule:first-chunk-transaction-id`). The
  further chunks take the id from the packed first chunk. The SDK does not check `number`, `total` or the payer of
  the initial id itself; the network does (`INVALID_CHUNK_NUMBER`, `INVALID_CHUNK_TRANSACTION_ID`).
- **Receipt field names.** HAPI calls them `topicSequenceNumber`, `topicRunningHash` and `topicRunningHashVersion`;
  the receipt drops the `topic` prefix, as `TopicInfo` of `queries-topics.md` does (`sequenceNumber`,
  `runningHash`).
- **Empty messages.** The network rejects an empty message (`INVALID_TOPIC_MESSAGE`), so `message` has
  `@@minSize(1)`. There is no `@@maxSize`: the limit is the size of the whole transaction, signatures included.
- The multi-signature pattern is shown in [`transactions-accounts.md`](transactions-accounts.md).
- `adminAuthority` / `submitAuthority` are the `Authority` authorization type (see
  [`authority.md`](../base/authority.md) / [ADR-0004](../../docs/adr/0004-authority-authorization-sum-type.md)).
  Clearing an optional key is a future write-side `KeyUpdate` operation (per ADR-0004), not
  expressible as an `Authority` value — see *Questions & Comments*.

## API Schema

```
namespace consensusnode.transactions.topics
requires {Address, AccountId, TransactionId} from ledger
requires {Authority} from authority
requires {Receipt, Transaction} from consensusnode.transactions

// Creates a new topic. Both keys are optional:
//   - adminAuthority unset  → topic is immutable (no update / delete possible)
//   - submitAuthority unset → topic is public (anyone may submit messages)
@@finalType
TopicCreateTransaction extends Transaction<TopicCreateReceipt, TopicCreateTransaction> {
    @@immutable @@nullable adminAuthority: Authority          // controls update / delete; unset → immutable topic; must sign the create transaction when set (anti-spoofing)
    @@immutable @@nullable submitAuthority: Authority         // controls message submission; unset → public topic; does NOT need to sign creation
    @@immutable @@nullable @@configuredByNetwork(100, "hedera.transaction.maxMemoUtf8Bytes") topicMemo: string   // short human-readable label
    @@immutable @@nullable autoRenewPeriod: seconds     // protocol default applies when unset
    @@immutable @@nullable autoRenewAccount: AccountId  // pays auto-renewal; must sign the create transaction if set
}

@@finalType
TopicCreateReceipt extends Receipt {
    @@immutable topicId: Address                        // id of the newly created topic
}

// Updates one or more of a topic's mutable fields. Every nullable field is "leave unchanged"
// when null. Requires the topic's current adminAuthority to sign; an immutable topic (no adminAuthority)
// cannot be updated.
@@finalType
TopicUpdateTransaction extends Transaction<TopicUpdateReceipt, TopicUpdateTransaction> {
    @@immutable topicId: Address
    @@immutable @@nullable adminAuthority: Authority          // when set, replaces the admin key; the new key must also sign
    @@immutable @@nullable submitAuthority: Authority         // when set, replaces the submit key
    @@immutable @@nullable @@configuredByNetwork(100, "hedera.transaction.maxMemoUtf8Bytes") topicMemo: string
    @@immutable @@nullable expirationTime: zonedDateTime
    @@immutable @@nullable autoRenewPeriod: seconds
    @@immutable @@nullable autoRenewAccount: AccountId  // when set, the new account must also sign
}

@@finalType
TopicUpdateReceipt extends Receipt {
}

// Deletes a topic. Only possible if the topic has an adminAuthority (an immutable topic cannot be
// deleted). The adminAuthority must sign.
@@finalType
TopicDeleteTransaction extends Transaction<TopicDeleteReceipt, TopicDeleteTransaction> {
    @@immutable topicId: Address
}

@@finalType
TopicDeleteReceipt extends Receipt {
}

// Submits a message, or one chunk of a message, to a topic. The topic's submitAuthority must sign if it is set. The
// message must fit into one transaction; a larger message is submitted in several transactions, one chunk each (the
// enterprise `TopicService` does this automatically).
@@finalType
TopicMessageSubmitTransaction extends Transaction<TopicMessageSubmitReceipt, TopicMessageSubmitTransaction> {
    @@immutable topicId: Address                           // the topic to submit the message to
    @@immutable @@minSize(1) message: bytes                // the message, or the part of it that this chunk carries
    @@immutable @@nullable chunk: TopicMessageChunk        // which part of a message in several chunks; unset for a message in one transaction
}

// The part of a message that one TopicMessageSubmitTransaction carries when the message is submitted in several
// transactions.
@@finalType
TopicMessageChunk {
    @@immutable @@min(1) number: int32                     // the number of this chunk, from 1 to total
    @@immutable @@min(1) total: int32                      // the number of chunks of the message
    // The id of the transaction of the first chunk. Unset for the first chunk: its own id is used when it is packed.
    // Every further chunk sets it.
    @@immutable @@nullable initialTransactionId: TransactionId
}

@@finalType
TopicMessageSubmitReceipt extends Receipt {
    @@immutable sequenceNumber: int64                      // the number of the message in the topic: 1 for the first message
    @@immutable runningHash: bytes                         // the running hash (SHA-384) of the topic after this message
    @@immutable runningHashVersion: int64                  // the version of the running hash algorithm; 3 for new messages
}
```

## Default Instances for Testing

```
// The expiration time of the topic update tests of the Swift SDK (TopicUpdateTransactionUnitTests:
// TestConstants.validStart = Timestamp(seconds: 1_554_158_542, subSecondNanos: 0)) and the Rust SDK
// (topic_update_transaction.rs: TEST_EXPIRATION_TIME = VALID_START, 1554158542 seconds), whole seconds.
values SDK_TEST_EXPIRATION_TIME: zonedDateTime = toZonedDateTime(text: "2019-04-01T22:42:22Z")

// The message of the topic message submit tests of the Java SDK (TopicMessageSubmitTransactionTest:
// testMessageBytes = {0x04, 0x05, 0x06}).
values SDK_TEST_MESSAGE: bytes = hex(text: "040506")
```

## Examples

### Create a public, immutable topic

No `adminAuthority`, no `submitAuthority`. Anyone may submit messages; no one — not even the creator —
can ever change the topic's metadata or delete it. Useful for cases where the operator wants
an unalterable audit log.

```
HieroClient client = ...;

Response<TopicCreateReceipt> response = new TopicCreateTransaction()
    .topicMemo("audit-log")
    .signWithOperatorAndSubmit(client);

Address topicId = response.queryReceipt(client).topicId;
```

### Create a private, mutable topic (operator controls both keys)

```
new TopicCreateTransaction()
    .adminAuthority(Authority.of(client.operatorPublicKey))
    .submitAuthority(Authority.of(client.operatorPublicKey))
    .topicMemo("ops-events")
    .signWithOperatorAndSubmit(client);
```

### Rotate the admin key (multi-signature)

Both the *current* and the *new* admin key must sign, in addition to the payer.

```
PackedTransaction<...> packed = new TopicUpdateTransaction()
    .topicId(topicId)
    .adminAuthority(Authority.of(newAdminPublicKey))
    .signWithOperator(client)        // payer + current adminAuthority (operator)
    .sign(newAdminSigner);           // new adminAuthority

packed.submit(client);
```

### Delete a topic

```
new TopicDeleteTransaction()
    .topicId(topicId)
    .signWithOperatorAndSubmit(client);
```

### Submit a message

The operator pays; if the topic has a `submitAuthority`, it must sign as well.

```
Response<TopicMessageSubmitReceipt> response = new TopicMessageSubmitTransaction()
    .topicId(topicId)
    .message("hello".bytes)
    .signWithOperatorAndSubmit(client);

int64 sequenceNumber = response.queryReceipt(client).sequenceNumber;
```

### Submit a message in several chunks

The first chunk leaves `initialTransactionId` unset; the further chunks name the id of the first one. The enterprise
`TopicService` does this for you.

```
PackedTransaction<...> first = new TopicMessageSubmitTransaction()
    .topicId(topicId)
    .message(part1)
    .chunk(TopicMessageChunk{number: 1, total: 2})
    .signWithOperator(client);
first.submit(client);

new TopicMessageSubmitTransaction()
    .topicId(topicId)
    .message(part2)
    .chunk(TopicMessageChunk{number: 2, total: 2, initialTransactionId: first.transactionId})
    .signWithOperatorAndSubmit(client);
```

## Testing

Offline tests of the topic transactions, written as given / when / then: the attributes a transaction keeps, the
defaults of the attributes it leaves out, and the packed form of each transaction. The network's key checks are
tested by the TCK, not here.

```tests
// Source: this spec (adminAuthority unset: an immutable topic, submitAuthority unset: a public topic); the Python SDK
// (test_constructor_default_values of TopicCreateTransaction).
@@testId("a-topic-create-transaction-without-attributes-creates-a-public-immutable-topic")
test "a topic create transaction without attributes creates a public, immutable topic" {
    // when
    let transaction = TopicCreateTransaction{}

    // then
    assertNull(actual: transaction.adminAuthority)
    assertNull(actual: transaction.submitAuthority)
    assertNull(actual: transaction.topicMemo)
    assertNull(actual: transaction.autoRenewPeriod)
    assertNull(actual: transaction.autoRenewAccount)
}

// Source: the Python SDK (test_constructor of TopicCreateTransaction: "Test Topic", an admin and a submit key) and the
// Swift SDK (TopicCreateTransactionUnitTests.test_GetSetSubmitKey, test_GetSetAdminKey, test_GetSetAutoRenewAccountId
// and test_GetSetAutoRenewPeriod: testAutoRenewPeriod = .days(1) = 86400 seconds).
@@testId("a-topic-create-transaction-keeps-its-authorities-memo-auto-renew-period-and-auto-renew-account")
test "a topic create transaction keeps its authorities, memo, auto-renew period and auto-renew account" {
    // given
    let submitAuthority: Authority = authority.PublicKeyAuthority{publicKey: keys.createPrivateKey(algorithm: keys.KeyAlgorithm.ECDSA,
            encoding: keys.ByteImportEncoding.HEX,
            value: "8776c6b831a1b61ac10dac0304a2843de4716f54b1919bb91a2685d0fe3f3048").createPublicKey()}

    // when
    let transaction = TopicCreateTransaction{adminAuthority: DEFAULT(Authority), submitAuthority: submitAuthority,
            topicMemo: "Test Topic", autoRenewPeriod: toSeconds(value: 86400),
            autoRenewAccount: AccountId.fromString(value: "0.0.5678")}

    // then
    assertEquals(expected: DEFAULT(Authority), actual: transaction.adminAuthority)
    assertEquals(expected: submitAuthority, actual: transaction.submitAuthority)
    assertEquals(expected: "Test Topic", actual: transaction.topicMemo)
    assertEquals(expected: toSeconds(value: 86400), actual: transaction.autoRenewPeriod)
    assertEquals(expected: AccountId.fromString(value: "0.0.5678"), actual: transaction.autoRenewAccount)
}

// Source: the Java SDK (TopicCreateTransactionTest.shouldBytes and shouldBytesNoSetters; auto-renew period
// Duration.ofHours(24) = 86400 seconds) and the Swift SDK (TopicCreateTransactionUnitTests.test_ToFromBytes).
@@testId("a-topic-create-transaction-survives-tobytes-and-frombytes")
test "a topic create transaction survives toBytes and fromBytes" {
    // given
    let payer = DEFAULT(consensusnode.client.Account)
    let nodes = [AccountId.fromString(value: "0.0.3"), AccountId.fromString(value: "0.0.4")]
    let withAttributes = TopicCreateTransaction{adminAuthority: DEFAULT(Authority), submitAuthority: DEFAULT(Authority),
            topicMemo: "Test Topic", autoRenewPeriod: toSeconds(value: 86400),
            autoRenewAccount: AccountId.fromString(value: "0.0.5678")}

    for transaction in [withAttributes, TopicCreateTransaction{}] {
        // given
        let packed = transaction.pack(payer: payer, nodes: nodes)

        // when
        let restored = consensusnode.transactions.PackedTransaction.fromBytes(bytes: packed.toBytes())

        // then
        assertEquals(expected: packed.toBytes(), actual: restored.toBytes())
        assertEquals(expected: packed.signableBodies(), actual: restored.signableBodies())
    }
}

// Source: this spec (every nullable field of an update is "leave unchanged"); the Python SDK
// (test_auto_renew_period_omitted_when_unset, test_topic_memo_serialization_distinguishes_unset_and_empty).
@@testId("a-topic-update-transaction-changes-nothing-but-what-it-names")
test "a topic update transaction changes nothing but what it names" {
    // when
    let transaction = TopicUpdateTransaction{topicId: DEFAULT(Address)}

    // then
    assertEquals(expected: DEFAULT(Address), actual: transaction.topicId)
    assertNull(actual: transaction.adminAuthority)
    assertNull(actual: transaction.submitAuthority)
    assertNull(actual: transaction.topicMemo)
    assertNull(actual: transaction.expirationTime)
    assertNull(actual: transaction.autoRenewPeriod)
    assertNull(actual: transaction.autoRenewAccount)
}

// Source: the Rust SDK (topic_update_transaction.rs get_set_expiration_time and get_set_auto_renew_period:
// TEST_EXPIRATION_TIME = VALID_START = 2019-04-01T22:42:22Z, TEST_AUTO_RENEW_PERIOD = Duration::days(1) = 86400
// seconds) and the Swift SDK (TopicUpdateTransactionUnitTests: the same values in makeTransaction2).
@@testId("a-topic-update-transaction-keeps-its-expiration-time-and-auto-renew-period")
test "a topic update transaction keeps its expiration time and auto-renew period" {
    // when
    let transaction = TopicUpdateTransaction{topicId: DEFAULT(Address), expirationTime: SDK_TEST_EXPIRATION_TIME,
            autoRenewPeriod: toSeconds(value: 86400)}

    // then
    assertEquals(expected: SDK_TEST_EXPIRATION_TIME, actual: transaction.expirationTime)
    assertEquals(expected: toSeconds(value: 86400), actual: transaction.autoRenewPeriod)
}

// Source: the Python SDK (test_topic_update_transaction_with_all_fields: "Comprehensive update", auto-renew account
// 0.0.5678), the Java SDK (TopicUpdateTransactionTest.shouldBytes) and the Swift SDK
// (TopicUpdateTransactionUnitTests.test_ToFromBytes2: expiration time TestConstants.validStart = 2019-04-01T22:42:22Z,
// auto-renew period .days(1) = 86400 seconds).
@@testId("a-topic-update-transaction-survives-tobytes-and-frombytes")
test "a topic update transaction survives toBytes and fromBytes" {
    // given
    let packed = TopicUpdateTransaction{topicId: DEFAULT(Address), adminAuthority: DEFAULT(Authority),
            submitAuthority: DEFAULT(Authority), topicMemo: "Comprehensive update",
            expirationTime: SDK_TEST_EXPIRATION_TIME, autoRenewPeriod: toSeconds(value: 86400),
            autoRenewAccount: AccountId.fromString(value: "0.0.5678")}
            .pack(payer: DEFAULT(consensusnode.client.Account), nodes: [AccountId.fromString(value: "0.0.3")])

    // when
    let restored = consensusnode.transactions.PackedTransaction.fromBytes(bytes: packed.toBytes())

    // then
    assertEquals(expected: packed.toBytes(), actual: restored.toBytes())
    assertEquals(expected: packed.signableBodies(), actual: restored.signableBodies())
}

// Source: the Java SDK (TopicDeleteTransactionTest.shouldBytes) and the Swift SDK (TopicDeleteTransactionUnitTests
// .test_GetSetTopicId and test_ToFromBytes).
@@testId("a-topic-delete-transaction-keeps-its-topic-and-survives-tobytes-and-frombytes")
test "a topic delete transaction keeps its topic and survives toBytes and fromBytes" {
    // given
    let transaction = TopicDeleteTransaction{topicId: DEFAULT(Address)}

    // when
    let packed = transaction.pack(payer: DEFAULT(consensusnode.client.Account), nodes: [AccountId.fromString(value: "0.0.3")])
    let restored = consensusnode.transactions.PackedTransaction.fromBytes(bytes: packed.toBytes())

    // then
    assertEquals(expected: DEFAULT(Address), actual: transaction.topicId)
    assertEquals(expected: packed.signableBodies(), actual: restored.signableBodies())
}

// Source: this spec (a message that fits into one transaction has no chunk); the Java SDK
// (TopicMessageSubmitTransactionTest.getSetTopicId and getSetMessage: the message {0x04, 0x05, 0x06}).
@@testId("a-topic-message-submit-transaction-keeps-its-topic-and-message-and-has-no-chunk")
@@rule("message-chunks")
test "a topic message submit transaction keeps its topic and message and has no chunk" {
    // when
    let transaction = TopicMessageSubmitTransaction{topicId: DEFAULT(Address), message: SDK_TEST_MESSAGE}

    // then
    assertEquals(expected: DEFAULT(Address), actual: transaction.topicId)
    assertEquals(expected: SDK_TEST_MESSAGE, actual: transaction.message)
    assertNull(actual: transaction.chunk)
}

// Source: this spec (`rule:message-chunks`: the further chunks name the id of the first one); the mirror node REST
// API (chunk_info of a topic message: initial_transaction_id, number, total).
@@testId("a-topic-message-submit-transaction-keeps-its-chunk")
@@rule("message-chunks")
test "a topic message submit transaction keeps its chunk" {
    // given
    let initial = DEFAULT(TransactionId)
    let first = TopicMessageChunk{number: 1, total: 3}
    let second = TopicMessageChunk{number: 2, total: 3, initialTransactionId: initial}

    // when
    let transaction = TopicMessageSubmitTransaction{topicId: DEFAULT(Address), message: SDK_TEST_MESSAGE, chunk: second}

    // then
    assertEquals(expected: second, actual: transaction.chunk)
    assertEquals(expected: 2, actual: second.number)
    assertEquals(expected: 3, actual: second.total)
    assertEquals(expected: initial, actual: second.initialTransactionId)
    assertNull(actual: first.initialTransactionId)
}

// Source: this spec (`message` is not empty); HAPI (an empty message fails with INVALID_TOPIC_MESSAGE).
@@testId("an-empty-topic-message-is-rejected")
test "an empty topic message is rejected" {
    // when / then
    @@expectThrows(invalid-argument-error)
    TopicMessageSubmitTransaction{topicId: DEFAULT(Address), message: hex(text: "")}
}

// Source: this spec (chunks are numbered from 1); HAPI (INVALID_CHUNK_NUMBER: the number is from 1 to total).
@@testId("a-chunk-numbered-below-1-is-rejected")
test "a chunk numbered below 1 is rejected" {
    // when / then
    @@expectThrows(invalid-argument-error)
    TopicMessageChunk{number: 0, total: 1}
    @@expectThrows(invalid-argument-error)
    TopicMessageChunk{number: 1, total: 0}
}

// Source: the Java SDK (TopicMessageSubmitTransactionTest.shouldBytesNoSetters and shouldSerialize: the message
// {0x04, 0x05, 0x06}); this spec (`rule:first-chunk-transaction-id`: the first chunk is packed with its own id).
@@testId("a-topic-message-submit-transaction-survives-tobytes-and-frombytes")
test "a topic message submit transaction survives toBytes and fromBytes" {
    // given
    let payer = DEFAULT(consensusnode.client.Account)
    let nodes = [AccountId.fromString(value: "0.0.5005"), AccountId.fromString(value: "0.0.5006")]
    let whole = TopicMessageSubmitTransaction{topicId: DEFAULT(Address), message: SDK_TEST_MESSAGE}
    let firstChunk = TopicMessageSubmitTransaction{topicId: DEFAULT(Address), message: SDK_TEST_MESSAGE,
            chunk: TopicMessageChunk{number: 1, total: 2}}
    let secondChunk = TopicMessageSubmitTransaction{topicId: DEFAULT(Address), message: SDK_TEST_MESSAGE,
            chunk: TopicMessageChunk{number: 2, total: 2, initialTransactionId: DEFAULT(TransactionId)}}

    for transaction in [whole, firstChunk, secondChunk] {
        // given
        let packed = transaction.pack(payer: payer, nodes: nodes)

        // when
        let restored = consensusnode.transactions.PackedTransaction.fromBytes(bytes: packed.toBytes())

        // then
        assertEquals(expected: packed.toBytes(), actual: restored.toBytes())
        assertEquals(expected: packed.signableBodies(), actual: restored.signableBodies())
    }
}
```

## Questions & Comments

- **`adminAuthority` / `submitAuthority` are the `Authority` authorization type.** Both fields are an
  `Authority` — a single key, a contract, or an m-of-n threshold (`AuthorityList`) —
  introduced in [ADR-0004](../../docs/adr/0004-authority-authorization-sum-type.md) and
  specified in [`authority.md`](../base/authority.md), resolving the former `PublicKey`
  placeholder.

- **Clearing `adminAuthority` / `submitAuthority` / `autoRenewAccount` on update — partial coverage.**
  HAPI distinguishes "leave unchanged" from "remove" via sentinel values that the consensus
  node interprets server-side:
  - For `Address`-typed fields (`autoRenewAccount`): the sentinel is `0.0.0`, exposed as
    [`ZERO_ADDRESS`](../base/ledger.md) in the `ledger` namespace. Pass `ZERO_ADDRESS` to
    `autoRenewAccount(...)` on an update to drop the auto-renew account.
  - For the `Authority`-typed fields (`adminAuthority`, `submitAuthority`): clearing — e.g. turning a
    private topic public via update or freezing an updatable topic by removing its admin key —
    is a future write-side `KeyUpdate` operation (per
    [ADR-0004](../../docs/adr/0004-authority-authorization-sum-type.md)), not expressible as
    an `Authority` value.

  V2 SDKs additionally expose dedicated `clearAutoRenewAccountId()` / `clearAdminKey()` /
  `clearSubmitKey()` methods that hide the sentinel from callers. V3 could later layer the
  same convenience methods over the sentinels (additive change) — see the placement
  decision recorded in the `ZERO_ADDRESS` comment in `ledger.md`.

- **Custom fee limits of a message submit (HIP-991).** A message to a topic with custom fees may carry the
  maximum custom fees the payer accepts (`max_custom_fees`, a list of `CustomFeeLimit`, in the transaction body).
  It depends on the write-side custom-fee model ([`missing-features.md`](../../docs/missing-features.md) section
  3.3): is it an attribute of `TopicMessageSubmitTransaction` or, as in HAPI, of every `Transaction`? Until then a
  message to a topic with custom fees is submitted without a limit. — open

- **Should the SDK check the chunks?** `rule:message-chunks` is checked only by the network. A `number` above
  `total`, a further chunk without `initialTransactionId`, or one whose initial id names another payer is sent and
  fails there (the network does not even notice a missing initial id of a further chunk; mirror nodes then cannot put
  the message together). Should `pack(...)` reject such a chunk with an `invalid-argument-error`? — open

- **HIP-991 custom-fee fields are out of scope.** `TopicCreate` / `TopicUpdate` in HAPI
  carry `customFees: list<FixedCustomFee>`, `feeScheduleAuthority: Key`, and
  `feeExemptAuthorities: list<Key>` for revenue-generating topics. These are tracked in
  [`missing-features.md`](../../docs/missing-features.md) sections 1.5 and 3.3 and depend on a
  write-side custom-fee model that does not yet exist in the spec. Adding them here is
  additive and breaks nothing. Until then the Java implementation cannot create a revenue-generating
  topic.

- **`ZERO_ADDRESS` does not fit `autoRenewAccount`.** The description says that `autoRenewAccount` is removed by
  setting it to `ZERO_ADDRESS`, but `ZERO_ADDRESS` is an `Address` and the field is an `AccountId`; `ledger` also
  defines `ZERO_ACCOUNT_ID`. Should the text name `ZERO_ACCOUNT_ID`?

- **Who pays the renewal of a topic created without `autoRenewAccount`?** The description says the topic itself. The
  current SDKs instead set the payer (Python: the operator, Swift: `test_AutomaticallySetAutoRenewAccountId`) as
  `autoRenewAccount` when the transaction is frozen and none is given. Should `pack(...)` do the same in V3, or is
  the field sent unset? The Java implementation follows the spec and sends none, so it differs from V2 here.

- **A `TopicCreateTransaction` without `autoRenewPeriod` is rejected by the network.** The description says that
  the protocol default applies when the field is unset, but HAPI has no such default and rejects the create. The Java
  implementation sends 90 days, as the V2 SDKs do. Should the spec state that default (e.g. `@@default` on
  `autoRenewPeriod`), or make the field required?
