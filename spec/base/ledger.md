# Ledger API

## Description

Foundational types that identify a Hiero network and the entities that live on it. They are used
throughout the SDK wherever a network, a node, an account, a contract or another ledger entity is
referenced.

`Network` identifies a specific network instance and the unit of its native token. `ConsensusNode`,
`MirrorNode` and `BlockNode` describe the nodes of a network that a client talks to; `IpAddress` holds
the address of a consensus node.

Every entity on a Hiero ledger lives in a `(shard, realm)` space and is selected within that space by
a third part — usually a number. `BaseAddress` is the common base of all entity identifiers and
provides the shard, the realm, the checksum and the string forms. The concrete identifier types are:

- `Address` — entities that are always identified by `shard.realm.num`: tokens, topics, files and
  schedules. `num` is always set.
- `ContractId` — a smart contract, identified either by its number or by its 20-byte EVM address
  (exactly one of the two is set).
- `AccountId` — an account, identified by its number, by an EVM-address alias, or by a public-key
  alias (exactly one of the three is set).

The EVM-address form of `ContractId` and `AccountId` is an `EvmAddress` of the namespace `evm`.

All identifier types can be parsed from and formatted to their canonical string form
(e.g. `0.0.1234` or `0.0.1234-abcde` with checksum). `TransactionId` identifies a transaction by its
payer account and valid-start time. The constants `ZERO_ADDRESS`, `ZERO_ACCOUNT_ID` and
`ZERO_CONTRACT_ID` are used in update transactions to remove a previously configured value.

The text forms and the checksum of an entity id are the same in every SDK:

- `rule:entity-id-text-form` The text form of an entity id is `shard.realm.num`, each number in decimal without
  leading zeros, optionally followed by `-` and a checksum of five lowercase letters, as defined by HIP-15. Text in
  any other form, including whitespace, a sign or upper-case letters, is rejected. `toString()` writes an id without
  its checksum, `toStringWithChecksum()` with it.
- `rule:evm-entity-id-text-form` A `ContractId` or `AccountId` addressed by an EVM address has the text form
  `shard.realm.<address>`, the address as 40 lowercase hexadecimal digits without `0x`, as defined by HIP-583. It has
  no checksum.
- `rule:entity-id-checksum` The checksum of an entity id on a network is the HIP-15 checksum of its text form
  `shard.realm.num`, computed with the `id` of the `Network` as the ledger id.
- `rule:checksum-validation` `validateChecksum(network)` is `true` for an id without a checksum and for an id without
  a number (addressed by an EVM address or a key alias), for which HIP-15 defines no checksum; otherwise it is `true`
  exactly if the checksum is the checksum of the id on that network. Parsing an id never validates its checksum.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class Network~Unit~ {
        +id: bytes
        +name: string?
        +nativeTokenUnit: Unit
    }

    class BaseAddress {
        <<abstraction>>
        +shard: uint64
        +realm: uint64
        +checksum: string
        +num: uint64?
        +validateChecksum(network: Network~ANY~) bool
        +toString() string
        +toStringWithChecksum() string
    }

    class Address {
        +num: uint64
        +fromString(address: string) Address$
    }

    class EvmCapableAddress {
        <<abstraction>>
        +evmAddress: EvmAddress?
    }

    class ContractId {
        +fromString(value: string) ContractId$
        +fromEvmAddress(shard: uint64, realm: uint64, address: EvmAddress) ContractId$
    }

    class AccountId {
        +alias: bytes?
        +fromString(value: string) AccountId$
        +fromEvmAddress(shard: uint64, realm: uint64, address: EvmAddress) AccountId$
    }

    class TransactionId {
        <<abstraction>>
        +accountId: AccountId
        +validStart: zonedDateTime
        +nonce: int32?
        +toString() string
        +toStringWithChecksum() string
        +generateTransactionId(accountId: Address) TransactionId$
        +fromString(transactionId: string) TransactionId$
    }

    class IpAddress {
        +bytes: bytes
        +toString() string
        +fromString(value: string) IpAddress$
        +fromBytes(value: bytes) IpAddress$
    }

    class ConsensusNode {
        +ip: IpAddress
        +port: uint16
        +account: AccountId
    }

    class MirrorNode {
        +restBaseUrl: string
    }

    class BlockNode {
        +host: string
        +port: uint16
        +requiresTls: bool
    }

    BaseAddress <|-- Address
    BaseAddress <|-- EvmCapableAddress
    EvmCapableAddress <|-- ContractId
    EvmCapableAddress <|-- AccountId
    TransactionId --> AccountId : accountId
    ConsensusNode --> IpAddress : ip
    ConsensusNode --> AccountId : account
```

## Design Notes

### The address hierarchy

Every entity on a Hiero ledger lives in a `(shard, realm)` space; what differs between entity
kinds is only the **selector** — the third part of the identifier that picks the specific
entity within `(shard, realm)`. That observation drives the type hierarchy:

```mermaid
classDiagram
    direction TB

    class BaseAddress {
        <<abstraction>>
        +shard: uint64
        +realm: uint64
        +checksum: string
        +num: uint64?
        +validateChecksum(network) bool
        +toString() string
        +toStringWithChecksum() string
    }

    class Address {
        +num: uint64
    }

    class EvmCapableAddress {
        <<abstraction>>
        +evmAddress: EvmAddress?
    }

    class ContractId

    class AccountId {
        +alias: bytes?
    }

    class EvmAddress {
        +bytes: bytes
        +toString() string
    }

    BaseAddress <|-- Address
    BaseAddress <|-- EvmCapableAddress
    EvmCapableAddress <|-- ContractId
    EvmCapableAddress <|-- AccountId
    EvmCapableAddress ..> EvmAddress : uses

    note for Address "@@override num: uint64\n(narrowed from nullable)\n\nused for: tokens, topics, files, schedules"
    note for ContractId "@@oneOf(num, evmAddress)\n\nHAPI ContractID:\noneof{contractNum, evm_address}"
    note for AccountId "@@oneOf(num, evmAddress, alias)\n\nHAPI AccountID:\noneof{accountNum,\n      alias: bytes\n        — EVM addr OR\n        — HIP-32 key alias}"
```

Nullable fields are marked with a trailing `?` in the diagram (Mermaid has no native
nullable notation); in the spec they carry `@@nullable`. The `num` slot lives on
`BaseAddress` as `@@nullable` and is **narrowed** to non-null on `Address` via
`@@override` — see the *Narrowing inherited nullability* section in
[`api-guideline.md`](../../guidelines/api-guideline.md) for the full rule.

- **`BaseAddress`** is an `abstraction` carrying the shared `(shard, realm, checksum)` and
  the `@@nullable num: uint64` slot, plus the common string / checksum methods. Never
  instantiated directly. The `num` slot is `@@nullable` here because some child kinds
  (EVM-only `ContractId` / `AccountId`) do not carry one.
- **`Address`** is the concrete address kind for entities whose HAPI id is purely
  `(shard, realm, num)`: tokens, topics, files, schedules. It **narrows** the inherited
  `num` slot to non-nullable via `@@override num: uint64` — on every `Address` instance,
  `num` is guaranteed to be set. Also the typed identifier used throughout the spec wherever
  a single-number entity is referenced.
- **`EvmCapableAddress`** is an `abstraction` for entities that can be addressed either
  numerically or by a 20-byte EVM address. Adds the `@@nullable evmAddress: EvmAddress` slot
  shared by `ContractId` and `AccountId`; `num` is inherited from `BaseAddress`, still
  `@@nullable`. Does **not** itself carry an `@@oneOf` — each concrete child tightens the
  constraint with its own `@@oneOf`, which is the LSP-safe direction (subtypes may
  strengthen invariants, never weaken them).
- **`ContractId`** mirrors HAPI's `ContractID` oneof. Structurally empty — `num` and
  `evmAddress` are inherited; ContractId's only contribution is the `@@oneOf(num, evmAddress)`
  constraint.
- **`AccountId`** mirrors HAPI's `AccountID`, but **splits** the opaque `bytes alias` field
  of HAPI into two typed slots — `evmAddress: EvmAddress` (HIP-583 EVM-alias, inherited from
  `EvmCapableAddress`) and `alias: bytes` (HIP-32 public-key alias) — so the type system
  tells the caller which alias form they hold instead of forcing a runtime length check.

The hierarchy is **strictly Liskov-clean**: every child either adds new fields, narrows an
inherited nullability via `@@override` (a tightening), or adds its own `@@oneOf` constraint
(also a tightening). Nothing in the hierarchy weakens a parent invariant. The single
meta-language addition this required is the *Narrowing inherited nullability* rule
documented in [`api-guideline.md`](../../guidelines/api-guideline.md); the `@@oneOf`
constraints sit on the concrete children only, so no constraint widening is needed.

`EvmAddress` is the value type for raw 20-byte EVM addresses — used both as the
`evmAddress` slot in `EvmCapableAddress` and as a stand-alone return type wherever a flat
EVM address appears (mirror-node responses, contract-call results, ...). It is declared in the namespace `evm`
([`evm.md`](evm.md)), which holds the EVM-generic types and imports nothing; what is Hiero-specific about an EVM
address — the EVM-address form of an id, a long-zero address — stays here
([ADR-0015](../../docs/adr/0015-evm-generic-types-in-a-namespace-without-imports.md)).

### Other settled decisions

- **`EvmCapableAddress` and `@@oneOf`:** `EvmCapableAddress` keeps `num` `@@nullable` (no
  `@@override`) and adds the `@@nullable evmAddress` slot shared by `ContractId` and `AccountId`.
  It does NOT itself carry an `@@oneOf` — each concrete child tightens the constraint with its own
  `@@oneOf`, which is the LSP-safe direction. `ContractId` is structurally empty; its only
  contribution over its parent is the `@@oneOf` constraint.
- **`IpAddress` naming:** The type is intentionally named `IpAddress` (not `IpV4Address`) so that
  adding IPv6 support later is purely additive: a future HIP that adds IPv6 to the wire shape
  (today `ServiceEndpoint.ipAddressV4`, IPv4-only) only needs to relax the `@@maxSize` constraint to
  16; every call site that takes `IpAddress` keeps working unchanged. Until then, IPv6 reachability
  for a node is achieved via `consensusnode.admin.nodes.ServiceEndpoint.domainName`.
- **`ConsensusNode` vs. DAB `nodeId`:** `ConsensusNode` is the routing / fee view and is
  intentionally distinct from the DAB `nodeId: int64` (HIP-869) that `consensusnode.admin.nodes`
  transactions use.
- **`MirrorNode.restBaseUrl` and `@@urlPattern`:** `@@urlPattern` makes "well-formed absolute URL"
  an invariant of the field, enforced wherever a `MirrorNode` is built rather than on the first
  request that uses it. `mirrornode.http` resolves request paths by concatenating onto this value,
  so both halves of every mirror-node URL are constrained and the resolved string is well-formed by
  construction.
- **Zero sentinels:** The consensus node interprets the `ZERO_*` clear-sentinels server-side; SDKs
  do not invent the semantic locally.

## API Schema

```
namespace ledger
requires {NativeTokenUnit} from nativeToken
requires {EvmAddress} from evm

// Represents a specific network instance
Network<$$Unit extends NativeTokenUnit> {
    @@immutable id: bytes // identifier of the network
    @@immutable @@nullable name: string // human readable name of the network
    @@immutable nativeTokenUnit: $$Unit
}

// Abstract base for every entity identifier that lives in the (shard, realm)-space of a Hiero
// ledger. Every concrete address kind has a num "slot" (the numeric selector within
// (shard, realm)) — required on Address, optional on EvmCapableAddress and its children. The
// shared methods (checksum validation, string formatting) live here as well. Never
// instantiated directly; use Address, ContractId or AccountId.
abstraction BaseAddress {
    @@immutable shard: uint64                                 // shard number
    @@immutable realm: uint64                                 // realm number
    @@immutable checksum: string                              // protocol-side checksum over the (shard, realm, selector) form; empty string when no checksum applies (e.g. an EVM-address-only ContractId / AccountId before materialisation)
    @@immutable @@nullable num: uint64                        // Hiero entity number. May be absent here because a ContractId / AccountId can be addressed by EVM address or alias without a num; always set on `Address`.

    // Validates the checksum against the given network's checksum scheme.
    bool validateChecksum(network: Network<ANY>)

    // Canonical string form, without checksum. Subtype-specific: "shard.realm.num" for Address /
    // numeric-form ContractId / numeric-form AccountId, each number in decimal without leading
    // zeros (HIP-15); "shard.realm.<40 lowercase hex digits>" without "0x" for EVM-form ContractId /
    // AccountId (HIP-583); "shard.realm.<base32>" for key-alias-form AccountId (HIP-32).
    string toString()

    // toString() with an appended "-<checksum>" suffix when a non-empty checksum is set.
    string toStringWithChecksum()
}

// Concrete address with a single numeric selector. Used for entities whose HAPI id is purely
// (shard, realm, num): tokens, topics, files, schedules. NOT used for accounts or contracts —
// those carry additional selector variants (see ContractId / AccountId). This is also the
// typed identifier used throughout the SDK wherever a single-num entity appears.
@@finalType
Address extends BaseAddress {
    @@immutable @@override num: uint64                        // Hiero entity number; always set on an Address

    // Parses Address from string format: "shard.realm.num" or "shard.realm.num-checksum"
    // (optional checksum suffix after the dash), exactly as HIP-15 defines it: decimal numbers
    // without leading zeros, a checksum of five lowercase letters, no whitespace or other
    // characters. Throws if the format is invalid, values are negative, or parsing fails. The
    // checksum is not validated here (see validateChecksum).
    @@throws(illegal-format) @@static Address fromString(address: string)
}

// Abstract subtype of BaseAddress for entities that can be addressed either by their numeric
// Hiero id (shard, realm, num) OR by a 20-byte EVM address. Both `num` (inherited from
// BaseAddress) and `evmAddress` may be absent on this level; each concrete subtype
// (ContractId, AccountId) defines which combinations are valid.
abstraction EvmCapableAddress extends BaseAddress {
    @@immutable @@nullable evmAddress: EvmAddress             // 20-byte EVM-side address; absent when addressed by Hiero number only
}

// Identifier of a smart contract. A contract may be addressed either by its numeric Hiero id
// (shard, realm, num) or by its 20-byte EVM address (e.g. from CREATE / CREATE2 / EIP-1014).
// HAPI carries this as `ContractID { shardNum, realmNum, oneof { contractNum, evm_address } }`;
// this type mirrors that wire shape exactly: exactly one of `num` and `evmAddress` is set.
@@oneOf(num, evmAddress)
@@finalType
ContractId extends EvmCapableAddress {
    // Structurally empty — `num` and `evmAddress` are inherited from EvmCapableAddress.
    // ContractId's only contribution over its parent is the @@oneOf constraint.

    // Parses "shard.realm.num" (with optional "-<checksum>" suffix) or "shard.realm.<40 lowercase
    // hex digits>" (HIP-583: the EVM address without "0x"). Throws if the format is invalid.
    @@throws(illegal-format) @@static ContractId fromString(value: string)

    // Builds a ContractId from a 20-byte EVM address.
    @@static ContractId fromEvmAddress(shard: uint64, realm: uint64, address: EvmAddress)
}

// Identifier of an account. An account may be addressed either by its numeric Hiero id
// (shard, realm, num), by a 20-byte EVM-address alias (HIP-583), or by a HIP-32 public-key
// alias (a serialised public key used to derive the account before an explicit account
// number is assigned).
//
// HAPI carries this as `AccountID { shardNum, realmNum, oneof { accountNum, alias: bytes } }`
// where the bytes-alias is opaque on the wire: a 20-byte payload is interpreted as an EVM
// address (HIP-583), a longer payload is interpreted as a serialised public key (HIP-32). V3
// splits that single HAPI alias slot into two typed fields (`evmAddress`, inherited from
// EvmCapableAddress, and `alias`) so the type system tells the caller which alias form they
// hold — no length-checking by callers. Exactly one of `num`, `evmAddress` and `alias` is set.
@@oneOf(num, evmAddress, alias)
@@finalType
AccountId extends EvmCapableAddress {
    @@immutable @@nullable alias: bytes                       // serialised public-key alias (HIP-32); absent when addressed by Hiero number or by EVM address

    // Parses "shard.realm.num" (with optional "-<checksum>" suffix), "shard.realm.<40 lowercase hex
    // digits>" (HIP-583: the EVM address without "0x"), or "shard.realm.<base32 key alias>"
    // (HIP-32). Throws if the format is invalid.
    @@throws(illegal-format) @@static AccountId fromString(value: string)

    // Builds an AccountId from a 20-byte EVM address (HIP-583 auto-create form).
    @@static AccountId fromEvmAddress(shard: uint64, realm: uint64, address: EvmAddress)
}

// Id of a transaction
abstraction TransactionId {
  @@immutable accountId:AccountId // the account that is the payer of the transaction
  @@immutable validStart:zonedDateTime // the start time of the transaction
  @@immutable @@nullable nonce:int32 // nonce of an internal transaction

  // returns the transaction id as "account@seconds.nanos", followed by "/nonce" if there is a
  // nonce; the nanoseconds are always written with 9 digits ("…@1641088801.000000002")
  string toString()
  string toStringWithChecksum() // returns the transaction id as a string with a checksum

  // Generates a new TransactionId for the given payer account.
  @@static TransactionId generateTransactionId(accountId:Address)

  // Parses a TransactionId from its string form (see toString). The digits after the dot are the
  // nanoseconds as a number, so "…@1641088801.2" is 2 nanoseconds. Throws if the format is invalid.
  @@throws(illegal-format) @@static TransactionId fromString(transactionId:string)
}

// Single IP address representation, stored as raw network-order bytes. Today the type
// only accepts IPv4 (exactly 4 bytes), matching the consensus-node wire format, which is
// IPv4-only. IPv6 support may be added later without changing the type. Until then, IPv6
// reachability for a node is achieved via a domain name in `ServiceEndpoint.domainName`
// whose DNS AAAA record resolves to the v6 address.
type IpAddress {
    @@immutable @@minSize(4) @@maxSize(4) bytes: bytes   // 4 bytes, network byte order (IPv4); constraint widens to allow 16 bytes once IPv6 lands

    // Dotted-quad form ("10.0.0.7") today; once IPv6 lands, this returns the RFC 5952
    // canonical form for 16-byte values.
    string toString()

    // Parses an IpAddress from its textual form. Today only dotted-quad IPv4 ("10.0.0.7") is
    // accepted; everything else throws.
    @@throws(illegal-format) @@static IpAddress fromString(value: string)

    // Wraps raw network-order bytes. `value.length` must equal 4; otherwise throws.
    // Will also accept 16 bytes once IPv6 support is added.
    @@throws(illegal-format) @@static IpAddress fromBytes(value: bytes)
}

// Represents a consensus node on a network. This is the routing / fee view: clients use
// (ip, port) to reach the node and `account` to identify where its transaction fees flow.
// It is distinct from the stable node id (`nodeId`, HIP-869) that node administration
// transactions use to identify a node for create / update / delete — `account` can be
// rotated by a node update while the node id is stable across the node's lifetime.
ConsensusNode {
    @@immutable ip: IpAddress // ip address of the node (IPv4 today; extensible to IPv6)
    @@immutable port: uint16 // port of the node
    @@immutable account: AccountId // fee account of the node (NOT the stable DAB nodeId)
}

// Represents a mirror node on a network.
MirrorNode {
    // Base URL of the mirror node REST API (scheme://host[:port]/api/v1). Must be a well-formed
    // absolute URL; this is checked when the MirrorNode is created, not on the first request.
    @@immutable @@urlPattern restBaseUrl: string
}

// Represents a block node on a network, reached over gRPC.
@@finalType
BlockNode {
    @@immutable @@minLength(1) host: string   // the host name or IP address of the block node
    @@immutable port: uint16                  // the gRPC port of the block node
    @@immutable requiresTls: bool             // whether the block node is reached over TLS
}

// The zero address (0.0.0). HAPI uses this value as a clear-sentinel on update
// transactions for Address-typed fields: writing ZERO_ADDRESS to e.g. a generic-Address
// update slot removes the previously configured value (distinct from leaving the field
// at its default "unchanged"). The consensus node interprets the sentinel server-side;
// SDKs do not invent the semantic locally. Callers should not use this value as an
// actual entity id — there is no entity 0.0.0 on the network.
constant ZERO_ADDRESS: Address = Address{shard: 0, realm: 0, num: 0, checksum: ""}

// Account-typed clear-sentinel. Same role as ZERO_ADDRESS, but for AccountId-typed update
// fields (e.g. AccountUpdateTransaction.stakedAccountId, TopicUpdateTransaction.autoRenewAccount,
// TokenUpdateTransaction.autoRenewAccount). Writing ZERO_ACCOUNT_ID to such a field removes
// the previously configured account. Carries num = 0 (so exactly one identifier form is set);
// evmAddress and alias are absent. Not a real account.
constant ZERO_ACCOUNT_ID: AccountId = AccountId{shard: 0, realm: 0, num: 0, checksum: "", evmAddress: null, alias: null}

// Contract-typed clear-sentinel. Same role as ZERO_ADDRESS, but for ContractId-typed update
// fields. Carries num = 0; evmAddress is absent.
// Not a real contract.
constant ZERO_CONTRACT_ID: ContractId = ContractId{shard: 0, realm: 0, num: 0, checksum: "", evmAddress: null}

```

## Default Instances for Testing

```
// A local network (Solo, ledger id 3) with HBAR as native token. Tests run against a local network, never against a
// public one: a test that submits must not reach testnet or mainnet.
instance Network<ANY> = Network<hedera.HbarUnit>{id: [3], name: "local", nativeTokenUnit: hedera.HbarUnit.HBAR}

// An account address.
instance Address = Address{shard: 0, realm: 0, num: 1001, checksum: ""}

// An account addressed by its number.
instance AccountId = AccountId{shard: 0, realm: 0, num: 1001, checksum: ""}

// A new transaction id of the default account.
instance TransactionId = TransactionId.generateTransactionId(accountId: DEFAULT)

// A contract addressed by its number.
instance ContractId = ContractId{shard: 0, realm: 0, num: 1001, checksum: "", evmAddress: null}

// The IPv4 address of the local host.
instance IpAddress = IpAddress{bytes: [127, 0, 0, 1]}

// The consensus node of a local Solo network (`solo one-shot single deploy`).
instance ConsensusNode = ConsensusNode{ip: DEFAULT, port: 35211,
        account: AccountId{shard: 0, realm: 0, num: 3, checksum: ""}}

// The mirror node of a local Solo network.
instance MirrorNode = MirrorNode{restBaseUrl: "http://127.0.0.1:38081"}

// A block node of a local network on the default gRPC port of the block node.
instance BlockNode = BlockNode{host: "127.0.0.1", port: 40840, requiresTls: false}

// HIP-15, section "Specification": the inputs that must be rejected (all but "0.0.123-abcde", which is well formed and
// fails only the checksum validation), checked against its regex.
values HIP15_REJECTED_IDS: list<string> = ["0.00.123", "0.0.0123-vfmkw", "0.0.123-VFMKW", "0.0.123-vFmKw",
        "0.0.123#vfmkw", "0.0.123vfmkw", "0.0.123 - vfmkw", "0.123", "0.0.123.", "0.0.123-vf", "0.0.123-vfm-kw",
        "0.0.123-vfmkwxxxx"]

// Checksums that are not five lowercase letters (HIP-15); rejected by the Java, Go, Rust and Swift SDKs.
values MALFORMED_CHECKSUMS: list<string> = ["0.0.123-ntjl", "0.0.123-ntjl1", "0.0.123-"]

// Text that is no entity id: from the JavaScript, Python, C++, Java, Rust and Swift SDKs, the C++ SDK (misplaced dots
// and characters) and the Python SDK (malformed checksum separators, whitespace).
values MALFORMED_ENTITY_IDS: list<string> = ["", "0.0", "0.0.", "0.0.a", "a.b.c", "0.0.-1", "-1.-1.-1", "1.2.3.4",
        "8901000", "8.901000", ".8.90.1000.", "8..901000", "890.1000.", "0.0.1!", "o.o.e", "abc", "0.0.123#vfmkw",
        "0.0.123 - vfmkw", "0.0.123vfmkw", "0.0.123-vfm-kw", " 0.0.100 "]

// Entity ids with a HIP-15 checksum and the id of the ledger it belongs to, each recomputed with the algorithm of
// HIP-15: the vectors of HIP-15 and of the Java, JavaScript, Rust, Swift, Go and Python SDKs (0.0.123 on mainnet,
// testnet and previewnet), of the Python SDK (ledger 3), the checksum tables of the Rust and Swift SDKs (0.0.0 to
// 0.0.255 per ledger, here the first, second and last entry, and a ledger id of four bytes), and the vectors of the
// Swift (0.0.1126123), Python (0.0.100), JavaScript (0.0.321) and Go (0.0.3) SDKs.
values HIP15_CHECKSUMS: map<string, bytes> = {
    "0.0.123-vfmkw": [0], "0.0.0-uvnqa": [0], "0.0.1-dfkxr": [0], "0.0.255-hpphi": [0], "0.0.100-hhghj": [0],
    "0.0.1126123-ycfte": [0],
    "0.0.123-esxsf": [1], "0.0.0-eiyxj": [1], "0.0.1-mswfa": [1], "0.0.3-dmqui": [1], "0.0.255-rdaor": [1],
    "0.0.321-uhcxp": [1],
    "0.0.123-ogizo": [2], "0.0.0-nwkes": [2], "0.0.1-wghmj": [2], "0.0.255-aqlwa": [2],
    "0.0.1-ftsts": [3],
    "0.0.0-kenvf": [12, 31, 0, 2], "0.0.1-solcw": [12, 31, 0, 2], "0.0.255-wypmn": [12, 31, 0, 2]
}

// EIP-55, section "Test Cases": addresses in their EIP-55 form (all caps, all lower and mixed case); the same
// vectors as in evm, used here for the EVM-address form of an id.
values EIP55_ADDRESSES: list<string> = ["0x52908400098527886E0F7030069857D2E4169EE7",
        "0x8617E340B3D01FA5F11F306F4090FD50E238070D", "0xde709f2102306220921060314715629080e2fb77",
        "0x27b1fdb04752bbc536007a920d24acb045561c26", "0x5aAeb6053F3E94C9b9A09f33669435E7Ef1BeAed",
        "0xfB6916095ca1df60bB79Ce92cE3Ea74c37c5d359", "0xdbF03B407c01E7cD3CBea99509d93f8DDDC8C6FB",
        "0xD1220A0cf47c7B9Be7A2E6BA89F429762e7b9aDb"]
```

## Testing

Tests of the ids, written as given / when / then. The checksums are those of HIP-15 for the ledger ids of mainnet
(`0`), testnet (`1`) and previewnet (`2`); the comment above each test names its source.

```tests
// Source: HIP-15 (the checksum belongs to every entity id and to its ledger); the vectors of HIP15_CHECKSUMS.
@@testId("the-hip-15-checksums-are-valid-on-their-ledger")
@@rule("entity-id-checksum")
test "the HIP-15 checksums are valid on their ledger" {
    for text in keys(value: HIP15_CHECKSUMS) {
        // given
        let ledger = Network<hedera.HbarUnit>{id: HIP15_CHECKSUMS[text], name: "ledger",
                nativeTokenUnit: hedera.HbarUnit.HBAR}

        // when
        let account = AccountId.fromString(value: text)

        // then
        assertEquals(expected: substring(value: text, start: length(value: text) - 5, end: length(value: text)),
                actual: account.checksum, message: text)
        assertEquals(expected: text, actual: account.toStringWithChecksum())
        assertTrue(condition: account.validateChecksum(network: ledger), message: text)
        assertTrue(condition: Address.fromString(address: text).validateChecksum(network: ledger), message: text)
        assertTrue(condition: ContractId.fromString(value: text).validateChecksum(network: ledger), message: text)
    }
}

// Source: HIP-15; the vectors of the Java, JavaScript, Rust, Swift, Go and Python SDKs (a checksum of another ledger),
// of the Python SDK (ledgers 0 to 3) and of the Rust and Swift SDKs (a ledger id of more than one byte); the token,
// topic, schedule and contract id tests of all SDKs.
@@testId("a-hip-15-checksum-is-not-valid-on-another-ledger")
@@rule("entity-id-checksum", "checksum-validation")
test "a HIP-15 checksum is not valid on another ledger" {
    // given
    let mainnet = Network<hedera.HbarUnit>{id: [0], name: "mainnet", nativeTokenUnit: hedera.HbarUnit.HBAR}
    let testnet = Network<hedera.HbarUnit>{id: [1], name: "testnet", nativeTokenUnit: hedera.HbarUnit.HBAR}
    let previewnet = Network<hedera.HbarUnit>{id: [2], name: "previewnet", nativeTokenUnit: hedera.HbarUnit.HBAR}
    let local = Network<hedera.HbarUnit>{id: [3], name: "local", nativeTokenUnit: hedera.HbarUnit.HBAR}

    // when / then
    assertFalse(condition: AccountId.fromString(value: "0.0.123-vfmkw").validateChecksum(network: testnet))
    assertFalse(condition: AccountId.fromString(value: "0.0.123-ntjli").validateChecksum(network: previewnet))
    assertFalse(condition: Address.fromString(address: "0.0.0-kenvf").validateChecksum(network: local))
    assertFalse(condition: Address.fromString(address: "0.0.123-vfmkw").validateChecksum(network: previewnet))
    assertFalse(condition: ContractId.fromString(value: "0.0.123-ogizo").validateChecksum(network: mainnet))
}

// Source: HIP-15 (five lowercase letters); rejected by the Java, Go, Rust and Swift SDKs.
@@testId("a-malformed-checksum-is-rejected")
@@rule("entity-id-text-form")
test "a malformed checksum is rejected" {
    for text in MALFORMED_CHECKSUMS {
        // when / then
        @@expectThrows(illegal-format)
        Address.fromString(address: text)
        @@expectThrows(illegal-format)
        AccountId.fromString(value: text)
        @@expectThrows(illegal-format)
        ContractId.fromString(value: text)
    }
}

// Source: the JavaScript, Python, C++, Java, Rust and Swift SDKs; the C++ and Python SDKs.
@@testId("text-that-is-no-entity-id-is-rejected")
@@rule("entity-id-text-form")
test "text that is no entity id is rejected" {
    for text in MALFORMED_ENTITY_IDS {
        // when / then
        @@expectThrows(illegal-format)
        Address.fromString(address: text)
        @@expectThrows(illegal-format)
        AccountId.fromString(value: text)
        @@expectThrows(illegal-format)
        ContractId.fromString(value: text)
    }
}

// Source: all seven SDKs.
@@testId("an-account-id-is-read-from-and-written-as-shard-realm-num")
@@rule("entity-id-text-form")
test "an account id is read from and written as shard.realm.num" {
    for text in ["0.0.5005", "1.2.3", "10.50.25050"] {
        // when
        let id = AccountId.fromString(value: text)

        // then
        assertEquals(expected: text, actual: id.toString())
        assertNotNull(actual: id.num)
        assertNull(actual: id.evmAddress)
    }
}

// Source: the Rust and Swift SDKs.
@@testId("an-account-id-keeps-its-shard-realm-and-number")
test "an account id keeps its shard, realm and number" {
    // when
    let id = AccountId.fromString(value: "10.50.25050")

    // then
    assertEquals(expected: 10, actual: id.shard)
    assertEquals(expected: 50, actual: id.realm)
    assertEquals(expected: 25050, actual: id.num)
    assertEquals(expected: "", actual: id.checksum)
}

// Source: the Java, Rust, Go and JavaScript SDKs. Following `@@oneOf(num, evmAddress)`, the number is absent.
@@testId("a-contract-id-of-an-evm-address-keeps-its-shard-realm-and-address")
test "a contract id of an EVM address keeps its shard, realm and address" {
    // given
    let address = EvmAddress.fromString(value: "98329e006610472e6B372C080833f6D79ED833cf")

    // when
    let id = ContractId.fromEvmAddress(shard: 1, realm: 2, address: address)

    // then
    assertEquals(expected: 1, actual: id.shard)
    assertEquals(expected: 2, actual: id.realm)
    assertEquals(expected: address, actual: id.evmAddress)
    assertNull(actual: id.num)
}

// Source: the dotted-quad notation of IPv4 (RFC 791); the C++ SDK.
@@testId("an-ipv4-address-is-written-as-dotted-quad-and-needs-four-bytes")
test "an IPv4 address is written as dotted quad and needs four bytes" {
    // when
    let address = IpAddress.fromBytes(value: [192, 168, 1, 1])

    // then
    assertEquals(expected: "192.168.1.1", actual: address.toString())
    assertEquals(expected: address, actual: IpAddress.fromString(value: "192.168.1.1"))
    for size in [3, 5] {
        // when / then
        @@expectThrows(illegal-format)
        IpAddress.fromBytes(value: repeat(value: hex(text: "01"), count: size))
    }
}

// Source: the Java, Rust and Swift SDKs.
@@testId("a-transaction-id-is-read-from-and-written-as-account-seconds-nanos")
test "a transaction id is read from and written as account@seconds.nanos" {
    // given
    let text = "0.0.23847@1588539964.632521325"

    // when
    let id = TransactionId.fromString(transactionId: text)

    // then
    assertEquals(expected: text, actual: id.toString())
    assertEquals(expected: AccountId.fromString(value: "0.0.23847"), actual: id.accountId)
    assertNull(actual: id.nonce)
}

// Source: the Java, Rust and Swift SDKs.
@@testId("a-transaction-id-keeps-its-nonce")
test "a transaction id keeps its nonce" {
    // given
    let text = "0.0.23847@1588539964.632521325/4"

    // when
    let id = TransactionId.fromString(transactionId: text)

    // then
    assertEquals(expected: text, actual: id.toString())
    assertEquals(expected: 4, actual: id.nonce)
}

// Source: the Rust, Swift, Java and Python SDKs.
@@testId("text-that-is-no-transaction-id-is-rejected")
test "text that is no transaction id is rejected" {
    for text in ["0.0.31415?1641088801.2", "0.0.31415/1641088801.2", "0.0.31415?scheduled/1412@1641088801.2",
            "0.0.23847.1588539964.632521325/4", "0.0.23847@1588539964/4", "0.0.123@abc.def"] {
        // when / then
        @@expectThrows(illegal-format)
        TransactionId.fromString(transactionId: text)
    }
}

// Source: the Java, Rust, Swift, JavaScript and Python SDKs (the canonical string form carries no checksum).
@@testId("tostring-omits-the-checksum-and-tostringwithchecksum-keeps-it")
@@rule("entity-id-text-form")
test "toString omits the checksum and toStringWithChecksum keeps it" {
    // given
    let id = AccountId.fromString(value: "0.0.123-esxsf")

    // when / then
    assertEquals(expected: "0.0.123", actual: id.toString())
    assertEquals(expected: "0.0.123-esxsf", actual: id.toStringWithChecksum())
}

// Source: HIP-583 (the EVM-address form of an id is shard.realm and the address without "0x", in lower case:
// 0.0.b794f5ea0ba39494ce839613fffba74279579268); the Java, Rust, JavaScript, Go and Python SDKs write it so. The
// addresses are those of EIP55_ADDRESSES.
@@testId("a-contract-id-and-an-account-id-of-an-evm-address-are-read-from-and-written-as-shard-realm-address")
@@rule("evm-entity-id-text-form")
test "a contract id and an account id of an EVM address are read from and written as shard.realm.<address>" {
    for checksummed in EIP55_ADDRESSES {
        // given
        let address = EvmAddress.fromString(value: checksummed)
        let digits = toHex(value: address.bytes)

        // when
        let contract = ContractId.fromString(value: "1.2." + digits)
        let account = AccountId.fromString(value: "0.0." + digits)

        // then
        assertEquals(expected: ContractId.fromEvmAddress(shard: 1, realm: 2, address: address), actual: contract)
        assertEquals(expected: "1.2." + digits, actual: contract.toString())
        assertEquals(expected: address, actual: account.evmAddress)
        assertNull(actual: account.num)
        assertEquals(expected: "0.0." + digits, actual: account.toString())
    }
}

// Source: HIP-583 and HIP-15 (no other formats are accepted): the "0x" belongs to the stand-alone Ethereum address,
// not to an id, and an id is written in lower case.
@@testId("an-id-with-0x-or-upper-case-hex-digits-in-its-evm-address-form-is-rejected")
@@rule("evm-entity-id-text-form")
test "an id with 0x or upper case hex digits in its EVM-address form is rejected" {
    for checksummed in EIP55_ADDRESSES {
        // when / then
        @@expectThrows(illegal-format)
        ContractId.fromString(value: "1.2." + checksummed)
        @@expectThrows(illegal-format)
        AccountId.fromString(value: "0.0." + checksummed)
    }

    // when / then
    @@expectThrows(illegal-format)
    ContractId.fromString(value: "1.2.B794F5EA0BA39494CE839613FFFBA74279579268")
}

// Source: the Java, Go and Swift SDKs (an account id built from an EVM address keeps that address, even a long-zero
// one, and has no number; the JavaScript SDK decodes a long-zero address to its number instead). Exactly one of num,
// evmAddress and alias is set.
@@testId("an-account-id-of-a-long-zero-evm-address-keeps-the-address-and-has-no-number")
test "an account id of a long-zero EVM address keeps the address and has no number" {
    // given
    let address = EvmAddress.fromString(value: "0x00000000000000000000000000000000000004d2")

    // when
    let id = AccountId.fromEvmAddress(shard: 1, realm: 2, address: address)

    // then
    assertNull(actual: id.num)
    assertEquals(expected: address, actual: id.evmAddress)
    assertEquals(expected: 1, actual: id.shard)
    assertEquals(expected: 2, actual: id.realm)
}

// Source: the Rust and Swift SDKs (the digits after the dot are the nanoseconds as a number) and the Java and Go SDKs
// (nanoseconds with a leading zero).
@@testId("the-nanoseconds-of-a-transaction-id-are-a-number-of-nanoseconds")
test "the nanoseconds of a transaction id are a number of nanoseconds" {
    // when
    let short = TransactionId.fromString(transactionId: "0.0.31415@1641088801.2")
    let padded = TransactionId.fromString(transactionId: "0.0.31415@1641088801.000000002")
    let leadingZero = TransactionId.fromString(transactionId: "0.0.4163533@1681876267.054802581")

    // then
    assertEquals(expected: padded, actual: short)
    assertEquals(expected: "0.0.4163533@1681876267.054802581", actual: leadingZero.toString())
}

// Source: the Python and Java SDKs.
@@testId("a-transaction-id-without-a-valid-start-of-seconds-and-nanoseconds-is-rejected")
test "a transaction id without a valid start of seconds and nanoseconds is rejected" {
    for text in ["invalid_string", "0.0.123@12345", "0.0.123@1234567890.1234567890"] {
        // when / then
        @@expectThrows(illegal-format)
        TransactionId.fromString(transactionId: text)
    }
}

// Source: the C++ SDK (100,000 ids), the Go SDK (concurrently) and the Python SDK (the payer is kept).
@@testId("generated-transaction-ids-keep-their-payer-and-differ")
@@rule("consensusnode.transactions/valid-start")
test "generated transaction ids keep their payer and differ" {
    // given
    let payer = DEFAULT(Address)

    // when
    let first = TransactionId.generateTransactionId(accountId: payer)
    let second = TransactionId.generateTransactionId(accountId: payer)

    // then
    assertEquals(expected: AccountId.fromString(value: "0.0.1001"), actual: first.accountId)
    assertEquals(expected: AccountId.fromString(value: "0.0.1001"), actual: second.accountId)
    assertNotEquals(unexpected: first, actual: second)
}

// Source: HIP-15, section "Specification": the inputs that must be rejected (all but "0.0.123-abcde", which is well
// formed and fails only the checksum validation), checked against its regex.
@@testId("the-inputs-that-hip-15-rejects-are-rejected")
@@rule("entity-id-text-form", "checksum-validation")
test "the inputs that HIP-15 rejects are rejected" {
    for text in HIP15_REJECTED_IDS {
        // when / then
        @@expectThrows(illegal-format)
        Address.fromString(address: text)
        @@expectThrows(illegal-format)
        AccountId.fromString(value: text)
        @@expectThrows(illegal-format)
        ContractId.fromString(value: text)
    }

    // when / then: the checksum of another address does not validate
    assertFalse(condition: Address.fromString(address: "0.0.123-abcde").validateChecksum(
            network: Network<hedera.HbarUnit>{id: [0], name: "mainnet", nativeTokenUnit: hedera.HbarUnit.HBAR}))
}

// Source: the Java, JavaScript and Go SDKs (the nanoseconds are written with 9 digits, the nonce follows after "/").
@@testId("a-transaction-id-is-written-with-9-digits-of-nanoseconds")
test "a transaction id is written with 9 digits of nanoseconds" {
    // when
    let id = TransactionId.fromString(transactionId: "0.0.31415@1641088801.2/4")

    // then
    assertEquals(expected: "0.0.31415@1641088801.000000002/4", actual: id.toString())
}

// Source: the C++ SDK (127.0.0.1); the rejections follow from "only dotted-quad IPv4" of this spec (a port or a leading
// zero is no dotted quad; the Swift SDK cannot read "127.0.0.1:50211" either).
@@testId("an-ipv4-address-is-read-only-from-a-dotted-quad-of-numbers-up-to-255")
test "an IPv4 address is read only from a dotted quad of numbers up to 255" {
    // when
    let localhost = IpAddress.fromString(value: "127.0.0.1")

    // then
    assertEquals(expected: IpAddress.fromBytes(value: hex(text: "7f000001")), actual: localhost)
    assertEquals(expected: "127.0.0.1", actual: localhost.toString())
    for text in ["256.0.0.1", "1.2.3", "127.0.0.1:50211", "01.2.3.4"] {
        // when / then
        @@expectThrows(illegal-format)
        IpAddress.fromString(value: text)
    }
}

// Source: this spec (`rule:checksum-validation`): HIP-15 defines no checksum for an id without one or for an id in its
// EVM form, so nothing contradicts the network.
@@testId("an-id-without-a-checksum-is-valid-on-every-network")
@@rule("checksum-validation")
test "an id without a checksum is valid on every network" {
    // given
    let mainnet = Network<hedera.HbarUnit>{id: [0], name: "mainnet", nativeTokenUnit: hedera.HbarUnit.HBAR}
    let local = Network<hedera.HbarUnit>{id: [3], name: "local", nativeTokenUnit: hedera.HbarUnit.HBAR}

    // when / then
    assertTrue(condition: Address.fromString(address: "0.0.123").validateChecksum(network: mainnet))
    assertTrue(condition: Address.fromString(address: "0.0.123").validateChecksum(network: local))
    assertTrue(condition: AccountId.fromString(value: "0.0.52908400098527886e0f7030069857d2e4169ee7")
            .validateChecksum(network: mainnet))
    assertTrue(condition: ContractId.fromString(value: "1.2.52908400098527886e0f7030069857d2e4169ee7")
            .validateChecksum(network: local))
}
```

## Questions & Comments

- [@hendrikebbers](https://github.com/hendrikebbers): Should we rename `Ledger` to `Network`?
  > [@oGranny](https://github.com/oGranny): In `ledger.config` we have `NetworkSetting` which does not match with `Ledger`, I think either we should rename `Ledger` to `Network` or `NetworkSetting` to `LedgerSetting`
- [@oGranny](https://github.com/oGranny): what are the rules for assigning and creating `Ledger.id` bytes?
- `ConsensusNode` does not carry the stable DAB `nodeId` (HIP-869) yet. Adding it is deferred until the
  typed-identifier roll-out (see `docs/missing-features.md` §3.1); see also the *Questions & Comments* in
  `consensus-node-admin-client/transactions-nodes.md`.
- **`TransactionId` has no `scheduled` flag.** HAPI's `TransactionID` carries a `scheduled` boolean that marks the id
  of a transaction executed by a schedule; the inner transaction has the same account and valid start as the
  `ScheduleCreate` / `ScheduleSign` transaction, and only this flag tells them apart. Without it,
  `ScheduleCreateReceipt.scheduledTransactionId` and `ScheduleSignReceipt.scheduledTransactionId` are equal to the id of
  the schedule transaction itself, and querying the receipt of the scheduled transaction returns the receipt of the
  schedule transaction. The Java implementation has no workaround. Should `TransactionId` gain a `scheduled` field
  (and `toString` / `fromString` the `?scheduled` suffix of the V2 SDKs)?
- **The default `MirrorNode` instance has no `/api/v1`.** `instance MirrorNode` uses `http://127.0.0.1:38081`, but
  `MirrorNode.restBaseUrl` and [`mirror-node-http.md`](../mirror-node-client/mirror-node-http.md) require the base URL
  to include the API version segment (`scheme://host[:port]/api/v1`). A client built from the default instance calls
  `http://127.0.0.1:38081/accounts/...` instead of `.../api/v1/accounts/...`. Should the instance be
  `http://127.0.0.1:38081/api/v1`, or should `restBaseUrl` be the host only and the prefix be added by the client?
