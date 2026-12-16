# Airdrop Service API

## Description

`AirdropService` handles the airdrops of fungible tokens and NFTs that are waiting for their receiver (HIP-904). An
airdrop sends tokens to an account whether or not it is associated with the token: if the receiver can take them at
once, they are transferred; otherwise the airdrop stays pending until the receiver claims it or the sender cancels it.
Airdrops are sent with `FungibleTokenService.airdropToken` and `NftService.airdropNfts`.

- `findPendingAirdrops` returns the airdrops that wait for an account to claim them.
- `findOutstandingAirdrops` returns the airdrops an account has sent that wait for their receivers.
- `claimAirdrops` takes the airdrops into the operator account, which is their receiver; `cancelAirdrops` takes back
  airdrops the operator account has sent.

The operator account of the `Session` pays for every transaction.

`rule:airdrop-batch-size` `claimAirdrops` and `cancelAirdrops` submit the airdrops in transactions of at most
`AirdropServiceConfig.maxAirdropsPerTransaction` airdrops each, in the given order, one after the other. The first
transaction that fails stops the method with a `service-error`; the airdrops of the transactions before it stay
claimed or cancelled.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class AirdropService {
        +findPendingAirdrops(receiverAccountId: AccountId) Page~TokenAirdrop~
        +findOutstandingAirdrops(senderAccountId: AccountId) Page~TokenAirdrop~
        +claimAirdrops(airdrops: list~TokenAirdrop~) void
        +cancelAirdrops(airdrops: list~TokenAirdrop~) void
    }

    class AirdropServiceConfig {
        +maxAirdropsPerTransaction: int32
    }
```

## Design Notes

- **A service of its own for pending airdrops.** Claiming and cancelling work on fungible tokens and NFTs alike, and
  the Mirror Node lists both kinds together, so they belong to neither `FungibleTokenService` nor `NftService`.
  Sending stays in those two services, next to the transfers.
- **The read type is the input.** `claimAirdrops` and `cancelAirdrops` take the `TokenAirdrop`s that the finders
  return, so a caller claims what it found without building ids.
- **The batch size is a setting of the service.** The network limits the airdrops of one transaction
  (`tokens.maxAllowedPendingAirdropsToClaim` and `…ToCancel`, 10 by default). As the chunk size of
  `TopicServiceConfig`, the value belongs to the service, which a framework integration configures once.

## API Schema

```
namespace enterprise.service.airdrop
requires {Page} from common
requires {AccountId} from ledger
requires {TokenAirdrop} from mirrornode.account
requires {Session} from enterprise.service

AirdropService {

    // Returns the airdrops that wait for the account to claim them.
    @@throws(service-error) Page<TokenAirdrop> findPendingAirdrops(receiverAccountId: AccountId)

    // Returns the airdrops the account has sent that wait for their receivers.
    @@throws(service-error) Page<TokenAirdrop> findOutstandingAirdrops(senderAccountId: AccountId)

    // Claims the airdrops into the operator account; each must have the operator account as receiver.
    @@throws(service-error) void claimAirdrops(@@minSize(1) airdrops: list<TokenAirdrop>)

    // Cancels the airdrops; each must have the operator account as sender.
    @@throws(service-error) void cancelAirdrops(@@minSize(1) airdrops: list<TokenAirdrop>)
}

// The settings of an AirdropService.
@@finalType
AirdropServiceConfig {
    // The largest number of airdrops that one claim or cancel transaction carries. The default is the limit of a
    // Hiero consensus node; set it if the network has another limit.
    @@immutable @@default(10) @@min(1) maxAirdropsPerTransaction: int32
}

// Creates the service for the given session, with the default settings. With a framework integration the service is
// usually obtained via dependency injection instead.
@@static
AirdropService createService(session: Session)

// Creates the service for the given session with the given settings.
@@static
AirdropService createService(session: Session, config: AirdropServiceConfig)
```

## Default Instances for Testing

```
// The default settings of the airdrop service.
instance AirdropServiceConfig = AirdropServiceConfig{}
```

## Testing

Tests of `AirdropServiceConfig`. The methods of `AirdropService` talk to the network and are not unit-tested here. A
violation of `@@min` is rejected with `invalid-argument-error`.

```tests
// Source: this spec (`rule:airdrop-batch-size`); the Hiero consensus node (TokensConfig:
// tokens.maxAllowedPendingAirdropsToClaim and tokens.maxAllowedPendingAirdropsToCancel, defaultValue = "10").
@@testId("the-airdrop-service-claims-up-to-10-airdrops-per-transaction-by-default")
@@rule("airdrop-batch-size")
test "the airdrop service claims up to 10 airdrops per transaction by default" {
    // when
    let config = AirdropServiceConfig{}

    // then
    assertEquals(expected: 10, actual: config.maxAirdropsPerTransaction)
    assertEquals(expected: config, actual: DEFAULT(AirdropServiceConfig))
    assertEquals(expected: 1, actual: AirdropServiceConfig{maxAirdropsPerTransaction: 1}.maxAirdropsPerTransaction)
}

// Source: this spec (a transaction carries at least one airdrop).
@@testId("an-airdrop-batch-size-below-1-is-rejected")
test "an airdrop batch size below 1 is rejected" {
    // when / then
    @@expectThrows(invalid-argument-error)
    AirdropServiceConfig{maxAirdropsPerTransaction: 0}
}
```

## Questions & Comments

- **Claiming airdrops of a receiver other than the operator.** A claim needs the signature of the receiver, so the
  service can only claim for its operator. Should a mismatch be rejected by the SDK before submitting, or left to
  the network (`INVALID_SIGNATURE`)? — open
