# Migration to `NetworkProperty` (ADR-0020): Analysis

Status: **analysis** (2026-12-16), input for carrying out the follow-ups of
[ADR-0020](../adr/0020-values-configured-by-the-network.md). Nothing here is decided; §7 proposes an order of work and
§8 lists what has to be decided first.

ADR-0020 decided two things: limits of the network are only documented (`@@configuredByNetwork`), and values the
client uses itself are typed property keys (`NetworkProperty<$$T>`), answered by `NetworkSetting.valueOf` and
overridable at the use. The first part is done (95 declarations in the API schemas of `spec/` today, 79 when the ADR was written). The second part is not started:
`NetworkProperty` does not exist in `spec/`, and every value the client uses is still a rule or a config field with a
default of its own. Since the ADR, the enterprise layer has added two more such fields
(`AirdropServiceConfig.maxAirdropsPerTransaction`, `SmartContractServiceConfig.maxEthereumDataBytes`), and the
proposals for jumbo transactions and registered nodes need keys too — the longer the migration waits, the more there
is to migrate.

Method: inventory of `spec/`, `sdk-java/impl` and the consensus node configuration (v0.78.2), and an experiment — the
model of §3 was added to a scratch copy of `spec/` with one key (`MESSAGE_MAX_BYTES`) and two spec tests, validated,
and generated for all five languages; Java and Go were compiled.

## 1. Inventory: values the client uses

ADR-0020 lists five values. A closer look shows that they are not all of the same kind, and four more have appeared:

| # | Value today | Where | Node property (default) | Kind |
|---|---|---|---|---|
| 1 | topic chunk size 1024 | `TopicServiceConfig.maxChunkBytes`, `rule:message-chunk-size`; impl `DefaultTopicService:101` | `consensus.message.maxBytesAllowed` (1024) | **direct**: the value is the property |
| 2 | airdrops per claim/cancel 10 | `AirdropServiceConfig.maxAirdropsPerTransaction`, `rule:airdrop-batch-size` (new) | `tokens.maxAllowedPendingAirdropsToClaim` / `…ToCancel` (10 / 10) | **direct**, but **two** properties for one field |
| 3 | Ethereum data threshold 128,000 | `SmartContractServiceConfig.maxEthereumDataBytes`, `rule:large-ethereum-data` (new) | `jumboTransactions.maxTxnSize` (133,120) | **direct** after the change proposed in [`transaction-size-analysis.md`](../proposals/transaction-size-analysis.md) §4.3; today an SDK choice |
| 4 | largest block node message 256 MiB | `rule:block-node-message-size`; impl `DefaultBlockNodeClient:51` | block node `server.maxMessageSizeBytes` (131,072,000) | **direct**, but a value of the **node operator** (belongs to `BlockNode`) and the client deliberately accepts more |
| 5 | file chunk size | not specified; impl `DefaultFileService:25` = **2048**, `FileKinds:35` = **4096** | `hedera.transaction.maxBytes` (6144) — the size of the **whole** transaction | **derived**: chunk = transaction limit − body − signatures |
| 6 | default valid duration 120 s | `rule:default-valid-duration`; impl `Packing:35`, `Querying:36` | `hedera.transaction.minValidDuration` / `maxValidDuration` (15 / 180) | **bounded SDK choice**: 120 is no property; the keys only bound it |
| 7 | default gas 5,000,000 | `SmartContractServiceConfig.defaultGas`, `rule:default-gas` | `contracts.maxGasPerTransaction` (15,000,000) | **SDK choice**: 5,000,000 is no property; the property is a limit |
| 8 | default max transaction fee 2 ℏ | `rule:default-max-transaction-fee` | none | **SDK choice**, no property |
| 9 | mirror node page size | 30 `limit` parameters | mirror `hiero.mirror.rest.response.limit.max` (100) | **limit**, documentation only (ADR-0020 follow-up "name the setting") |

Findings:

- **Only #1–#4 fit the model of the ADR as written** (the key's default is the value the client uses).
- **#6 and #7 are not values of the network.** The ADR's follow-up "`SmartContractServiceConfig.defaultGas` becomes an
  override of a key" has no key to override: `contracts.maxGasPerTransaction` is 15,000,000, the default gas is an SDK
  choice of 5,000,000. The same holds for the valid duration: 120 s is a choice inside the network's bounds. For both,
  a key can only *bound* the SDK's choice (e.g. "the default, but at most `maxGasPerTransaction`"), and that bounding
  is new behaviour that needs a rule. #8 has no property at all and stays a rule.
- **#5 cannot be read from a property.** The file chunk size must leave room for the body and the signatures, which
  vary. The property is the limit of #9's kind; the chunk size is a derived SDK choice. `impl` today has two different
  values (2048 in the enterprise service, 4096 in the consensus node client), and
  **`FileKinds` rejects an append above 4096 bytes on the client side** — exactly the check of a network limit that
  ADR-0020 forbids. That check should go regardless of the migration.
- **#2 needs two keys for one config field** — or the config gets two fields (claim and cancel). A small but real
  modelling decision.
- **#4 is not a network value.** It belongs to the `BlockNode` entry (as the ADR says), and the client's value is
  deliberately larger than the node's default. Whether it should follow the node at all is open (§8).

## 2. Where the values are used, and whether the user can reach the setting

| Layer | Has the `NetworkSetting`? | Consequence |
|---|---|---|
| enterprise services | yes: `createSession(networkSettings, operatorAccount)` | #1, #2, #3, #5, #7 can call `valueOf` |
| consensus node client | **yes since [ADR-0021](../adr/0021-client-holds-its-typed-network-setting.md)**: `HieroClient.networkSetting` (in `impl` still bridged by `ClientRuntime`) | #6 can call `valueOf` |
| block node client | `BlockNode` only | #4 needs `valueOf` on `BlockNode` |
| mirror node client | `MirrorNode` only | #9 would need `valueOf` on `MirrorNode` (only if the page size is ever used, not just documented) |

Spec problem 1 blocked the consensus node client; ADR-0021 resolved it in the specs, so no layer is blocked any more.

## 3. The model to add

The experiment used this model, which follows the ADR literally:

```
namespace ledger

// The key of a value that the nodes of a network are configured with: the name of the property in the node software
// and the value the software uses when the network does not change it.
@@finalType
NetworkProperty<$$T> {
    @@immutable @@minLength(1) name: string
    @@immutable defaultValue: $$T
}

// The value of a property in one network.
@@finalType
NetworkPropertyValue<$$T> {
    @@immutable property: NetworkProperty<$$T>
    @@immutable value: $$T
}
```

```
namespace ledger.config

NetworkSetting {
    // ...
    @@immutable @@default([]) propertyValues: list<NetworkPropertyValue<ANY>>

    // The value of the property in this network; its default if the setting holds none.
    @@finalMethod $$T valueOf<$$T>(property: NetworkProperty<$$T>)
}
```

```
namespace enterprise.service.topic
requires {NetworkProperty} from ledger

constant MESSAGE_MAX_BYTES: NetworkProperty<int32> =
        NetworkProperty{name: "consensus.message.maxBytesAllowed", defaultValue: 1024}
```

Open points of the model itself:

- **Identity of a key.** `valueOf` finds a pair by `name`. Two constants with the same name and different defaults
  (two namespaces using the same property) would be "the same key" with different defaults. Either a name is declared
  once (a validator rule), or equality is by name and default.
- **Duplicates in `propertyValues`.** A `list` allows two values for one name. A validation (unique by name) or a
  `map<string, …>` is needed; the meta-language has no "unique by field" annotation.
- **`ANY` in the list.** `NetworkPropertyValue<ANY>` is a wildcard type argument, which the guideline allows; the
  value is untyped at the setting and typed again by `valueOf` — the "less strongly typed" consequence of the ADR.
- **Where the Hedera values come from.** `HederaNetworkSetting` is filled by `rule:hedera-mainnet-setting` /
  `…testnet-setting`; for each key that Hedera sets differently from the default, the rule has to name the value, and
  the rule has to be kept up to date with the network (the ADR's negative consequence). Today no key of §1 differs on
  Hedera from its default, so the rules would start empty.
- **The guideline contradicts the ADR.** `api-guideline.md` ("Behavior rules", *Content*) says: "A value that is not
  part of the API — a default the SDK sends, an internal timeout — is specified as a rule, not as a `constant`." A key
  is a constant *and* carries a default. The guideline needs a sentence that a value the network configures is a
  `NetworkProperty` constant, and a value the SDK chooses stays a rule.
- **Configs without own defaults.** The ADR turns config fields into overrides "without a default of their own", i.e.
  `@@nullable`. The spec tests that assert a config default (`the-topic-service-submits-up-to-1024-message-bytes-per-transaction-by-default`,
  `the-airdrop-service-claims-up-to-10-…`, `the-contract-service-submits-ethereum-transactions-…`) move to the
  key (`MESSAGE_MAX_BYTES` has the default 1024) — the rule ids stay.

## 4. Tooling: result of the experiment

Validation: the model and the key validate without findings. Generation, per language:

| | Key type, `valueOf` | Constant of the key | Spec tests | Compiles |
|---|---|---|---|---|
| Java | ✔ (`record NetworkProperty<T>`) — but `valueOf` is **not `final`** although `@@finalMethod` maps to a `final` method | **deferred** ("Type '$$T = 1024' has no Java mapping yet") | generated, but **reference the deferred constant**; a `let` of a generic type is emitted as a **raw type** (`final NetworkPropertyValue value`), which fails under `-Werror` | main code yes; the tests would not |
| TypeScript | ✔ (`valueOf<T>`) | ✔ `new NetworkProperty({…})` | ✔ | not run |
| Rust | ✔ (`value_of<T>`) | ✔ `LazyLock<NetworkProperty<i32>>` | ✔ | not run |
| Go | ✔ (generic method, Go 1.27) — redeclared in `HederaNetworkSetting` and `SoloNetworkSetting` | **no constants at all** (known gap of the Go generator) | – (no tests) | ✔ |
| Python | ✔ (`value_of[T]`) — redeclared as a stub in both subclasses, although `@@finalMethod` | **no constants at all** (known gap) | – (no tests) | not run (no mypy installed) |

Further:

- **The test language cannot read a field of a constant**: `MESSAGE_MAX_BYTES.defaultValue` is rejected with
  `test.invalid` ("is no constant and no enum constant"); `let key = MESSAGE_MAX_BYTES` then `key.defaultValue` works.
- **A `NetworkSetting` with its own values can be built in a test** (`NetworkSetting{…, propertyValues: [value]}`), so
  the precedence "value of the setting before the key's default" is testable once the Java issues are fixed.
- The raw-type issue is the same one that broke the build of `service-staking.md` earlier (a `let` of
  `DEFAULT(NativeToken)`); it is a general gap of the Java test generator, not specific to keys.

Tooling work, in short: (T1) Java constants of a generic type; (T2) Java test generator: no test that references a
deferred declaration, and type arguments for a `let` of a generic type; (T3) Java `@@finalMethod` → `final`;
(T4) test language: field access on a constant; (T5) constants in Go and Python (a general gap, needed here first);
(T6) Python: do not redeclare a `@@finalMethod` in subclasses.

## 5. Impact on `sdk-java/impl`

`impl` is maintained by hand (the update workflow is undecided, see `CLAUDE.md`). The migration touches:

- `org.hiero.base`: `NetworkSetting` (+ `propertyValues`, `valueOf`), `HederaNetworkSetting`, `SoloNetworkSetting`,
  `ledger/config/internal/NetworkSettings` (registry), new `NetworkProperty`, `NetworkPropertyValue`; `MirrorNode` /
  `BlockNode` if they get `valueOf`.
- `org.hiero.enterprise`: `TopicServiceConfig`, `SmartContractServiceConfig`, `AirdropServiceConfig` (nullable
  overrides), `DefaultTopicService`, `DefaultSmartContractService`, `DefaultFileService` (`CHUNK_SIZE`), the airdrop
  service, `DefaultSession` (passes the setting on).
- `org.hiero.consensus.node.client`: `Packing` / `Querying` (valid duration), `FileKinds` (remove the 4096 check) —
  the first two only after spec problem 1 is solved.
- `org.hiero.block.node.client`: `DefaultBlockNodeClient.MAX_MESSAGE_SIZE`.

## 6. What the migration does *not* need to touch

- The 95 `@@configuredByNetwork` declarations: they are limits and stay documentation. Naming the setting on the 30
  mirror `limit` parameters is an independent follow-up.
- `rule:default-max-transaction-fee` (#8): no property exists.
- Reading `0.0.121` at runtime: deferred by the ADR.

## 7. Proposed order of work

1. **Decide the open points of §8** (most need one sentence each); amend the guideline sentence of §3.
2. **Tooling T1–T4** (Java and test language), so that a key with a test can be generated and compiled; T5/T6 in the
   same go or as tracked gaps (Go and Python have no tests, so they do not block).
3. **Add the model** (§3) to `ledger` / `ledger.config`, with default instances and tests of `valueOf` (default,
   value of the setting).
4. **Migrate the enterprise layer** (#1, #2, #3), which has the setting: keys in the service namespaces, config fields
   become `@@nullable` overrides, rules reference the keys, tests move to the keys. Then #5 as a derived, documented
   chunk size (and drop the client-side check of `FileKinds`).
5. ~~Solve spec problem 1~~ — done by ADR-0021 (`HieroClient` holds its `NetworkSetting`); `impl` still to follow.
6. **Migrate the consensus node client** (#6, bounded by keys) and the block node client (#4 on `BlockNode`), if §8
   decides so.
7. **Carry everything over to `impl`** (§5) and update the open questions of the affected specs.

With step 5 done, nothing blocks steps 2–6.

## 8. To decide

- **SDK choices bounded by the network (#6, #7):** keep them as plain rules (the ADR's follow-ups for them are
  dropped), or add bounding rules ("at most `maxValidDuration`", "at most `maxGasPerTransaction`") with keys?
- **Derived values (#5):** a chunk size the SDK derives from `hedera.transaction.maxBytes`, or a fixed documented
  chunk size (rule) that fits the default limit?
- **Two properties for one config field (#2):** two fields in `AirdropServiceConfig`, or one field and the smaller of
  the two keys?
- **Operator values (#4):** should the block node client follow `server.maxMessageSizeBytes` of the node entry at all,
  or keep accepting a fixed, larger size (rule)?
- **Key identity:** one declaration per property name (validator rule), or equality by name and default?
- **Uniqueness in `propertyValues`:** validation, or a map keyed by name?
