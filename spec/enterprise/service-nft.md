# NFT Service API

## Description

`NftService` creates and manages non-fungible tokens (NFTs): creating an NFT type (collection), account association,
minting NFTs with metadata, burning, transfers and lookups. An NFT type is identified by an `Address`
(shard.realm.num), accounts by an `AccountId`. An individual NFT is identified by its type plus its serial number.
NFT metadata is an opaque byte payload.

An NFT type is managed with the authorities it was created with: `updateNftType` and `deleteNftType` need the admin
authority, `freezeNft` and `unfreezeNft` the freeze authority, `grantNftKyc` and `revokeNftKyc` the KYC authority,
`pauseNftType` and `unpauseNftType` the pause authority, `wipeNfts` the wipe authority, and `updateNftMetadata` the
metadata authority (HIP-657).

`airdropNfts` sends NFTs to an account even if it is not associated with the type: they are transferred at once if the
account can take them, otherwise they wait until the receiver claims them (`AirdropService`). `rejectNfts` sends NFTs
back to the treasury of their type; `rejectNftsAndDissociate` also removes the association.

`rule:nft-reject-and-dissociate` `rejectNftsAndDissociate` submits a `TokenRejectTransaction` of the given NFTs of the
operator account, and after it has succeeded a `TokenDissociateTransaction` of their type. The dissociation succeeds
only if the operator account holds no further NFT of the type. The two transactions are not atomic: if the
dissociation fails, the NFTs stay rejected.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class NftTypeCreateParams {
        +name: string
        +symbol: string
        +treasuryAccountId: AccountId?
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

    class NftTypeUpdateParams {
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

    class NftService {
        +createNftType(name: string, symbol: string) NftMetadata
        +createNftType(name: string, symbol: string, supplyAuthority: Authority) NftMetadata
        +createNftType(name: string, symbol: string, treasuryAccount: AccountId, supplyAuthority: Authority) NftMetadata
        +createNftType(params: NftTypeCreateParams) NftMetadata
        +associateNft(accountId: AccountId, tokenIds: Address...) void
        +dissociateNft(accountId: AccountId, tokenIds: Address...) void
        +mintNft(tokenId: Address, metadata: bytes) Nft
        +mintNfts(tokenId: Address, metadata: bytes...) list~Nft~
        +burnNft(tokenId: Address, serialNumber: int64) void
        +burnNft(nft: Nft) void
        +burnNfts(tokenId: Address, serialNumbers: set~int64~) void
        +burnNfts(nfts: set~Nft~) void
        +transferNft(tokenId: Address, serialNumber: int64, fromAccountId: AccountId, toAccountId: AccountId) void
        +transferNfts(nft: Nft, fromAccountId: AccountId, toAccountId: AccountId) void
        +transferNfts(tokenId: Address, serialNumbers: list~int64~, fromAccountId: AccountId, toAccountId: AccountId) void
        +transferNfts(nfts: set~Nft~, fromAccountId: AccountId, toAccountId: AccountId) void
        +updateNftType(tokenId: Address, params: NftTypeUpdateParams) void
        +deleteNftType(tokenId: Address) void
        +updateNftMetadata(tokenId: Address, serialNumbers: set~int64~, metadata: bytes) void
        +freezeNft(tokenId: Address, accountId: AccountId) void
        +unfreezeNft(tokenId: Address, accountId: AccountId) void
        +grantNftKyc(tokenId: Address, accountId: AccountId) void
        +revokeNftKyc(tokenId: Address, accountId: AccountId) void
        +pauseNftType(tokenId: Address) void
        +unpauseNftType(tokenId: Address) void
        +wipeNfts(tokenId: Address, accountId: AccountId, serialNumbers: set~int64~) void
        +airdropNfts(tokenId: Address, serialNumbers: set~int64~, toAccountId: AccountId) void
        +rejectNfts(tokenId: Address, serialNumbers: set~int64~) void
        +rejectNftsAndDissociate(tokenId: Address, serialNumbers: set~int64~) void
        +findAllTypes() Page~NftMetadata~
        +findTypesByOwner(ownerId: AccountId) Page~NftMetadata~
        +findTypeById(tokenId: Address) NftMetadata?
        +findByOwner(ownerId: AccountId) Page~Nft~
        +findByType(tokenId: Address) Page~Nft~
        +findByTypeAndSerial(tokenId: Address, serialNumber: int64) Nft?
        +findByOwnerAndType(ownerId: AccountId, tokenId: Address) Page~Nft~
        +findByOwnerAndTypeAndSerial(ownerId: AccountId, tokenId: Address, serialNumber: int64) Nft?
    }
```

## API Schema

```
namespace enterprise.service.nft
requires {Page} from common
requires {Address, AccountId} from ledger
requires {Authority} from authority
requires {Nft, NftMetadata} from mirrornode.nft
requires {Session} from enterprise.service
requires {TokenSupplyType} from token

// The parameters of a new NFT type (collection): everything that can be set when it is created. Name and symbol are
// required.
@@finalType
NftTypeCreateParams {
    @@immutable @@configuredByNetwork(100, "tokens.maxTokenNameUtf8Bytes") name: string
    @@immutable @@configuredByNetwork(100, "tokens.maxSymbolUtf8Bytes") symbol: string
    // The account that receives the initial supply and every mint; the operator account if absent.
    @@immutable @@nullable treasuryAccountId: AccountId
    // INFINITE or FINITE; cannot be changed later.
    @@immutable @@default(INFINITE) supplyType: TokenSupplyType
    // The highest total supply; only for a FINITE supply type.
    @@immutable @@nullable @@min(1) maxSupply: int64
    // When true, newly associated accounts start frozen; requires a freeze authority.
    @@immutable @@default(false) freezeDefault: bool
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

// The changes of an NFT type: every value that is set replaces the current one, every value that is absent stays as
// it is. An authority can only be replaced if the type was created with one.
@@finalType
NftTypeUpdateParams {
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

NftService {

    // Create a new NFT type (collection); returns the metadata of the new type, including its token id.
    // The treasury defaults to the operator account; a supply authority enables minting. The same as createNftType
    // with NftTypeCreateParams that have only these values.
    @@throws(service-error) NftMetadata createNftType(name: string, symbol: string)

    @@throws(service-error) NftMetadata createNftType(name: string, symbol: string, supplyAuthority: Authority)

    @@throws(service-error) NftMetadata createNftType(name: string, symbol: string, treasuryAccount: AccountId, supplyAuthority: Authority)

    // Create a new NFT type with the given parameters: the general form of the methods above, for every option of
    // a new NFT type.
    @@throws(service-error) NftMetadata createNftType(params: NftTypeCreateParams)

    // Associate an account with one or more NFT types so it can hold them
    @@throws(service-error) void associateNft(accountId: AccountId, tokenIds: Address...)

    // Remove the association between an account and one or more NFT types
    @@throws(service-error) void dissociateNft(accountId: AccountId, tokenIds: Address...)

    // Mint a single NFT with the given metadata; returns the new NFT including its serial number
    @@throws(service-error) Nft mintNft(tokenId: Address, @@configuredByNetwork(100, "tokens.nfts.maxMetadataBytes") metadata: bytes)

    // Mint multiple NFTs in one operation; returns the new NFTs in the order of the given metadata
    @@throws(service-error) list<Nft> mintNfts(tokenId: Address, metadata: bytes...)

    // Burn a single NFT by serial number
    @@throws(service-error) void burnNft(tokenId: Address, serialNumber: int64)

    // Burn the given NFT
    @@throws(service-error) void burnNft(nft: Nft)

    // Burn multiple NFTs by serial number
    @@throws(service-error) void burnNfts(tokenId: Address, serialNumbers: set<int64>)

    // Burn the given NFTs
    @@throws(service-error) void burnNfts(nfts: set<Nft>)

    // Transfer a single NFT to another account
    @@throws(service-error) void transferNft(tokenId: Address, serialNumber: int64, fromAccountId: AccountId, toAccountId: AccountId)

    @@throws(service-error) void transferNfts(nft: Nft, fromAccountId: AccountId, toAccountId: AccountId)


    // Transfer multiple NFTs of the same type to another account
    @@throws(service-error) void transferNfts(tokenId: Address, serialNumbers: list<int64>, fromAccountId: AccountId, toAccountId: AccountId)

    @@throws(service-error) void transferNfts(nfts: set<Nft>, fromAccountId: AccountId, toAccountId: AccountId)

    // Change the NFT type (requires the admin authority)
    @@throws(service-error) void updateNftType(tokenId: Address, params: NftTypeUpdateParams)

    // Delete the NFT type (requires the admin authority); the NFTs stay but can no longer be used
    @@throws(service-error) void deleteNftType(tokenId: Address)

    // Replace the metadata of single NFTs (requires the metadata authority, HIP-657)
    @@throws(service-error) void updateNftMetadata(tokenId: Address,
            @@minSize(1) @@configuredByNetwork(10, "tokens.nfts.maxBatchSizeUpdate") serialNumbers: set<int64>,
            @@configuredByNetwork(100, "tokens.nfts.maxMetadataBytes") metadata: bytes)

    // Freeze the NFT type for an account, which can then neither send nor receive its NFTs (requires the freeze
    // authority)
    @@throws(service-error) void freezeNft(tokenId: Address, accountId: AccountId)

    // Unfreeze the NFT type for an account (requires the freeze authority)
    @@throws(service-error) void unfreezeNft(tokenId: Address, accountId: AccountId)

    // Grant KYC of the NFT type to an account (requires the KYC authority)
    @@throws(service-error) void grantNftKyc(tokenId: Address, accountId: AccountId)

    // Revoke KYC of the NFT type from an account (requires the KYC authority)
    @@throws(service-error) void revokeNftKyc(tokenId: Address, accountId: AccountId)

    // Pause the NFT type: nobody can use its NFTs until it is unpaused (requires the pause authority)
    @@throws(service-error) void pauseNftType(tokenId: Address)

    // Unpause the NFT type (requires the pause authority)
    @@throws(service-error) void unpauseNftType(tokenId: Address)

    // Remove NFTs from an account other than the treasury (requires the wipe authority)
    @@throws(service-error) void wipeNfts(tokenId: Address, accountId: AccountId,
            @@minSize(1) @@configuredByNetwork(10, "tokens.nfts.maxBatchSizeWipe") serialNumbers: set<int64>)

    // Send NFTs of the operator account to an account whether or not it is associated with the type; they wait for
    // the receiver to claim them if it cannot take them at once
    @@throws(service-error) void airdropNfts(tokenId: Address, @@minSize(1) serialNumbers: set<int64>, toAccountId: AccountId)

    // Send NFTs of the operator account back to the treasury of their type
    @@throws(service-error) void rejectNfts(tokenId: Address,
            @@minSize(1) @@configuredByNetwork(10, "ledger.tokenRejects.maxLen") serialNumbers: set<int64>)

    // Send NFTs of the operator account back to the treasury of their type and remove the association
    @@throws(service-error) void rejectNftsAndDissociate(tokenId: Address,
            @@minSize(1) @@configuredByNetwork(10, "ledger.tokenRejects.maxLen") serialNumbers: set<int64>)

    // Return all known NFT types (collections)
    @@throws(service-error) Page<NftMetadata> findAllTypes()

    // Return all NFT types that the given account holds at least one NFT of
    @@throws(service-error) Page<NftMetadata> findTypesByOwner(ownerId: AccountId)

    // Return the metadata of a single NFT type
    @@throws(service-error) @@nullable NftMetadata findTypeById(tokenId: Address)

    // Return all NFTs owned by the given account
    @@throws(service-error) Page<Nft> findByOwner(ownerId: AccountId)

    // Return all NFTs of the given type
    @@throws(service-error) Page<Nft> findByType(tokenId: Address)

    // Return a single NFT identified by type and serial number
    @@throws(service-error) @@nullable Nft findByTypeAndSerial(tokenId: Address, serialNumber: int64)

    // Return all NFTs of the given type that are owned by the given account
    @@throws(service-error) Page<Nft> findByOwnerAndType(ownerId: AccountId, tokenId: Address)

    // Return a single NFT identified by owner, type, and serial number
    @@throws(service-error) @@nullable Nft findByOwnerAndTypeAndSerial(ownerId: AccountId, tokenId: Address, serialNumber: int64)
}

// Creates the service for the given session. With a framework integration the service is usually obtained via
// dependency injection instead.
@@static
NftService createService(session: Session)
```

## Default Instances for Testing

```
// The parameters of an NFT type with only the required name and symbol.
instance NftTypeCreateParams = NftTypeCreateParams{name: "Nft Tokens", symbol: "NT"}

// The changes of an NFT type that change nothing.
instance NftTypeUpdateParams = NftTypeUpdateParams{}
```

## Testing

Tests of `NftTypeCreateParams` and `NftTypeUpdateParams`. The methods of `NftService` talk to the network and are not unit-tested here. A
value that violates a validation annotation (`@@min`) is rejected with `invalid-argument-error`; the lengths of name,
symbol, memo and metadata are limited by the network, not by the SDK (`@@configuredByNetwork`).

```tests
// Source: this spec (@@default and @@nullable of NftTypeCreateParams).
@@testId("nft-type-parameters-with-only-name-and-symbol-have-the-defaults-of-the-spec")
test "NFT type parameters with only name and symbol have the defaults of the spec" {
    // when
    let params = DEFAULT(NftTypeCreateParams)

    // then
    assertEquals(expected: "Nft Tokens", actual: params.name)
    assertEquals(expected: "NT", actual: params.symbol)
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
// (token_create_transaction_unit_test.go), C++ (TokenCreateTransactionUnitTests, with NON_FUNGIBLE_UNIQUE and FINITE)
// and Python (token_create_transaction_test.py, test_build_transaction_body_non_fungible) SDKs: every value that is
// set is read back unchanged. The expiration time and the auto-renew period are those of the Java test
// (spawnTestTransactionNft: Instant.ofEpochSecond(1554158542) and Duration.ofHours(10), converted exactly to
// 2019-04-01T22:42:22Z and 36000 seconds).
@@testId("nft-type-parameters-keep-the-values-they-are-created-with")
test "NFT type parameters keep the values they are created with" {
    // given
    let authority = DEFAULT(Authority)
    let treasury = DEFAULT(AccountId)
    let metadata = utf8(text: "ipfs://bafkreigh2akiscaildc")
    let expirationTime = toZonedDateTime(text: "2019-04-01T22:42:22Z")
    let autoRenewPeriod = toSeconds(value: 36000)

    // when
    let params = NftTypeCreateParams{name: "Nft Tokens", symbol: "NT", treasuryAccountId: treasury,
            supplyType: TokenSupplyType.FINITE, maxSupply: 10, freezeDefault: true, tokenMemo: "memo",
            metadata: metadata, expirationTime: expirationTime, autoRenewPeriod: autoRenewPeriod,
            autoRenewAccount: treasury, adminAuthority: authority, supplyAuthority: authority, kycAuthority: authority,
            freezeAuthority: authority, wipeAuthority: authority, pauseAuthority: authority,
            feeScheduleAuthority: authority, metadataAuthority: authority}

    // then
    assertEquals(expected: "Nft Tokens", actual: params.name)
    assertEquals(expected: "NT", actual: params.symbol)
    assertEquals(expected: treasury, actual: params.treasuryAccountId)
    assertEquals(expected: TokenSupplyType.FINITE, actual: params.supplyType)
    assertEquals(expected: 10, actual: params.maxSupply)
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
@@testId("an-nft-type-accepts-a-name-a-symbol-and-a-memo-of-100-characters")
test "an NFT type accepts a name, a symbol and a memo of 100 characters" {
    // given
    let text = repeat(value: "a", count: 100)

    // when
    let params = NftTypeCreateParams{name: text, symbol: text, tokenMemo: text}

    // then
    assertEquals(expected: 100, actual: length(value: params.name))
    assertEquals(expected: 100, actual: length(value: params.symbol))
    assertEquals(expected: text, actual: params.tokenMemo)
}

// Source: this spec (@@min(1) of maxSupply, which applies to a FINITE supply type).
@@testId("a-finite-nft-type-accepts-a-max-supply-of-1")
test "a finite NFT type accepts a max supply of 1" {
    // when
    let params = NftTypeCreateParams{name: "Nft Tokens", symbol: "NT", supplyType: TokenSupplyType.FINITE,
            maxSupply: 1}

    // then
    assertEquals(expected: TokenSupplyType.FINITE, actual: params.supplyType)
    assertEquals(expected: 1, actual: params.maxSupply)
}

// Source: this spec (@@min(1) of maxSupply).
@@testId("a-finite-nft-type-rejects-a-max-supply-of-0")
test "a finite NFT type rejects a max supply of 0" {
    // when / then
    @@expectThrows(invalid-argument-error)
    NftTypeCreateParams{name: "Nft Tokens", symbol: "NT", supplyType: TokenSupplyType.FINITE, maxSupply: 0}
}

// Source: this spec (NftTypeUpdateParams: "every value that is absent stays as it is").
@@testId("nft-type-update-parameters-without-values-change-nothing")
test "NFT type update parameters without values change nothing" {
    // when
    let params = DEFAULT(NftTypeUpdateParams)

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
// auto-renew period are those of the NFT type creation test above.
@@testId("nft-type-update-parameters-keep-the-values-they-are-created-with")
test "NFT type update parameters keep the values they are created with" {
    // given
    let authority = DEFAULT(Authority)
    let account = DEFAULT(AccountId)
    let metadata = utf8(text: "ipfs://bafkreigh2akiscaildc")
    let expirationTime = toZonedDateTime(text: "2019-04-01T22:42:22Z")
    let autoRenewPeriod = toSeconds(value: 36000)

    // when
    let params = NftTypeUpdateParams{name: "Nft Tokens", symbol: "NT", treasuryAccountId: account,
            tokenMemo: "memo", metadata: metadata, expirationTime: expirationTime, autoRenewPeriod: autoRenewPeriod,
            autoRenewAccount: account, adminAuthority: authority, supplyAuthority: authority, kycAuthority: authority,
            freezeAuthority: authority, wipeAuthority: authority, pauseAuthority: authority,
            feeScheduleAuthority: authority, metadataAuthority: authority}

    // then
    assertEquals(expected: "Nft Tokens", actual: params.name)
    assertEquals(expected: "NT", actual: params.symbol)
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

- The `supplyAuthority` parameters of `createNftType` accept the full `Authority` type, so multisig (m-of-n) and
  contract-controlled supply keys work at the enterprise layer too — not just single public keys. See
  [ADR-0004](../../docs/adr/0004-authority-authorization-sum-type.md) and [`authority.md`](../base/authority.md).
- Open option: simple single-key convenience overloads taking a `PublicKey` directly could be added later if the
  enterprise layer wants extra ergonomics for the common single-signer case.
- **`burnNfts(nfts)` is not atomic.** The NFTs of the set can belong to different NFT types, and a `TokenBurn` burns
  serials of one token only, so the Java implementation sends one transaction per NFT type. If one of them fails, the
  NFTs of the earlier types are already burned. Should the method require NFTs of a single type, use an atomic batch
  (HIP-551), or document the partial outcome?

- **Custom fees are missing (HIP-18).** Royalty and fixed fees of an NFT type, and the update of its fee schedule, are
  blocked on the write-side custom-fee model of the consensus node client; add them when it exists.
- **`NftTypeUpdateParams` duplicates `TokenUpdateParams`.** The two are equal, as `NftTypeCreateParams` and
  `TokenCreateParams` are nearly equal. Should the update parameters be one type in a namespace both services
  import? — open

We should have immutable data objects as input params for the "create" methods.
That would allow full flexibility and we only need 1 method with such data object + a hand full of convenience methods.
The following code shows how it could look like in Java:


```
NonFungibleTokenDef def = NonFungibleTokenDef.builder()
    .name("Nft Tkens")
    .symbol("NT")
    .metadata(bytes)
    .supplyKey(minterKey)
    .freezeKey(freezeKey)
    .pauseKey(pasueKey)
    .build();

NftMetadata meta = nftClient.createNftType(def);
```
