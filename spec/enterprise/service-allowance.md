# Allowance Service API

## Description

`AllowanceService` lets the operator account of a `Session` allow other accounts to spend its assets (allowances):
an amount of the native token, an amount of a fungible token, single NFTs or all NFTs of a type. An account that has
been granted an allowance spends from it with the `transfer…FromAllowance` methods: its session pays and signs, the
owner does not sign.

- **Granting.** The `approve…` methods grant an allowance of the operator to a spender. Granting an allowance for the
  same spender and the same asset again replaces the previous one.
- **Revoking.** `revokeHbarAllowance` and `revokeTokenAllowance` set the allowance to 0; `revokeNftAllowance` removes
  the allowance of single NFTs, `revokeNftAllowanceForAll` the allowance of all NFTs of a type.
- **Spending.** The operator of the session is the spender: `transferHbarFromAllowance`, `transferTokenFromAllowance`
  and `transferNftFromAllowance` move assets of the owner as far as the owner has allowed it.
- **Reading.** `findHbarAllowances`, `findTokenAllowances` and `findNftAllowances` read the allowances an account has
  granted from the Mirror Node.

`rule:revoke-sets-zero` `revokeHbarAllowance` and `revokeTokenAllowance` grant an allowance of 0 to the spender; the
protocol has no other way to remove a fungible allowance. `revokeNftAllowance` deletes the allowance of the given
serial numbers for every spender, as the protocol does.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class AllowanceService {
        +approveHbarAllowance(spenderAccountId: AccountId, amount: NativeToken~ANY, ANY~) void
        +approveTokenAllowance(tokenId: Address, spenderAccountId: AccountId, amount: int64) void
        +approveNftAllowance(tokenId: Address, spenderAccountId: AccountId, serialNumbers: set~int64~) void
        +approveNftAllowanceForAll(tokenId: Address, spenderAccountId: AccountId) void
        +revokeHbarAllowance(spenderAccountId: AccountId) void
        +revokeTokenAllowance(tokenId: Address, spenderAccountId: AccountId) void
        +revokeNftAllowance(tokenId: Address, serialNumbers: set~int64~) void
        +revokeNftAllowanceForAll(tokenId: Address, spenderAccountId: AccountId) void
        +transferHbarFromAllowance(ownerAccountId: AccountId, toAccountId: AccountId, amount: NativeToken~ANY, ANY~) void
        +transferTokenFromAllowance(tokenId: Address, ownerAccountId: AccountId, toAccountId: AccountId, amount: int64) void
        +transferNftFromAllowance(tokenId: Address, serialNumber: int64, ownerAccountId: AccountId, toAccountId: AccountId) void
        +findHbarAllowances(ownerAccountId: AccountId) Page~CryptoAllowance~
        +findTokenAllowances(ownerAccountId: AccountId) Page~TokenAllowance~
        +findNftAllowances(ownerAccountId: AccountId) Page~NftAllowance~
    }
```

## Design Notes

- **The owner is the operator.** Granting an allowance needs the signature of the owner, and a service signs with the
  operator of its session only (see [`service.md`](service.md)), so the owner of every granted allowance is the
  operator. For the same reason the spending methods use the operator as spender: they are the way a service moves
  assets of an account that is not its operator.
- **One method per kind of asset.** The protocol grants several allowances of different kinds in one
  `AccountAllowanceApproveTransaction`; the service grants one allowance per call, which is what an application
  usually does. Use the consensus node client to grant several in one transaction.
- **Amounts like the other services.** The native token is a `NativeToken`, as in `AccountService`; a fungible token
  is an amount in its smallest unit, as in `FungibleTokenService`.

## API Schema

```
namespace enterprise.service.allowance
requires {Page} from common
requires {Address, AccountId} from ledger
requires {NativeToken} from nativeToken
requires {CryptoAllowance, TokenAllowance, NftAllowance} from mirrornode.account
requires {Session} from enterprise.service

AllowanceService {

    // Allows the spender to transfer up to the amount of the native token from the operator account.
    @@throws(service-error) void approveHbarAllowance(spenderAccountId: AccountId, amount: NativeToken<ANY, ANY>)

    // Allows the spender to transfer up to the amount (in the token's smallest unit) of the token from the operator
    // account.
    @@throws(service-error) void approveTokenAllowance(tokenId: Address, spenderAccountId: AccountId,
            @@min(0) amount: int64)

    // Allows the spender to transfer the given NFTs of the operator account.
    @@throws(service-error) void approveNftAllowance(tokenId: Address, spenderAccountId: AccountId,
            @@minSize(1) serialNumbers: set<int64>)

    // Allows the spender to transfer every NFT of the type that the operator account holds, now or later.
    @@throws(service-error) void approveNftAllowanceForAll(tokenId: Address, spenderAccountId: AccountId)

    // Sets the allowance of the native token of the spender to 0.
    @@throws(service-error) void revokeHbarAllowance(spenderAccountId: AccountId)

    // Sets the allowance of the token of the spender to 0.
    @@throws(service-error) void revokeTokenAllowance(tokenId: Address, spenderAccountId: AccountId)

    // Removes the allowance of the given NFTs of the operator account, for every spender.
    @@throws(service-error) void revokeNftAllowance(tokenId: Address, @@minSize(1) serialNumbers: set<int64>)

    // Removes the allowance of the spender for every NFT of the type.
    @@throws(service-error) void revokeNftAllowanceForAll(tokenId: Address, spenderAccountId: AccountId)

    // Transfers the amount of the native token from the owner to the recipient, drawn from the allowance the owner
    // granted to the operator of the session.
    @@throws(service-error) void transferHbarFromAllowance(ownerAccountId: AccountId, toAccountId: AccountId,
            amount: NativeToken<ANY, ANY>)

    // Transfers the amount of the token from the owner to the recipient, drawn from the allowance the owner granted
    // to the operator of the session.
    @@throws(service-error) void transferTokenFromAllowance(tokenId: Address, ownerAccountId: AccountId,
            toAccountId: AccountId, @@min(1) amount: int64)

    // Transfers the NFT from the owner to the recipient, drawn from the allowance the owner granted to the operator
    // of the session.
    @@throws(service-error) void transferNftFromAllowance(tokenId: Address, serialNumber: int64,
            ownerAccountId: AccountId, toAccountId: AccountId)

    // Returns the allowances of the native token that the account has granted.
    @@throws(service-error) Page<CryptoAllowance> findHbarAllowances(ownerAccountId: AccountId)

    // Returns the allowances of fungible tokens that the account has granted.
    @@throws(service-error) Page<TokenAllowance> findTokenAllowances(ownerAccountId: AccountId)

    // Returns the allowances of NFTs for all serial numbers of a type that the account has granted.
    @@throws(service-error) Page<NftAllowance> findNftAllowances(ownerAccountId: AccountId)
}

// Creates the service for the given session. With a framework integration the service is usually obtained via
// dependency injection instead.
@@static
AllowanceService createService(session: Session)
```

## Questions & Comments

- **The allowances of single NFTs cannot be read.** The Mirror Node lists only the allowances for all NFTs of a type
  (`approved_for_all`); an allowance of single serial numbers is visible as the `spender` of each NFT
  (`mirrornode.nft`). Should `findNftAllowances` also return those, or should `NftService` offer a finder by spender?
  — open
- **Delegating spenders are not supported.** A spender that holds an allowance for all NFTs of a type may grant
  allowances of single NFTs to others (`NftAllowance.delegatingSpender`). The service has no method for it, because
  its owner is always the operator. Is it needed at the enterprise layer? — open
