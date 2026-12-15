# Token Custom Fees (HIP-18): Analysis of the V2 SDKs and a First V3 API Proposal

Status: **draft proposal**, not yet part of `spec/`. Covers the HTS part of [`missing-features.md`](../missing-features.md)
§3.3. Custom fees on topics (HIP-991) and `CustomFeeLimit` are deferred: on mainnet, 1 of the 1000 newest topics
(2026-11-11 to 2026-12-10) has custom fees, while 40 of the 300 newest tokens do (measured 2026-12-10 via the public
mirror node). The model below is designed so that HIP-991 can be added without a break (§5).

## 1. The protocol in short

Source: `tooling/protobuf/consensus-node/services/custom_fees.proto`, `token_create.proto`,
`token_fee_schedule_update.proto`, `token_get_info.proto`, `transaction_record.proto`, `response_code.proto`.

- **`CustomFee`** = `oneof {fixed_fee, fractional_fee, royalty_fee}` + `fee_collector_account_id` +
  `all_collectors_are_exempt` (HIP-573).
- **Fee types:**
  - **`FixedFee{amount, denominating_token_id}`:** a fixed amount per transfer, charged to the sender.
    - Without a token, the amount is in tinybars (HBAR).
    - The token can be any token; it must be fungible (`CUSTOM_FEE_DENOMINATION_MUST_BE_FUNGIBLE_COMMON`).
    - **`0.0.0` in `TokenCreate`** stands for "the new token itself" and is replaced by its id.
    - Allowed for every token type.
  - **`FractionalFee{fractional_amount: Fraction, minimum_amount, maximum_amount, net_of_transfers}`:** a fraction of the
    transferred units, at most 1, and only for fungible tokens.
    - `0` means "no minimum" / "no maximum".
    - `net_of_transfers = true` means the **sender** pays on top and the receiver gets the full amount. With `false`
      (the default), the fee is deducted from what the receiver gets.
  - **`RoyaltyFee{exchange_value_fraction, fallback_fee: FixedFee}`:** only for NFTs. A fraction of the fungible value
    the NFT sender receives in the same transaction.
    - If the sender receives nothing, the **receiver** pays the fallback fee.
    - The fallback fee is a plain `FixedFee` without a collector of its own.
    - Airdrops of NFTs with a fallback fee are rejected (`TOKEN_AIRDROP_WITH_FALLBACK_ROYALTY`).
- **Exemptions:** the treasury and the collector of a fee never pay that fee. With `all_collectors_are_exempt`, the
  collectors of all fees of the token are exempt too.
- **Where custom fees appear:**
  - **`TokenCreate.custom_fees`:** may be empty. With at most 10 fees, the network property `tokens.maxCustomFeesAllowed`
    applies (`CUSTOM_FEES_LIST_TOO_LONG`).
  - **`TokenFeeScheduleUpdate{token_id, custom_fees}`:** replaces the whole fee schedule.
    - An empty list clears the fees; on a token that has none, the network answers `CUSTOM_SCHEDULE_ALREADY_HAS_NO_FEES`.
    - The fee schedule key must sign.
    - A token without that key has immutable fees.
  - **`TokenInfo.custom_fees`:** the token's fees when it is queried.
  - **Record:** `TransactionRecord.assessed_custom_fees` (`AssessedCustomFee{amount, token_id, fee_collector_account_id,
    effective_payer_account_id[]}`) lists what was actually charged.
- **HIP-991 (deferred):** topics use their own `FixedCustomFee{fixed_fee, fee_collector_account_id}` without an
  exempt flag, plus `FeeExemptKeyList` and `CustomFeeLimit{account_id, fees: FixedFee[]}`. `CustomFeeLimit` is a field
  of the transaction body (`max_custom_fees`). The network accepts it only for transaction types that support it;
  others fail with `MAX_CUSTOM_FEES_IS_NOT_SUPPORTED`.

## 2. How the V2 SDKs implement it

Checkouts: Java `f917e67b3` (2026-08-17), JS `83dd15c` (2026-04-02), Go `eb2a9bd` (2026-04-06), Rust `9ae3b3f`
(2026-04-06), C++ `f1537cc` (2026-04-07), Swift `f8e0a10` (2026-04-02), Python `56c884a` (2026-02-13, old).

### 2.1 Common shape (reference: Java)

| Concept | Java V2 |
|---|---|
| Base type | `abstract CustomFee` (collector nullable, `allCollectorsAreExempt`), fluent via `CustomFeeBase<F>` |
| Fixed fee | `CustomFixedFee`: `long amount` + `@Nullable TokenId denominatingTokenId`. `setHbarAmount(Hbar)` clears the token; `setDenominatingTokenToSameToken()` sets `0.0.0` |
| Fractional fee | `CustomFractionalFee`: `numerator`, `denominator` (default 1), `min`, `max`, `FeeAssessmentMethod { INCLUSIVE, EXCLUSIVE }` |
| Royalty fee | `CustomRoyaltyFee`: `numerator`, `denominator`, `fallbackFee: CustomFixedFee` |
| Use | `TokenCreateTransaction.setCustomFees`, `TokenFeeScheduleUpdateTransaction.setCustomFees`, `TokenInfo.customFees` |
| Record | `AssessedCustomFee{amount, tokenId, feeCollectorAccountId, payerAccountIdList}` on `TransactionRecord` |
| HIP-991 | Topics take `List<CustomFixedFee>`; `CustomFeeLimit{payerId, List<CustomFixedFee>}` only on `TopicMessageSubmitTransaction` |

All other SDKs follow this shape. Python is partly behind: its `TransactionRecord` has no `assessed_custom_fees`.

### 2.2 Differences between the SDKs

| Topic | Java | JS | Go | Rust | C++ | Swift | Python |
|---|---|---|---|---|---|---|---|
| Fixed amount type | `long` | `Long` | `int64` | `i64` (`u64` in the topic type) | `uint64_t` | `UInt64` | int |
| HBAR helper | `setHbarAmount` | yes | yes (**wrong getter**, §2.4) | `from_hbar` | yes | **no** | yes |
| Same-token helper | yes | yes | yes | **no** | yes | **no** | yes |
| Fraction type | no | no | no | `Fraction` (**reduces**) | no | `Rational` | no |
| Assessment default | inclusive | inclusive | inclusive | inclusive | inclusive | **exclusive** | inclusive |
| Collector optional | yes | yes | yes | yes | **no** (always sent) | yes | yes |
| Fallback fee type | `CustomFixedFee` (collector ignored) | same | same | `FixedFeeData` (no collector) | `CustomFixedFee` | `FixedFee` | `CustomFixedFee` |
| Separate topic fee type | no (special serialisation) | no | no | `CustomFixedFee` | no | `CustomFixedFee` | no |
| `CustomFeeLimit` settable on | TopicMessageSubmit | same | same | **every** transaction | same | same | every transaction |
| Payer list field | `payerAccountIdList` | `payerAccountIds` | `PayerAccountIDs` | `payer_account_id_list` | same | same | `effective_payer_account_ids` |

### 2.3 Gaps common to all SDKs

- **No client-side validation.** No SDK checks: denominator ≠ 0, fraction ≤ 1, min ≤ max, positive amounts, at most 10
  fees, a fractional fee only on a fungible token, or a royalty fee only on an NFT. The network answers
  `FRACTION_DIVIDES_BY_ZERO`, `ROYALTY_FRACTION_CANNOT_EXCEED_ONE`, `CUSTOM_FEE_MUST_BE_POSITIVE`, ….
- **The currency of a fixed fee is implicit.** `amount` is "tinybars or token units", depending on whether a token is
  set. The `0.0.0` sentinel is a third meaning in the same field. Every SDK has bugs or inconsistencies exactly here.
- **The fallback fee reuses the full fixed-fee type.** Its collector and exempt flag are silently dropped (Go even
  copies the parent's collector into them when decoding).
- **`netOfTransfers` is confusing.** Every SDK wraps the boolean as `FeeAssessmentMethod { INCLUSIVE, EXCLUSIVE }`, a
  name that does not say *who* pays. Swift even has the opposite default.

### 2.4 Bugs found

The bugs marked ✔ were checked in the code; the others come from a code-reading comparison.

| SDK | Bug |
|---|---|
| Go ✔ | `CustomFixedFee.GetAmount()` / `GetHbarAmount()` return `NewHbar(float64(fee.Amount))`. The stored tinybars are read back as whole HBAR, so the value is **10^8 times too large**; `GetAmount` also returns `Hbar` for token fees (`custom_fixed_fee.go:116-131`). |
| Go | `SetCustomFeeLimits` appends instead of replacing. `GetFeeCollectorAccountID` panics when unset. Decoding returns a pointer for fixed fees but values for the other kinds. The constructor defaults the denominator to 0. |
| Rust ✔ | Fractional fees are reduced on encode and decode (`Fraction::new`), so 2/10 round-trips as 1/5. Royalty fees are not reduced. A denominator of 0 probably panics. |
| C++ ✔ | The collector is always serialised (`CustomFee.cc:74`), so an unset collector is sent as `0.0.0`. |
| Swift ✔ | The fractional fee defaults to `.exclusive`, unlike every other SDK (`CustomFee.swift:287`). `CustomFixedFee.allCollectorsAreExempt(_:)` is a no-op. |
| Java | `CustomFeeLimit.toProtobuf` throws an NPE without a payer. `TopicMessageSubmit.setCustomFeeLimits` and `TopicCreate.setCustomFees` do not copy the list. |
| JS | The internal class is misspelled `CustomRoyalyFee`, and a JSDoc type is wrong (cosmetic). |
| Python | No `assessed_custom_fees` on the record. There is no setter for a token-denominated amount. |

**Also in V3 today:** the comment of `mirrornode.token.FractionalFee.netOfTransfers` says "charged to the receiver
instead of the sender". That is the wrong way round: with `net_of_transfers = true` the **sender** pays on top.

## 3. Where V3 stands today

- **Mirror node:** read models exist: `FixedFee` (`mirror-node-common.md`), `FractionalFee`, `RoyaltyFee` and a
  `CustomFee` that groups the fees by kind (`mirror-node-token.md`), plus `AssessedCustomFee` and `CustomFeeLimit`
  (`mirror-node-transaction.md`). They follow the REST shape: amounts as `int64`, and the token as a nullable
  `Address`.
- **Consensus node:**
  - `TokenCreateTransaction` and `TokenUpdateTransaction` have `feeScheduleAuthority`, but not `customFees`.
  - `TokenFeeScheduleUpdate` is missing.
  - `TokenInfo` has no `customFees`.
  - The base `Record` has no `assessedCustomFees`.
  - All four gaps are recorded as "additive once the write-side model lands" in the `## Questions & Comments` of
    `transactions-tokens.md` and `queries-tokens.md`.
- **TCK:** `tooling/tck/bindings/token-service.md` declares `customFees` of `createToken` and of `getTokenInfo`, and
  `updateTokenFeeSchedule`, as unsupported.

## 4. First V3 API proposal

The proposal was checked against a scratch copy of `spec/` with `metalang validate`. It adds no error and no warning;
the only new finding is an INFO about the missing `## Testing` section. The Java generator produces an
`abstract sealed class CustomFee permits FixedFee, FractionalFee, RoyaltyFee` with builders from it.

### 4.1 New base namespace `customFees` (`spec/base/custom-fees.md`)

**Why a base namespace:** `TokenCreate` and `TokenFeeScheduleUpdate` (in `consensusnode.transactions.tokens`),
`TokenInfo` (in `consensusnode.queries.tokens`) and the base `Record` (in `consensusnode.transactions`) all need the
types, and later the topic transactions and `CustomFeeLimit` will too. The name is not tied to tokens because
HIP-991 reuses the model.

```
namespace customFees
requires {Address, AccountId} from ledger
requires {NativeToken} from nativeToken

// A fraction of two positive whole numbers. A custom fee uses fractions of at most one.
@@finalType
Fraction {
    @@immutable @@min(1) numerator: int64
    @@immutable @@min(1) denominator: int64
}

// An amount a fee is charged in.
@@sealed(NativeTokenFeeAmount, TokenFeeAmount) abstraction FeeAmount {}

// An amount of the native token of the network.
@@finalType
NativeTokenFeeAmount extends FeeAmount {
    @@immutable amount: NativeToken<ANY, ANY>
}

// An amount of a fungible token, in its smallest unit.
@@finalType
TokenFeeAmount extends FeeAmount {
    @@immutable tokenId: Address        // the fungible token; ZERO_ADDRESS for the token the fee belongs to
    @@immutable @@min(1) amount: int64
}

// A fee charged on every transfer of the token it belongs to.
@@sealed(FixedFee, FractionalFee, RoyaltyFee)
abstraction CustomFee {
    @@immutable feeCollectorAccountId: AccountId               // the account the fee is credited to
    @@immutable @@default(false) allCollectorsAreExempt: bool  // the fee collectors of all fees of the token do not pay it
}

// A fixed amount charged to the sender of every transfer. Allowed for every token type.
@@finalType
FixedFee extends CustomFee {
    @@immutable amount: FeeAmount
}

// Who pays a fractional fee.
enum FractionalFeePayer {
    RECEIVER    // the fee is deducted from the transferred units: the receiver gets less
    SENDER      // the fee is charged on top: the receiver gets the full amount, the sender pays more
}

// A fraction of the transferred units, charged in the token itself. Only for fungible tokens.
@@finalType
FractionalFee extends CustomFee {
    @@immutable fraction: Fraction
    @@immutable @@default(0) @@min(0) minimumAmount: int64     // in the smallest unit of the token; 0 for no minimum
    @@immutable @@nullable @@min(1) maximumAmount: int64       // in the smallest unit of the token; absent for no maximum
    @@immutable @@default(RECEIVER) payer: FractionalFeePayer
}

// A fraction of the fungible value the sender of an NFT receives for it. Only for non-fungible tokens.
@@finalType
RoyaltyFee extends CustomFee {
    @@immutable fraction: Fraction
    // Charged to the receiver of the NFT if the sender receives no fungible value in the same transaction.
    @@immutable @@nullable fallbackFee: FeeAmount
}

// A custom fee that a transaction was charged.
@@finalType
AssessedCustomFee {
    @@immutable amount: FeeAmount
    @@immutable feeCollectorAccountId: AccountId
    @@immutable @@default([]) effectivePayerAccountIds: set<AccountId>  // the accounts that paid the fee
}
```

Plus two behaviour rules in the `## Description`:

> `rule:fee-collector-exemption` The treasury of a token and the fee collector of a fee never pay that fee. With
> `allCollectorsAreExempt`, the fee collectors of all fees of the token are exempt from it as well.
>
> `rule:fee-in-created-token` A `TokenFeeAmount` whose `tokenId` is `ZERO_ADDRESS` denominates the fee in the token the
> fee belongs to: in a token creation, the network replaces it with the id of the new token; in an update of the fee
> schedule, the SDK replaces it with the id of the updated token.

### 4.2 Changes to existing specs

```
// transactions-tokens.md  (requires {CustomFee} from customFees)
TokenCreateTransaction { ... @@immutable @@default([]) customFees: list<CustomFee> }

// transactions-tokens-management.md  (requires {CustomFee} from customFees)
// Replaces the custom fees of a token. An empty list removes all of them. Must be signed by the fee schedule
// authority of the token.
@@finalType
TokenFeeScheduleUpdateTransaction extends Transaction<TokenFeeScheduleUpdateReceipt, TokenFeeScheduleUpdateTransaction> {
    @@immutable tokenId: Address
    @@immutable @@default([]) customFees: list<CustomFee>
}
@@finalType
TokenFeeScheduleUpdateReceipt extends Receipt {
}

// queries-tokens.md  (requires {CustomFee} from customFees)
TokenInfo { ... @@immutable @@default([]) customFees: list<CustomFee> }

// transactions.md  (requires {AssessedCustomFee} from customFees)
Record<$$Receipt> { ... @@immutable @@default([]) assessedCustomFees: list<AssessedCustomFee> }
```

Java usage (generated builders):

```java
// An NFT collection with 5 % royalty; without a payment, the buyer pays 1 HBAR
var royalty = RoyaltyFee.builder()
        .feeCollectorAccountId(artist)
        .fraction(new Fraction(5, 100))
        .fallbackFee(new NativeTokenFeeAmount(new Hbar(1, HbarUnit.HBAR)))
        .build();

// A fungible token: 0.1 % of every transfer, at least 1 unit, paid on top by the sender
var fractional = FractionalFee.builder()
        .feeCollectorAccountId(treasuryOps)
        .fraction(new Fraction(1, 1000))
        .minimumAmount(1)
        .payer(FractionalFeePayer.SENDER)
        .build();

// A fixed fee of 10 units of the token being created
var fixed = new FixedFee(collector, new TokenFeeAmount(ZERO_ADDRESS, 10));
```

### 4.3 Design decisions in the proposal

| Decision | Instead of (V2) | Reason |
|---|---|---|
| **The currency of a fixed fee as a sealed `FeeAmount`** (`NativeTokenFeeAmount` with `NativeToken` \| `TokenFeeAmount` with token + units) | `long amount` + nullable token id + `setHbarAmount` | Makes the meaning of `amount` explicit; the Go getter bug and the "tinybars or units" ambiguity cannot occur. Uses V3's `NativeToken` like `HbarTransfer`. Reused by the fallback fee and `AssessedCustomFee`, later by `CustomFeeLimit`. |
| **`fallbackFee: FeeAmount`** | `CustomFixedFee` with a collector that is ignored | Matches the wire type (`FixedFee` without a collector). The type no longer offers fields that have no effect. |
| **`CustomFee` as a `@@sealed` abstraction carrying the collector and the exempt flag** | abstract class / interface / Rust generic | ADR-0011: model a choice as a type. Exhaustive `switch` over `TokenInfo.customFees`. |
| **`feeCollectorAccountId` required** | nullable in every SDK except C++ | The network requires a collector (`INVALID_CUSTOM_FEE_COLLECTOR`). |
| **`Fraction` type with `@@min(1)` on both parts, not reduced** | raw `numerator`/`denominator`; Rust reduces | Denominator 0 and negative values are rejected with the generic validation. The value round-trips unchanged (unlike Rust). "At most one" is a cross-field rule (Q1). |
| **`FractionalFeePayer { RECEIVER, SENDER }`** | `netOfTransfers` / `FeeAssessmentMethod { INCLUSIVE, EXCLUSIVE }` | Says who pays; it is the only real question of the flag. It also avoids the direction mistake that the V3 mirror spec comment already makes. Default `RECEIVER` = protocol default. |
| **`maximumAmount` nullable instead of `0` = none** | `0` as "no maximum" | "No maximum" is absence, not a number; `@@min(1)` rejects a meaningless 0. The SDK sends 0 when it is absent. `minimumAmount` keeps 0, because a minimum of 0 *is* no minimum. |
| **"Same token" = `ZERO_ADDRESS` + a rule; the SDK substitutes the id in `TokenFeeScheduleUpdate`** | `setDenominatingTokenToSameToken()` (missing in Rust/Swift) | Reuses V3's existing sentinel (`autoRenewAccount(ZERO_ADDRESS)`). It works in the update as well, because the SDK knows the token id there. Alternative in Q2. |
| **`effectivePayerAccountIds: set<AccountId>`** | lists | A set of payers has no order and no duplicates (the mirror spec uses `list`, see Q6). |
| **No `clearCustomFees` method** | – | An empty list is the clear; the description says so. |
| **No topic-specific types yet** | Rust/Swift `CustomFixedFee` for topics | HIP-991 is deferred. A topic fee is `FixedFee` without the exempt flag (§5). |

## 5. Path to HIP-991 (deferred)

- **Topic fees:**
  - `TopicCreate.customFees` can be `list<FixedFee>`. `allCollectorsAreExempt` is not on the wire there, so either a
    rule says it is ignored for topics, or the flag moves from `CustomFee` into a token-specific subtype (Q5).
  - Plus `feeScheduleAuthority` and `feeExemptAuthorities: list<Authority>`.
- **`CustomFeeLimit { @@nullable accountId: AccountId, @@minSize(1) maxFees: list<FeeAmount> }`** reuses `FeeAmount`
  directly. The network rejects a denomination that appears twice (`DUPLICATE_DENOMINATION_IN_MAX_CUSTOM_FEE_LIST`).
  - Only `TopicMessageSubmit` (and `ScheduleCreate` for a scheduled submit) supports it.
  - It therefore belongs on those transactions, not on the base `Transaction` as in Rust and Python.

## 6. Open questions

1. **"At most one" for fractions, and min ≤ max.** Both are cross-field constraints that no annotation expresses.
   Should we use behaviour rules (`rule:fee-fraction-at-most-one`) that the SDK validates, or a new annotation? A
   related point is unclear in the protocol: its documentation allows max ≤ min (then the fee is always max), but the
   network has a status `FRACTIONAL_FEE_MAX_AMOUNT_LESS_THAN_MIN_AMOUNT`. Which is it?
2. **"Same token": sentinel or type?** The alternative to `ZERO_ADDRESS` is a third arm `OwnTokenFeeAmount { amount }`.
   It is more explicit, but it would appear in `TokenInfo` and `AssessedCustomFee`, where it can never occur, unless
   the SDK maps the token's own id back to it.
3. **Validation that depends on the token type.** `TokenCreate` knows `tokenType`. Should the SDK reject a
   `FractionalFee` on an NFT and a `RoyaltyFee` on a fungible token before sending? `TokenFeeScheduleUpdate` cannot
   check this without a query.
4. ~~**At most 10 fees.**~~ Decided (2026-12-10): no `@@maxSize` on `customFees`. 10 is a network property
   (`tokens.maxCustomFeesAllowed`) that can change, and a limit the network configures is not fixed in the API. The
   network rejects too many with `CUSTOM_FEES_LIST_TOO_LONG`. With the new annotation the field becomes
   `@@configuredByNetwork(10, "tokens.maxCustomFeesAllowed") customFees: list<CustomFee>`: documented, not checked
   (see `@@configuredByNetwork` in [`api-guideline.md`](../../guidelines/api-guideline.md)).
5. **`allCollectorsAreExempt` on topics.** Topic fees (HIP-991) do not have the flag. Leave it on `CustomFee` with a
   rule, or move it to the token fees?
6. **Mirror node alignment.**
   - The mirror read models (`int64` + nullable `denominatingTokenId`, `CustomFee` grouping by kind) differ from the
     consensus model. Should the mirror client map onto `customFees` types?
   - Should `list` → `set` for the payers apply there too?
   - The wrong comment on `netOfTransfers` should be fixed in either case.
   - Today both namespaces have a type named `FractionalFee`, which clashes when a user imports both.
7. **Royalty semantics in the documentation.** Royalties are not enforced. The network only recognises value that the
   sender receives in the *same* transaction; escrow and split transactions avoid them. How much of this belongs in the
   API documentation of `RoyaltyFee`, and how much in the enterprise layer (e.g. an NFT sale helper that builds the
   transaction the right way)?
8. **TCK.** The bindings for `customFees` of `createToken` / `getTokenInfo` and for `updateTokenFeeSchedule` can be
   switched from "unsupported" to real bindings once the spec lands.
