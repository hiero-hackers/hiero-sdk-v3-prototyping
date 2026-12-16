# Registered Nodes (HIP-1137): Analysis of the V2 SDKs and a First V3 API Proposal

Status: **draft proposal** (2026-12-16). Not part of `spec/`. Closes the analysis part of
[`missing-features.md`](../missing-features.md) §2 ("Registered nodes (HIP-1137, block-node discoverability)").

## 1. The protocol in short

Sources: [HIP-1137](https://hips.hedera.com/hip/hip-1137) (Final, v0.73.0, updated 2026-06-08), the vendored
protobufs (`tooling/protobuf/consensus-node`, v0.78.2: `services/registered_node_{create,update,delete}.proto`,
`registered_service_endpoint.proto`, `state/addressbook/registered_node.proto`, `node_create.proto`,
`node_update.proto`, `transaction_receipt.proto`, `response_code.proto`, `basic_types.proto`), the consensus node at
`v0.78.2` (`NodesConfig.java`, `RegisteredNode{Create,Update,Delete}Handler.java`) and the mirror node OpenAPI
(`tooling/openapi/mirror-node/openapi.yml`).

- A **registered node** is a node of a network that is not a consensus node: a block node, a mirror node, an RPC
  relay or a general service. The registry holds only its type(s) and endpoints, so that clients can find it on the
  ledger. Each registered node has a `registered_node_id` (`uint64`), assigned by the network, never reused and never
  equal to the id of a consensus node.
- **Three transactions** of the `AddressBookService`:

  | Transaction | Body | `HederaFunctionality` | Schedulable |
  |---|---|---|---|
  | `RegisteredNodeCreate` | `admin_key` (required), `description` (optional), `service_endpoint` (1..50) | 113 | yes |
  | `RegisteredNodeUpdate` | `registered_node_id`; `admin_key`, `description` (`StringValue`), `service_endpoint` — each optional | 114 | yes |
  | `RegisteredNodeDelete` | `registered_node_id` | 115 | yes |

  The HIP text says 101–103 for the functionalities; the protobuf is authoritative.
- **Signatures** (handlers of v0.78.2):
  - Create: the new `admin_key` must sign. The handler checks nothing else, but the **API permissions** do:
    `createRegisteredNode` defaults to `2-55` (`ApiPermissionConfig`, like `createNode`), so only a system account may
    pay for it. Mainnet keeps the default (its `api-permission.properties` does not override it); every create on
    mainnet visible in the mirror node (2026-12-16: 6 of 9 registered nodes) was paid by 0.0.2. The HIP wants creation
    open to anybody "long term" and allows networks to restrict it "in the short term"; the software restricts it by
    default.
  - `updateRegisteredNode` and `deleteRegisteredNode` default to `0-*`: anybody may pay, the admin key decides.
  - Update: the current `admin_key`; a new `admin_key` must sign as well.
  - Delete: the `admin_key`, **or** no key if the payer is the treasury (0.0.2), the system admin or the address book
    admin — the "network governance" deletion of the HIP.
- **The endpoint** (`RegisteredServiceEndpoint`):
  - `oneof address`, required: `ip_address` (4 or 16 bytes, IPv4 **or IPv6**) or `domain_name` (FQDN, at most
    `nodes.maxRegisteredFqdnSize` = 250 ASCII characters).
  - `port` (0..65535), `requires_tls` (self-signed certificates allowed but discouraged in production).
  - `oneof endpoint_type`, required: `block_node { repeated BlockNodeApi endpoint_api }` (`OTHER`, `STATUS`,
    `PUBLISH`, `SUBSCRIBE_STREAM`, `STATE_PROOF`), `mirror_node {}`, `rpc_relay {}`, `general_service { description }`
    (at most `nodes.maxGeneralServiceDescriptionUtf8Bytes` = 100 bytes).
  - One registered node may offer endpoints of several types; all of them behave as one logical system.
- **Receipt:** `TransactionReceipt.registered_node_id` (16), set only after a create.
- **Association with consensus nodes:** `NodeCreate.associated_registered_node` (repeated) and
  `NodeUpdate.associated_registered_node_list` (a wrapper: unset = unchanged, set and empty = clear), at most
  `nodes.maxAssociatedRegisteredNodes` = 20. A registered node that is still associated cannot be deleted
  (`REGISTERED_NODE_STILL_ASSOCIATED`).
- **Limits** (`NodesConfig`, all network properties): `registeredNodesEnabled` (true), `maxRegisteredServiceEndpoint`
  (50), `maxRegisteredFqdnSize` (250), `maxAssociatedRegisteredNodes` (20), `maxGeneralServiceDescriptionUtf8Bytes`
  (100); the node description uses `nodeMaxDescriptionUtf8Bytes` (100).
- **Status codes** 529–535 (`INVALID_REGISTERED_NODE_ID`, `INVALID_REGISTERED_ENDPOINT`,
  `REGISTERED_ENDPOINTS_EXCEEDED_LIMIT`, `INVALID_REGISTERED_ENDPOINT_ADDRESS`, `INVALID_REGISTERED_ENDPOINT_TYPE`,
  `REGISTERED_NODE_STILL_ASSOCIATED`, `MAX_REGISTERED_NODES_EXCEEDED`); none is retryable.
- **Reading:** there is **no consensus node query**. Registered nodes are read from the mirror node
  (`GET /api/v1/network/registered-nodes`, filters `registerednode.id`, `type`, `order`, `limit`; and
  `associated_registered_nodes` on `/network/nodes`) or from the block stream.
- **HIP and protobuf disagree.** Since February 2026 the HIP defines an `AccountID node_account` on create, update
  (`0.0.0` removes it) and state. Neither v0.78.2 nor `main` of `hiero-consensus-node` (checked 2026-12-16) has it, and
  no SDK implements it.

## 2. How the V2 SDKs implement it

Checkouts analysed: Java at `f917e67b3` (feature commit `7c577b85a`); the other SDKs at their `origin/main`, because
the commits used for the other analyses predate the feature (JS `060fd81` + fix `ffbb85b`, Go `dd5a08f`, Rust
`3781ca5`, C++ `35ffa5d`, Swift `486cb78`, Python `679e4a6`). All follow the cross-SDK design document
`sdk-collaboration-hub/proposals/hips/hip-1137.md`, not equally faithfully.

### 2.1 Common shape (reference: Java)

- `RegisteredNodeCreateTransaction` (`adminKey`, `description`, `serviceEndpoints`), `RegisteredNodeUpdateTransaction`
  (`registeredNodeId`, nullable `adminKey`, `description` sent as `StringValue`, endpoints — an empty list is not
  sent), `RegisteredNodeDeleteTransaction` (`registeredNodeId`). All schedulable.
- An abstract `RegisteredServiceEndpoint` (`ipAddress: byte[]`, `domainName`, `port`, `requiresTls`) with four
  subclasses `BlockNodeServiceEndpoint` (`endpointApis`), `MirrorNodeServiceEndpoint`, `RpcRelayServiceEndpoint`,
  `GeneralServiceEndpoint` (`description`); `enum BlockNodeApi`. The design document chose inheritance over
  composition so that "each endpoint is exactly one kind".
- `TransactionReceipt.registeredNodeId`; `Status` 529–535; `RequestType` 113–115.
- `NodeCreateTransaction.associatedRegisteredNodes`, `NodeUpdateTransaction.associatedRegisteredNodes` (`null` =
  unchanged) plus `clearAssociatedRegisteredNodes()`.
- `RegisteredNodeAddressBookQuery`: reads `/network/registered-nodes` from the mirror node, follows every page and
  returns `RegisteredNodeAddressBook { List<RegisteredNode> }`.

### 2.2 Differences between the SDKs

| | Java | JS | Go | Rust | C++ | Swift | Python |
|---|---|---|---|---|---|---|---|
| endpoint model | abstract class + 4 subclasses | same | interface + 4 structs | **one struct with two enums** (address, type) | abstract class + 4 subclasses | **enum** of 4 structs, address as enum | base class + 4 subclasses |
| IP and domain both set | domain wins on the wire | throws | IP wins | impossible | setters clear each other | impossible | setters clear each other |
| IPv6 | bytes | own parser | bytes | `Ipv6Addr` | mirror parsing IPv4 only | mirror parsing IPv4 only | bytes, length checked |
| receipt id when absent | `0` | `null` | `nil` | `0` | empty `optional` | `nil` | `None` |
| association fields | yes | yes | yes | **always empty** | yes | yes | yes |
| `RequestType` 113–115 | yes | yes | **no** | **no** | **no** | yes | no (not certain) |
| mirror query | all pages, id filter | all pages, no filter | id filter, ≤ 1000 pages | **none** | all pages | **first page only** | id filter, total cap |
| complex admin keys from the mirror node | **no** | yes | no | – | no | no | no |
| client-side checks | port only | address exclusivity | `Validate()`, never called | by the types | – | by the types | IP length, FQDN, port, description |

### 2.3 Gaps common to all SDKs

- **`node_account` is missing everywhere** — the protobuf does not have it.
- **The meaning of the receipt id differs** (`0` vs. absent), because the receipt is one type for every transaction.
- **No query supports the `type` and `order` filters**; `limit` is the page size in Java, JS and C++; the timestamps
  of a registered node are dropped (only Go keeps `created_timestamp`).
- **The mirror node URL is guessed.** Java, Python, C++ and Swift rewrite `localhost:38081` to port 8084 (Go routes
  locally to 8084) to reach the `rest-java` part of the mirror node.
- **The endpoint is mutable, with a hand-made exclusivity rule** — except in Rust and Swift, which use sum types.
- **Update cannot say "replace the endpoints with none"** and removes the description only with `""` — both follow
  from the wire format.
- **No SDK exposes `associated_registered_nodes` on the address book entry** of a consensus node.
- **No TCK tests**, although the design document asks for them; the association tests of C++ and Swift are
  commented-out stubs.

### 2.4 Bugs found

- **C++: not schedulable.** `WrappedTransaction::toSchedulableProtobuf` has no branch for `registerednode*`, so
  scheduling throws `UninitializedException` (verified; parsing a schedulable body works).
- **C++: `BlockNodeServiceEndpoint` keeps one API.** It holds a single `mEndpointApi` and reads only
  `endpoint_api(0)`, so every further API is lost.
- **Java: IP and domain both on the wire.** `toProtobuf` of every subclass sets both when both are present, and the
  `oneof` keeps the domain; `validateNoIpAndDomain` runs only when the endpoint is added to a transaction, and the
  endpoint stays mutable afterwards. `setIpAddress` does not copy the array; `getServiceEndpoints()` and
  `getEndpointApis()` return the internal lists.
- **Java: mirror node parsing.** `RegisteredNode.fromJson` reads the admin key as a `PublicKey` (a `ProtobufEncoded`
  key list fails), throws on a `null` description and on `UNRECOGNIZED`, and resolves addresses with
  `InetAddress.getByName` (possibly DNS).
- **Rust: fee schedules with 113–115 panic** (`fee_schedules.rs`, `_ => todo!()`), and the association fields are
  hard-coded empty, so they are dropped when a transaction is parsed.
- **Go:** an endpoint without a type becomes `nil` in the list, and a later rebuild panics.
- **Swift:** the query reads only the first page, crashes with an empty mirror network (`mirrorNetwork[0]`), fails on
  IPv6 and always returns empty `endpointApis` (a code comment claims the mirror node does not return them; the
  OpenAPI says it does).
- **Python (inferred, not executed):** `BlockNodeServiceEndpoint` never calls `SetInParent()`, so with an empty API list
  the `block_node` arm of the `oneof` is not set on the wire, which the network rejects with
  `INVALID_REGISTERED_ENDPOINT_TYPE`.
- **The protobuf documentation of status 533** lists only block node, mirror node and RPC relay, not the general
  service; JS and Swift copy it.

## 3. Where V3 stands today

- **The mirror node side is specified** in [`mirror-node-network.md`](../../spec/mirror-node-client/mirror-node-network.md):
  `RegisteredNode`, `RegisteredServiceEndpoint` (flattened: `type`, `blockNodeApis`, `generalServiceDescription`,
  `ipAddress` as text), `RegisteredNodeType`, `RegisteredBlockNodeApi`, `NetworkRepository.registeredNodes(...)` with
  all filters, and `NetworkNode.associatedRegisteredNodes`.
- **The consensus node side is missing:** the three transactions, the receipt, and the association fields of
  `NodeCreateTransaction` / `NodeUpdateTransaction` (`consensusnode.admin.nodes`).
- **Already present:** `BasicRequestType.REGISTERED_NODE_CREATE/UPDATE/DELETE` (113–115) in `request-types.md`, the
  status codes 529–535 in `status.md`, and the protobufs in `tooling/protobuf`.
- **`IpAddress` is IPv4 only** (`ledger.md`: `@@minSize(4) @@maxSize(4)`, "widens to allow 16 bytes once IPv6
  lands"). A registered endpoint is the first place where the protocol accepts IPv6.
- **`block-node.md` asks** how a registered block node becomes a `BlockNode` (open question there).
- **Rules that apply:** a choice is a sealed type (ADR-0011), collections are never nullable (ADR-0010), every
  transaction has its own typed receipt, and network limits are documented, never checked (ADR-0020).

## 4. First V3 API proposal

### 4.1 New file in `consensusnode.admin.nodes` (`spec/consensus-node-admin-client/transactions-registered-nodes.md`)

Registered nodes belong to the **admin client**, next to the consensus nodes of the dynamic address book
(`transactions-nodes.md`, same namespace). Both have the same permission model: creating needs a system account as
payer (`createNode` and `createRegisteredNode` both default to `2-55`), updating and deleting need the admin key of
the entry. Whoever can use these transactions on a known network today is an administrator; the operator of a
registered node owns its entry, but the governance creates it.

```
namespace consensusnode.admin.nodes
requires {IpAddress} from ledger
requires {Authority} from authority
requires {Receipt, Transaction} from consensusnode.transactions

// An API that a block node offers on an endpoint.
enum BlockNodeApi {
    OTHER              // an API of its own; ask the status API of the block node what it is
    STATUS
    PUBLISH
    SUBSCRIBE_STREAM
    STATE_PROOF
}

// An endpoint of a registered node: where it can be reached, and what it offers there. Exactly one of ipAddress and
// domainName is set.
@@sealed(BlockNodeEndpoint, MirrorNodeEndpoint, RpcRelayEndpoint, GeneralServiceEndpoint)
@@oneOf(ipAddress, domainName)
abstraction RegisteredServiceEndpoint {
    @@immutable @@nullable ipAddress: IpAddress     // IPv4 or IPv6
    @@immutable @@nullable @@configuredByNetwork(250, "nodes.maxRegisteredFqdnSize") domainName: string  // a fully qualified domain name, ASCII
    @@immutable @@min(0) @@max(65535) port: int32
    @@immutable @@default(false) requiresTls: bool  // when true, a client must connect with TLS
}

@@finalType
BlockNodeEndpoint extends RegisteredServiceEndpoint {
    @@immutable @@minSize(1) apis: set<BlockNodeApi>
}

@@finalType
MirrorNodeEndpoint extends RegisteredServiceEndpoint {}

@@finalType
RpcRelayEndpoint extends RegisteredServiceEndpoint {}

// An endpoint of a service that the protocol does not know.
@@finalType
GeneralServiceEndpoint extends RegisteredServiceEndpoint {
    @@immutable @@nullable @@configuredByNetwork(100, "nodes.maxGeneralServiceDescriptionUtf8Bytes") description: string
}

// Registers a node that is not a consensus node. The admin authority must sign.
@@finalType
RegisteredNodeCreateTransaction extends Transaction<RegisteredNodeCreateReceipt, RegisteredNodeCreateTransaction> {
    @@immutable adminAuthority: Authority
    @@immutable @@nullable @@configuredByNetwork(100, "nodes.nodeMaxDescriptionUtf8Bytes") description: string
    @@immutable @@minSize(1) @@configuredByNetwork(50, "nodes.maxRegisteredServiceEndpoint") serviceEndpoints: list<RegisteredServiceEndpoint>
}

@@finalType
RegisteredNodeCreateReceipt extends Receipt {
    @@immutable @@min(0) registeredNodeId: int64
}

// Changes a registered node. Fields that are not set stay as they are; an empty endpoint list means "unchanged".
// The current admin authority must sign, and a new one as well.
@@finalType
RegisteredNodeUpdateTransaction extends Transaction<RegisteredNodeUpdateReceipt, RegisteredNodeUpdateTransaction> {
    @@immutable @@min(0) registeredNodeId: int64
    @@immutable @@nullable adminAuthority: Authority
    // The new description; "" removes it.
    @@immutable @@nullable @@configuredByNetwork(100, "nodes.nodeMaxDescriptionUtf8Bytes") description: string
    // When not empty, replaces the whole list.
    @@immutable @@default([]) @@configuredByNetwork(50, "nodes.maxRegisteredServiceEndpoint") serviceEndpoints: list<RegisteredServiceEndpoint>
}

@@finalType
RegisteredNodeUpdateReceipt extends Receipt {
}

// Removes a registered node. Signed by its admin authority, or paid by a system account of the network (the treasury,
// the system admin or the address book admin) without it. A registered node that a consensus node still lists as associated cannot be deleted.
@@finalType
RegisteredNodeDeleteTransaction extends Transaction<RegisteredNodeDeleteReceipt, RegisteredNodeDeleteTransaction> {
    @@immutable @@min(0) registeredNodeId: int64
}

@@finalType
RegisteredNodeDeleteReceipt extends Receipt {
}
```

### 4.2 Changes to existing specs

- **`ledger.md` — `IpAddress` accepts IPv6.** `bytes` becomes 4 **or** 16 bytes, `toString()` the RFC 5952 form for
  16 bytes, as its comment already announces. The meta-language has no "4 or 16" annotation: either a new validation
  annotation (`@@sizeOneOf(4, 16)`), or `IpAddress` becomes a sealed type `Ipv4Address` / `Ipv6Address` (ADR-0011,
  shape 1). `consensusnode.admin.nodes.ServiceEndpoint` stays IPv4 because its protocol field is `ip_address_v4`; it
  documents that the network rejects 16 bytes.
- **`transactions-nodes.md` — associations.**
  - `NodeCreateTransaction.associatedRegisteredNodes: @@default([]) @@configuredByNetwork(20, "nodes.maxAssociatedRegisteredNodes") set<int64>`.
  - `NodeUpdateTransaction.associatedRegisteredNodes: @@nullable AssociatedRegisteredNodes`, with
    `@@finalType AssociatedRegisteredNodes { @@immutable @@default([]) registeredNodeIds: set<int64> }`: `null` leaves
    the associations unchanged, an empty set removes them. The wrapper is the protocol's own
    (`AssociatedRegisteredNodeList`) and keeps the collection non-nullable (ADR-0010).
- **`transactions-schedule.md`:** nothing to change — the three transactions are ordinary `Transaction`s and can be
  scheduled (ADR-0005).
- **`missing-features.md` §2:** the item moves to the spec once the proposal is accepted.

### 4.3 Reading registered nodes

No new query: the consensus node has none, and the mirror node client already has
`NetworkRepository.registeredNodes(...)` with every filter. Two small follow-ups:

- **A registered block node as `BlockNode`.** The open question of `block-node.md` is answered by a factory in the
  mirror node client, which already depends on `ledger`: `BlockNode RegisteredServiceEndpoint.toBlockNode()` for an
  endpoint of type `BLOCK_NODE` (the mirror node type has `type` and `requiresTls`). The block node client stays
  independent of the mirror node client.
- **The enterprise layer** may later offer discovery (`findBlockNodes(api: BlockNodeApi)`); it is not part of this
  proposal.

### 4.4 Design decisions in the proposal

- **Admin client, not consensus node client.** The HIP wants creation open to anybody "long term", but the consensus
  node restricts it by default (`createRegisteredNode = 2-55`), and mainnet keeps that default: every create so far
  was paid by 0.0.2. An open registry would be a trust signal without any trust behind it — the HIP defers reputation
  to a future HIP. The module boundary follows who can use the transactions today. If a later HIP opens the creation,
  the types move to the consensus node client; that is a breaking change, accepted because the opening needs a new
  HIP anyway.
- **The same namespace as the consensus nodes.** The association fields of `NodeCreateTransaction` /
  `NodeUpdateTransaction` refer to registered node ids, and both kinds of entry form the address book of the network.
  A file of its own keeps `transactions-nodes.md` readable; the names (`RegisteredServiceEndpoint`, `BlockNodeEndpoint`,
  `BlockNodeApi`) do not clash with `ServiceEndpoint` of the consensus nodes.
- **The endpoint type is shape 1 of ADR-0011** (the variants are the types): a caller builds a `BlockNodeEndpoint`
  and puts it into the list. This is the choice of the cross-SDK design document and of four SDKs; Swift's enum and
  Rust's sealed types are what the language mappings of `@@sealed` produce anyway. The address is a `@@oneOf` of two
  scalar arms, which ADR-0011 keeps.
- **`apis` is a `set`.** The order of the APIs of an endpoint means nothing, and a repeated API means nothing either.
  `@@minSize(1)` because an endpoint of a block node without an API is useless and Python's empty list showed that it
  breaks the wire format.
- **`serviceEndpoints` stays a `list`.** A node publishes its endpoints in an order, and the mirror node returns them
  in it; whether a client should treat it as a preference is open.
- **Typed receipt, required id.** `RegisteredNodeCreateReceipt.registeredNodeId` is set exactly when the create
  succeeded, so the `0`-vs-absent difference of the V2 SDKs cannot arise.
- **`int64` ids with `@@min(0)`,** as `nodeId` of the consensus node transactions; the protocol's `uint64` would need
  a value above 2^63, which a network never assigns.
- **Limits are documented, not checked** (ADR-0020): every limit names its property in `NodesConfig`.
- **Authority, not Key.** `adminAuthority` is an `Authority` (ADR-0004), like `adminAuthority` of the consensus node
  transactions. The HIP's "SHOULD NOT be a contract ID key" is documented, not enforced.
- **No `node_account`.** It is in the HIP but in no protobuf; it is added when a pinned protobuf has it.

## 5. Open questions

- **`node_account`.** The HIP specifies it, the consensus node (v0.78.2 and `main`) does not. Ask the HIP authors
  whether it is still planned; until then the spec follows the protobuf. — open
- **How does `IpAddress` take IPv6** — a new annotation or two sealed types? The choice affects every language mapping
  of `IpAddress`. — open
- **Which status does an ordinary payer get for a create?** The API permissions reject it before the handler runs;
  the spec should name the status (presumably `NOT_SUPPORTED`, as for other permission failures — to be verified on a
  network). — open
- **When does the creation open?** The HIP's "long term" depends on reputation, which no HIP specifies yet. The
  placement in the admin client is to be revisited then. — open
- **Is the order of `serviceEndpoints` a preference?** If yes, a client should try them in order; if no, the field
  should be a `set`. The HIP says nothing about it. — open
- **`ServiceEndpoint` of the consensus nodes and `RegisteredServiceEndpoint` share address and port.** A common
  supertype in `ledger` would let a client connect to both alike; the protocols differ (IPv4 only, no TLS flag), so the
  proposal keeps them apart. — open
- **The cross-SDK design document** (`sdk-collaboration-hub/proposals/hips/hip-1137.md`) declares
  `NodeUpdateTransaction.associatedRegisteredNodes` as a nullable list and the receipt id as nullable; both contradict
  V3's rules. Worth feeding back? — open
