# ADR-0020: Values configured by the network: limits are only documented, used values are typed property keys

**Status:** Accepted
**Date:** 2026-12-15

## Context

### V3 is a client for any Hiero network

A V3 client talks to Hedera mainnet and testnet, a local Solo network or a private network; each is a
`NetworkSetting` [1]. The software of a node makes many values configurable:

- The consensus node defines its configuration as 43 records with 336 properties annotated `@NetworkProperty` [2]. A
  network property has the same value on every node of a network.
- A mirror node and a block node have settings of their own, for example the maximum page size of the REST API [3]
  and the maximum message size of a block stream [4]. These are settings of the **operator** of the node, not of the
  network, so two mirror nodes of the same network can differ.

A client cannot rely on the defaults alone, because any network may change them.

### Two kinds of values

**Limits the client only passes values against.** Examples are the length of a memo
(`hedera.transaction.maxMemoUtf8Bytes`, default 100 [2]) and the number of NFTs per mint. If a value is too large, the
network rejects the transaction with its own status. The V2-style specs fixed such limits as validation annotations
(`@@maxBytes(100)`, `@@maxSize(10)`). That caused two problems:

- A client that checks a fixed limit rejects values that a network with a higher limit accepts.
- On a read model the check is plainly wrong: `TokenInfo.name` carried `@@maxBytes(100)`, so the SDK would fail on a
  valid answer from a network with a longer limit.

On 2026-12-10 these annotations were replaced by `@@configuredByNetwork(default[, "setting"])` [5]. The specs now carry
79 such declarations [6]:

- 49 of them name one of 15 consensus node properties.
- The other 30 are the `limit` parameter of the mirror node queries, which all stand for the single setting
  `hiero.mirror.rest.response.limit.max` without naming it [7].

**Values the client uses itself.** These must fit the network:

| Value in V3 | Where | Network value and default |
|---|---|---|
| chunk size of topic messages, 1024 | `TopicServiceConfig.maxChunkBytes` [8] | `consensus.message.maxBytesAllowed`, 1024 [2] |
| default valid duration, 120 s | `rule:default-valid-duration` [9] | `hedera.transaction.minValidDuration` / `maxValidDuration`, 15 s / 180 s [2] |
| default gas, 5,000,000 | `SmartContractServiceConfig.defaultGas` [10] | `contracts.maxGasPerTransaction`, 15,000,000 [2] |
| chunk size of file contents | not specified [11] | `hedera.transaction.maxBytes`, 6144 for the whole transaction [2] |
| largest message from a block node, 256 MiB | `rule:block-node-message-size` [12] | `server.maxMessageSizeBytes`, 131,072,000 [4] |

These values appear in two places today, and neither fits other networks. A fixed rule leaves no place for another
value. A config of the service, such as `TopicServiceConfig`, has to be set by every application on every network
that differs, and nothing ties it to the network setting of the client.

### How the nodes organise their configuration

All three node types name a value by a string key with dots:

- The consensus node uses names such as `consensus.message.maxBytesAllowed` [2].
- The mirror node uses Spring properties such as `hiero.mirror.rest.response.limit.max` [3].
- The block node uses keys such as `server.maxMessageSizeBytes` [4].

The set of values grows with the software. The block node discovers its configuration types per plugin through
`ServiceLoader` [13]. The consensus node lists its types in one class, `ServicesConfigExtension` [14]. Of the 336
consensus node properties, a client depends on about two dozen: the 15 limits the specs name and the values of the
table above.

### Reading the values at runtime

The consensus node puts the system file `0.0.121` on top of the defaults of its code, as a further configuration
source [15]. The file holds a protobuf `ServicesConfigurationList` of `Setting{name, value}` [16].

A client could read it, but it would get only the values that differ from the defaults. It would still have to know
the defaults of the node version. The mirror node and the block node offer no such source: their network and status
endpoints return no configuration [3][17].

## Decision

**Limits are documented, never checked.** A limit that a network or a node operator configures is declared with
`@@configuredByNetwork(default[, "setting"])`. It is never declared as `@@max`, `@@maxLength`, `@@maxBytes` or
`@@maxSize`.

- The SDK does not check such a limit, not even when the network setting knows its value. The network is the
  authority on its own limits, and its status says what was wrong.
- Every SDK documents the limit and its default.
- Only limits of the protocol or of a data format stay validation annotations: key and hash sizes, ports, the ABI, and
  lower bounds such as `@@min(1)`.
- Naming the setting stays optional. It may later be added to every declaration. From then on it is mandatory for new
  declarations, checked by a validator rule.

**Values the client uses are typed property keys.** A value the client uses itself, and that has to fit the network,
is declared as a constant `NetworkProperty<$$T>`. The constant holds the name of the node's property and its default.

- The key is declared by the namespace that uses the value. A topic chunk key belongs to the topic service, a page
  size key to the mirror node client. A custom service registered through the SPI brings its own keys.
- The name is exactly the key of the node software, the same string `@@configuredByNetwork` names.
- `NetworkSetting` holds the values of its network for consensus node properties as typed key/value pairs and answers
  them with `@@finalMethod $$T valueOf<$$T>(property: NetworkProperty<$$T>)`, a form ADR-0006 allows. A setting that
  holds no value for a key returns the key's default.
- Values of a mirror node or a block node belong to its entry, `MirrorNode` or `BlockNode` in `ledger`. Each entry
  answers `valueOf` for its own keys, because two nodes of one network can be configured differently.

**A value at the use overrides the network.** Where a value is used, the SDK takes the first value that is present:

1. an explicit value at the use: a field of the transaction or a config of the service, such as
   `TopicServiceConfig`;
2. the value of the network setting, or of the node entry for a mirror or block node;
3. the default of the key.

The configs of today stay. Their fields become overrides without a default of their own.

**Rejected alternatives:**

- **One flat type of values at `NetworkSetting`.** It grows with every property the client ever needs, and it mixes
  consensus, mirror and block node values. A custom service cannot add its own values. Mirror and block node values
  do not belong to the network at all.
- **One typed settings type per node type** (`ConsensusNodeSettings`, `MirrorNodeSettings`, `BlockNodeSettings`).
  This puts the values in the right place, but every type still grows with every property. `ConsensusNodeSettings`
  would become the meeting point of all services, including the enterprise layer, and custom services would stay
  locked out.
- **Values only at the use** (the state before this ADR). Every application would have to know and set what differs
  per network, for every service it uses. The low-level API would have no place for a value such as the valid
  duration.
- **Read the values from the network at runtime.** The file `0.0.121` holds only overrides; reading it is a paid
  query; and the mirror node and the block node publish nothing [15][3][17]. This is deferred, not rejected for
  good. Because a key is the property name, values read from `0.0.121` would fit `valueOf` without a new type.
- **Check limits against the network setting's value.** A network setting can be outdated, while the network always
  answers correctly. A second check in the client adds a second source of truth.

## Consequences

### Positive

- One application can run against different networks with one network setting per network, instead of a set of
  service configs per network.
- The API does not grow with every new property. A namespace adds a constant, and custom services can do the same.
- Mirror and block node values live where they apply, per node.
- No SDK rejects a value that the network would accept, and no read model fails on a valid answer.
- The key space is the one of the nodes. This keeps the door open to reading `0.0.121` later, and the same names appear
  in the API documentation of the limits.

### Negative

- The values inside a network setting are less strongly typed than fields would be. The pairs are typed when they are
  added, but the setting has to find a pair by the name of the key and return it as `$$T`.
- The keys are spread over the namespaces that use them. No single type lists everything a client depends on.
- A network setting has to be kept up to date when a network changes a value. The defaults of the keys have to follow
  the node software.
- More is checked by the network and less by the SDK. The caller learns of a value above a limit only from the
  network's status, after the transaction is sent.
- The Java generator cannot yet generate a constant of a generic type built from a type literal: `MESSAGE_MAX_BYTES:
  NetworkProperty<int32> = NetworkProperty{…}` validates, but the generator defers it [18].

### Follow-ups

- Add `NetworkProperty<$$T>` and the typed key/value pair to `ledger`, and `valueOf` plus the values to
  `NetworkSetting`, `MirrorNode` and `BlockNode`. The type goes in `ledger` because `MirrorNode` and `BlockNode` live
  there.
- Teach the generators to generate a constant of a generic type: they must substitute the type argument in the
  literal.
- Migrate the values of the table in *Context*:
  - `TopicServiceConfig.maxChunkBytes` and `SmartContractServiceConfig.defaultGas` become overrides of keys.
  - `rule:default-valid-duration` reads its bounds through keys.
  - The enterprise `FileService` gets a key for its chunk size.
- Name the setting `hiero.mirror.rest.response.limit.max` on the 30 mirror node `limit` parameters. Then decide
  whether naming the setting becomes mandatory.
- **Revisit** when a network publishes its effective values in a stable form, or when reading `0.0.121` together
  with the defaults of the node version becomes cheap enough. Then a network setting may fill its values at runtime.

---

**References:**

1. `spec/base/ledger-config.md:53` — `NetworkSetting`.
2. `hiero-ledger/hiero-consensus-node` at `e3920b70`, `hedera-node/hedera-config/src/main/java/com/hedera/node/config/data/`:
   - `ConsensusConfig.java:10` — `message.maxBytesAllowed` = 1024
   - `HederaConfig.java:44,53,56,59` — `transaction.maxBytes` = 6144, `maxMemoUtf8Bytes` = 100,
     `maxValidDuration` = 180, `minValidDuration` = 15
   - `ContractsConfig.java:33-34` — `maxGasPerTransaction` = 15000000

   Counts by `grep -c` over `data/*.java`: 43 `@ConfigData`, 336 `@NetworkProperty`. Accessed 2026-12-15.
3. `hiero-ledger/hiero-mirror-node` v0.168.0, `docs/configuration.md:645-646` (`hiero.mirror.rest.response.limit.default` 25,
   `.max` 100). The `/api/v1/network/*` endpoints return no configuration (`rest/api/v1/openapi.yml`). Accessed 2026-12-15.
4. `hiero-ledger/hiero-block-node` at `8969cd5c`, `block-node/app-config/.../ServerConfig.java:40`
   (`server.maxMessageSizeBytes` = 131072000). Accessed 2026-12-15.
5. `guidelines/api-guideline.md:559-574` — `@@configuredByNetwork`.
6. Counted on 2026-12-15 over `spec/`: declarations carrying `@@configuredByNetwork` (79), of them with a setting (49,
   15 distinct names).
7. e.g. `spec/mirror-node-client/mirror-node-account.md:226`.
8. `spec/enterprise/service-topic.md:158-161`.
9. `spec/consensus-node-client/transactions.md:127`.
10. `spec/enterprise/service-contract.md:129-131`.
11. `spec/enterprise/service-file.md:5-7` — the service splits contents into chunks; no size is given.
12. `spec/block-node-client/block-node.md:35`.
13. `hiero-ledger/hiero-block-node` at `8969cd5c`, `block-node/app/.../BlockNodeApp.java:181`
    (`autoDiscoverExtensions()`). Accessed 2026-12-15.
14. `hiero-ledger/hiero-consensus-node` at `e3920b70`, `hedera-node/hedera-app/.../config/ServicesConfigExtension.java`.
    Accessed 2026-12-15.
15. Same repository, `hedera-node/hedera-app/src/main/java/com/hedera/node/app/config/ConfigProviderImpl.java:110-147`:
    `update` adds the file as a `SettingsConfigSource` with ordinal 101 on top of the defaults. Accessed 2026-12-15.
16. Same repository, `hapi/hedera-protobuf-java-api/src/main/proto/services/basic_types.proto:2378-2406`
    (`ServicesConfigurationList`, `Setting`). Accessed 2026-12-15.
17. `hiero-ledger/hiero-block-node` at `8969cd5c`, `protobuf-sources/src/main/proto/block-node/api/node_service.proto:170`
    (`ServerStatusResponse` holds only block numbers). Accessed 2026-12-15.
18. Run on 2026-12-15: a spec with `constant MESSAGE_MAX_BYTES: NetworkProperty<int32> = NetworkProperty{name: …,
    defaultValue: 1024}` validates without findings; `generate --language=java` defers it ("Type '$$T = 1024' has no
    Java mapping yet").
