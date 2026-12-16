# Schedule Service API

## Description

`ScheduleService` stores transactions on the ledger that execute later (the Schedule Service): once every signature
the transaction requires has been collected, or — for a long-term schedule — at a given expiration time. The operator
account of the `Session` pays for creating, signing and deleting a schedule; who pays for the scheduled transaction
when it executes is set by `ScheduleCreateParams.payerAccountId`.

The transaction to schedule is a transaction of the consensus node client (for example a `TransferTransaction`),
built but neither packed nor signed: the schedule stores only its body. Which transactions can be scheduled is decided
by the network; a transaction that cannot be scheduled is rejected with a `service-error`.

- `scheduleTransaction` stores the transaction and signs the creation with the operator. If the operator's signature
  is the only one the transaction needs and the schedule does not wait for its expiration time, the transaction
  executes right away.
- `signSchedule` adds the operator's signature to a stored schedule. Every party whose signature the scheduled
  transaction needs signs in the same way, each with its own session.
- `deleteSchedule` removes a schedule before it executes; only a schedule with an admin authority can be deleted.
- `findById` and `findAll` read schedules from the Mirror Node, together with the signatures collected so far and
  whether and when the transaction executed.

`rule:scheduled-transaction-id` `scheduleTransaction` returns the id of the new schedule and the transaction id the
scheduled transaction carries when it executes. Use that transaction id to read the outcome of the execution with the
consensus node client.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class ScheduleCreateParams {
        +adminAuthority: Authority?
        +payerAccountId: AccountId?
        +scheduleMemo: string?
        +expirationTime: zonedDateTime?
        +waitForExpiry: bool
    }

    class ScheduledTransaction {
        +scheduleId: Address
        +scheduledTransactionId: TransactionId
    }

    class ScheduleService {
        +scheduleTransaction(transaction: Transaction~ANY, ANY~) ScheduledTransaction
        +scheduleTransaction(transaction: Transaction~ANY, ANY~, params: ScheduleCreateParams) ScheduledTransaction
        +signSchedule(scheduleId: Address) void
        +deleteSchedule(scheduleId: Address) void
        +findById(scheduleId: Address) Schedule?
        +findAll() Page~Schedule~
    }
```

## Design Notes

- **The scheduled transaction is a transaction of the consensus node client.** The enterprise layer has no model of
  its own for the content of a transaction, and scheduling is about an arbitrary transaction, including those of
  custom services. Accepting `Transaction<ANY, ANY>` reuses the model of `ScheduleCreateTransaction`
  ([ADR-0005](../../docs/adr/0005-schedule-service-reuses-transaction-model.md)) instead of offering one scheduling
  method per service method.
- **Signing is done by the operator of each session.** As every service, `ScheduleService` signs with the operator of
  its session only (see the open item in [`service.md`](service.md)). For a schedule this is the natural model: every
  party signs with its own session, and the network collects the signatures.
- **Reads come from the Mirror Node.** `findById` returns the `Schedule` of `mirrornode.schedule`, which carries the
  collected signatures and the execution time; the session's read-your-writes guarantee applies, so a schedule found
  right after `scheduleTransaction` or `signSchedule` reflects it.

## API Schema

```
namespace enterprise.service.schedule
requires {Page} from common
requires {Address, AccountId, TransactionId} from ledger
requires {Authority} from authority
requires {Transaction} from consensusnode.transactions
requires {Schedule} from mirrornode.schedule
requires {Session} from enterprise.service

// The options of a new schedule: everything that can be set when a transaction is scheduled. Nothing is required.
@@finalType
ScheduleCreateParams {
    // Allows to delete the schedule before it executes; without it the schedule cannot be deleted.
    @@immutable @@nullable adminAuthority: Authority
    // Pays the fee of the scheduled transaction when it executes; the operator of the session if absent.
    @@immutable @@nullable payerAccountId: AccountId
    @@immutable @@nullable @@configuredByNetwork(100, "hedera.transaction.maxMemoUtf8Bytes") scheduleMemo: string
    // When the schedule expires; the network default if absent.
    @@immutable @@nullable expirationTime: zonedDateTime
    // When true, the transaction executes at the expiration time only, even if all signatures are collected
    // earlier (HIP-423).
    @@immutable @@default(false) waitForExpiry: bool
}

// A schedule created by the service.
@@finalType
ScheduledTransaction {
    @@immutable scheduleId: Address                      // the id of the schedule
    @@immutable scheduledTransactionId: TransactionId    // the id the scheduled transaction carries when it executes
}

ScheduleService {

    // Schedules the transaction with the default options; the same as scheduleTransaction with empty
    // ScheduleCreateParams.
    @@throws(service-error) ScheduledTransaction scheduleTransaction(transaction: Transaction<ANY, ANY>)

    // Schedules the transaction with the given options. The transaction is not packed or signed; only its body is
    // stored. The operator of the session signs the creation.
    @@throws(service-error) ScheduledTransaction scheduleTransaction(transaction: Transaction<ANY, ANY>,
            params: ScheduleCreateParams)

    // Adds the signature of the operator of the session to the schedule.
    @@throws(service-error) void signSchedule(scheduleId: Address)

    // Deletes the schedule before it executes (requires the admin authority of the schedule).
    @@throws(service-error) void deleteSchedule(scheduleId: Address)

    // Returns the schedule with its collected signatures; null if there is none with this id.
    @@throws(service-error) @@nullable Schedule findById(scheduleId: Address)

    // Returns all schedules.
    @@throws(service-error) Page<Schedule> findAll()
}

// Creates the service for the given session. With a framework integration the service is usually obtained via
// dependency injection instead.
@@static
ScheduleService createService(session: Session)
```

## Default Instances for Testing

```
// The options of a schedule that sets none of them.
instance ScheduleCreateParams = ScheduleCreateParams{}

// A schedule with the default address and transaction id.
instance ScheduledTransaction = ScheduledTransaction{scheduleId: DEFAULT, scheduledTransactionId: DEFAULT}
```

## Testing

Tests of `ScheduleCreateParams` and `ScheduledTransaction`. The methods of `ScheduleService` talk to the network and
are not unit-tested here. The length of a memo is limited by the network, not by the SDK (`@@configuredByNetwork`).

```tests
// Source: this spec (@@default and @@nullable of ScheduleCreateParams, "Nothing is required").
@@testId("schedule-parameters-without-values-have-the-defaults-of-the-spec")
test "schedule parameters without values have the defaults of the spec" {
    // when
    let params = DEFAULT(ScheduleCreateParams)

    // then
    assertNull(actual: params.adminAuthority)
    assertNull(actual: params.payerAccountId)
    assertNull(actual: params.scheduleMemo)
    assertNull(actual: params.expirationTime)
    assertFalse(condition: params.waitForExpiry)
}

// Source: the ScheduleCreateTransaction unit tests of the Java (ScheduleCreateTransactionTest) and Python
// (schedule_create_transaction_test.py) SDKs: every value that is set is read back unchanged. The expiration time is
// the one of the Java test (Instant.ofEpochSecond(1554158542), converted exactly to 2019-04-01T22:42:22Z).
@@testId("schedule-parameters-keep-the-values-they-are-created-with")
test "schedule parameters keep the values they are created with" {
    // given
    let authority = DEFAULT(Authority)
    let payer = DEFAULT(AccountId)
    let expirationTime = toZonedDateTime(text: "2019-04-01T22:42:22Z")

    // when
    let params = ScheduleCreateParams{adminAuthority: authority, payerAccountId: payer, scheduleMemo: "memo",
            expirationTime: expirationTime, waitForExpiry: true}

    // then
    assertEquals(expected: authority, actual: params.adminAuthority)
    assertEquals(expected: payer, actual: params.payerAccountId)
    assertEquals(expected: "memo", actual: params.scheduleMemo)
    assertEquals(expected: expirationTime, actual: params.expirationTime)
    assertTrue(condition: params.waitForExpiry)
}

// Source: this spec (@@configuredByNetwork(100) of scheduleMemo); HAPI limits a memo to 100 bytes, which ASCII text of
// 100 characters is.
@@testId("a-schedule-memo-of-100-characters-is-accepted")
test "a schedule memo of 100 characters is accepted" {
    // given
    let memo = repeat(value: "a", count: 100)

    // when
    let params = ScheduleCreateParams{scheduleMemo: memo}

    // then
    assertEquals(expected: memo, actual: params.scheduleMemo)
}

// Source: this spec (`rule:scheduled-transaction-id`: a scheduled transaction is the schedule id and the transaction
// id of the execution).
@@testId("a-scheduled-transaction-keeps-the-values-it-is-created-with")
@@rule("scheduled-transaction-id")
test "a scheduled transaction keeps the values it is created with" {
    // given
    let scheduleId = Address{shard: 0, realm: 0, num: 1002, checksum: ""}
    let transactionId = DEFAULT(TransactionId)

    // when
    let scheduled = ScheduledTransaction{scheduleId: scheduleId, scheduledTransactionId: transactionId}

    // then
    assertEquals(expected: scheduleId, actual: scheduled.scheduleId)
    assertEquals(expected: transactionId, actual: scheduled.scheduledTransactionId)
    assertNotEquals(unexpected: DEFAULT(ScheduledTransaction), actual: scheduled)
}
```

## Questions & Comments

- **The custom fee limits of HIP-991 are missing.** A scheduled transaction that submits a message to a topic with
  custom fees needs `customFeeLimits` on the schedule. They are blocked on the write-side custom-fee model of the
  consensus node client; add them to `ScheduleCreateParams` when it exists.
- **Is `scheduledTransactionId` enough to read the outcome?** Reading the receipt of the executed transaction needs the
  consensus node client. Should `ScheduleService` offer a method that waits for the execution and returns its status
  (for example `awaitExecution(scheduleId)` on the Mirror Node)? — open
