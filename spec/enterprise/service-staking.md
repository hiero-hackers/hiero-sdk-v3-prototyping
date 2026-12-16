# Staking Service API

## Description

`StakingService` stakes accounts and reads their staking rewards. An account stakes its whole balance of the native
token either to a consensus node, which earns rewards, or to another account, whose stake grows by it (the rewards go
to the other account if it stakes to a node). Staking does not lock the balance: the account can spend it at any
time. The operator account of the `Session` pays for every transaction.

- `stakeToNode` and `stakeToAccount` set where an account stakes; `unstake` ends the staking.
- `declineRewards` lets a node-staked account keep staking without receiving rewards, `acceptRewards` undoes it.
- `claimRewards` pays out the pending rewards of the account.
- `getStakingInfo` reads where an account stakes and its pending reward; `findRewards` the rewards paid to it so far.

`rule:reward-payout` The network pays the pending reward of an account when a transaction involves the account, not
on its own. `claimRewards` therefore submits a transaction that involves the account without changing it: an
`AccountUpdateTransaction` of the account that sets `declineStakingReward` to its current value.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class StakingInfo {
        +accountId: AccountId
        +stakedNodeId: int64?
        +stakedAccountId: AccountId?
        +declineRewards: bool
        +stakePeriodStart: zonedDateTime?
        +pendingReward: NativeToken~ANY, ANY~
    }

    class StakingReward {
        +accountId: AccountId
        +amount: NativeToken~ANY, ANY~
        +timestamp: zonedDateTime
    }

    class StakingService {
        +stakeToNode(accountId: AccountId, nodeId: int64) void
        +stakeToAccount(accountId: AccountId, stakedAccountId: AccountId) void
        +unstake(accountId: AccountId) void
        +declineRewards(accountId: AccountId) void
        +acceptRewards(accountId: AccountId) void
        +claimRewards(accountId: AccountId) void
        +getStakingInfo(accountId: AccountId) StakingInfo?
        +findRewards(accountId: AccountId) Page~StakingReward~
    }
```

## Design Notes

- **A service of its own.** Staking is set on the account (`AccountUpdateTransaction`), but it is a topic of its own
  for an application (rewards, node choice), and `AccountService` and `SmartContractService` deliberately leave it out.
  The service covers accounts; a contract is staked with `ContractUpdateTransaction` of the consensus node client.
- **The account must be the operator or be signed by it.** Changing the staking of an account needs the signature of
  its key, and a service signs with the operator only (see [`service.md`](service.md)), so in practice the account is
  the operator of the session or an account whose authority the operator's key fulfils.
- **Amounts as `NativeToken`.** The Mirror Node reports rewards in the smallest unit of the native token; the service
  returns them as `NativeToken`, as `AccountService` does for balances.

## API Schema

```
namespace enterprise.service.staking
requires {Page} from common
requires {AccountId} from ledger
requires {NativeToken} from nativeToken
requires {Session} from enterprise.service

// Where an account stakes and the reward it will receive.
@@finalType
@@oneOrNoneOf(stakedAccountId, stakedNodeId)
StakingInfo {
    @@immutable accountId: AccountId
    @@immutable @@nullable stakedNodeId: int64             // the node the account stakes to; null if it does not
    @@immutable @@nullable stakedAccountId: AccountId      // the account the account stakes to; null if it does not
    @@immutable @@default(false) declineRewards: bool      // true if the account does not receive rewards
    @@immutable @@nullable stakePeriodStart: zonedDateTime // the start of the period the account has been staking
    @@immutable pendingReward: NativeToken<ANY, ANY>       // the reward that is paid at the next payout
}

// A staking reward paid to an account.
@@finalType
StakingReward {
    @@immutable accountId: AccountId
    @@immutable amount: NativeToken<ANY, ANY>
    @@immutable timestamp: zonedDateTime                   // when the reward was paid
}

StakingService {

    // Stakes the account to the consensus node with the given id.
    @@throws(service-error) void stakeToNode(accountId: AccountId, @@min(0) nodeId: int64)

    // Stakes the account to another account.
    @@throws(service-error) void stakeToAccount(accountId: AccountId, stakedAccountId: AccountId)

    // Ends the staking of the account.
    @@throws(service-error) void unstake(accountId: AccountId)

    // The account keeps staking but receives no rewards.
    @@throws(service-error) void declineRewards(accountId: AccountId)

    // The account receives rewards again.
    @@throws(service-error) void acceptRewards(accountId: AccountId)

    // Pays out the pending reward of the account.
    @@throws(service-error) void claimRewards(accountId: AccountId)

    // Returns where the account stakes and its pending reward; null if there is no such account.
    @@throws(service-error) @@nullable StakingInfo getStakingInfo(accountId: AccountId)

    // Returns the rewards paid to the account, the most recent first.
    @@throws(service-error) Page<StakingReward> findRewards(accountId: AccountId)
}

// Creates the service for the given session. With a framework integration the service is usually obtained via
// dependency injection instead.
@@static
StakingService createService(session: Session)
```

## Default Instances for Testing

```
// An account that does not stake.
instance StakingInfo = StakingInfo{accountId: DEFAULT, pendingReward: DEFAULT}

// A reward paid to the default account.
instance StakingReward = StakingReward{accountId: DEFAULT, amount: DEFAULT, timestamp: DEFAULT}
```

## Testing

Tests of `StakingInfo` and `StakingReward`. The methods of `StakingService` talk to the network and are not
unit-tested here. A violation of `@@oneOrNoneOf` is rejected with `invalid-argument-error`.

```tests
// Source: this spec (@@default and @@nullable of StakingInfo: an account that does not stake).
@@testId("staking-info-without-a-stake-has-neither-a-node-nor-an-account")
test "staking info without a stake has neither a node nor an account" {
    // when
    let info = DEFAULT(StakingInfo)

    // then
    assertNull(actual: info.stakedNodeId)
    assertNull(actual: info.stakedAccountId)
    assertFalse(condition: info.declineRewards)
    assertNull(actual: info.stakePeriodStart)
}

// Source: this spec (StakingInfo is a value of its attributes): every value that is set is read back unchanged.
@@testId("staking-info-keeps-the-values-it-is-created-with")
test "staking info keeps the values it is created with" {
    // given
    let accountId = DEFAULT(AccountId)
    let start = toZonedDateTime(text: "2019-04-01T22:42:22Z")

    // when
    let info = StakingInfo{accountId: accountId, stakedNodeId: 3, declineRewards: true, stakePeriodStart: start,
            pendingReward: DEFAULT(NativeToken)}

    // then
    assertEquals(expected: accountId, actual: info.accountId)
    assertEquals(expected: 3, actual: info.stakedNodeId)
    assertNull(actual: info.stakedAccountId)
    assertTrue(condition: info.declineRewards)
    assertEquals(expected: start, actual: info.stakePeriodStart)
    assertEquals(expected: DEFAULT(NativeToken), actual: info.pendingReward)
}

// Source: this spec (@@oneOrNoneOf(stakedAccountId, stakedNodeId) of StakingInfo, as of AccountUpdateTransaction).
@@testId("staking-info-rejects-a-node-and-an-account-at-once")
test "staking info rejects a node and an account at once" {
    // when / then
    @@expectThrows(invalid-argument-error)
    StakingInfo{accountId: DEFAULT(AccountId), stakedNodeId: 3, stakedAccountId: DEFAULT(AccountId),
            pendingReward: DEFAULT(NativeToken)}
}

// Source: this spec (StakingReward is a value of its attributes).
@@testId("a-staking-reward-keeps-the-values-it-is-created-with")
test "a staking reward keeps the values it is created with" {
    // given
    let accountId = DEFAULT(AccountId)
    let timestamp = toZonedDateTime(text: "2019-04-01T22:42:22Z")

    // when
    let reward = StakingReward{accountId: accountId, amount: DEFAULT(NativeToken), timestamp: timestamp}

    // then
    assertEquals(expected: accountId, actual: reward.accountId)
    assertEquals(expected: DEFAULT(NativeToken), actual: reward.amount)
    assertEquals(expected: timestamp, actual: reward.timestamp)
}
```

## Questions & Comments

- **Does an update without a change pay out the reward?** `rule:reward-payout` relies on the network paying the pending
  reward of an account for any transaction that involves it (HIP-406), including an `AccountUpdateTransaction` that
  sets `declineStakingReward` to its current value. This has to be verified against a network; the alternative is a
  transfer of the smallest unit of the native token from the account to the operator, which costs the account that
  unit. — open
- **Staking of contracts.** A contract stakes like an account (`ContractUpdateTransaction`), and the Mirror Node reports
  its staking. Should the service accept a `ContractId` too? — open
- **Which nodes can an account stake to?** An application that offers the choice needs the list of nodes and their
  stake (`mirrornode.network`). Should the service return it, or is that a task for the Mirror Node client? — open
