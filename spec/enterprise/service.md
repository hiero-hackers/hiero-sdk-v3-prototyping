# Service API

## Description

The enterprise service layer sits on top of the low-level consensus node and Mirror Node APIs and makes common tasks
easy to perform and to integrate into enterprise applications and frameworks. Every concrete service
(`AccountService`, `AllowanceService`, `StakingService`, `FungibleTokenService`, `NftService`, `AirdropService`,
`TopicService`, `FileService`, `SmartContractService`, `ScheduleService`, `BatchService`) is created from a
`Session`.

A `Session` bundles what all services of one workflow share:

1. **Network configuration** — the `NetworkSetting` describing the target ledger and any tunables.
2. **Operator credentials** — the `Account` used to pay for and sign transactions; its `TransactionSigner` holds the
   key in memory or reaches a key outside the process (HSM, KMS, wallet).
3. **Read-your-writes consistency across services** — every successful write executed through a service of the
   session advances a *high-water-mark* (the consensus timestamp of the receipt). Before any service of the same
   session reads from the Mirror Node, it waits until the Mirror Node has data at or beyond that high-water-mark. So
   within one session, `nftService.transferNft(...)` followed by `accountService.findById(...)` reflects the balance
   change, even though the two calls hit different back-ends with different propagation delays. The wait cannot be
   disabled; use the low-level APIs directly if you need raw throughput without this guarantee.

Streaming operations such as `TopicService.subscribe(topicId)` are live subscriptions and do not wait; every other
Mirror Node read does. A session that never writes never waits. Sessions are independent of each other: a write in one
session never blocks a read in another. A `Session` is thread-safe and can be used concurrently from any number of
threads or asynchronous tasks.

Use one `Session` per **workflow** — the logical unit a write and its follow-up reads belong to, such as an HTTP
request, a batch-job iteration or a processed message — not one per process. Sharing a single session across a whole
server would make unrelated workflows wait for each other. Framework integrations bind the session to the matching
scope (for example request scope) so that injected services just work. Consistency across process boundaries is not
supported yet.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class Session {
        <<abstraction>>
        +awaitConsistency() void
    }
```

## Design Notes

The service layer is a layer on top of the classical SDK functionalities (that exist in V2 and V3). The idea is to
make it easier to use the SDK and to allow a better integration in enterprise applications. Every concrete service is
constructed from a `Session` defined in this namespace.

### Conventions of the services

The services follow the same shape, so that a new one fits in:

- **Construction.** A service is created by `createService(session)`; a service with settings also has
  `createService(session, config)` with a `@@finalType` `…ServiceConfig` (`TopicServiceConfig`,
  `SmartContractServiceConfig`, `AirdropServiceConfig`). A setting belongs to the service, not to the session, because
  a framework integration creates a service once and a session per workflow.
- **Synchronous methods.** Every method blocks until the transaction has reached consensus or the read has returned,
  and reports every failure as `service-error`. Only live subscriptions are `@@streaming`.
- **Parameters.** The general form of a create or update method takes an immutable `…CreateParams` or `…UpdateParams`
  object (every field `@@nullable` for an update: absent means unchanged); a few overloads cover the common cases.
- **The operator signs.** Every transaction is paid for and signed by the operator of the session only (see the open
  item below). Methods that move assets of another account do so through an allowance (`AllowanceService`).
- **Reads come from the Mirror Node** and return its types (`mirrornode.*`), paginated as `Page<$$T>`.
- **Transactions of the consensus node client** are accepted where the service is about arbitrary transactions
  (`ScheduleService`, `BatchService`); everywhere else the service builds them.
- **Behaviour every SDK must implement identically** (splitting into chunks, defaults, several transactions per call)
  is a `rule:` of the service's description.

### Why the session must span all services

The high-water-mark is a **global ledger property**, not per service type. A `SmartContractService.callContractFunction`
can change HBAR balances, NFT ownership, token supply, and topic state in a single transaction. Splitting the
consistency scope per service type would let a follow-up `accountService.findById` see a stale state right after the
contract call. Putting every service of a workflow into the same session is therefore the only correct granularity.

### Opt-out

The service layer offers **no toggle to disable the wait**. Applications that need raw throughput should go directly
to the lower-level `mirrornode.*` and `consensusnode.*` APIs, which expose the same operations without the
consistency guarantee.

### Scoping in framework integrations

The correct lifetime of a `Session` is **one workflow**, not one process. A workflow is whatever logical unit a write
and its follow-up reads belong to: a single HTTP request, a single batch-job iteration, a single scheduled task run,
a single message processed by a worker. Sharing one `Session` across the whole server is wrong — it would couple
unrelated workflows (user A's write would block user B's reads) and undermine the isolation property documented
above.

How that maps to common framework integrations:

- **Spring (servlet stack):** `Session` becomes a `@RequestScope` bean (with `ScopedProxyMode.TARGET_CLASS`). The
  concrete `*Service` beans stay singletons and hold the scoped-proxy, so developers can `@Autowired` services into
  any controller or service bean without thinking about lifecycle. Inside the request, every service sees the same
  underlying session instance.
- **Spring (reactive / WebFlux):** request-scope is not thread-bound, so the session lives in the Reactor
  `ContextView` instead. The adapter is responsible for putting a fresh `Session` into the context at the start of
  the exchange and for forwarding it across `flatMap` boundaries.
- **Kotlin coroutines / structured concurrency:** the session is a `CoroutineContext.Element` propagated by the
  language's own context-propagation rules.
- **Non-HTTP workloads (`@Scheduled`, `@Async`, Spring Batch, Kafka listeners, CLI tools):** there is no built-in
  scope. Either define a custom scope (`@JobScope`, `@StepScope`, thread-bound scope) or create and close a session
  manually around the unit of work (`try`/`with`/`use`).
- **Plain SDK usage / scripts / tests:** one `Session` per logical operation, created via `createSession(...)` and
  discarded afterwards.

A framework adapter is therefore responsible for two things:

1. Picking the right scope abstraction (request, exchange, job, message, …) and binding `Session` to it.
2. Hiding the scope from the developer so that `@Autowired NftService` (or its language-equivalent) "just works".

### Threading

`Session` is `@@threadSafe`: the high-water-mark is monotonically advanced (newer timestamps win) and can be read and
advanced concurrently from any number of threads or asynchronous tasks.

### Distributed workflows (multiple processes)

When one workflow spans multiple processes — e.g. service A submits a transaction and synchronously calls service B
which then queries the Mirror Node — the high-water-mark must travel with the call. Today this is not supported and
must be solved at a higher layer (e.g. by sleeping, by waiting on an event, or by always going through service A for
reads). A future iteration of `Session` is expected to add an opaque consistency-token export/import pair so that an
HTTP/gRPC interceptor (analogous to W3C Trace Context propagation) can forward the token across process boundaries.
See the open question below.

## API Schema

```
namespace enterprise.service
requires {NetworkSetting} from ledger.config
requires {Account} from consensusnode.client

@@threadSafe
abstraction Session {

    // Waits until the Mirror Node has caught up to the session's high-water-mark, i.e. until it reflects
    // all writes executed through this session. Returns immediately if no write has been executed yet.
    // Throws if the Mirror Node does not catch up within the session's timeout.
    @@async @@throws(service-error) void awaitConsistency()
}

// Creates a session that pays for and signs every transaction with the operator account.
@@static Session createSession(networkSettings: NetworkSetting<ANY>, operatorAccount: Account)
```

## Questions & Comments

- **Cross-process consistency-token propagation.** Should `Session` expose `exportConsistencyToken(): @@nullable
  string` and `importConsistencyToken(token: string)` so that a framework adapter can forward the high-water-mark
  across HTTP/gRPC boundaries via a header (e.g. `X-Hiero-Consistency`)? The token would be opaque so the
  underlying representation (currently just a `zonedDateTime`) can evolve. Out of scope for the first iteration but
  required as soon as workflows span multiple processes — see "Distributed workflows" above.
- Should `awaitConsistency()` accept an explicit timeout override per call, or only be configured at session
  creation? Currently the wait/timeout policy is an implementation detail of the session.
- Is `service-error` enough on `awaitConsistency()`, or do we want a distinct `consistency-timeout-error` so callers
  can branch on it? Today the surrounding services already throw `service-error` for everything, so introducing a
  new id would only pay off if applications regularly need to recover from this specific failure mode.

- **Receipts carry no consensus timestamp, so the high-water-mark cannot be one.** The description defines the
  high-water-mark as "the consensus timestamp of the receipt", but a HAPI `TransactionReceipt` has no consensus
  timestamp (only the record has one, and fetching it costs a paid query per write). The Java implementation instead
  remembers the transaction ids of the session's writes, and `awaitConsistency()` polls the Mirror Node until it knows
  all of them. Should the spec describe the high-water-mark in these terms (which also changes what an exported
  consistency token would contain), or should a write fetch the record to obtain the timestamp?

- **Services can only sign with the operator.** The service methods take `Authority` values, never private keys, so
  the only key a service can sign with is the one of the session's operator account. Every
  operation that needs another signature therefore fails on the network unless that authority is the operator's key:
  `updateAccountAuthority` (needs the old and the new key), `deleteAccount` of another account, transfers from an
  account other than the operator, and tokens or NFT types with a non-operator treasury or supply authority (mint,
  burn). The Java implementation signs with the operator only; the `oldAuthority` parameter of
  `updateAccountAuthority` is unused. Should these methods take additional signers (keys or a `TransactionSigner`),
  or should the services be documented as operator-only?

- **`createService(session)` needs more from a `Session` than `awaitConsistency()`.** To execute transactions and read
  from the Mirror Node, a service needs the network setting, the operator account, the signer and a way to advance the
  high-water-mark — none of which `Session` exposes. The Java implementation therefore accepts only sessions created by
  `createSession(...)` and rejects any other implementation of `Session`. This conflicts with the framework
  integration described above, where a service holds a scoped proxy of the session (e.g. Spring's
  `ScopedProxyMode.TARGET_CLASS`, which works only if the proxy can stand in for the real session). Should `Session`
  expose what a service needs (perhaps through an SPI), or should services be created per session by the adapter?
