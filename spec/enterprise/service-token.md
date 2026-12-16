# Fungible Token Service API

## Description

`FungibleTokenService` creates and manages fungible tokens (the Token Service): creation, account association,
minting, burning, transfers and lookups of token information and balances. Tokens are identified by an `Address`
(shard.realm.num), accounts by an `AccountId`. Amounts are given in the token's smallest unit. A token that should
support minting and burning later must be created with a supply authority.

A token is managed with the authorities it was created with: `updateToken` and `deleteToken` need the admin
authority, `freezeToken` and `unfreezeToken` the freeze authority, `grantTokenKyc` and `revokeTokenKyc` the KYC
authority, `pauseToken` and `unpauseToken` the pause authority, and `wipeToken` the wipe authority. A frozen account
cannot send or receive the token, an account without KYC neither if the token has a KYC authority, and a paused token
cannot be used by anybody until it is unpaused.

`airdropToken` sends units to an account even if it is not associated with the token: the units are transferred at
once if the account can take them, otherwise they wait until the receiver claims them (`AirdropService`).
`rejectToken` sends the whole balance of tokens back to their treasuries, for example tokens that were airdropped
without being wanted; `rejectTokenAndDissociate` also removes the association.

`rule:reject-and-dissociate` `rejectTokenAndDissociate` submits a `TokenRejectTransaction` for the whole balance of the
operator account of every given token, and after it has succeeded a `TokenDissociateTransaction` of these tokens. The
two transactions are not atomic: if the dissociation fails, the tokens stay rejected.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class TokenCreateParams {
        +name: string
        +symbol: string
        +treasuryAccountId: AccountId?
        +decimals: int32
        +initialSupply: int64
        +supplyType: TokenSupplyType
        +maxSupply: int64?
        +freezeDefault: bool
        +tokenMemo: string?
        +metadata: bytes
        +expirationTime: zonedDateTime?
        +autoRenewPeriod: seconds?
        +autoRenewAccount: AccountId?
        +adminAuthority: Authority?
        +supplyAuthority: Authority?
        +kycAuthority: Authority?
        +freezeAuthority: Authority?
        +wipeAuthority: Authority?
        +pauseAuthority: Authority?
        +feeScheduleAuthority: Authority?
        +metadataAuthority: Authority?
    }

    class TokenUpdateParams {
        +name: string?
        +symbol: string?
        +treasuryAccountId: AccountId?
        +tokenMemo: string?
        +metadata: bytes?
        +expirationTime: zonedDateTime?
        +autoRenewPeriod: seconds?
        +autoRenewAccount: AccountId?
        +adminAuthority: Authority?
        +supplyAuthority: Authority?
        +kycAuthority: Authority?
        +freezeAuthority: Authority?
        +wipeAuthority: Authority?
        +pauseAuthority: Authority?
        +feeScheduleAuthority: Authority?
        +metadataAuthority: Authority?
    }

    class FungibleTokenService {
        +createToken(name: string, symbol: string) Address
        +createToken(name: string, symbol: string, supplyAuthority: Authority) Address
        +createToken(name: string, symbol: string, treasuryAccount: AccountId, supplyAuthority: Authority) Address
        +createToken(params: TokenCreateParams) Address
        +associateToken(accountId: AccountId, tokenIds: Address...) void
        +dissociateToken(accountId: AccountId, tokenIds: Address...) void
        +mintToken(tokenId: Address, amount: int64) int64
        +burnToken(tokenId: Address, amount: int64) int64
        +transferToken(tokenId: Address, toAccountId: AccountId, amount: int64) void
        +transferToken(tokenId: Address, fromAccountId: AccountId, toAccountId: AccountId, amount: int64) void
        +updateToken(tokenId: Address, params: TokenUpdateParams) void
        +deleteToken(tokenId: Address) void
        +freezeToken(tokenId: Address, accountId: AccountId) void
        +unfreezeToken(tokenId: Address, accountId: AccountId) void
        +grantTokenKyc(tokenId: Address, accountId: AccountId) void
        +revokeTokenKyc(tokenId: Address, accountId: AccountId) void
        +pauseToken(tokenId: Address) void
        +unpauseToken(tokenId: Address) void
        +wipeToken(tokenId: Address, accountId: AccountId, amount: int64) int64
        +airdropToken(tokenId: Address, toAccountId: AccountId, amount: int64) void
        +rejectToken(tokenIds: Address...) void
        +rejectTokenAndDissociate(tokenIds: Address...) void
        +findById(tokenId: Address) TokenInfo?
        +findByAccount(accountId: AccountId) Page~Token~
        +getBalances(tokenId: Address) Page~Balance~
        +getBalancesForAccount(tokenId: Address, accountId: AccountId) Page~Balance~
    }
```

## API Schema

```
namespace enterprise.service.token
requires {Page} from common
requires {Address, AccountId} from ledger
requires {Authority} from authority
requires {Token, TokenInfo, Balance} from mirrornode.token
requires {Session} from enterprise.service
requires {TokenSupplyType} from token

// The parameters of a new fungible token: everything that can be set when it is created. Name and symbol are
// required.
@@finalType
TokenCreateParams {
    @@immutable @@configuredByNetwork(100, "tokens.maxTokenNameUtf8Bytes") name: string
    @@immutable @@configuredByNetwork(100, "tokens.maxSymbolUtf8Bytes") symbol: string
    // The account that receives the initial supply and every mint; the operator account if absent.
    @@immutable @@nullable treasuryAccountId: AccountId
    // The number of decimal places of the smallest unit (e.g. 6 for a currency like USDC).
    @@immutable @@default(0) decimals: int32
    // The amount minted to the treasury when the token is created, in the smallest unit.
    @@immutable @@default(0) initialSupply: int64
    // INFINITE or FINITE; cannot be changed later.
    @@immutable @@default(INFINITE) supplyType: TokenSupplyType
    // The highest total supply; only for a FINITE supply type.
    @@immutable @@nullable @@min(1) maxSupply: int64
    // When true, newly associated accounts start frozen; requires a freeze authority.
    @@immutable @@default(false) freezeDefault: bool
    // A short human-readable label of the token; none if absent.
    @@immutable @@nullable @@configuredByNetwork(100, "hedera.transaction.maxMemoUtf8Bytes") tokenMemo: string
    // Opaque metadata of the token (e.g. an IPFS CID, a URL or a JSON manifest).
    @@immutable @@default([]) @@configuredByNetwork(100, "tokens.maxMetadataBytes") metadata: bytes
    // When the token expires; the network default if absent.
    @@immutable @@nullable expirationTime: zonedDateTime
    // The renewal period applied when the expiration approaches; the network default if absent.
    @@immutable @@nullable autoRenewPeriod: seconds
    // The account that pays for the renewal.
    @@immutable @@nullable autoRenewAccount: AccountId

    // The authorities of the token. An authority that is not set when the token is created cannot be added later.

    // Allows to update and delete the token; without it the token cannot be changed.
    @@immutable @@nullable adminAuthority: Authority
    // Allows to mint and burn; without it the supply is fixed after creation.
    @@immutable @@nullable supplyAuthority: Authority
    // Allows to grant and revoke KYC; without it KYC is disabled.
    @@immutable @@nullable kycAuthority: Authority
    // Allows to freeze and unfreeze accounts; without it accounts cannot be frozen.
    @@immutable @@nullable freezeAuthority: Authority
    // Allows to wipe the balances of accounts other than the treasury; without it wiping is disabled.
    @@immutable @@nullable wipeAuthority: Authority
    // Allows to pause and unpause the token; without it the token cannot be paused.
    @@immutable @@nullable pauseAuthority: Authority
    // Allows to update the custom fee schedule; without it the fees cannot be changed.
    @@immutable @@nullable feeScheduleAuthority: Authority
    // Allows to update the metadata of single tokens (HIP-657); without it that metadata cannot be changed.
    @@immutable @@nullable metadataAuthority: Authority
}

// The changes of a token: every value that is set replaces the current one, every value that is absent stays as it
// is. An authority can only be replaced if the token was created with one.
@@finalType
TokenUpdateParams {
    @@immutable @@nullable @@configuredByNetwork(100, "tokens.maxTokenNameUtf8Bytes") name: string
    @@immutable @@nullable @@configuredByNetwork(100, "tokens.maxSymbolUtf8Bytes") symbol: string
    // The new treasury; the old and the new treasury must sign.
    @@immutable @@nullable treasuryAccountId: AccountId
    @@immutable @@nullable @@configuredByNetwork(100, "hedera.transaction.maxMemoUtf8Bytes") tokenMemo: string
    @@immutable @@nullable @@configuredByNetwork(100, "tokens.maxMetadataBytes") metadata: bytes
    // A later expiration time; it cannot be earlier than the current one.
    @@immutable @@nullable expirationTime: zonedDateTime
    @@immutable @@nullable autoRenewPeriod: seconds
    // The new account that pays for the renewal; it must sign.
    @@immutable @@nullable autoRenewAccount: AccountId

    // The new authorities; each must sign.
    @@immutable @@nullable adminAuthority: Authority
    @@immutable @@nullable supplyAuthority: Authority
    @@immutable @@nullable kycAuthority: Authority
    @@immutable @@nullable freezeAuthority: Authority
    @@immutable @@nullable wipeAuthority: Authority
    @@immutable @@nullable pauseAuthority: Authority
    @@immutable @@nullable feeScheduleAuthority: Authority
    @@immutable @@nullable metadataAuthority: Authority
}

FungibleTokenService {

    // Create a fungible token and return its id. The treasury defaults to the operator account; a supply authority
    // enables minting and burning. The same as createToken with TokenCreateParams that have only these values.
    @@throws(service-error) Address createToken(name: string, symbol: string)

    @@throws(service-error) Address createToken(name: string, symbol: string, supplyAuthority: Authority)

    @@throws(service-error) Address createToken(name: string, symbol: string, treasuryAccount: AccountId, supplyAuthority: Authority)

    // Create a fungible token with the given parameters and return its id: the general form of the methods above,
    // for every option of a new token.
    @@throws(service-error) Address createToken(params: TokenCreateParams)

    // Associate an account with one or more tokens so it can hold them
    @@throws(service-error) void associateToken(accountId: AccountId, tokenIds: Address...)

    // Remove the association between an account and one or more tokens
    @@throws(service-error) void dissociateToken(accountId: AccountId, tokenIds: Address...)

    // Mint new units into the treasury; returns the new total supply
    @@throws(service-error) int64 mintToken(tokenId: Address, amount: int64)

    // Burn units from the treasury; returns the new total supply
    @@throws(service-error) int64 burnToken(tokenId: Address, amount: int64)

    // Transfer units from the operator account to a recipient
    @@throws(service-error) void transferToken(tokenId: Address, toAccountId: AccountId, amount: int64)

    // Transfer units from a specific account to a recipient
    @@throws(service-error) void transferToken(tokenId: Address, fromAccountId: AccountId, toAccountId: AccountId, amount: int64)

    // Change the token (requires the admin authority)
    @@throws(service-error) void updateToken(tokenId: Address, params: TokenUpdateParams)

    // Delete the token (requires the admin authority); the balances stay but can no longer be used
    @@throws(service-error) void deleteToken(tokenId: Address)

    // Freeze the token for an account, which can then neither send nor receive it (requires the freeze authority)
    @@throws(service-error) void freezeToken(tokenId: Address, accountId: AccountId)

    // Unfreeze the token for an account (requires the freeze authority)
    @@throws(service-error) void unfreezeToken(tokenId: Address, accountId: AccountId)

    // Grant KYC of the token to an account (requires the KYC authority)
    @@throws(service-error) void grantTokenKyc(tokenId: Address, accountId: AccountId)

    // Revoke KYC of the token from an account (requires the KYC authority)
    @@throws(service-error) void revokeTokenKyc(tokenId: Address, accountId: AccountId)

    // Pause the token: nobody can use it until it is unpaused (requires the pause authority)
    @@throws(service-error) void pauseToken(tokenId: Address)

    // Unpause the token (requires the pause authority)
    @@throws(service-error) void unpauseToken(tokenId: Address)

    // Remove units from an account other than the treasury; returns the new total supply (requires the wipe
    // authority)
    @@throws(service-error) int64 wipeToken(tokenId: Address, accountId: AccountId, @@min(1) amount: int64)

    // Send units from the operator account to an account whether or not it is associated with the token; they wait
    // for the receiver to claim them if it cannot take them at once
    @@throws(service-error) void airdropToken(tokenId: Address, toAccountId: AccountId, @@min(1) amount: int64)

    // Send the whole balance of the operator account of the tokens back to their treasuries
    @@throws(service-error) void rejectToken(tokenIds: Address...)

    // Send the whole balance of the operator account of the tokens back to their treasuries and remove the
    // association
    @@throws(service-error) void rejectTokenAndDissociate(tokenIds: Address...)

    // Return the full token information for the given token id
    @@throws(service-error) @@nullable TokenInfo findById(tokenId: Address)

    // Return all tokens that the given account is associated with
    @@throws(service-error) Page<Token> findByAccount(accountId: AccountId)

    // Return the balance of the given token held by every account that holds it
    @@throws(service-error) Page<Balance> getBalances(tokenId: Address)

    // Return the balance of the given token for a specific account
    @@throws(service-error) Page<Balance> getBalancesForAccount(tokenId: Address, accountId: AccountId)
}

// Creates the service for the given session. With a framework integration the service is usually obtained via
// dependency injection instead.
@@static
FungibleTokenService createService(session: Session)
```

## Default Instances for Testing

```
// The parameters of a token with only the required name and symbol.
instance TokenCreateParams = TokenCreateParams{name: "Token Name", symbol: "TKN"}

// The changes of a token that change nothing.
instance TokenUpdateParams = TokenUpdateParams{}
```

## Testing

Tests of `TokenCreateParams` and `TokenUpdateParams`. The methods of `FungibleTokenService` talk to the network and are not unit-tested here.
A value that violates a validation annotation (`@@min`) is rejected with `invalid-argument-error`; the lengths of name,
symbol, memo and metadata are limited by the network, not by the SDK (`@@configuredByNetwork`).

```tests
// Source: this spec (@@default and @@nullable of TokenCreateParams); the Python SDK
// (token_create_transaction_test.py, test_overwrite_defaults: decimals and initial supply are 0, no expiration time).
@@testId("token-parameters-with-only-name-and-symbol-have-the-defaults-of-the-spec")
test "token parameters with only name and symbol have the defaults of the spec" {
    // when
    let params = DEFAULT(TokenCreateParams)

    // then
    assertEquals(expected: "Token Name", actual: params.name)
    assertEquals(expected: "TKN", actual: params.symbol)
    assertEquals(expected: 0, actual: params.decimals)
    assertEquals(expected: 0, actual: params.initialSupply)
    assertEquals(expected: TokenSupplyType.INFINITE, actual: params.supplyType)
    assertFalse(condition: params.freezeDefault)
    assertEquals(expected: 0, actual: length(value: params.metadata))
    assertNull(actual: params.treasuryAccountId)
    assertNull(actual: params.maxSupply)
    assertNull(actual: params.tokenMemo)
    assertNull(actual: params.expirationTime)
    assertNull(actual: params.autoRenewPeriod)
    assertNull(actual: params.autoRenewAccount)
    assertNull(actual: params.adminAuthority)
    assertNull(actual: params.supplyAuthority)
    assertNull(actual: params.kycAuthority)
    assertNull(actual: params.freezeAuthority)
    assertNull(actual: params.wipeAuthority)
    assertNull(actual: params.pauseAuthority)
    assertNull(actual: params.feeScheduleAuthority)
    assertNull(actual: params.metadataAuthority)
}

// Source: the TokenCreateTransaction unit tests of the Java (TokenCreateTransactionTest), Go
// (token_create_transaction_unit_test.go), C++ (TokenCreateTransactionUnitTests), Swift
// (TokenCreateTransactionUnitTests) and Python (token_create_transaction_test.py) SDKs: every value that is set is
// read back unchanged. The expiration time and the auto-renew period are those of the Java test (spawnTestTransactionFungible:
// Instant.ofEpochSecond(1554158542) and Duration.ofHours(10), converted exactly to 2019-04-01T22:42:22Z and 36000
// seconds).
@@testId("token-parameters-keep-the-values-they-are-created-with")
test "token parameters keep the values they are created with" {
    // given
    let authority = DEFAULT(Authority)
    let treasury = DEFAULT(AccountId)
    let metadata = utf8(text: "ipfs://bafkreigh2akiscaildc")
    let expirationTime = toZonedDateTime(text: "2019-04-01T22:42:22Z")
    let autoRenewPeriod = toSeconds(value: 36000)

    // when
    let params = TokenCreateParams{name: "USD Coin", symbol: "USDC", treasuryAccountId: treasury, decimals: 6,
            initialSupply: 1_000_000, supplyType: TokenSupplyType.FINITE, maxSupply: 10_000_000, freezeDefault: true,
            tokenMemo: "memo", metadata: metadata, expirationTime: expirationTime,
            autoRenewPeriod: autoRenewPeriod, autoRenewAccount: treasury, adminAuthority: authority,
            supplyAuthority: authority, kycAuthority: authority, freezeAuthority: authority,
            wipeAuthority: authority, pauseAuthority: authority, feeScheduleAuthority: authority,
            metadataAuthority: authority}

    // then
    assertEquals(expected: "USD Coin", actual: params.name)
    assertEquals(expected: "USDC", actual: params.symbol)
    assertEquals(expected: treasury, actual: params.treasuryAccountId)
    assertEquals(expected: 6, actual: params.decimals)
    assertEquals(expected: 1_000_000, actual: params.initialSupply)
    assertEquals(expected: TokenSupplyType.FINITE, actual: params.supplyType)
    assertEquals(expected: 10_000_000, actual: params.maxSupply)
    assertTrue(condition: params.freezeDefault)
    assertEquals(expected: "memo", actual: params.tokenMemo)
    assertEquals(expected: metadata, actual: params.metadata)
    assertEquals(expected: expirationTime, actual: params.expirationTime)
    assertEquals(expected: autoRenewPeriod, actual: params.autoRenewPeriod)
    assertEquals(expected: treasury, actual: params.autoRenewAccount)
    assertEquals(expected: authority, actual: params.adminAuthority)
    assertEquals(expected: authority, actual: params.supplyAuthority)
    assertEquals(expected: authority, actual: params.kycAuthority)
    assertEquals(expected: authority, actual: params.freezeAuthority)
    assertEquals(expected: authority, actual: params.wipeAuthority)
    assertEquals(expected: authority, actual: params.pauseAuthority)
    assertEquals(expected: authority, actual: params.feeScheduleAuthority)
    assertEquals(expected: authority, actual: params.metadataAuthority)
}

// Source: this spec (@@configuredByNetwork(100) of name, symbol and tokenMemo); HAPI limits them to 100 bytes, which ASCII text
// of 100 characters is.
@@testId("a-name-a-symbol-and-a-memo-of-100-characters-are-accepted")
test "a name, a symbol and a memo of 100 characters are accepted" {
    // given
    let text = repeat(value: "a", count: 100)

    // when
    let params = TokenCreateParams{name: text, symbol: text, tokenMemo: text}

    // then
    assertEquals(expected: 100, actual: length(value: params.name))
    assertEquals(expected: 100, actual: length(value: params.symbol))
    assertEquals(expected: text, actual: params.tokenMemo)
}

// Source: this spec (@@min(1) of maxSupply, which applies to a FINITE supply type).
@@testId("a-finite-token-accepts-a-max-supply-of-1")
test "a finite token accepts a max supply of 1" {
    // when
    let params = TokenCreateParams{name: "Token Name", symbol: "TKN", supplyType: TokenSupplyType.FINITE,
            maxSupply: 1}

    // then
    assertEquals(expected: TokenSupplyType.FINITE, actual: params.supplyType)
    assertEquals(expected: 1, actual: params.maxSupply)
}

// Source: this spec (@@min(1) of maxSupply).
@@testId("a-finite-token-rejects-a-max-supply-of-0")
test "a finite token rejects a max supply of 0" {
    // when / then
    @@expectThrows(invalid-argument-error)
    TokenCreateParams{name: "Token Name", symbol: "TKN", supplyType: TokenSupplyType.FINITE, maxSupply: 0}
}

// Source: this spec (TokenUpdateParams: "every value that is absent stays as it is").
@@testId("token-update-parameters-without-values-change-nothing")
test "token update parameters without values change nothing" {
    // when
    let params = DEFAULT(TokenUpdateParams)

    // then
    assertNull(actual: params.name)
    assertNull(actual: params.symbol)
    assertNull(actual: params.treasuryAccountId)
    assertNull(actual: params.tokenMemo)
    assertNull(actual: params.metadata)
    assertNull(actual: params.expirationTime)
    assertNull(actual: params.autoRenewPeriod)
    assertNull(actual: params.autoRenewAccount)
    assertNull(actual: params.adminAuthority)
    assertNull(actual: params.supplyAuthority)
    assertNull(actual: params.kycAuthority)
    assertNull(actual: params.freezeAuthority)
    assertNull(actual: params.wipeAuthority)
    assertNull(actual: params.pauseAuthority)
    assertNull(actual: params.feeScheduleAuthority)
    assertNull(actual: params.metadataAuthority)
}

// Source: the TokenUpdateTransaction unit tests of the Java (TokenUpdateTransactionTest) and Python
// (token_update_transaction_test.py) SDKs: every value that is set is read back unchanged. The expiration time and the
// auto-renew period are those of the token creation test above.
@@testId("token-update-parameters-keep-the-values-they-are-created-with")
test "token update parameters keep the values they are created with" {
    // given
    let authority = DEFAULT(Authority)
    let account = DEFAULT(AccountId)
    let metadata = utf8(text: "ipfs://bafkreigh2akiscaildc")
    let expirationTime = toZonedDateTime(text: "2019-04-01T22:42:22Z")
    let autoRenewPeriod = toSeconds(value: 36000)

    // when
    let params = TokenUpdateParams{name: "USD Coin", symbol: "USDC", treasuryAccountId: account, tokenMemo: "memo",
            metadata: metadata, expirationTime: expirationTime, autoRenewPeriod: autoRenewPeriod,
            autoRenewAccount: account, adminAuthority: authority, supplyAuthority: authority, kycAuthority: authority,
            freezeAuthority: authority, wipeAuthority: authority, pauseAuthority: authority,
            feeScheduleAuthority: authority, metadataAuthority: authority}

    // then
    assertEquals(expected: "USD Coin", actual: params.name)
    assertEquals(expected: "USDC", actual: params.symbol)
    assertEquals(expected: account, actual: params.treasuryAccountId)
    assertEquals(expected: "memo", actual: params.tokenMemo)
    assertEquals(expected: metadata, actual: params.metadata)
    assertEquals(expected: expirationTime, actual: params.expirationTime)
    assertEquals(expected: autoRenewPeriod, actual: params.autoRenewPeriod)
    assertEquals(expected: account, actual: params.autoRenewAccount)
    assertEquals(expected: authority, actual: params.adminAuthority)
    assertEquals(expected: authority, actual: params.supplyAuthority)
    assertEquals(expected: authority, actual: params.kycAuthority)
    assertEquals(expected: authority, actual: params.freezeAuthority)
    assertEquals(expected: authority, actual: params.wipeAuthority)
    assertEquals(expected: authority, actual: params.pauseAuthority)
    assertEquals(expected: authority, actual: params.feeScheduleAuthority)
    assertEquals(expected: authority, actual: params.metadataAuthority)
}

```

## Questions & Comments

- The `supplyAuthority` parameters of `createToken` accept the full `Authority` type, so multisig (m-of-n) and
  contract-controlled supply keys work at the enterprise layer too — not just single public keys. See
  [ADR-0004](../../docs/adr/0004-authority-authorization-sum-type.md) and [`authority.md`](../base/authority.md).
- Open option: simple single-key convenience overloads taking a `PublicKey` directly could be added later if the
  enterprise layer wants extra ergonomics for the common single-signer case.

- **Custom fees are missing (HIP-18).** `TokenCreateParams` has no custom fees, and there is no method to update the
  fee schedule, although both have a `feeScheduleAuthority`. They are blocked on the write-side custom-fee model of
  the consensus node client; add them when it exists.

We need better "annotation" support to define ranges of params. For example:

```
@@throws(service-error) @@positiveValue int64 mintToken(tokenId: Address, @@positiveValue amount: int64)
```
Here `@@positiveValue` is added at 2 positions to define a better restriction.
