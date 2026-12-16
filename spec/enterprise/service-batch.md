# Batch Service API

## Description

`BatchService` executes several transactions as one atomic unit (HIP-551): either all of them change the state of the
ledger, or none does. The transactions run in the given order. The operator account of the `Session` pays for and
signs every transaction of the batch and the batch itself.

The transactions are transactions of the consensus node client (for example a `TransferTransaction` and a
`TokenMintFungibleTransaction`), built but neither packed nor signed: the service prepares them for the batch. Which
transactions can be part of a batch is decided by the network; a batch with a transaction that cannot be part of one is
rejected with a `service-error`, and nothing is changed.

`rule:batch-preparation` `executeAtomically` packs every transaction for the batch with the operator of the session as
payer and the key of the operator as batch key, signs it with the operator, puts the transactions into one
`BatchTransaction` in the given order, signs it with the operator and executes it.

`rule:batch-fees` A batch that fails changes no state, but every transaction of it that the network processed is still
charged, as the protocol defines; the operator pays these fees.

`rule:batch-result` `executeAtomically` returns the transaction ids of the transactions in the given order, once the
batch has succeeded. Use them to read the receipts of the single transactions with the consensus node client.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class BatchService {
        +executeAtomically(transactions: list~Transaction~ANY, ANY~~) list~TransactionId~
        +executeAtomically(transactions: Transaction~ANY, ANY~...) list~TransactionId~
    }
```

## Design Notes

- **Transactions, not service calls.** The methods of the other services execute at once and return results that
  depend on it (the id of a new token, the serial numbers of new NFTs), so they cannot be collected into a batch
  without changing what they return. The service therefore takes transactions of the consensus node client, as
  `ScheduleService` does ([ADR-0005](../../docs/adr/0005-schedule-service-reuses-transaction-model.md)).
- **One payer and signer for everything.** A service signs with the operator of its session only (see
  [`service.md`](service.md)), so the operator is the payer of every transaction and the batch key. A batch with
  transactions of other payers, or one prepared on other machines, is built with `BatchTransaction` of the consensus
  node client.

## API Schema

```
namespace enterprise.service.batch
requires {TransactionId} from ledger
requires {Transaction} from consensusnode.transactions
requires {Session} from enterprise.service

BatchService {

    // Executes the transactions in the given order as one atomic unit and returns their transaction ids in the same
    // order. The transactions are not packed or signed; the service does it.
    @@throws(service-error) list<TransactionId> executeAtomically(@@minSize(1) transactions: list<Transaction<ANY, ANY>>)

    // The same with the transactions as arguments.
    @@throws(service-error) list<TransactionId> executeAtomically(transactions: Transaction<ANY, ANY>...)
}

// Creates the service for the given session. With a framework integration the service is usually obtained via
// dependency injection instead.
@@static
BatchService createService(session: Session)
```

## Questions & Comments

- **Batching the calls of the other services.** An application would rather write "mint, then transfer, atomically"
  with the methods of `FungibleTokenService` than build transactions. That needs services whose methods can be
  collected instead of executed, for example a batch session in which every method returns at once and the results
  are available after the batch. Is it worth the second mode of every service? — open
- **Receipts instead of transaction ids?** Returning the receipts of the single transactions would save the caller a
  query each, but they are of different types (`Receipt` of the consensus node client). — open
