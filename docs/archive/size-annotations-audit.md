# Audit: Size and Range Annotations vs. Network Settings

> **Archived.** Implemented with `@@configuredByNetwork` (2026-12-10), see [`guidelines/api-guideline.md`](../../guidelines/api-guideline.md).

Status: **implemented** (2026-12-10). The limits of §1 are now `@@configuredByNetwork(default[, "setting"])` (see
`guidelines/api-guideline.md`): not checked by the SDK, documented with their default in every generated SDK. The
`@@maxSize(100)` of §2 is removed, and the spec tests that expected a client-side rejection are deleted.

**Principle (decided 2026-12-10, while drafting the custom fees proposal):** a limit that a network configures is
**not** fixed in the API as `@@maxSize`, `@@maxBytes`, `@@max`, …. Its documentation says that the network limits
it, and the network rejects a value that is too large with its own status. Only limits that are part of the protocol
or of a data format become annotations.

**Sources:**

- **Consensus node:** the configuration classes of `hiero-consensus-node` (`hedera-node/hedera-config/.../config/data/*Config.java`,
  commit `c8baca9`, 2026-12-08). Every property listed below carries `@NetworkProperty`. The mainnet configuration in
  the same repository (`hedera-node/configuration/mainnet/*.properties`) overrides none of them, so the defaults
  apply.
- **Mirror node:** `docs/configuration.md` of `hiero-mirror-node` v0.164.0 (the pinned release) and
  `tooling/openapi/mirror-node/openapi.yml`.

## 1. Network settings: remove the annotation

### 1.1 Consensus node

| Annotation | Where (spec) | Network property (default) |
|---|---|---|
| `@@maxBytes(100)` on every memo | `Transaction.memo`, `accountMemo`, `topicMemo`, `fileMemo`, `tokenMemo`, `contractMemo`, `scheduleMemo` (create and update), the enterprise services | `hedera.transaction.maxMemoUtf8Bytes` (100) |
| `@@maxBytes(100)` on `name` / `symbol` | `TokenCreate`, `TokenUpdate`, **`TokenInfo` (read side)**, `enterprise.service.token`/`nft` | `tokens.maxTokenNameUtf8Bytes`, `tokens.maxSymbolUtf8Bytes` (100) |
| `@@maxSize(100)` on token metadata | `TokenCreate.metadata`, `TokenUpdate.metadata`, enterprise | `tokens.maxMetadataBytes` (100) |
| `@@maxSize(100)` on NFT metadata | `TokenUpdateNfts.metadata`, `enterprise.service.nft.mintNft` | `tokens.nfts.maxMetadataBytes` (100) |
| `@@maxSize(10)` on NFT serials / metadata | `TokenMintNft.metadata`, `TokenBurnNft.serials`, `TokenWipeNft.serials`, `TokenUpdateNfts.serials` | `tokens.nfts.maxBatchSizeMint` / `…Burn` / `…Wipe` / `…Update` (10) |
| `@@maxSize(10)` on pending airdrops | `TokenClaimAirdrop`, `TokenCancelAirdrop` | `tokens.maxAllowedPendingAirdropsToClaim` / `…ToCancel` (10) |
| `@@maxSize(10)` on rejections | `TokenReject.rejections` | `ledger.tokenRejects.maxLen` (10) |
| `@@maxBytes(100)` on `description` | `NodeCreate`, `NodeUpdate` | `nodes.nodeMaxDescriptionUtf8Bytes` (100) |
| `@@maxSize(10)` on `gossipEndpoints` | `NodeCreate`, `NodeUpdate` | `nodes.maxGossipEndpoint` (10) |
| `@@maxSize(8)` on `serviceEndpoints` | `NodeCreate`, `NodeUpdate` | `nodes.maxServiceEndpoint` (8) |

That is about 32 `@@maxBytes(100)` and about 20 `@@maxSize(…)` declarations.

**Particularly problematic:** `TokenInfo.name` and `TokenInfo.symbol` (`queries-tokens.md`). These are values the SDK
*reads*. On a network with a higher limit, the SDK would fail on a valid answer. An annotation on a read model is
wrong even independent of this principle.

### 1.2 Mirror node

| Annotation | Where | Setting |
|---|---|---|
| `@@max(100)` on `limit` (31 query methods) | every `Page<…>` query of the `mirrornode.*` specs | `hiero.mirror.rest.response.limit.max` (100), a setting of each mirror node operator. The OpenAPI definition writes the default as `maximum: 100`. |

**Proposal:** keep `@@min(1)` (a page of 0 entries is meaningless) and remove `@@max(100)`. A different mirror node
(e.g. a private one) may allow more.

## 2. Without a source: check or remove

| Annotation | Where | Finding |
|---|---|---|
| `@@maxSize(100)` on `tokens` | `TokenAssociate`, `TokenDissociate` | The handlers (`TokenAssociateToAccountHandler`, `TokenDissociateFromAccountHandler`) do **not** limit the number per transaction. They only check the total number of token relations (`tokens.maxAggregateRels`) and, if enabled, the relations per account (`tokens.maxPerAccount`, both network settings). No source for 100 was found, so the limit is presumably a V2 legacy. Remove, unless someone names a source. |

## 3. Keep: protocol or data format

| Annotation | Examples | Why it stays |
|---|---|---|
| `@@min(0)`, `@@min(1)` | amounts, gas, ids, `maxSupply` | A meaning ("no negative values", "at least one"), not a configurable limit |
| `@@minSize(1)` | lists that must not be empty | Meaning |
| `@@minSize/@@maxSize(32)`, `(64)`, `(20)`, `(4)` | keys, hashes, signatures, `EvmAddress`, IPv4 | Format of the data |
| `@@min(8) @@max(256) @@multipleOf(8)`, `@@max(32)` | ABI types (`evm.md`) | Solidity ABI specification |
| `@@max(65535)` | ports | TCP/UDP |
| `@@min(0) @@max(10000)` `highVolumeThrottle` | `mirror-node-network.md` | Basis points: 10000 = 100 % |
| `@@minLength(3) @@maxLength(100)` token name filter, `@@maxLength(262146)` call data | `mirror-node-token.md`, `mirror-node-contract.md` | Contract of the REST API (OpenAPI). The mirror node documentation lists no setting for them. Keep as long as that holds. |
| `@@maxSize(32)` (new) | storage keys/values of the hooks proposal | EVM word size |

## 4. Consequences of the change

- **Specs:**
  - Remove the annotations from §1 and §2.
  - Add a sentence to the documentation of each field, e.g. "The network limits the length (100 UTF-8 bytes by
    default)".
  - Adjust the notes in the `## Questions & Comments` that justify the annotations, e.g. `transactions-tokens.md` on
    the 10 NFTs per mint and `transactions-nodes.md` on the endpoint lists.
- **Tests:** the spec tests that check the boundary client-side (`… beyond the @@maxBytes(100) …`, `… beyond the
  @@maxSize(10) …`, the `values` blocks with 101 bytes or 11 entries) become invalid. They either go or become network
  tests (the network answers `MEMO_TOO_LONG`, `TOKEN_NAME_TOO_LONG`, `TOKEN_MAX_BATCH_SIZE_REACHED`, …).
- **`sdk-java/impl`:** the validation generated from the annotations goes away with the regeneration. Hand-written
  checks of the same limits have to be removed by hand.
- **Guideline:** `guidelines/api-guideline.md` (section on validation annotations: "Should be included if the value
  must be enforced at the SDK level") needs the principle. Proposed text: "A limit that is a configurable setting of
  the network (or of a mirror node) is not an annotation; the documentation names the limit and its default, and the
  network rejects a larger value."
- **Validator (optional):** a rule cannot recognise network settings by itself. At most, a list of known
  annotation/field combinations could be checked, which is not worth it.
- **TCK:** the TCK tests for memos and names that are too long expect the status of the network. Without the
  client-side check, the SDK passes them on unchanged; whether this changes TCK results has not been checked.
