# Client API

This section defines the client API.

## Description

A `HieroClient` is your entry point to a Hiero network. It represents a connection to one concrete network and an
operator `Account` — the account that pays for and signs the requests you send. Create a client once with
`createClient(...)` from a `NetworkSetting` and an operator account, and reuse it for all queries and transactions.
The client keeps its `NetworkSetting`: its consensus nodes, its mirror nodes and the values of its network. A client
created from a typed setting knows the unit of the native token of its network, e.g. `HieroClient<HbarUnit>` for a
Hedera setting.

Every call of `createClient(...)` returns a client of its own, with its own connections to the nodes; two clients are
never the same because they were created with equal values. Close a client with `close()` when you no longer need it:

`rule:closed-client` `close()` releases the connections and threads of the client. After it, every request sent
through the client fails with a `client-closed-error`; `close()` of a closed client has no effect.

Everything you send to the network — queries as well as packed transactions — is a `Submittable`. Call
`submit(client)` to hand it to the network and receive its typed result asynchronously.

### How a request is executed

A request is sent in one or more **attempts**. Each attempt goes to one consensus node and ends in an
`AttemptOutcome`: the node accepted the request, it was not reachable or did not answer in time, it was busy or
throttled the request, it was the wrong node, the answer is not ready yet (a receipt before consensus), or it rejected
the request. Which outcome an answer of the network has is fixed and the same in every SDK.

What happens after an attempt that did not succeed is decided by three exchangeable parts, which the client holds in
its `ExecutionSettings`:

- the **`RetryPolicy`** decides whether to try again — on the same node or on another one — and how long to wait
  before, or to give up;
- the **`NodeSelector`** picks the node for an attempt and keeps track of nodes that failed, so that they are avoided
  for a while by all requests of the client;
- the **`attemptTimeout`** bounds the time a single attempt may take.

`ExecutionSettings.createDefault()` gives the behavior of the SDK; `ExecutionSettings.createDefault(maxAttempts,
attemptTimeout)` the same with your own number of attempts and attempt timeout. Implement `RetryPolicy` or `NodeSelector` to use your own strategy, and
add an `AttemptListener` to log or measure every attempt. A single request can override the retry policy and the
attempt timeout of the client. When the retry policy gives up, `submit(client)` fails with
`attempts-exhausted-error`. An answer with a status code that the SDK cannot name fails the request at once with
`unknown-status-error` (see `TransactionStatusSupport`), and creating a client fails with `status-conflict-error` if
two registered status supports name the same code, and with `request-type-conflict-error` if two registered request
type supports do.

A transaction is packed for a fixed set of consensus nodes, so its attempts only go to these nodes.

### The outcome of an attempt

`rule:attempt-outcome` Every SDK classifies the answer of a node in the same way:

| `AttemptOutcome` | Answer of the node |
|---|---|
| `SUCCESS` | precheck `OK`; for a receipt or record a status other than `UNKNOWN` and `OK` |
| `NODE_UNAVAILABLE` | transport failure `CONNECTION`, `OVERLOADED` or `INTERRUPTED` |
| `NODE_TIMEOUT` | transport failure `TIMEOUT` |
| `NODE_BUSY` | precheck `BUSY`, `PLATFORM_TRANSACTION_NOT_CREATED`, `PLATFORM_NOT_ACTIVE` |
| `WRONG_NODE` | precheck `INVALID_NODE_ACCOUNT` |
| `PENDING` | a receipt or record that is not available yet: precheck `UNKNOWN`, `RECEIPT_NOT_FOUND` or `RECORD_NOT_FOUND`, receipt status `UNKNOWN` or `OK` |
| `REJECTED` | every other status, and the transport failure `PROTOCOL` |

`DUPLICATE_TRANSACTION`, for example, is `REJECTED`. The result of a transport failure is classified by its kind, which
the SDK derives from the error of its transport.

### The default execution

`ExecutionSettings.createDefault(maxAttempts, attemptTimeout)` executes every request by the following rules;
`ExecutionSettings.createDefault()` is the same with 10 attempts and an attempt timeout of 10 seconds. Every SDK
implements them exactly. Except for the choice among equally suitable nodes, which is random, the execution is
deterministic: the same answers of the network lead to the same decisions and the same waits.

**Candidates.** The nodes the attempts of a request may go to:

1. `rule:candidates-of-a-packed-transaction` a packed transaction: the nodes it was packed for;
2. `rule:candidates-of-a-receipt-of-a-node` a `TransactionReceiptQuery` whose `nodeAccountId` is set, and the receipt
   and record queries of a `Response` whose `nodeAccountId` is set: that node alone;
3. `rule:candidates-of-every-other-request` every other request: all consensus nodes of the network of the client.

**Attempts.**

4. `rule:every-attempt-counts` A request is sent in attempts, numbered from 1. Every attempt counts towards
   `maxAttempts`, whatever its outcome; this includes every attempt that asks again for a receipt or record that is not
   available yet.
5. `rule:attempt-duration` An attempt starts when the SDK begins to send the request to its node, including establishing
   the connection. It ends when the complete answer has arrived, when the transport fails, or when `attemptTimeout` has
   elapsed since its start, whichever comes first. An attempt that ends by the timeout has the result `TransportFailure`
   with the kind `TIMEOUT`.
6. `rule:after-an-attempt` The answer of an attempt is classified into an `AttemptOutcome` as described in "The outcome
   of an attempt". After that, in this order:
   1. the node selector is told about the attempt (`NodeSelector.attemptCompleted`);
   2. every `AttemptListener` is told about it, in the order of `listeners`. An error raised by a listener is
      ignored: it neither changes nor ends the request;
   3. if the outcome is `SUCCESS`, the request is complete. Otherwise the retry policy decides (see **Retry policy**).

**Retry policy.**

7. `rule:retry-decision` The decision depends on the outcome of the last attempt:

   | Outcome of the last attempt | Decision |
   |---|---|
   | `NODE_UNAVAILABLE`, `NODE_TIMEOUT`, `NODE_BUSY`, `WRONG_NODE` | try again on another node (`RetryOnOtherNode`) |
   | `PENDING` | try again on the same node (`RetryOnSameNode`) |
   | `REJECTED` | give up (`GiveUp`) |

8. `rule:give-up-after-max-attempts` When the last attempt is attempt number `maxAttempts`, the policy gives up,
   whatever the outcome.
9. `rule:wait-between-attempts` Before attempt n + 1 the SDK waits min(250 ms × 2^(n − 1), 8 s): 250 ms before the
   second attempt, then 500 ms, 1 s, 2 s, 4 s, and 8 s before every further attempt. The wait starts when attempt n
   ends. There is no random share.
10. `rule:request-duration` A request therefore takes at most `maxAttempts` × `attemptTimeout` plus the waits between
    its attempts; with 10 attempts the waits add up to 39.75 s.

**Node selection.**

11. `rule:node-failures-in-a-row` The node selector keeps, for every node, the number k of its attempts in a row with
    the outcome `NODE_UNAVAILABLE`, `NODE_TIMEOUT` or `WRONG_NODE`, starting at 0. This state is shared by all requests
    of the client.
12. `rule:node-avoidance` After an attempt with one of these three outcomes, k of its node grows by 1, and the node is
    avoided until min(8 s × 2^(k − 1), 1 h) after the end of the attempt: 8 s after the first such attempt, then 16 s,
    32 s and so on, at most 1 hour. After an attempt with any other outcome, k of its node is 0 again and the node is no
    longer avoided.
13. `rule:node-choice` For the first attempt, and after a decision to try again on another node, the node is chosen
    among the candidates; after such a decision without the node of the last attempt, unless it is the only candidate.
    The choice is uniformly random among the candidates that are not avoided at that moment. When every candidate is
    avoided, it is the candidate whose avoidance ends first; when several end at the same time, uniformly random among
    them.
14. `rule:same-node-retry` After a decision to try again on the same node, the attempt goes to the node of the last
    attempt, also when that node is avoided; no node is chosen.

**Paid queries.**

15. `rule:cost-of-a-paid-query` Before a paid query is sent, the SDK asks for its cost in a request of its own, which
    follows the same rules.
16. `rule:payment-of-a-paid-query` Every attempt of a paid query carries a payment to its node. An attempt on the same
    node as the attempt before it sends the same payment again; an attempt on another node gets a new payment to that
    node.

**Giving up.**

17. `rule:attempts-exhausted` When the retry policy gives up, `submit(client)` fails with `attempts-exhausted-error`.
    The error describes the outcome and the result of the last attempt.
18. `rule:unknown-status` When an answer carries a status code that no registered `TransactionStatusSupport` names (the
    SDK registers the one of `BasicTransactionStatus` itself), `submit(client)` fails with `unknown-status-error`; there
    is no further attempt.

An `Account` is an account id together with the `TransactionSigner` that signs for it. For a key held in memory,
create it with `Account.of(accountId, privateKey)`. If the key lives elsewhere (for example in an HSM, a cloud KMS or
a remote signing service), create the `Account` with your own `TransactionSigner`; the operator account, a payer and
every further signer are then handled the same way.

### External signing

A `TransactionSigner` signs transactions with a key the SDK does not hold — a cloud KMS (AWS KMS, Google Cloud KMS,
Azure Key Vault), HashiCorp Vault transit, a PKCS#11 HSM, or a hardware wallet. Signing with such a key is I/O, so
`signTransaction` is asynchronous. One key contributes one signature per target node, so the SDK calls the signer once
per `NodeBody`.

Every `TransactionSigner` follows this contract:

- `rule:signer-input` `body.bytes` is the serialized `TransactionBody` addressed to `body.node`, exactly as returned by
  `PackedTransaction.signableBodies()`. The signer signs these bytes and nothing else.
- `rule:signer-digest` The signer applies the digest of its key algorithm itself: Ed25519 signs the raw body bytes;
  ECDSA secp256k1 signs the Keccak-256 digest of the body bytes. A backend that cannot compute Keccak-256 (no cloud
  KMS offers it) receives the 32-byte digest computed locally by the signer.
- `rule:signer-signature-encoding` `NodeSignature.signature` is 64 bytes for both algorithms. For ECDSA secp256k1 it
  is `r || s` (32 bytes each, big-endian) with `s` in the lower half of the curve order; a DER-encoded or high-`s`
  signature returned by a backend is converted by the signer.
- `rule:signer-identity` `NodeSignature.node` is `body.node`, and `NodeSignature.publicKey` is the signer's
  `publicKey`.
- `rule:signer-concurrency` The SDK may call `signTransaction` concurrently for the bodies of different target nodes.

The signer for a key held in memory, `TransactionSigner.of(privateKey)`, follows the same contract:

- `rule:private-key-signer` Its `publicKey` is `privateKey.createPublicKey()`, and it signs with
  `privateKey.sign(body.bytes)`. Two signers created from equal private keys are equal.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class Account {
        +accountId: AccountId
        +signer: TransactionSigner
        +of(accountId: AccountId, privateKey: PrivateKey) Account$
    }

    class NodeBody {
        +node: AccountId
        +bytes: bytes
    }

    class NodeSignature {
        +node: AccountId
        +publicKey: PublicKey
        +signature: bytes
    }

    class TransactionSigner {
        <<abstraction>>
        +publicKey: PublicKey
        +signTransaction(body: NodeBody) NodeSignature
        +of(privateKey: PrivateKey) TransactionSigner$
    }

    class Submittable~Result~ {
        <<abstraction>>
        +retryPolicy: RetryPolicy?
        +attemptTimeout: duration?
        +submit(client: HieroClient~ANY~) Result
    }

    class AttemptOutcome {
        <<enumeration>>
        SUCCESS
        NODE_UNAVAILABLE
        NODE_TIMEOUT
        NODE_BUSY
        WRONG_NODE
        PENDING
        REJECTED
    }

    class AttemptResult {
        <<sealed>>
    }

    class NodeAnswer {
        +status: TransactionStatus
    }

    class TransportFailureKind {
        <<enumeration>>
        CONNECTION
        TIMEOUT
        OVERLOADED
        INTERRUPTED
        PROTOCOL
    }

    class TransportFailure {
        +kind: TransportFailureKind
        +message: string
    }

    class Attempt {
        +number: int32
        +node: ConsensusNode
        +result: AttemptResult
        +outcome: AttemptOutcome
        +duration: duration
    }

    class RetryDecision {
        <<sealed>>
    }

    class RetryOnSameNode {
        +delay: duration
    }

    class RetryOnOtherNode {
        +delay: duration
    }

    class GiveUp

    class RetryContext {
        +request: Submittable~ANY~
        +attempts: list~Attempt~
        +elapsed: duration
    }

    class RetryPolicy {
        <<abstraction>>
        +decide(context: RetryContext) RetryDecision
    }

    class NodeSelector {
        <<abstraction>>
        +select(candidates: list~ConsensusNode~, attempts: list~Attempt~) ConsensusNode
        +attemptCompleted(attempt: Attempt) void
    }

    class AttemptListener {
        <<abstraction>>
        +attemptCompleted(request: Submittable~ANY~, attempt: Attempt) void
    }

    class ExecutionSettings {
        +retryPolicy: RetryPolicy
        +nodeSelector: NodeSelector
        +attemptTimeout: duration
        +listeners: list~AttemptListener~
        +createDefault() ExecutionSettings$
        +createDefault(maxAttempts: int32, attemptTimeout: duration) ExecutionSettings$
    }

    class HieroClient~Unit~ {
        <<abstraction>>
        +operatorAccount: Account
        +networkSetting: NetworkSetting~Unit~
        +executionSettings: ExecutionSettings
        +close() void
    }

    AttemptResult <|-- NodeAnswer
    AttemptResult <|-- TransportFailure
    RetryDecision <|-- RetryOnSameNode
    RetryDecision <|-- RetryOnOtherNode
    RetryDecision <|-- GiveUp
    Account --> TransactionSigner : signer
    Submittable --> RetryPolicy : retryPolicy
    TransportFailure --> TransportFailureKind : kind
    Attempt --> AttemptResult : result
    Attempt --> AttemptOutcome : outcome
    RetryContext --> Submittable : request
    RetryContext --> Attempt : attempts
    ExecutionSettings --> RetryPolicy : retryPolicy
    ExecutionSettings --> NodeSelector : nodeSelector
    ExecutionSettings --> AttemptListener : listeners
    HieroClient --> Account : operatorAccount
    HieroClient --> ExecutionSettings : executionSettings
```

## Design Notes

- **Classification and decision are separate.** The SDK classifies every attempt into an `AttemptOutcome`, and that
  classification is normative; only the reaction to it is exchangeable. A custom `RetryPolicy` can still look at the
  raw `AttemptResult` (the status of the node, or the kind of the transport failure). The current Hiero SDKs differ in
  exactly this point: the same answer (`BUSY`, a gRPC deadline, `PLATFORM_TRANSACTION_NOT_CREATED`) is retried on the
  same node, on another node or not at all depending on the SDK, and none of them lets a caller replace the strategy.
- **Throttling is `NODE_BUSY`.** The protocol has no precheck status for throttling of its own: a node that throttles
  a request answers `BUSY` ("If API is throttled out", `response_code.proto`), so a throttled request is retried on
  another node like a busy one. `THROTTLED_AT_CONSENSUS` is a final status of a receipt: the transaction was executed
  and failed, and whether to send a new one is up to the caller.
- **Transport failures are transport neutral.** `TransportFailureKind` does not name gRPC codes, so that another
  transport only needs its own mapping. For gRPC:

  | gRPC | `TransportFailureKind` |
  |---|---|
  | `UNAVAILABLE`, no connection | `CONNECTION` |
  | `DEADLINE_EXCEEDED`, the attempt timeout elapsed | `TIMEOUT` |
  | `RESOURCE_EXHAUSTED` | `OVERLOADED` |
  | `INTERNAL` with an `RST_STREAM` reset, `CANCELLED` by the server | `INTERRUPTED` |
  | an answer that cannot be read, every other code | `PROTOCOL` |

- **`RetryPolicy` is stateless, `NodeSelector` is not.** A policy decides from the attempts of one request
  (`RetryContext`), so a request can bring its own. The health of the nodes is shared by all requests of a client and
  lives in the `NodeSelector`, which therefore exists once per client. `RetryContext` is a type of its own so that it
  can grow (e.g. by a retry hint of the network, as proposed by HIP-1383) without changing the signature of `decide`.
- **No overall timeout setting.** The default policy is bounded by the number of attempts and the attempt timeout, so
  its longest duration follows from the two values a caller sets. A policy that needs a total time can give up based
  on `RetryContext.elapsed`.
- **An account signs through a `TransactionSigner`.** `Account` holds a signer, not a `PrivateKey`, so that a key in a
  KMS or an HSM is used exactly like a key in memory and there is only one signing path
  ([ADR-0018](../../docs/adr/0018-account-signs-through-a-transaction-signer.md)). An `Account` is an account id
  together with one way to sign for it, so its equality includes the signer: the holders of an account with a
  threshold authority are different `Account`s with the same id. The signer of `TransactionSigner.of(privateKey)` is
  no public type, because its public key is derived from the private key and a constructor taking both could receive
  keys that do not match.
- **Language-specific execution means.** The sentence in the documentation of `ExecutionSettings` invites a language
  to add its own means of running asynchronous work (in Java an `Executor`); the language guides describe it.

## API Schema

```
namespace consensusnode.client
requires {AccountId, ConsensusNode} from ledger
requires {NetworkSetting} from ledger.config
requires {PrivateKey, PublicKey} from keys
requires {NativeTokenUnit} from nativeToken
requires {TransactionStatus} from consensusnode.status

// An account that pays for and signs requests: an account id together with the signer that signs for it. An account
// whose authority needs several keys is signed for by several `Account`s with the same id and different signers.
Account {
    @@immutable accountId: AccountId // the id of the account
    @@immutable signer: TransactionSigner // signs for the account

    // Creates an account that signs with the given private key held in memory; the same as
    // `Account{accountId, TransactionSigner.of(privateKey)}`.
    @@static Account of(accountId: AccountId, privateKey: PrivateKey)
}

// A serialized TransactionBody for one target consensus node: the exact bytes a signer must sign. The bytes differ
// per node because each body carries the account of its target node.
NodeBody {
    @@immutable node: AccountId
    @@immutable bytes: bytes
}

// A signature of a transaction for one specific consensus node.
type NodeSignature {
      @@immutable node: AccountId       // the consensus node's fee account
      @@immutable publicKey: PublicKey  // the public key that verifies the signature
      @@immutable signature: bytes      // the 64-byte signature over the transaction bytes (see "External signing")
}

// Signs transactions for an account. Use `TransactionSigner.of(privateKey)` for a key held in memory, and implement it
// to sign with a key that is not, for example in a cloud KMS, an HSM or a remote signing service; see "External
// signing" for the contract.
abstraction TransactionSigner {

  @@immutable publicKey: PublicKey // the public key that verifies every signature of this signer

  // Signs the TransactionBody addressed to body.node. Called once per target node, possibly concurrently for
  // different nodes.
  @@threadSafe
  @@async NodeSignature signTransaction(body: NodeBody)

  // Creates a signer for the given private key held in memory. Its public key is derived from the private key; two
  // signers of equal private keys are equal.
  @@static TransactionSigner of(privateKey: PrivateKey)
}

// Common base for anything that is sent to the consensus node network and produces a typed result — both
// queries (`Query`) and packed transactions (`PackedTransaction`). It is sent in attempts as the `ExecutionSettings`
// of the client define; the retry policy and the attempt timeout can be overridden for this request.
abstraction Submittable<$$Result> {

    @@nullable retryPolicy: RetryPolicy    // the retry policy for this request; if absent, the one of the client is used
    @@nullable attemptTimeout: duration    // the time one attempt may take; if absent, the one of the client is used

    // Sends this request to the network and returns the typed result asynchronously. Node selection, retries
    // and operation-specific protocol details (for example cost discovery and payment for a `PaidQuery`) are
    // handled transparently. Fails with `attempts-exhausted-error` when the retry policy gives up, with
    // `unknown-status-error` when a node answers with a status code that the SDK cannot name, and with
    // `client-closed-error` when the client is closed.
    @@async @@throws(attempts-exhausted-error, unknown-status-error, client-closed-error)
    $$Result submit(client: HieroClient<ANY>)
}

// How the SDK classifies the outcome of one attempt. The classification is the same in every SDK.
enum AttemptOutcome {
    SUCCESS,           // the node accepted the request, or the requested receipt or record is final
    NODE_UNAVAILABLE,  // the node could not be reached, refused further requests or broke off the answer
    NODE_TIMEOUT,      // the node did not answer within the attempt timeout
    NODE_BUSY,         // the node answered that it is busy, throttles the request, or is not ready to handle it
    WRONG_NODE,        // the node answered that the request is meant for another node
    PENDING,           // the requested receipt or record is not available yet
    REJECTED           // the node rejected the request, or its answer could not be read
}

// What one attempt got from the node: an answer or a transport failure.
@@sealed(NodeAnswer, TransportFailure)
abstraction AttemptResult {}

// The node answered: the status of its precheck, or the status of the requested receipt.
NodeAnswer extends AttemptResult {
    @@immutable status: TransactionStatus  // the status the node reported
}

// Why no answer of the node arrived, independent of the transport.
enum TransportFailureKind {
    CONNECTION,   // there is no connection to the node, or it broke down
    TIMEOUT,      // no answer arrived within the attempt timeout
    OVERLOADED,   // the connection refuses further requests because it is exhausted
    INTERRUPTED,  // the answer was broken off on the way
    PROTOCOL      // the answer could not be read
}

// The node did not answer.
TransportFailure extends AttemptResult {
    @@immutable kind: TransportFailureKind  // why no answer arrived
    @@immutable message: string             // a description for diagnosis and logs; not meant to be evaluated
}

// One attempt to send a request to a consensus node.
Attempt {
    @@immutable @@min(1) number: int32      // the number of the attempt within its request, 1 for the first one
    @@immutable node: ConsensusNode         // the node the attempt was sent to
    @@immutable result: AttemptResult       // what the attempt got from the node
    @@immutable outcome: AttemptOutcome     // how the SDK classifies the result
    @@immutable duration: duration          // the time the attempt took
}

// What happens after an attempt that did not succeed.
@@sealed(RetryOnSameNode, RetryOnOtherNode, GiveUp)
abstraction RetryDecision {}

// Try again on the node of the last attempt after the delay.
RetryOnSameNode extends RetryDecision {
    @@immutable delay: duration  // the time to wait before the next attempt
}

// Try again on another node after the delay. The `NodeSelector` picks the node among the candidates of the request
// other than the node of the last attempt; when there is no other candidate, the same node is used.
RetryOnOtherNode extends RetryDecision {
    @@immutable delay: duration  // the time to wait before the next attempt
}

// Do not try again: the request fails with `attempts-exhausted-error`.
GiveUp extends RetryDecision {}

// What a `RetryPolicy` knows when it decides.
RetryContext {
    @@immutable request: Submittable<ANY>  // the request, e.g. to tell a transaction from a query
    @@immutable attempts: list<Attempt>    // the attempts of the request so far, the last one at the end; never empty
    @@immutable elapsed: duration          // the time since the first attempt started
}

// Decides after every attempt that did not succeed whether and where the request is tried again. Implement it to
// use your own strategy. A policy is shared by all requests that use it and must not keep state of a request.
@@threadSafe
abstraction RetryPolicy {

    // The decision after the last attempt of the context, which did not succeed.
    RetryDecision decide(context: RetryContext)
}

// Picks the consensus node for an attempt and learns from the attempts of all requests of a client which nodes to
// avoid. Implement it to use your own strategy. One selector serves all requests of a client concurrently.
@@threadSafe
abstraction NodeSelector {

    // The node for the next attempt: one of the candidates, which are never empty. For a transaction the candidates
    // are the nodes it was packed for; `attempts` are the attempts of the request so far, empty for the first one.
    ConsensusNode select(candidates: list<ConsensusNode>, attempts: list<Attempt>)

    // Called after every attempt of every request of the client.
    void attemptCompleted(attempt: Attempt)
}

// Is told about every attempt, e.g. for logging and metrics; it cannot change the course of a request.
@@threadSafe
abstraction AttemptListener {

    // Called after every attempt of every request of the client.
    void attemptCompleted(request: Submittable<ANY>, attempt: Attempt)
}

// How a client executes requests: which node an attempt goes to, whether and when a failed attempt is repeated, how
// long a single attempt may take, and who is told about each attempt.
// A language that has its own means to run asynchronous work (an executor, a scheduler, a runtime handle) adds an
// attribute for it here, with a default, so that callers can choose where the work of the SDK runs.
@@finalType
ExecutionSettings {
    @@immutable retryPolicy: RetryPolicy                         // decides whether and where a request is tried again
    @@immutable nodeSelector: NodeSelector                       // picks the node of an attempt
    @@immutable attemptTimeout: duration                         // the time one attempt may take
    @@immutable @@default([]) listeners: list<AttemptListener>   // told about every attempt

    // The execution settings of the SDK: `createDefault(maxAttempts, attemptTimeout)` with 10 attempts and an attempt
    // timeout of 10 seconds. A request takes at most 10 attempts of 10 seconds each plus the waits between them
    // (39.75 seconds), about 2 minutes and 20 seconds.
    @@static ExecutionSettings createDefault()

    // The execution settings of the SDK with the given number of attempts and attempt timeout, and no listeners. They
    // execute a request as the section "The default execution" of this API describes: on another node after a node
    // failure, on the same node while a receipt is pending, giving up after a rejection or the last attempt;
    // waiting 250 ms before the second attempt, doubled up to 8 s; avoiding a failed node for 8 s, doubled
    // up to 1 hour. A request takes at most `maxAttempts` times `attemptTimeout` plus the waits between the attempts.
    @@static ExecutionSettings createDefault(@@min(1) maxAttempts: int32, @@min(1) attemptTimeout: duration)
}

// A connection to one network with one operator account; the entry point for all queries and transactions. Every
// createClient call returns a client of its own.
abstraction HieroClient<$$Unit extends NativeTokenUnit> {
    @@immutable operatorAccount: Account // the account that pays for and signs requests
    @@immutable networkSetting: NetworkSetting<$$Unit> // the network to connect to: its nodes and the values of the network
    @@immutable executionSettings: ExecutionSettings // how requests are executed; by default `ExecutionSettings.createDefault()`

    // Releases the connections and threads of the client; afterwards every request through it fails with
    // client-closed-error. Closing a closed client has no effect.
    void close()
}

// factory methods of `HieroClient` that should be added to the namespace in the best language dependent way

// Creates a client for the given network that uses the operator account to pay for and sign requests. Every
// createClient loads the registered status and request type supports first and fails if two of them name the same
// code.
@@throws(status-conflict-error, request-type-conflict-error)
@@static HieroClient<$$Unit> createClient<$$Unit extends NativeTokenUnit>(networkSettings: NetworkSetting<$$Unit>,
        operatorAccount: Account)
// Creates a client for the given network that uses the operator account to pay for and sign requests and the given
// settings to execute requests.
@@throws(status-conflict-error, request-type-conflict-error)
@@static HieroClient<$$Unit> createClient<$$Unit extends NativeTokenUnit>(networkSettings: NetworkSetting<$$Unit>,
        operatorAccount: Account, executionSettings: ExecutionSettings)
```

## Default Instances for Testing

```
// The operator account: the default account id, signed for with the default private key.
instance Account = Account.of(accountId: DEFAULT, privateKey: DEFAULT)

// A client for the default network with the default operator account.
instance HieroClient<ANY> = createClient(networkSettings: DEFAULT, operatorAccount: DEFAULT)

// The signer of the default private key, which is also the signer of the default operator account.
instance TransactionSigner = TransactionSigner.of(privateKey: DEFAULT)

// The execution settings of the SDK.
instance ExecutionSettings = ExecutionSettings.createDefault()
instance RetryPolicy = DEFAULT(ExecutionSettings).retryPolicy
instance NodeSelector = DEFAULT(ExecutionSettings).nodeSelector
```

## Examples

The following example shows how to create a `HieroClient` instance:

```
AccountId accountId = ...;
PrivateKey privateKey = ...;
Account operatorAccount = Account.of(accountId, privateKey);

NetworkSetting networkSettings = ...;

HieroClient client = HieroClient.createClient(networkSettings, operatorAccount);
```

The following example signs a transfer for an account whose key is held in a cloud KMS. For an ECDSA secp256k1 key, the
`TransactionSigner` implementation computes `keccak256(body.bytes)` locally, has the KMS sign that digest, and
converts the DER signature it gets back into the 64-byte low-`s` form (see _External signing_):

```
HieroClient client = ...;
TransactionSigner kmsSigner = ...;           // wraps an ECDSA secp256k1 key in a cloud KMS
AccountId treasury = ...;                    // an account whose key is kmsSigner.publicKey
AccountId recipient = ...;
list<AccountId> nodes = ...;                 // two target nodes

PackedTransaction<...> packed = new TransferTransaction()
    .hbarTransfers([
        new HbarTransfer(treasury,  NativeToken.of(-10, HBAR_UNIT)),
        new HbarTransfer(recipient, NativeToken.of(+10, HBAR_UNIT)),
    ])
    .sign(new Account(treasury, kmsSigner), nodes);   // asynchronous: two KMS calls, one per target node

packed.submit(client);
```

## Testing

Offline tests of client creation and of the signer of an account, written as given / when / then. Nothing is sent to a
network; connecting, node selection and retries need a network and are tested by the Hiero TCK. The comment above
each test names where the current SDKs test the same.

```tests
// Source: the Go SDK (TestUnitClientFromConfigWithOperator), the Python SDK (client_test.py,
// test_for_testnet_then_set_operator) and the C++ SDK (ClientUnitTests): a client keeps its operator.
@@testId("a-client-keeps-the-operator-account-it-was-created-with")
test "a client keeps the operator account it was created with" {
    // given
    let operator = DEFAULT(Account)

    // when
    let client = createClient(networkSettings: DEFAULT, operatorAccount: operator)

    // then
    assertEquals(expected: operator, actual: client.operatorAccount)
    assertEquals(expected: operator.accountId, actual: client.operatorAccount.accountId)
    assertEquals(expected: operator.signer, actual: client.operatorAccount.signer)
}

// Source: the Java SDK (ClientTest.forMainnet, forNameReturnsCorrectNetwork), the Go SDK (TestUnitClientFromConfig)
// and the Python SDK (client_test.py, test_factory_basic_setup): a client is bound to the network it was created for.
@@testId("a-client-is-bound-to-the-network-of-its-network-setting")
test "a client is bound to the network of its network setting" {
    // given
    let setting = DEFAULT(NetworkSetting)

    // when
    let client = createClient(networkSettings: setting, operatorAccount: DEFAULT)

    // then
    assertEquals(expected: setting, actual: client.networkSetting)
    assertEquals(expected: setting.network, actual: client.networkSetting.network)
}

// Source: this spec (`Account.of` signs with the given private key); the Java and JavaScript SDKs
// (Client.setOperator signs with the operator's private key) and the Go SDK (the operator's key signs).
@@testId("the-operator-account-signs-with-its-private-key")
@@rule("signer-identity", "signer-signature-encoding", "private-key-signer")
test "the operator account signs with its private key" {
    // given
    let client = createClient(networkSettings: DEFAULT, operatorAccount: DEFAULT)
    let node = AccountId.fromString(value: "0.0.3")
    let transactionBytes = utf8(text: "transaction body")

    // when
    let signature = client.operatorAccount.signer.signTransaction(body: NodeBody{node: node,
            bytes: transactionBytes})

    // then
    assertEquals(expected: node, actual: signature.node)
    assertEquals(expected: DEFAULT(PrivateKey).createPublicKey(), actual: signature.publicKey)
    assertEquals(expected: client.operatorAccount.signer.publicKey, actual: signature.publicKey)
    assertEquals(expected: 64, actual: length(value: signature.signature))
    assertTrue(condition: signature.publicKey.verify(message: transactionBytes, signature: signature.signature))
    assertFalse(condition: signature.publicKey.verify(message: utf8(text: "another body"),
            signature: signature.signature))
}

// Source: the Java and JavaScript SDKs (Client.setOperatorWith: an operator whose transactions are signed by a
// given signer instead of its private key). The key is the secp256k1 key of the tests of keys.md.
@@testId("an-account-created-with-a-signer-signs-with-that-signer")
@@rule("signer-identity", "signer-digest", "signer-signature-encoding", "private-key-signer")
test "an account created with a signer signs with that signer" {
    // given
    let signerKey = keys.createPrivateKey(algorithm: keys.KeyAlgorithm.ECDSA, encoding: keys.ByteImportEncoding.HEX,
            value: "8776c6b831a1b61ac10dac0304a2843de4716f54b1919bb91a2685d0fe3f3048")
    let signer = TransactionSigner.of(privateKey: signerKey)
    let transactionBytes = utf8(text: "transaction body")

    // when
    let operator = Account{accountId: AccountId.fromString(value: "0.0.1002"), signer: signer}
    let client = createClient(networkSettings: DEFAULT, operatorAccount: operator)
    let signature = client.operatorAccount.signer.signTransaction(body: NodeBody{
            node: AccountId.fromString(value: "0.0.3"), bytes: transactionBytes})

    // then
    assertEquals(expected: signer, actual: client.operatorAccount.signer)
    assertEquals(expected: signerKey.createPublicKey(), actual: signer.publicKey)
    assertEquals(expected: signerKey.createPublicKey(), actual: signature.publicKey)
    assertEquals(expected: 64, actual: length(value: signature.signature))
    assertTrue(condition: signature.publicKey.verify(message: transactionBytes, signature: signature.signature))
}

// Source: this spec (`rule:private-key-signer`: two signers of equal private keys are equal; the signer is part of
// the equality of an `Account`, so that the holders of a threshold authority stay different accounts).
@@testId("accounts-are-equal-if-their-id-and-their-signer-are-equal")
@@rule("private-key-signer")
test "accounts are equal if their id and their signer are equal" {
    // given
    let otherKey = keys.createPrivateKey(algorithm: keys.KeyAlgorithm.ECDSA, encoding: keys.ByteImportEncoding.HEX,
            value: "8776c6b831a1b61ac10dac0304a2843de4716f54b1919bb91a2685d0fe3f3048")

    // when
    let first = Account.of(accountId: DEFAULT, privateKey: DEFAULT)
    let again = Account.of(accountId: DEFAULT, privateKey: DEFAULT)
    let otherHolder = Account.of(accountId: DEFAULT, privateKey: otherKey)

    // then
    assertEquals(expected: TransactionSigner.of(privateKey: DEFAULT), actual: TransactionSigner.of(privateKey: DEFAULT))
    assertEquals(expected: first, actual: again)
    assertNotEquals(unexpected: first, actual: otherHolder)
}

// Source: this spec (`rule:retry-decision`): a node failure is retried on another node, a pending receipt on the
// same node, a rejection is not retried. The current SDKs differ here (see the Design Notes).
@@testId("the-default-retry-policy-decides-by-the-outcome-of-the-last-attempt")
@@rule("retry-decision")
test "the default retry policy decides by the outcome of the last attempt" {
    // given
    let policy = ExecutionSettings.createDefault().retryPolicy
    let request = consensusnode.queries.accounts.AccountBalanceQuery{accountId: DEFAULT, contractId: null}
    let failure: AttemptResult = TransportFailure{kind: TransportFailureKind.CONNECTION, message: "connection refused"}
    let firstWait = toDuration(text: "PT0.25S")
    let onOtherNode: RetryDecision = RetryOnOtherNode{delay: firstWait}
    let onSameNode: RetryDecision = RetryOnSameNode{delay: firstWait}
    let giveUp: RetryDecision = GiveUp{}

    for outcome in [AttemptOutcome.NODE_UNAVAILABLE, AttemptOutcome.NODE_TIMEOUT, AttemptOutcome.NODE_BUSY,
            AttemptOutcome.WRONG_NODE] {
        // when
        let decision = policy.decide(context: RetryContext{request: request, attempts: [Attempt{number: 1,
                node: DEFAULT, result: failure, outcome: outcome, duration: toDuration(text: "PT1S")}],
                elapsed: toDuration(text: "PT1S")})

        // then
        assertEquals(expected: onOtherNode, actual: decision)
    }

    // when
    let pending = policy.decide(context: RetryContext{request: request, attempts: [Attempt{number: 1, node: DEFAULT,
            result: NodeAnswer{status: consensusnode.status.BasicTransactionStatus.OK}, outcome: AttemptOutcome.PENDING,
            duration: toDuration(text: "PT1S")}], elapsed: toDuration(text: "PT1S")})
    let rejected = policy.decide(context: RetryContext{request: request, attempts: [Attempt{number: 1, node: DEFAULT,
            result: NodeAnswer{status: consensusnode.status.BasicTransactionStatus.INVALID_TRANSACTION}, outcome: AttemptOutcome.REJECTED,
            duration: toDuration(text: "PT1S")}], elapsed: toDuration(text: "PT1S")})

    // then
    assertEquals(expected: onSameNode, actual: pending)
    assertEquals(expected: giveUp, actual: rejected)
}

// Source: this spec (`rule:wait-between-attempts`, `rule:request-duration`): 250 ms before the second attempt,
// doubled up to 8 s, no random share; with 10 attempts the waits add up to 39.75 s.
@@testId("the-default-retry-policy-waits-250-ms-doubled-up-to-8-s")
@@rule("wait-between-attempts", "request-duration")
test "the default retry policy waits 250 ms doubled up to 8 s" {
    // given
    let policy = ExecutionSettings.createDefault().retryPolicy
    let request = consensusnode.queries.accounts.AccountBalanceQuery{accountId: DEFAULT, contractId: null}
    let busy: AttemptResult = NodeAnswer{status: consensusnode.status.BasicTransactionStatus.OK}
    let second = toDuration(text: "PT1S")
    let attempts: list<Attempt> = [Attempt{number: 1, node: DEFAULT, result: busy, outcome: AttemptOutcome.NODE_BUSY, duration: second},
            Attempt{number: 2, node: DEFAULT, result: busy, outcome: AttemptOutcome.NODE_BUSY, duration: second},
            Attempt{number: 3, node: DEFAULT, result: busy, outcome: AttemptOutcome.NODE_BUSY, duration: second},
            Attempt{number: 4, node: DEFAULT, result: busy, outcome: AttemptOutcome.NODE_BUSY, duration: second},
            Attempt{number: 5, node: DEFAULT, result: busy, outcome: AttemptOutcome.NODE_BUSY, duration: second},
            Attempt{number: 6, node: DEFAULT, result: busy, outcome: AttemptOutcome.NODE_BUSY, duration: second},
            Attempt{number: 7, node: DEFAULT, result: busy, outcome: AttemptOutcome.NODE_BUSY, duration: second},
            Attempt{number: 8, node: DEFAULT, result: busy, outcome: AttemptOutcome.NODE_BUSY, duration: second},
            Attempt{number: 9, node: DEFAULT, result: busy, outcome: AttemptOutcome.NODE_BUSY, duration: second}]
    let waits = [toDuration(text: "PT0.25S"), toDuration(text: "PT0.5S"), toDuration(text: "PT1S"),
            toDuration(text: "PT2S"), toDuration(text: "PT4S"), toDuration(text: "PT8S"), toDuration(text: "PT8S"),
            toDuration(text: "PT8S"), toDuration(text: "PT8S")]

    for n in range(start: 1, end: 10) {
        // when
        let decision = policy.decide(context: RetryContext{request: request,
                attempts: slice(value: attempts, start: 0, end: n), elapsed: second})

        // then: the wait before attempt n + 1
        let expected: RetryDecision = RetryOnOtherNode{delay: waits[n - 1]}
        assertEquals(expected: expected, actual: decision, message: toString(value: n))
    }
}

// Source: this spec (`rule:give-up-after-max-attempts`): after attempt number maxAttempts the policy gives up,
// whatever the outcome; 10 attempts by default.
@@testId("the-default-retry-policy-gives-up-after-the-last-attempt")
@@rule("give-up-after-max-attempts")
test "the default retry policy gives up after the last attempt" {
    // given
    let request = consensusnode.queries.accounts.AccountBalanceQuery{accountId: DEFAULT, contractId: null}
    let pending: AttemptResult = NodeAnswer{status: consensusnode.status.BasicTransactionStatus.OK}
    let second = toDuration(text: "PT1S")
    let onSameNode: RetryDecision = RetryOnSameNode{delay: toDuration(text: "PT0.5S")}
    let giveUp: RetryDecision = GiveUp{}
    let three = ExecutionSettings.createDefault(maxAttempts: 3, attemptTimeout: second).retryPolicy

    // when
    let afterSecond = three.decide(context: RetryContext{request: request, attempts: [
            Attempt{number: 1, node: DEFAULT, result: pending, outcome: AttemptOutcome.PENDING, duration: second},
            Attempt{number: 2, node: DEFAULT, result: pending, outcome: AttemptOutcome.PENDING, duration: second}],
            elapsed: second})
    let afterThird = three.decide(context: RetryContext{request: request, attempts: [
            Attempt{number: 1, node: DEFAULT, result: pending, outcome: AttemptOutcome.PENDING, duration: second},
            Attempt{number: 2, node: DEFAULT, result: pending, outcome: AttemptOutcome.PENDING, duration: second},
            Attempt{number: 3, node: DEFAULT, result: pending, outcome: AttemptOutcome.PENDING, duration: second}],
            elapsed: second})
    let afterTenth = ExecutionSettings.createDefault().retryPolicy.decide(context: RetryContext{request: request,
            attempts: [Attempt{number: 10, node: DEFAULT, result: pending, outcome: AttemptOutcome.NODE_BUSY,
            duration: second}], elapsed: second})

    // then
    assertEquals(expected: onSameNode, actual: afterSecond)
    assertEquals(expected: giveUp, actual: afterThird)
    assertEquals(expected: giveUp, actual: afterTenth)
}

// Source: this spec (`rule:node-avoidance`, `rule:node-choice`): after NODE_UNAVAILABLE, NODE_TIMEOUT or WRONG_NODE
// a node is avoided, so the choice among the candidates falls on the others. The choice among equal candidates is
// random, so it is repeated.
@@testId("the-default-node-selector-avoids-a-node-that-failed")
@@rule("node-avoidance", "node-choice")
test "the default node selector avoids a node that failed" {
    // given
    let a = DEFAULT(ConsensusNode)
    let b = ConsensusNode{ip: DEFAULT, port: 35212, account: AccountId.fromString(value: "0.0.4")}

    for outcome in [AttemptOutcome.NODE_UNAVAILABLE, AttemptOutcome.NODE_TIMEOUT, AttemptOutcome.WRONG_NODE] {
        // given
        let selector = ExecutionSettings.createDefault().nodeSelector

        // when
        selector.attemptCompleted(attempt: Attempt{number: 1, node: a,
                result: TransportFailure{kind: TransportFailureKind.CONNECTION, message: "failed"}, outcome: outcome,
                duration: toDuration(text: "PT1S")})

        // then
        for i in range(start: 0, end: 20) {
            assertEquals(expected: b, actual: selector.select(candidates: [a, b], attempts: []),
                    message: "choice " + toString(value: i))
        }
    }
}

// Source: this spec (`rule:node-failures-in-a-row`, `rule:node-avoidance`): only NODE_UNAVAILABLE, NODE_TIMEOUT and
// WRONG_NODE make a node avoided; a busy node is chosen like any other. (That a retry on another node leaves out the
// node of the last attempt is part of the execution, which passes the remaining candidates to the selector.)
@@testId("the-default-node-selector-does-not-avoid-a-busy-node")
@@rule("node-failures-in-a-row", "node-avoidance")
test "the default node selector does not avoid a busy node" {
    // given
    let selector = ExecutionSettings.createDefault().nodeSelector
    let a = DEFAULT(ConsensusNode)
    let b = ConsensusNode{ip: DEFAULT, port: 35212, account: AccountId.fromString(value: "0.0.4")}
    let second = toDuration(text: "PT1S")

    // when: a is busy, b cannot be reached
    selector.attemptCompleted(attempt: Attempt{number: 1, node: a,
            result: NodeAnswer{status: consensusnode.status.BasicTransactionStatus.OK},
            outcome: AttemptOutcome.NODE_BUSY, duration: second})
    selector.attemptCompleted(attempt: Attempt{number: 1, node: b,
            result: TransportFailure{kind: TransportFailureKind.CONNECTION, message: "failed"},
            outcome: AttemptOutcome.NODE_UNAVAILABLE, duration: second})

    // then
    for i in range(start: 0, end: 20) {
        assertEquals(expected: a, actual: selector.select(candidates: [a, b], attempts: []),
                message: "choice " + toString(value: i))
    }
}

// Source: this spec (`rule:node-avoidance`, `rule:node-choice`): every failure doubles the time a node is avoided
// (8 s, 16 s, ...); when every candidate is avoided, the one whose avoidance ends first is chosen; an attempt with
// another outcome ends the avoidance.
@@testId("the-default-node-selector-picks-the-node-whose-avoidance-ends-first")
@@rule("node-avoidance", "node-choice")
test "the default node selector picks the node whose avoidance ends first" {
    // given
    let selector = ExecutionSettings.createDefault().nodeSelector
    let a = DEFAULT(ConsensusNode)
    let b = ConsensusNode{ip: DEFAULT, port: 35212, account: AccountId.fromString(value: "0.0.4")}
    let failure: AttemptResult = TransportFailure{kind: TransportFailureKind.TIMEOUT, message: "timeout"}
    let second = toDuration(text: "PT1S")

    // when: a is avoided for 8 s, b for 16 s
    selector.attemptCompleted(attempt: Attempt{number: 1, node: a, result: failure,
            outcome: AttemptOutcome.NODE_TIMEOUT, duration: second})
    selector.attemptCompleted(attempt: Attempt{number: 1, node: b, result: failure,
            outcome: AttemptOutcome.NODE_TIMEOUT, duration: second})
    selector.attemptCompleted(attempt: Attempt{number: 2, node: b, result: failure,
            outcome: AttemptOutcome.NODE_TIMEOUT, duration: second})

    // then
    assertEquals(expected: a, actual: selector.select(candidates: [a, b], attempts: []))

    // when: a answers again, b still fails
    selector.attemptCompleted(attempt: Attempt{number: 1, node: a, result: NodeAnswer{status: consensusnode.status.BasicTransactionStatus.OK},
            outcome: AttemptOutcome.SUCCESS, duration: second})
    selector.attemptCompleted(attempt: Attempt{number: 1, node: a, result: failure,
            outcome: AttemptOutcome.NODE_TIMEOUT, duration: second})

    // then: a is avoided for 8 s again, not 16 s, so it still ends first
    assertEquals(expected: a, actual: selector.select(candidates: [a, b], attempts: []))
}
```

### Scenarios on a Solo network

The following scenarios need a network and are described as Given / When / Then scenarios on a local Solo network
(see [`guidelines/testing-guideline.md`](../../guidelines/testing-guideline.md) for the platform and the shared
*"`HieroClient` connected to a solo network with a funded operator account"* fixture). They use a *test signer*: a
`TransactionSigner` over an in-memory key that follows the *External signing* contract and records every `NodeBody` it
is asked to sign. It stands in for a KMS or HSM, which the Solo platform does not provide.

#### `client/external-signer-signs-as-payer`

- **Given** a `HieroClient` connected to a solo network with a funded operator account, a test signer over a new
  Ed25519 key, and an account created by the operator with the test signer's `publicKey` as its key and a balance of
  1 HBAR.
- **When** a `TransferTransaction` moving 1 tinybar from that account to the operator's account id is signed with
  `sign(Account{accountId, testSigner}, nodes)` for two target nodes and submitted.
- **Then** the receipt status is `SUCCESS`, the test signer was called exactly once per target node, and the recorded
  bodies equal the `signableBodies()` of the packed transaction.

#### `client/external-ecdsa-signer-signs-as-payer`

- **Given** the same setup as `client/external-signer-signs-as-payer`, but with a test signer over a new ECDSA
  secp256k1 key.
- **When** the same transfer is signed with `sign(Account{accountId, testSigner}, nodes)` and submitted.
- **Then** the receipt status is `SUCCESS`, and every `NodeSignature` produced by the test signer is 64 bytes and
  verifies with `publicKey.verify(body.bytes, signature)` against its node's body.


## Questions & Comments

- **Which error does `submit` raise for a rejected request?** `attempts-exhausted-error` is raised whenever the retry
  policy gives up, also after a `REJECTED` attempt (e.g. `INSUFFICIENT_PAYER_BALANCE`) that no policy would repeat.
  Callers need the status and the attempts in the error, but an error id cannot declare attributes in the
  meta-language. See the question on the status of a rejected transaction in `transactions.md`. — open
- **Retrying a transaction after `NODE_TIMEOUT`.** The node may have received the transaction although its answer did
  not arrive. The default policy sends it to another node, whose precheck may then answer `DUPLICATE_TRANSACTION`,
  which is classified `REJECTED` although the transaction may succeed. Should `DUPLICATE_TRANSACTION` after an earlier
  attempt of the same request count as `SUCCESS`? — open
- **The values of the defaults.** The default execution follows the majority of the current Hiero SDKs: 10 attempts,
  a wait from 250 ms to 8 s, 10 s per attempt, nodes avoided from 8 s to 1 h. None of these values is derived from
  measured answer times of the nodes; the current SDKs took them over from the Java SDK without a documented reason.
  Changing a value is not a change of the API, but of the specified behavior. — open, to be measured
- **A payment sent again.** `rule:payment-of-a-paid-query` sends the payment of a paid query again when the query is
  retried on the same node. If the earlier attempt timed out after the node had accepted the payment, the node answers
  `DUPLICATE_TRANSACTION` (the same question as for transactions above). — open
- **The address book after `WRONG_NODE`.** The current SDKs update their list of nodes when a node answers
  `INVALID_NODE_ACCOUNT`. Where V3 keeps its nodes is the first question above. — open
- **A replaceable clock.** Waiting between attempts makes tests of the execution slow. A clock in `ExecutionSettings`
  would let tests run without real waiting, in every language. — open
- **Errors of a `NodeSelector` or `RetryPolicy`.** What happens when a custom implementation fails or returns a node
  that is not a candidate is not specified. — open
- **Open points of the `TransactionSigner` contract.** The contract of *External signing* was validated with a library
  that implements this API on top of the V2 JavaScript SDK, with AWS KMS and HashiCorp Vault signers (ported from
  [hiero-remote-signer](https://github.com/Jexsie/hiero-remote-signer)). It surfaced these open points:
  - **Signing cost scales with the number of target nodes.** A remote signer makes one billed, rate-limited,
    audit-logged backend call per target node and key. Should `HieroClient` own node selection (callers of
    `pack(payer, nodes)` have no API to obtain `nodes`), and should `TransactionSigner` offer an optional batch method
    such as `@@async list<NodeSignature> signTransactions(bodies: list<NodeBody>)`? — open
  - **Lifecycle.** A PKCS#11 signer holds a session that must be closed. Should `TransactionSigner` be closeable, or is
    that left to implementations? — open
  - **Wire format.** Out-of-process signing ships `NodeBody` values to a signing service and `NodeSignature` values
    back, but neither has a defined serialization (unlike `PackedTransaction.toBytes()`), so every pipeline invents
    its own. — open
