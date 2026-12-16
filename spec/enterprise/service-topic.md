# Topic Service API

## Description

`TopicService` works with consensus topics (the Consensus Service): creating and deleting topics, submitting messages
and reading them. Messages can be read page by page with `getMessages`, fetched by sequence number, or received live
with `subscribe`, which keeps delivering new messages as they reach consensus. A topic without a submit authority is
public, so anyone may submit messages to it; a topic with an admin authority can be updated or deleted later.

`subscribe` with `TopicSubscriptionParams` limits the subscription: it starts with the messages from a point in time
(also in the past, so older messages are delivered first), ends with the messages up to a point in time, or after a
number of messages. A subscription without an end keeps delivering until it is cancelled.

`rule:subscription-window` A subscription delivers every message whose consensus timestamp is at or after `startTime`
and before `endTime`, in the order of their sequence numbers, and ends after `endTime` has passed or after `limit`
messages. Without `startTime` it starts with the messages that reach consensus after it was opened. For a message in
several chunks, the consensus timestamp of its last chunk counts.

The service works with whole messages: a message that was submitted in several chunks is one `TopicMessage`, both
when it is submitted and when it is read. To work with the single chunks, use the mirror node client
(`mirrornode.topic`).

### Large messages

A consensus node accepts a limited number of message bytes per transaction, so `submitMessage` submits a longer
message in several transactions (chunks). The limit is set per network; `TopicServiceConfig.maxChunkBytes` tells the
service how many bytes one transaction may carry. Its default of 1024 bytes is the limit of a Hiero consensus node
unless the network changes it.

`rule:message-chunk-size` `submitMessage` submits a message of at most `maxChunkBytes` bytes in one transaction
without chunk information. A longer message is cut into chunks of `maxChunkBytes` bytes in order, the last one with
the rest, and each chunk is submitted in a transaction of its own, numbered from 1 and linked to the first one as
`TopicMessageSubmitTransaction` describes for chunks. The operator of the session pays for every chunk.

`rule:message-chunks-in-order` The chunks are submitted one after the other: a chunk is submitted only when the one
before it has reached consensus successfully. The first chunk that fails stops `submitMessage` with a `service-error`;
the chunks submitted before it stay in the topic, since a message on a topic cannot be removed.

`rule:submitted-message` `submitMessage` returns the `TopicMessage` of the whole message: the topic, the operator of
the session as payer, the message as it was passed, and the sequence number and the consensus timestamp of the last
chunk, the moment the whole message has reached consensus. A receipt carries no consensus timestamp, so the service
takes it from where
`TopicServiceConfig.consensusTimestampSource` says: from the mirror node (free, but the service waits until the mirror
node has the last chunk) or from the record of the last chunk (available at once, but a paid query).

`rule:whole-messages-are-read` `getMessages`, `getMessageBySequenceNumber` and `subscribe` put the chunks of a message
together (the chunks with the same initial transaction id, in the order of their numbers) and return one
`TopicMessage` per message, with the sequence number and the consensus timestamp of its last chunk. A message is
complete when all its chunks are present; an incomplete message is never returned. `getMessages` returns a message
on the page that holds its last chunk. `getMessageBySequenceNumber` returns `null` unless the sequence number is that
of a message in one transaction or of the last chunk of a complete message. `subscribe` delivers a message as soon as
its last chunk has reached consensus; a message in one transaction is delivered as soon as it is there.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class Topic {
        +topicId: Address
        +adminAuthority: Authority?
        +submitAuthority: Authority?
        +createdTimestamp: zonedDateTime
        +memo: string
    }

    class TopicCreateParams {
        +adminAuthority: Authority?
        +submitAuthority: Authority?
        +topicMemo: string?
        +autoRenewPeriod: seconds?
        +autoRenewAccount: AccountId?
    }

    class TopicUpdateParams {
        +adminAuthority: Authority?
        +submitAuthority: Authority?
        +topicMemo: string?
        +expirationTime: zonedDateTime?
        +autoRenewPeriod: seconds?
        +autoRenewAccount: AccountId?
    }

    class TopicSubscriptionParams {
        +startTime: zonedDateTime?
        +endTime: zonedDateTime?
        +limit: int64?
    }

    class TopicMessage {
        +consensusTimestamp: zonedDateTime
        +message: bytes
        +payerAccountId: AccountId
        +sequenceNumber: int64
        +topicId: Address
    }

    class TopicService {
        +createTopic() Topic
        +createTopic(memo: string) Topic
        +createTopic(adminAuthority: Authority, memo: string) Topic
        +createTopic(params: TopicCreateParams) Topic
        +findById(topicId: Address) Topic?
        +getAll() Page~Topic~
        +updateTopic(topicId: Address, params: TopicUpdateParams) void
        +deleteTopic(topicId: Address) void
        +submitMessage(topicId: Address, message: bytes) TopicMessage
        +getMessages(topicId: Address) Page~TopicMessage~
        +getMessageBySequenceNumber(topicId: Address, sequenceNumber: int64) TopicMessage?
        +subscribe(topicId: Address) TopicMessage
        +subscribe(topicId: Address, params: TopicSubscriptionParams) TopicMessage
    }

    class ConsensusTimestampSource {
        <<enumeration>>
        MIRROR_NODE
        RECORD
    }

    class TopicServiceConfig {
        +maxChunkBytes: int32
        +consensusTimestampSource: ConsensusTimestampSource
    }

    TopicServiceConfig --> ConsensusTimestampSource : consensusTimestampSource
```

## Design Notes

- **The chunk size is a setting of the service.** Only the enterprise layer splits messages, so the low-level API
  has no value for it. A Hiero consensus node rejects a longer message with `MESSAGE_SIZE_TOO_LARGE`; its limit is
  the network property `consensus.message.maxBytesAllowed` (`ConsensusConfig` of `hiero-consensus-node`, default
  1024), so the default of `maxChunkBytes` matches every network that keeps the default. The setting belongs to the
  service and not to the `Session`: a service is usually created once (a singleton of a framework integration,
  configured from the application's properties), a session once per workflow.
- **Whole messages, not chunks.** Chunks are a detail of the transport: a reader usually needs the whole message (half
  of a JSON or protobuf document is of no use), so every method of the service works with whole messages, as the V2
  `TopicMessageQuery` does. This costs latency only for a message of several chunks, which `subscribe` delivers when
  its last chunk arrives; a message in one transaction — every message up to `maxChunkBytes` — is delivered without
  delay. Who needs the chunks as early as possible uses the mirror node client, which returns chunks with their
  `chunkInfo`; its subscription over gRPC is not specified yet.
- **A `TopicMessage` describes the whole message.** Only `topicId` and the payer are the same for every chunk;
  `message` is put together from the chunks. The sequence number and the consensus timestamp are those of the last
  chunk, as in `TopicMessage.ofMany` of the V2 Java SDK. Sequence numbers count every message of the topic, so the
  chunks of one message need not have consecutive numbers (another submitter may come in between); the sequence
  numbers of the other chunks are not kept. `TopicMessage.message` is `bytes`, as the message of the protocol and the
  parameter of `submitMessage`.
- **Where the consensus timestamp comes from is a setting.** `TopicMessageSubmitReceipt` has no consensus timestamp;
  the record has it (`TransactionRecordQuery`, a paid query), the mirror node too (free, after a delay). Which one fits
  is a trade-off of the application, so it is `TopicServiceConfig.consensusTimestampSource`, by default the mirror
  node, which the enterprise layer reads from anyway.
- **No maximum number of chunks.** The V2 SDKs stop at 20 chunks; that is a limit of the SDKs, not of the protocol,
  and V3 does not adopt it.

## API Schema

```
namespace enterprise.service.topic
requires {Page} from common
requires {Address, AccountId} from ledger
requires {Authority} from authority
requires {Session} from enterprise.service

@@finalType
Topic {
    @@immutable topicId: Address
    @@immutable @@nullable adminAuthority: Authority
    @@immutable @@nullable submitAuthority: Authority
    @@immutable createdTimestamp: zonedDateTime
    @@immutable memo: string
}

// The parameters of a new topic: everything that can be set when it is created. Nothing is required: without values
// the topic is public and cannot be changed.
@@finalType
TopicCreateParams {
    // Allows to update and delete the topic; without it the topic cannot be changed. It must sign the creation.
    @@immutable @@nullable adminAuthority: Authority
    // Allows to submit messages; without it anybody can submit messages.
    @@immutable @@nullable submitAuthority: Authority
    @@immutable @@nullable @@configuredByNetwork(100, "hedera.transaction.maxMemoUtf8Bytes") topicMemo: string
    // The renewal period applied when the expiration approaches; the network default if absent.
    @@immutable @@nullable autoRenewPeriod: seconds
    // The account that pays for the renewal; it must sign the creation.
    @@immutable @@nullable autoRenewAccount: AccountId
}

// The changes of a topic: every value that is set replaces the current one, every value that is absent stays as it
// is. Requires the admin authority of the topic; a topic without one can only be extended (expirationTime).
@@finalType
TopicUpdateParams {
    // The new admin authority; the old and the new one must sign.
    @@immutable @@nullable adminAuthority: Authority
    // The new submit authority.
    @@immutable @@nullable submitAuthority: Authority
    @@immutable @@nullable @@configuredByNetwork(100, "hedera.transaction.maxMemoUtf8Bytes") topicMemo: string
    // A later expiration time; it cannot be earlier than the current one.
    @@immutable @@nullable expirationTime: zonedDateTime
    @@immutable @@nullable autoRenewPeriod: seconds
    // The new account that pays for the renewal; it must sign.
    @@immutable @@nullable autoRenewAccount: AccountId
}

// The limits of a subscription to a topic. Nothing is required: without values the subscription delivers every new
// message until it is cancelled.
@@finalType
TopicSubscriptionParams {
    // Deliver the messages from this point in time on; the moment of subscribing if absent.
    @@immutable @@nullable startTime: zonedDateTime
    // Deliver the messages before this point in time, then end; no end if absent.
    @@immutable @@nullable endTime: zonedDateTime
    // End after this number of messages; no limit if absent.
    @@immutable @@nullable @@min(1) limit: int64
}

// A message of a topic. For a message submitted in several chunks, the sequence number and the consensus timestamp are
// those of the last chunk.
@@finalType
TopicMessage {
    @@immutable consensusTimestamp: zonedDateTime                  // when the (last chunk of the) message reached consensus
    @@immutable message: bytes                                     // the message
    @@immutable payerAccountId: AccountId
    @@immutable sequenceNumber: int64                              // the place of the (last chunk of the) message in the topic
    @@immutable topicId: Address
}

TopicService {

    // Create a public topic (anyone may submit messages). An admin authority allows later updates and deletion.
    // The same as createTopic with TopicCreateParams that have only these values.
    @@throws(service-error) Topic createTopic()

    @@throws(service-error) Topic createTopic(@@configuredByNetwork(100, "hedera.transaction.maxMemoUtf8Bytes") memo: string)

    @@throws(service-error) Topic createTopic(adminAuthority: Authority, @@configuredByNetwork(100, "hedera.transaction.maxMemoUtf8Bytes") memo: string)

    // Create a topic with the given parameters: the general form of the methods above, for every option of a new
    // topic.
    @@throws(service-error) Topic createTopic(params: TopicCreateParams)
    
    @@throws(service-error) @@nullable Topic findById(topicId: Address)
    
    @@throws(service-error) Page<Topic> getAll()

    // Change a topic (requires the topic's admin authority)
    @@throws(service-error) void updateTopic(topicId: Address, params: TopicUpdateParams)

    // Delete a topic (requires the topic's admin authority)
    @@throws(service-error) void deleteTopic(topicId: Address)

    // Submit a message to a topic. A message longer than the service's maxChunkBytes is submitted in several
    // transactions, one chunk each; if one of them fails, the chunks submitted before it stay in the topic.
    @@throws(service-error) TopicMessage submitMessage(topicId: Address, @@minSize(1) message: bytes)
    
    @@throws(service-error) Page<TopicMessage> getMessages(topicId: Address)
    
    // The message with the given sequence number: a message in one transaction, or the last chunk of a message in
    // several chunks; null for any other number.
    @@throws(service-error) @@nullable TopicMessage getMessageBySequenceNumber(topicId: Address, sequenceNumber: int64)
    
    @@streaming TopicMessage subscribe(topicId: Address)

    // Subscribe to the messages of a topic within the limits of the params.
    @@streaming TopicMessage subscribe(topicId: Address, params: TopicSubscriptionParams)
}

// Where submitMessage takes the consensus timestamp of a submitted message from; a receipt does not carry it.
enum ConsensusTimestampSource {
    MIRROR_NODE, // the last chunk as the mirror node has it: free, but submitMessage waits until the mirror node has it
    RECORD       // the record of the last chunk from the consensus node: available at once, but a paid query
}

// The settings of a TopicService.
@@finalType
TopicServiceConfig {
    // The largest number of message bytes that one transaction carries; a longer message is submitted in chunks of
    // this size. The default is the limit of a Hiero consensus node; set it if the network has another limit.
    @@immutable @@default(1024) @@min(1) maxChunkBytes: int32

    // Where submitMessage takes the consensus timestamp of the submitted message from.
    @@immutable @@default(MIRROR_NODE) consensusTimestampSource: ConsensusTimestampSource
}

// Creates the service for the given session, with the default settings. With a framework integration the service is
// usually obtained via dependency injection instead.
@@static
TopicService createService(session: Session)

// Creates the service for the given session with the given settings.
@@static
TopicService createService(session: Session, config: TopicServiceConfig)
```

## Default Instances for Testing

```
// The parameters of a public topic that cannot be changed: no values.
instance TopicCreateParams = TopicCreateParams{}

// The default settings of the topic service.
instance TopicServiceConfig = TopicServiceConfig{}

// The changes of a topic that change nothing.
instance TopicUpdateParams = TopicUpdateParams{}

// A subscription without limits.
instance TopicSubscriptionParams = TopicSubscriptionParams{}
```

## Testing

Tests of `TopicCreateParams`, `TopicUpdateParams`, `TopicSubscriptionParams`, `Topic`, `TopicMessage` and
`TopicServiceConfig`. The methods of `TopicService` talk to the network and are
not unit-tested here. The length of a memo is limited by the network, not by the SDK (`@@configuredByNetwork`). Points in time
have millisecond precision, the precision every target language can hold.

```tests
// Source: this spec (TopicCreateParams: "Nothing is required: without values the topic is public and cannot be
// changed"); the Python SDK (topic_create_transaction_test.py, test_constructor_default_values: no admin and no submit
// key).
@@testId("topic-parameters-without-values-describe-a-public-topic-that-cannot-be-changed")
test "topic parameters without values describe a public topic that cannot be changed" {
    // when
    let params = DEFAULT(TopicCreateParams)

    // then
    assertNull(actual: params.adminAuthority)
    assertNull(actual: params.submitAuthority)
    assertNull(actual: params.topicMemo)
    assertNull(actual: params.autoRenewPeriod)
    assertNull(actual: params.autoRenewAccount)
}

// Source: the TopicCreateTransaction unit tests of the Java (TopicCreateTransactionTest), Go
// (topic_create_transaction_unit_test.go), C++ (TopicCreateTransactionUnitTests), Swift
// (TopicCreateTransactionUnitTests) and Python (topic_create_transaction_test.py, test_constructor) SDKs: every value
// that is set is read back unchanged. The auto-renew period is the one of the Java test (Duration.ofHours(24), which
// is exactly 86400 seconds).
@@testId("topic-parameters-keep-the-values-they-are-created-with")
test "topic parameters keep the values they are created with" {
    // given
    let authority = DEFAULT(Authority)
    let autoRenewAccount = DEFAULT(AccountId)
    let autoRenewPeriod = toSeconds(value: 86400)

    // when
    let params = TopicCreateParams{adminAuthority: authority, submitAuthority: authority, topicMemo: "memo",
            autoRenewPeriod: autoRenewPeriod, autoRenewAccount: autoRenewAccount}

    // then
    assertEquals(expected: authority, actual: params.adminAuthority)
    assertEquals(expected: authority, actual: params.submitAuthority)
    assertEquals(expected: "memo", actual: params.topicMemo)
    assertEquals(expected: autoRenewPeriod, actual: params.autoRenewPeriod)
    assertEquals(expected: autoRenewAccount, actual: params.autoRenewAccount)
}

// Source: this spec (@@configuredByNetwork(100) of topicMemo); HAPI limits a memo to 100 bytes, which ASCII text of 100
// characters is.
@@testId("a-topic-memo-of-100-characters-is-accepted")
test "a topic memo of 100 characters is accepted" {
    // given
    let memo = repeat(value: "a", count: 100)

    // when
    let params = TopicCreateParams{topicMemo: memo}

    // then
    assertEquals(expected: memo, actual: params.topicMemo)
}

// Source: hiero-enterprise-java (Topic, and the Mirror Node fixture topic.json of MirrorNodeJsonConverterTest: topic
// 0.0.1926 with an admin key, a submit key and the memo "1706816668096 Mirror node created test topic"). The created
// timestamp of the fixture has nanosecond precision, so the test uses some valid point in time instead.
@@testId("a-topic-keeps-the-values-it-is-created-with")
test "a topic keeps the values it is created with" {
    // given
    let topicId = Address{shard: 0, realm: 0, num: 1926, checksum: ""}
    let authority = DEFAULT(Authority)
    let createdTimestamp = DEFAULT(zonedDateTime)

    // when
    let topic = Topic{topicId: topicId, adminAuthority: authority, submitAuthority: authority,
            createdTimestamp: createdTimestamp, memo: "1706816668096 Mirror node created test topic"}

    // then
    assertEquals(expected: topicId, actual: topic.topicId)
    assertEquals(expected: authority, actual: topic.adminAuthority)
    assertEquals(expected: authority, actual: topic.submitAuthority)
    assertEquals(expected: createdTimestamp, actual: topic.createdTimestamp)
    assertEquals(expected: "1706816668096 Mirror node created test topic", actual: topic.memo)
}

// Source: this spec (Description: "A topic without a submit authority is public"; TopicCreateParams.adminAuthority:
// "without it the topic cannot be changed").
@@testId("a-topic-without-authorities-has-neither-an-admin-nor-a-submit-authority")
test "a topic without authorities has neither an admin nor a submit authority" {
    // when
    let topic = Topic{topicId: DEFAULT(Address), adminAuthority: null, submitAuthority: null,
            createdTimestamp: DEFAULT(zonedDateTime), memo: ""}

    // then
    assertNull(actual: topic.adminAuthority)
    assertNull(actual: topic.submitAuthority)
}

// Source: this spec (Topic is a value of its attributes); the points in time are the fixed timestamps of the Java
// SDK tests (TopicMessageTest: Instant.ofEpochSecond(1554158542), FileCreateTransactionTest:
// Instant.ofEpochSecond(1554158728); converted exactly to 2019-04-01T22:42:22Z and 2019-04-01T22:45:28Z).
@@testId("topics-created-at-different-times-are-not-equal")
test "topics created at different times are not equal" {
    // given
    let created = toZonedDateTime(text: "2019-04-01T22:42:22Z")
    let createdLater = toZonedDateTime(text: "2019-04-01T22:45:28Z")

    // when
    let topic = Topic{topicId: DEFAULT(Address), adminAuthority: null, submitAuthority: null,
            createdTimestamp: created, memo: "memo"}
    let sameTopic = Topic{topicId: DEFAULT(Address), adminAuthority: null, submitAuthority: null,
            createdTimestamp: created, memo: "memo"}
    let laterTopic = Topic{topicId: DEFAULT(Address), adminAuthority: null, submitAuthority: null,
            createdTimestamp: createdLater, memo: "memo"}

    // then
    assertEquals(expected: topic, actual: sameTopic)
    assertNotEquals(unexpected: topic, actual: laterTopic)
    assertTrue(condition: topic.createdTimestamp < laterTopic.createdTimestamp)
}

// Source: the Java SDK (TopicMessageTest, constructWithArgs: consensus timestamp Instant.ofEpochSecond(1554158542),
// converted exactly to 2019-04-01T22:42:22Z, sequence number 7, payer 0.0.1 of the transaction id); every value that
// is set is read back unchanged.
@@testId("a-topic-message-keeps-the-values-it-is-created-with")
test "a topic message keeps the values it is created with" {
    // given
    let consensusTimestamp = toZonedDateTime(text: "2019-04-01T22:42:22Z")
    let payer = AccountId{shard: 0, realm: 0, num: 1, checksum: ""}
    let topicId = DEFAULT(Address)

    // when
    let message = TopicMessage{consensusTimestamp: consensusTimestamp, message: utf8(text: "Hello, Hiero!"),
            payerAccountId: payer, sequenceNumber: 7, topicId: topicId}

    // then
    assertEquals(expected: consensusTimestamp, actual: message.consensusTimestamp)
    assertEquals(expected: utf8(text: "Hello, Hiero!"), actual: message.message)
    assertEquals(expected: payer, actual: message.payerAccountId)
    assertEquals(expected: 7, actual: message.sequenceNumber)
    assertEquals(expected: topicId, actual: message.topicId)
}

// Source: this spec (`rule:message-chunk-size`); the Hiero consensus node (ConsensusConfig:
// consensus.message.maxBytesAllowed, defaultValue = "1024") and the V2 SDKs (chunk size 1024 bytes).
@@testId("the-topic-service-submits-up-to-1024-message-bytes-per-transaction-by-default")
@@rule("message-chunk-size")
test "the topic service submits up to 1024 message bytes per transaction by default" {
    // when
    let config = TopicServiceConfig{}

    // then
    assertEquals(expected: 1024, actual: config.maxChunkBytes)
    assertEquals(expected: config, actual: DEFAULT(TopicServiceConfig))
}

// Source: this spec (`rule:submitted-message`: the mirror node is the default source of the consensus timestamp).
@@testId("the-topic-service-takes-the-consensus-timestamp-from-the-mirror-node-by-default")
@@rule("submitted-message")
test "the topic service takes the consensus timestamp from the mirror node by default" {
    // when / then
    assertEquals(expected: ConsensusTimestampSource.MIRROR_NODE, actual: TopicServiceConfig{}.consensusTimestampSource)
    assertEquals(expected: ConsensusTimestampSource.RECORD,
            actual: TopicServiceConfig{consensusTimestampSource: ConsensusTimestampSource.RECORD}.consensusTimestampSource)
}

// Source: this spec (`maxChunkBytes` is set for a network with another limit).
@@testId("the-topic-service-config-keeps-its-chunk-size")
test "the topic service config keeps its chunk size" {
    // when / then
    assertEquals(expected: 4096, actual: TopicServiceConfig{maxChunkBytes: 4096}.maxChunkBytes)
    assertEquals(expected: 1, actual: TopicServiceConfig{maxChunkBytes: 1}.maxChunkBytes)
}

// Source: this spec (a chunk carries at least one byte).
@@testId("a-chunk-size-below-1-is-rejected")
test "a chunk size below 1 is rejected" {
    // when / then
    @@expectThrows(invalid-argument-error)
    TopicServiceConfig{maxChunkBytes: 0}
    @@expectThrows(invalid-argument-error)
    TopicServiceConfig{maxChunkBytes: -1}
}

// Source: this spec (TopicUpdateParams: "every value that is absent stays as it is").
@@testId("topic-update-parameters-without-values-change-nothing")
test "topic update parameters without values change nothing" {
    // when
    let params = DEFAULT(TopicUpdateParams)

    // then
    assertNull(actual: params.adminAuthority)
    assertNull(actual: params.submitAuthority)
    assertNull(actual: params.topicMemo)
    assertNull(actual: params.expirationTime)
    assertNull(actual: params.autoRenewPeriod)
    assertNull(actual: params.autoRenewAccount)
}

// Source: the TopicUpdateTransaction unit tests of the Java (TopicUpdateTransactionTest) and Python
// (topic_update_transaction_test.py) SDKs: every value that is set is read back unchanged. The expiration time is
// the one of the topic tests above (Instant.ofEpochSecond(1554158542), converted exactly to 2019-04-01T22:42:22Z), the
// auto-renew period the one of the topic creation test (86400 seconds).
@@testId("topic-update-parameters-keep-the-values-they-are-created-with")
test "topic update parameters keep the values they are created with" {
    // given
    let authority = DEFAULT(Authority)
    let account = DEFAULT(AccountId)
    let expirationTime = toZonedDateTime(text: "2019-04-01T22:42:22Z")
    let autoRenewPeriod = toSeconds(value: 86400)

    // when
    let params = TopicUpdateParams{adminAuthority: authority, submitAuthority: authority, topicMemo: "memo",
            expirationTime: expirationTime, autoRenewPeriod: autoRenewPeriod, autoRenewAccount: account}

    // then
    assertEquals(expected: authority, actual: params.adminAuthority)
    assertEquals(expected: authority, actual: params.submitAuthority)
    assertEquals(expected: "memo", actual: params.topicMemo)
    assertEquals(expected: expirationTime, actual: params.expirationTime)
    assertEquals(expected: autoRenewPeriod, actual: params.autoRenewPeriod)
    assertEquals(expected: account, actual: params.autoRenewAccount)
}

// Source: this spec (TopicSubscriptionParams: "without values the subscription delivers every new message until it is
// cancelled"; `rule:subscription-window`).
@@testId("subscription-parameters-without-values-have-no-limits")
@@rule("subscription-window")
test "subscription parameters without values have no limits" {
    // when
    let params = DEFAULT(TopicSubscriptionParams)

    // then
    assertNull(actual: params.startTime)
    assertNull(actual: params.endTime)
    assertNull(actual: params.limit)
}

// Source: this spec (TopicSubscriptionParams is a value of its attributes; the V2 TopicMessageQuery has the same three
// limits: setStartTime, setEndTime, setLimit); the points in time are those of the topic tests above.
@@testId("subscription-parameters-keep-the-values-they-are-created-with")
test "subscription parameters keep the values they are created with" {
    // given
    let start = toZonedDateTime(text: "2019-04-01T22:42:22Z")
    let end = toZonedDateTime(text: "2019-04-01T22:45:28Z")

    // when
    let params = TopicSubscriptionParams{startTime: start, endTime: end, limit: 10}

    // then
    assertEquals(expected: start, actual: params.startTime)
    assertEquals(expected: end, actual: params.endTime)
    assertEquals(expected: 10, actual: params.limit)
}

// Source: this spec (@@min(1) of limit).
@@testId("a-subscription-limit-below-1-is-rejected")
test "a subscription limit below 1 is rejected" {
    // when / then
    @@expectThrows(invalid-argument-error)
    TopicSubscriptionParams{limit: 0}
}
```

## Questions & Comments

- The authorization-key fields/parameters here (`Topic.adminAuthority`, `Topic.submitAuthority`, and `createTopic(adminAuthority)`)
  accept the full `Authority` type, so multisig (m-of-n) and contract-controlled keys work at the enterprise layer
  too — not just single public keys. See [ADR-0004](../../docs/adr/0004-authority-authorization-sum-type.md) and
  [`authority.md`](../base/authority.md).
- Open option: simple single-key convenience overloads taking a `PublicKey` directly could be added later if the
  enterprise layer wants extra ergonomics for the common single-signer case.

- **`getAll` cannot be implemented.** The mirror-node `TopicRepository` has no find-all (see
  [`mirror-node-topic.md`](../mirror-node-client/mirror-node-topic.md)), so the Java implementation fails for it.
  Should `getAll` stay in the API once there is no Mirror Node endpoint that lists topics?

- **Custom fees are missing (HIP-991).** `TopicCreateParams` and `TopicUpdateParams` have no custom fees, fee schedule
  authority or fee-exempt authorities, and `submitMessage` no custom fee limits. They are blocked on the write-side
  custom-fee model of the consensus node client; add them when it exists. `Topic` could already carry the fees that the
  Mirror Node reports (`mirrornode.topic`).
- **An end time before the start time.** `TopicSubscriptionParams` accepts an `endTime` before its `startTime`, which
  yields an empty subscription. Should the SDK reject it with `invalid-argument-error` (the meta-language has no
  annotation that compares two fields)? — open

- **How long does `subscribe` wait for the missing chunks of a message?** A message can stay incomplete for good:
  `submitMessage` stops at the first chunk that fails, and the chunks before it stay in the topic. `subscribe` never
  delivers such a message, but it must not keep its chunks forever. After which time (or how many later messages) is
  an incomplete message dropped — a fixed rule, or a further value of `TopicServiceConfig`? — open

- **`getMessages` has to read beyond a page of the mirror node.** A message whose chunks are spread over two pages of
  the mirror node needs the chunks of the previous page. Is a page of `getMessages` allowed to hold fewer messages than
  the page size of the mirror node, and how far back does it read for the first chunks? — open
