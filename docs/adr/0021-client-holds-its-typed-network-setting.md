# ADR-0021: A `HieroClient` is an abstraction that holds its typed `NetworkSetting`

**Status:** Accepted
**Date:** 2026-12-16

## Context

### A client cannot reach its network

`HieroClient` is a concrete type with three immutable fields: `operatorAccount`, `network: Network<$$Unit>` and
`executionSettings` [1]. It is created by `createClient(networkSettings: NetworkSetting, operatorAccount: Account)` [2],
but the `NetworkSetting` is not kept: `Network` carries only an id, a name and the unit of the native token [3], no
consensus node. The consensus nodes are only in the `NetworkSetting` [4]. A client therefore has no place to take the
target nodes of a request from, and no place to keep a connection to them. The spec records this as an open question
[5].

The Java implementation bridges the gap with a process-wide registry: `ClientRuntime` maps each `HieroClient` to the
nodes of its setting, a gRPC channel per node and an executor [6], and `ClientFactory` registers every new client there
[7]. Nine classes of `impl` look a client up in this registry [8]. Because `HieroClient` is generated as a Java
`record` [9], the registry is keyed by the value of the client: two clients with the same operator, network and
execution settings are equal, share one entry, and the second registration replaces the first [6].

### Values of the network are needed by the consensus node client

ADR-0020 decides that values the client uses are read from the network setting with `NetworkSetting.valueOf` [10].
The consensus node client uses such values itself (the valid duration of a transaction), so it needs the setting of the
client.

### The unit of the native token is never known statically

`HieroClient` has a type parameter `$$Unit` [1], but `NetworkSetting.network` is `Network<ANY>` [4] and
`createClient` returns `HieroClient<ANY>` [2]; the Java implementation returns `HieroClient<?>` [7]. The specs use the
client only as `HieroClient<ANY>` (11 places) and `HieroClient<?>` (one place) [11]. The unit of a client has never been
known to a caller; the spec asks whether the factory should be generic [12].

## Decision

**`HieroClient` holds the `NetworkSetting` it was created from, typed with the unit of its native token, and it is an
abstraction.**

- `NetworkSetting<$$Unit extends NativeTokenUnit>` becomes generic, with `network: Network<$$Unit>`.
  `HederaNetworkSetting` is a `NetworkSetting<HbarUnit>`.
- `HieroClient<$$Unit extends NativeTokenUnit>` becomes an `abstraction` with `operatorAccount`,
  `networkSetting: NetworkSetting<$$Unit>` and `executionSettings`. The field `network` is removed; the network of a
  client is `client.networkSetting.network`.
- `createClient` becomes generic: `HieroClient<$$Unit> createClient<$$Unit>(networkSettings: NetworkSetting<$$Unit>, …)`.
  Static functions may declare type parameters without restriction [13].
- Every call of `createClient` returns an instance of its own. Two clients are never the same client because their
  values are equal.
- Where an implementation keeps the connections, node health and executors of a client is an implementation detail.
- The namespaces `hedera` and `solo` get factories of their typed settings (for example a `HederaNetworkSetting` of
  mainnet), so that `createClient` infers the unit. They get no factory of a client: `hedera` and `solo` are in the
  module `base`, on which `consensus-node-client` depends [14], so a client factory there would be a cycle between the
  two modules. The registry `getNetworkSetting(identifier)` [15] returns `NetworkSetting<ANY>`.

**Rejected alternatives:**

- **`Network` holds its `NetworkSetting`.** `Network` is in `ledger`, `NetworkSetting` in `ledger.config`, which imports
  `ledger` [4], so this is an import cycle. `Network` is a small value that identifies a network, used for example by
  the checksum of an entity id [16]; it should not carry nodes.
- **Keep `network` beside `networkSetting`.** The same information twice, with an invariant
  (`network == networkSetting.network`) that every implementation has to keep.
- **Keep `HieroClient` a value and add the field.** The nodes would be reachable, but the connection state still needs
  a key; with value equality, equal clients keep sharing it, as the registry shows today.
- **Remove `$$Unit` from `HieroClient`.** Nothing uses it today, but making `NetworkSetting` generic lets the unit reach
  the caller for the first time at little cost.

## Consequences

### Positive

- A client reaches its consensus nodes, its mirror nodes and the values of its network through its own API; the
  registry of `impl` is no longer needed as a bridge.
- The consensus node client can read network values with `valueOf` (ADR-0020).
- A client created from a typed setting knows the unit of its native token, e.g. `HieroClient<HbarUnit>`.
- A client has an identity, which is the natural key of its connection state.

### Negative

- `HieroClient` is no longer a value: it cannot be compared or used as a map key by its content, and a test cannot
  build one with a literal; it is obtained from `createClient` only.
- `NetworkSetting` gets a type parameter, which every use must state or wildcard (`NetworkSetting<ANY>`), including
  `createSession` of the enterprise layer and the registry.
- Through the registry, the main way of obtaining a setting by identifier, the unit stays unknown (`ANY`).
- `impl` has to change: `HieroClient` (record → interface and implementation), `ClientFactory`, and the nine classes
  that use `ClientRuntime`.

### Follow-ups

- Change `client.md` (`HieroClient`, `createClient`, the test `a-client-is-bound-to-the-network-of-its-network-setting`,
  the two open questions), `ledger-config.md`, `hedera.md`, `solo.md`, and every `HieroClient<ANY>` / `NetworkSetting`
  use; regenerate the class diagrams.
- Remove spec problem 1 from `CLAUDE.md` and carry the change over to `sdk-java/impl`.
- The release of the connection state is decided in ADR-0022.
- Revisit if a typed way to a setting by identifier is needed.

---

**References:**

1. `spec/consensus-node-client/client.md:549-551` — `HieroClient<$$Unit extends NativeTokenUnit>` with
   `network: Network<$$Unit>`.
2. `spec/consensus-node-client/client.md:563,567` — `@@static HieroClient<ANY> createClient(networkSettings: NetworkSetting, …)`.
3. `spec/base/ledger.md:262` — `Network<$$Unit extends NativeTokenUnit>` with `id`, `name`, `nativeTokenUnit`.
4. `spec/base/ledger-config.md:84-86` — `NetworkSetting` with `network: Network<ANY>` and the consensus and mirror
   nodes; `namespace ledger.config` imports `Network` from `ledger` (`ledger-config.md:81`).
5. `spec/consensus-node-client/client.md:953` — open question "A `HieroClient` cannot reach its network".
6. `sdk-java/impl/org.hiero.consensus.node.client/src/main/java/org/hiero/consensusnode/client/internal/ClientRuntime.java:45,65-66`
   — `Map<HieroClient<?>, ClientRuntime> BY_CLIENT`, `register` puts the runtime of a client.
7. `sdk-java/impl/org.hiero.consensus.node.client/src/main/java/org/hiero/consensusnode/client/ClientFactory.java:18,27,34-35`
   — returns `HieroClient<?>`, builds it from `networkSettings.network()` and registers it.
8. `grep -rln ClientRuntime sdk-java/impl --include=*.java` (excluding `target`): 9 files, 2026-12-16.
9. `sdk-java/impl/org.hiero.consensus.node.client/src/main/java/org/hiero/consensusnode/client/HieroClient.java:12` —
   `public record HieroClient<Unit extends NativeTokenUnit>(…)`.
10. [ADR-0020](0020-values-configured-by-the-network.md), Decision — `valueOf(property)` of `NetworkSetting`.
11. `grep -rho "HieroClient<[^>]*>" spec`: 11 × `HieroClient<ANY>`, 1 × `HieroClient<?>`, 2026-12-16.
12. `spec/consensus-node-client/client.md:964` — open question "`ClientFactory.createClient` returns `HieroClient<?>`".
13. `guidelines/api-guideline.md:406` — "`@@static` methods and namespace-level functions may declare type parameters
    without further restrictions."
14. `spec/dependencies.md` — module graph: `consensus-node-client` → `base`; `hedera` and `solo` are in `base`.
15. `spec/base/ledger-config.md:134` — `@@static NetworkSetting getNetworkSetting(identifier: string)`.
16. `spec/base/ledger.md` — `rule:entity-id-checksum`: the checksum is computed with the `id` of the `Network`.
