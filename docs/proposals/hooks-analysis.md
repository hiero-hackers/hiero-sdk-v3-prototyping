# Hooks (HIP-1195): Analysis of the V2 SDKs and a First V3 API Proposal

Status: **draft proposal, deferred** (2026-12-10). Not part of `spec/`. Hooks have the lowest priority of the missing
features: on mainnet there has been no `HookStore` transaction in the last ~20 months (on testnet there are some), and
the hook endpoints of the mirror node REST API are disabled on both public networks. Revisit when hooks are used on
mainnet. Closes the analysis part of [`missing-features.md`](../missing-features.md) §1.7.

## 1. The protocol in short

Source: [HIP-1195](https://hips.hedera.com/hip/hip-1195) and the vendored protobufs (`tooling/protobuf/consensus-node/services/hook_*.proto`,
`basic_types.proto`, `crypto_create.proto`, `crypto_update.proto`, `contract_create.proto`, `contract_update.proto`,
`contract_types.proto`, `response_code.proto`).

- A **hook** is a program that an account or a contract (its *owner*) attaches to itself under a 64-bit **hook id** of
  its own choosing. Hook ids need not be sequential. The id of a hook is `HookId(HookEntityId owner, int64 hookId)`, and
  `HookEntityId` is either an `AccountID` or a `ContractID`.
- **Extension point:** today only `ACCOUNT_ALLOWANCE_HOOK`. **Program kind:** today only the **EVM hook**. This is the
  bytecode of an existing contract that runs at address `0x16d` with **its own storage** and with the privileges of the
  owner. `HookCreationDetails` and `HookCall` use protobuf `oneof`s so that more kinds can be added later.
- **Lifecycle:**
  - **Create:** a hook is created with the `hook_creation_details` of `CryptoCreate`, `CryptoUpdate`, `ContractCreate` or
    `ContractUpdate`. The fields are `extension_point`, `hook_id`, `evm_hook{spec{contract_id}, storage_updates}` and an
    optional `admin_key`.
  - **Delete:** a hook is deleted with `hook_ids_to_delete`, which only the two update transactions have. In an update,
    the deletions run first and then the creations, so a hook can be replaced atomically under the same id.
  - **Preconditions for deleting:** a hook can only be deleted when it has no storage slots
    (`HOOK_DELETION_REQUIRES_ZERO_STORAGE_SLOTS`). An account or contract can only be deleted when it has no hooks
    (`TRANSACTION_REQUIRES_ZERO_HOOKS`).
- **Storage:** `HookStore` (HAPI `HookStoreTransactionBody`, function `HookStore` = 111) sets or clears EVM storage
  directly, without a contract call.
  - **Signature:** the owner's key or the hook's admin key must sign it.
  - **Two kinds of update:** a single slot (`key`, `value`), or entries of a Solidity mapping (`mapping_slot` + entries
    addressed by `key` or by `preimage`).
  - **Value rules:** keys and values have at most 32 bytes in *minimal representation*, i.e. no leading zeros. An empty
    value clears the slot.
- **Call:** only `CryptoTransfer` calls hooks. Each leg can carry a `HookCall{hook_id, evm_hook_call{data, gas_limit}}`:
  - **HBAR or fungible-token leg (`AccountAmount`):** `oneof {pre_tx_allowance_hook, pre_post_tx_allowance_hook}`.
  - **`NftTransfer`:** the same choice separately for the sender (`pre_tx_sender_…` / `pre_post_tx_sender_…`) and for the
    receiver (`pre_tx_receiver_…` / `pre_post_tx_receiver_…`).
  - **Owner:** the call site implies the owner of the hook, namely the account of the leg.
  - **What the hook decides:** it must return `true`, i.e. `allow(...)`, or `allowPre(...)` and then `allowPost(...)`.
  - **Restrictions:**
    - Not together with `is_approval` on the same leg (`CANNOT_SET_HOOKS_AND_APPROVAL`).
    - Not in airdrops (`HOOKS_ARE_NOT_SUPPORTED_IN_AIRDROPS`).
    - Only in a *top-level* CryptoTransfer, so not inside a batch or a schedule
      (`HOOKS_EXECUTIONS_REQUIRE_TOP_LEVEL_CRYPTO_TRANSFER`). *Creating* hooks is allowed in batches and schedules.
  - **Cost:** the payer of the transaction pays the gas, at most `gas_limit` per hook.
- **Results:** every hook execution produces a synthetic child `ContractCall` whose `ContractFunctionResult` carries
  `executed_hook_id` (field 7). `HookDispatch` (function 110) is an internal dispatch of the network, not a transaction
  that users send.
- **Fees:** sub-type `CRYPTO_TRANSFER_WITH_HOOKS` (already in `queries-fee.md`). Status codes 499–528 (already in
  `status.md`).

## 2. How the V2 SDKs implement it

Checkouts analysed:

| SDK | Commit | Date |
|---|---|---|
| Java | `f917e67b3` | 2026-08-17 |
| JS | `83dd15c` | 2026-04-02 |
| Go | `eb2a9bd` | 2026-04-06 |
| Rust | `9ae3b3f` | 2026-04-06 |
| C++ | `f1537cc` | 2026-04-07 |
| Swift | `f8e0a10` | 2026-04-02 |
| Python | `56c884a` | 2026-02-13 (old) |

### 2.1 Common shape (reference: Java)

All SDKs except Python translate the protobufs almost 1:1 into SDK types:

| Concept | Java V2 |
|---|---|
| Extension point | `enum HookExtensionPoint { ACCOUNT_ALLOWANCE_HOOK }` |
| Program | `abstract EvmHookSpec(contractId)` ← `EvmHook(contractId, List<EvmHookStorageUpdate>)` |
| Hook to create | `HookCreationDetails(extensionPoint, long hookId, EvmHook, @Nullable Key adminKey)` |
| Id | `HookId(HookEntityId, long)`, `HookEntityId(AccountId \| ContractId)` |
| Call | `abstract HookCall(hookId, EvmHookCall)` ← `FungibleHookCall(+FungibleHookType)`, `NftHookCall(+NftHookType)` |
| Call data | `EvmHookCall(byte[] data, long gasLimit)` |
| Timing (+ side) | `FungibleHookType { PRE_TX_ALLOWANCE_HOOK, PRE_POST_TX_ALLOWANCE_HOOK }`, `NftHookType { PRE_HOOK_SENDER, PRE_POST_HOOK_SENDER, PRE_HOOK_RECEIVER, PRE_POST_HOOK_RECEIVER }` |
| Storage | `abstract EvmHookStorageUpdate` ← `EvmHookStorageSlot(key, value)`, `EvmHookMappingEntries(mappingSlot, entries)`; `EvmHookMappingEntry.ofKey / withPreimage` |
| Transaction | `HookStoreTransaction(hookId, storageUpdates)` |
| On create transactions | `AccountCreate/ContractCreate.addHook / setHooks / getHooks` |
| On update transactions | `AccountUpdate/ContractUpdate.addHookToCreate / setHooksToCreate / addHookToDelete(Long) / setHooksToDelete` |
| On transfers | `TransferTransaction.addHbarTransferWithHook(AccountId, Hbar, FungibleHookCall)`, `addTokenTransferWithHook(TokenId, AccountId, long, FungibleHookCall)`, `addNftTransferWithHook(NftId, sender, receiver, NftHookCall, NftHookCall)` |

### 2.2 Differences between the SDKs

| Topic | Java | JS | Go | Rust | C++ | Swift |
|---|---|---|---|---|---|---|
| `EvmHookSpec` as its own type | yes (base class) | no | embedded, unexported | yes (composition) | yes | no |
| `HookEntityId` supports contracts | yes | **no** | yes | field yes, `new()` account only | **no** | yes |
| Fungible timing enum | `PRE_TX_ALLOWANCE_HOOK`, `PRE_POST_TX_…` | as Java | **`PRE_HOOK`, `PRE_POST_HOOK`** | as Java | as Java + `UNINITIALIZED` | **NFT names (sender/receiver)** |
| NFT timing enum | 4 values (side × timing) | as Java | as Java | as Java | **`PRE_HOOK`, `PRE_POST_HOOK`** (side from argument position) | **`preHook`, `prePostHook`** – the two enums are swapped compared with Java |
| Storage update | class hierarchy | class hierarchy | interface | `enum` (sum type) | **one class with 2 optionals** | **one struct with 2 optionals** |
| Mapping updates can be built by users | yes | yes | yes | **no** (types not re-exported) | yes | yes |
| Update method names | `addHookToCreate / addHookToDelete` | as Java | as Java | `add_hook / delete_hook` | as Java | as Java |
| Hooks on airdrops | no | no | no | no (internal only) | no | **yes, inherited – the network rejects them** |
| Hooks survive `fromBytes` of create/update | yes | **no** | yes | yes | – | – |
| Python | – | – | – | – | – | – |

Python has no hook API: the local checkout only contains generated protobuf code from before the protobufs were renamed.

### 2.3 Gaps common to all SDKs

- **No client-side validation.** No SDK checks the 32-byte limit, the minimal representation (no leading zeros) or the
  gas limit; the network rejects such values with `EVM_HOOK_STORAGE_UPDATE_BYTES_*` or `HOOK_CREATION_BYTES_*`. The Java
  Javadoc *mentions* "max 32 bytes, minimal representation", but the code does not enforce it.
- **No results.** No SDK exposes `executed_hook_id` of `ContractFunctionResult`, so the child records of hook
  executions cannot be linked to their hook. The only way left is the call order in HIP-1195.
- **Approval vs. hook.** No SDK models the mutual exclusion in its types; the network answers
  `CANNOT_SET_HOOKS_AND_APPROVAL`.
- **Restrictions not documented.** Neither the restriction to top-level transfers (no batch, no schedule) nor the
  preconditions for deleting are documented in the API.

### 2.4 Bugs found

The transfer methods of the V2 SDKs *merge* legs for the same account. Hook calls are lost in that merge:

| SDK | Behaviour |
|---|---|
| Java | `doAddHbarTransfer` merges by account and ignores the hook of the second call (`TransferTransaction.java:145-158`). `doAddTokenTransfer` overwrites the hook, **even with `null`** (`AbstractTokenTransferTransaction.java:89-94`). |
| JS | The merge drops the new hook (`TransferTransaction.js:188-194`, `AbstractTokenTransferTransaction.js:136-145`). Hooks of create/update transactions are lost in `_fromProtobuf`. `EvmHookCall` turns `gasLimit = 0` into `null`. |
| Go | The merge always overwrites, so `AddHbarTransferWithHook` followed by `AddHbarTransfer` sets the hook back to `nil` (`transfer_transaction.go:187`, `:310`). |
| Rust | The token-transfer merge drops the hook. `add_evm_hook` hard-codes `hookId = 1`. A leftover, unused `HookType` enum with 6 values. |
| C++ | The merge drops the hook (`TransferTransaction.cc:342-365`). |
| Swift | Hook methods on airdrops. When decoding, the fungible hook type is guessed from the *sign of the amount*. Merge: the most sensible of all (a non-nil hook replaces, nil keeps). |

**Lessons for V3:**

1. **No implicit merging of legs.** V3 already has immutable lists of legs instead of `add…` with merging.
2. **Model which side a hook belongs to through the field, not through the enum.** Sender and receiver are fields of
   `NftTransfer`; the enum only carries the timing. The swapped enums in Swift/C++ show that the combined enum confuses
   people.
3. **Validate the value rules in the SDK.**
4. **Expose `executedHookId`.**

## 3. Where V3 stands today

- **Mirror node:** specified in `mirror-node-account.md`: `Hook`, `HookStorage`, `getHooks`, `getHookStorage`. It also
  has its own `HookExtensionPoint` and `HookType` enums in the namespace `mirrornode.account`.
- **Consensus node:** nothing.
  - `transactions-contracts.md` says explicitly that the HIP-1195 fields are "not exposed".
  - `RequestType` already has `HOOK_DISPATCH(110)` and `HOOK_STORE(111)`.
  - `BasicFeeSubType` already has `CRYPTO_TRANSFER_WITH_HOOKS`.
  - `BasicTransactionStatus` already has the hook status codes.
- **Transfer legs:** `HbarTransfer`, `TokenTransfer` and `NftTransfer` are immutable value types with `approved: bool`.
  `TokenAirdropTransaction` *reuses* `TokenTransfer` and `NftTransfer`.

## 4. First V3 API proposal

The proposal was checked against a scratch copy of `spec/` with `metalang validate`. It adds no error and no warning;
the only new findings are two INFOs about the missing `## Testing` section of the two new files.

### 4.1 New base namespace `hooks` (`spec/base/hooks.md`)

**Why a base namespace:**

- **No cycle:** `ContractFunctionResult` in `consensusnode.transactions` needs `HookId`, and the hook transaction needs
  `Transaction`. With the shared types in a separate namespace, there is no cycle between namespaces.
- **One enum for both sides:** the mirror node can import `HookExtensionPoint` instead of declaring its own. This is the
  same pattern as `token` (`TokenType` for the write and the read side).

```
namespace hooks
requires {AccountId, ContractId} from ledger
requires {Authority} from authority

// The point of a transaction at which a hook is called.
enum HookExtensionPoint {
    ACCOUNT_ALLOWANCE_HOOK    // called to approve a transfer in place of a signature or an allowance
}

// Identifies a hook: the entity that owns it and the id the owner chose for it.
@@oneOf(accountId, contractId)
HookId {
    @@immutable @@nullable accountId: AccountId     // the account that owns the hook
    @@immutable @@nullable contractId: ContractId   // the contract that owns the hook
    @@immutable hookId: int64                       // the id of the hook, unique per owner
}

// The program a hook runs.
@@sealed(EvmHook) abstraction HookProgram {}

// A hook programmed in EVM bytecode: the bytecode of an existing contract, executed with storage of its own.
@@finalType
EvmHook extends HookProgram {
    @@immutable contractId: ContractId                                   // the contract whose bytecode the hook runs
    @@immutable @@default([]) initialStorage: list<EvmHookStorageUpdate>  // storage the hook starts with
}

// A hook that a transaction creates for the entity it creates or updates.
@@finalType
HookDefinition {
    @@immutable hookId: int64                             // the id of the new hook; must not be in use by the owner
    @@immutable extensionPoint: HookExtensionPoint
    @@immutable program: HookProgram
    // May delete the hook and change its storage. Without it only the owner can.
    @@immutable @@nullable adminAuthority: Authority
}

// A change of the storage of an EVM hook.
@@sealed(EvmHookStorageSlot, EvmHookMappingEntries) abstraction EvmHookStorageUpdate {}

// Sets or clears one storage slot. Key and value are big-endian numbers of at most 32 bytes.
@@finalType
EvmHookStorageSlot extends EvmHookStorageUpdate {
    @@immutable @@maxSize(32) key: bytes
    @@immutable @@maxSize(32) @@default([]) value: bytes   // empty clears the slot
}

// Sets or clears entries of a Solidity mapping whose base slot is `mappingSlot`.
@@finalType
EvmHookMappingEntries extends EvmHookStorageUpdate {
    @@immutable @@maxSize(32) mappingSlot: bytes
    @@immutable @@minSize(1) entries: list<EvmHookMappingEntry>
}

// One entry of a Solidity mapping, addressed by its key or by the preimage the key is the Keccak-256 hash of.
@@oneOf(key, preimage)
@@finalType
EvmHookMappingEntry {
    @@immutable @@nullable @@maxSize(32) key: bytes
    @@immutable @@nullable preimage: bytes
    @@immutable @@maxSize(32) @@default([]) value: bytes   // empty removes the entry
}

// When an allowance hook is called during a transfer.
enum AllowanceHookMode {
    PRE         // once before the transfer, method allow(...)
    PRE_POST    // before the transfer, method allowPre(...), and after it, method allowPost(...)
}

// How a hook is called.
@@sealed(EvmHookCall) abstraction HookCallSpec {}

// A call of an EVM hook.
@@finalType
EvmHookCall extends HookCallSpec {
    @@immutable @@default([]) data: bytes   // passed to the hook as HookContext.data
    @@immutable gasLimit: uint64            // the transaction payer pays for at most this gas
}

// A call of an allowance hook of the account whose transfer it authorizes.
@@finalType
AllowanceHookCall {
    @@immutable hookId: int64    // the id of the hook; its owner is the account of the transfer
    @@immutable mode: AllowanceHookMode
    @@immutable call: HookCallSpec
}
```

Plus a behaviour rule in the `## Description`:

> `rule:hook-lifecycle` In an update, the hooks to delete are deleted before the hooks to create are created. A hook
> can only be deleted when its storage is empty, and an account or contract only when it has no hooks.

### 4.2 New transaction (`spec/consensus-node-client/transactions-hooks.md`)

```
namespace consensusnode.transactions.hooks
requires {HookId, EvmHookStorageUpdate} from hooks
requires {Receipt, Transaction} from consensusnode.transactions

// Sets and clears storage slots of an EVM hook, in the order of the list.
// Must be signed by the owner of the hook or by its admin authority.
@@finalType
HookStoreTransaction extends Transaction<HookStoreReceipt, HookStoreTransaction> {
    @@immutable hookId: HookId
    @@immutable @@minSize(1) storageUpdates: list<EvmHookStorageUpdate>
}

@@finalType
HookStoreReceipt extends Receipt {
}
```

### 4.3 Changes to existing specs

```
// transactions-accounts.md  (requires {AllowanceHookCall, HookDefinition} from hooks)
AccountCreateTransaction  { ... @@immutable @@default([]) hooks: list<HookDefinition> }
AccountUpdateTransaction  { ... @@immutable @@default([]) hooksToDelete: set<int64>             // deleted first
                                @@immutable @@default([]) hooksToCreate: list<HookDefinition> } // created afterwards
HbarTransfer   { ... @@immutable @@nullable allowanceHook: AllowanceHookCall }
TokenTransfer  { ... @@immutable @@nullable allowanceHook: AllowanceHookCall }
NftTransfer    { ... @@immutable @@nullable senderAllowanceHook: AllowanceHookCall
                     @@immutable @@nullable receiverAllowanceHook: AllowanceHookCall }

// transactions-contracts.md  (requires {HookDefinition} from hooks)
ContractCreateTransaction { ... @@immutable @@default([]) hooks: list<HookDefinition> }
ContractUpdateTransaction { ... hooksToDelete: set<int64>, hooksToCreate: list<HookDefinition> (as for accounts) }

// transactions.md  (requires {HookId} from hooks)
ContractFunctionResult { ... @@immutable @@nullable executedHookId: HookId }  // set on the child record of a hook execution

// mirror-node-account.md: import HookExtensionPoint from hooks instead of declaring it
```

Java usage, with the record constructors the generator produces today (sketch):

```java
// Account alice attaches allowance hook 1, implemented by the contract hookContract
var hook = new HookDefinition(1, HookExtensionPoint.ACCOUNT_ALLOWANCE_HOOK,
        new EvmHook(hookContract, List.of()), null);
// AccountUpdateTransaction(..., hooksToDelete = Set.of(), hooksToCreate = List.of(hook))

// Bob debits alice without her signature; hook 1 of alice decides with the passcode in data
var call = new AllowanceHookCall(1, AllowanceHookMode.PRE, new EvmHookCall(passcode, 30_000));
var transfer = new TransferTransaction(List.of(
        new HbarTransfer(alice, new Hbar(-10, HbarUnit.HBAR), false, call),
        new HbarTransfer(bob, new Hbar(10, HbarUnit.HBAR), false, null)), List.of(), List.of());
```

### 4.4 Design decisions in the proposal

| Decision | Instead of (V2) | Reason |
|---|---|---|
| **`AllowanceHookCall` + `AllowanceHookMode { PRE, PRE_POST }`.** The side (sender/receiver) is decided by the *field* on `NftTransfer`. | `FungibleHookCall` / `NftHookCall` with two enums (2 and 4 values) | One call type for all legs, and no combinations that do not fit the field. The swapped enums in Swift/C++ show how error-prone the V2 shape is. The protobuf `oneof pre_tx… / pre_post_tx…` maps directly to the enum. |
| **`hookId: int64` in the call, no `HookId`.** | Rust also allows a full `HookId` | Protobuf says the call site implies the owner; `HookCall.id` today only has `hook_id`. |
| **`HookId` with `@@oneOf(accountId, contractId)`.** | `HookEntityId` as its own wrapper type | The guideline keeps `@@oneOf` for a choice between scalar fields; one wrapper level fewer. |
| **`@@sealed` abstractions with one arm** (`HookProgram`, `HookCallSpec`). | `EvmHookSpec` base class (Java/Rust/C++) or none (JS/Swift) | Follows the protobuf `oneof` (meant to be extended) and ADR-0011. A second hook kind does not change the field types. |
| **`EvmHookStorageUpdate` as a sealed type, `EvmHookMappingEntry` with `@@oneOf(key, preimage)`.** | One class with two optionals (C++/Swift) | ADR-0011: model a choice as a type. |
| **`hooksToDelete: set<int64>`, `hooksToCreate: list<…>`.** | `List<Long>` for both | Deleting is an unordered set (an id twice makes no sense). Creating keeps the list because `HOOK_ID_REPEATED_IN_CREATION_DETAILS` is a network-side rule on the elements. |
| **`initialStorage` instead of `storageUpdates` on `EvmHook`.** | `storageUpdates` | When the hook is created, it is the initial storage, not an update. |
| **`adminAuthority` instead of `adminKey`.** | `Key` | V3 convention (`ContractCreateTransaction.adminAuthority`). |
| **`@@maxSize(32)` on keys and values.** | No validation | Covers the 32-byte limit with the generic validation. The rule "minimal representation" is still open (Q2). |
| **The hook fields sit directly on the existing legs.** | `add…WithHook` methods | V3 has no `add…` API; the legs are immutable values. Airdrops reuse the legs, see Q3. |
| **No typed helper** (e.g. `allow(...)` ABI encoding, deploy + attach in one step). | – | That belongs in `enterprise.service.*` (convenience layer). `EvmHookCall.data` stays `bytes`, like `callData` of `ContractCallTransaction`. |

## 5. Open questions

1. **Approval vs. hook on the same leg.** `approved: bool` and `allowanceHook` are mutually exclusive
   (`CANNOT_SET_HOOKS_AND_APPROVAL`), but `@@oneOrNoneOf` only covers nullable fields.
   - **Option a)** Extend `@@oneOrNoneOf` so that a `bool` arm counts as "set" when it is `true`. This is a change to
     the meta-language: grammar, rule and fixture.
   - **Option b)** Replace `approved` with a sealed `DebitAuthorization` (`Allowance` | `AllowanceHook(call)`).
     Cleaner, but bigger, and it changes the airdrop as well.
   - Recommendation: **a)**, in line with "annotations over API surface".
2. **Minimal representation.** Should the SDK *normalise* keys and values (strip leading zeros; the EVM value is the
   same) or *reject* them?
   - Recommendation: normalise, as a rule `rule:minimal-storage-bytes`, because a `bytes32` from an ABI encoding has
     leading zeros in almost every case.
   - The alternative is a new validation annotation such as `@@minimalBytes`.
3. **Hooks in airdrops, batches and schedules.** `TokenAirdropTransaction` reuses `TokenTransfer` and `NftTransfer`, so
   the hook fields would be settable there, although the network rejects them. Batches and schedules contain normal
   `TransferTransaction`s with hooks, which a type cannot exclude anyway.
   - Proposal: no separate leg types; instead a rule `rule:hooks-top-level-transfer-only` that names the three cases in
     the documentation.
   - Open: should the SDK check this *before* sending (airdrop yes, batch/schedule only when they are assembled)?
4. **`@@minSize(1)` on `HookStoreTransaction.storageUpdates`.** Does the network reject an empty list? If not, drop the
   annotation.
5. **Value range of the hook id.** Protobuf has `int64` with no stated range, and the network knows `INVALID_HOOK_ID`.
   The mirror node spec uses `@@min(1)` for the `hookId` filter of `getHooks` and `@@min(0)` for `getHookStorage`.
   Which is right? Clarify with the consensus node team and then use the same annotation everywhere.
6. **`gasLimit: uint64` vs. `gas: int64 @@min(0)`.** `ContractCreateTransaction` follows the wire type `int64`, and
   `EvmHookCall` follows the wire type `uint64`. Should they be the same?
7. **Mirror node types.**
   - `Hook.contractId` and `ownerId` are `Address`. Should they become `ContractId` and a `HookId`-like owner?
   - Should the mirror-node enum `HookType { EVM }` move to `hooks` too?
8. **TCK.** There are no hook methods in `tooling/tck/bindings` yet; the TCK test plan for HIP-1195 still has to be
   checked.
