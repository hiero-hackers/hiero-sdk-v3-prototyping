# File Queries API

This namespace defines the read-side counterpart to the file transactions in
[`transactions-files.md`](transactions-files.md). Both queries are *paid*: the consensus node
charges a fee for serving file content and metadata.

## Description

Queries for reading files stored on the network. Both queries are paid, so you can bound the spend with
`maxQueryPayment`, ask for the price up front with `getCost(client)`, and read the actually paid `cost` from the
`PaidQueryResponse`.

- **`FileContentsQuery`** — returns the raw bytes of a file. The price grows roughly with the file size; set
  `maxQueryPayment` when you fetch large files.
- **`FileInfoQuery`** — returns the file's metadata: size, expiration time, deletion flag, write-access authority
  and memo. It does not return the content; use `FileContentsQuery` for that.

Some files of the network are system files with a known content, such as the exchange rates. Read them with the
typed queries of `consensusnode.queries.systemFiles` and the fee schedule with `FeeScheduleQuery`
(`consensusnode.queries.fees`), which return the content decoded; `FileContentsQuery` offers factories for them
(`FileContentsQuery.forExchangeRates()`, `FileContentsQuery.forFeeSchedule()`).

Querying a deleted file does not fail: `FileInfoQuery` returns a `FileInfo` with `deleted = true` (most other fields
cleared), and `FileContentsQuery` returns empty `contents`. Check `FileInfo.deleted` instead of treating empty
contents as proof of deletion.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class FileContents {
        +fileId: Address
        +contents: bytes
    }

    class FileContentsQuery {
        +fileId: Address
        +forExchangeRates() ExchangeRatesQuery$
        +forFeeSchedule() FeeScheduleQuery$
    }

    class FileInfo {
        +fileId: Address
        +size: int64
        +expirationTime: zonedDateTime
        +deleted: bool
        +authority: Authority?
        +fileMemo: string
    }

    class FileInfoQuery {
        +fileId: Address
    }

    PaidQuery <|-- FileContentsQuery
    PaidQuery <|-- FileInfoQuery
```

## Design Notes

Both queries extend `PaidQuery`; see [`queries.md`](queries.md) for the full payment / envelope semantics.

## API Schema

```
namespace consensusnode.queries.files
requires {Address} from ledger
requires {Authority} from authority
requires {PaidQuery} from consensusnode.queries
requires {ExchangeRatesQuery} from consensusnode.queries.systemFiles
requires {FeeScheduleQuery} from consensusnode.queries.fees

// Raw byte payload of a file. Returned by `FileContentsQuery`.
type FileContents {
    @@immutable fileId: Address                       // the file this snapshot belongs to
    @@immutable contents: bytes                       // full file content; empty for a deleted file
}

// Paid query for the raw byte content of a file. The fee scales with file size; bound
// the spend with `maxQueryPayment` for large files.
@@finalType
FileContentsQuery extends PaidQuery<FileContents> {
    @@immutable fileId: Address

    // Creates a query for the exchange rate file of the network, which returns the rates already decoded. Same as
    // `new ExchangeRatesQuery()`.
    @@static ExchangeRatesQuery forExchangeRates()

    // Creates a query for the fee schedule file of the network, which returns the schedules already decoded. Same as
    // `new FeeScheduleQuery()`.
    @@static FeeScheduleQuery forFeeSchedule()
}

// Full file metadata snapshot. Returned by `FileInfoQuery`.
type FileInfo {
    @@immutable fileId: Address
    @@immutable size: int64                            // current file size in bytes
    @@immutable expirationTime: zonedDateTime          // when the file expires
    @@immutable deleted: bool                          // true if the file has been deleted
    @@immutable @@nullable authority: Authority            // write-access authorization; absent if the file is immutable
    @@immutable @@default("") fileMemo: string           // empty if the file has no memo
}

// Paid query for the metadata of a file. Does not return the file's byte content — use
// `FileContentsQuery` for that.
@@finalType
FileInfoQuery extends PaidQuery<FileInfo> {
    @@immutable fileId: Address
}
```

## Examples

### Read file contents (paid)

```
HieroClient client = ...;

FileContents contents = new FileContentsQuery()
    .fileId(fileId)
    .maxQueryPayment(NativeToken.of(...))       // bound spend for large files
    .submit(client)
    .value;

bytes payload = contents.contents;
```

### Read file metadata, branch on deleted

```
FileInfo info = new FileInfoQuery()
    .fileId(fileId)
    .submit(client)
    .value;

if (info.deleted) {
    return;                                     // file no longer exists; other fields not meaningful
}

int64 sizeInBytes = info.size;
zonedDateTime expiresAt = info.expirationTime;
```

### Confirm price up-front for a large file

```
PaidQuery<FileContents> query = new FileContentsQuery().fileId(fileId);

NativeToken<ANY, ANY> quotedCost = query.getCost(client);
// show quotedCost to the user, wait for approval, then:

FileContents contents = query.submit(client).value;
```

`getCost(client)` is non-binding — the price on the subsequent `submit(client)` may differ;
combine it with `maxQueryPayment` for a hard ceiling. See
[`queries.md`](queries.md#examples) for the full pattern.

## Testing

Offline tests of the file queries and their result types, written as given / when / then. Nothing is submitted; the
comment above each test names where the current SDKs test the same.

```tests
// Source: the Python SDK (file_contents_query_test.py and file_info_query_test.py, test_constructor and
// test_get_method) and the Swift SDK (FileContentsQueryUnitTests and FileInfoQueryUnitTests, the get / set tests).
@@testId("the-file-queries-keep-the-id-of-their-file")
test "the file queries keep the id of their file" {
    // given
    let file = DEFAULT(Address)

    // when
    let contents = FileContentsQuery{fileId: file}
    let info = FileInfoQuery{fileId: file}

    // then
    assertEquals(expected: file, actual: contents.fileId)
    assertEquals(expected: file, actual: info.fileId)
}

// Source: this spec (the authority is absent if the file is immutable); the Python SDK (file_info_test.py,
// test_file_info_default_initialization and test_to_proto_with_none_values).
@@testId("a-file-info-of-an-immutable-file-without-memo-has-no-authority-and-no-memo")
test "a file info of an immutable file without memo has no authority and no memo" {
    // when
    let info = FileInfo{fileId: DEFAULT, size: 0, expirationTime: DEFAULT, deleted: false, authority: null,
            fileMemo: ""}

    // then
    assertEquals(expected: DEFAULT(Address), actual: info.fileId)
    assertEquals(expected: 0, actual: info.size)
    assertFalse(condition: info.deleted)
    assertNull(actual: info.authority)
    assertEquals(expected: "", actual: info.fileMemo)
}

// Source: the Java SDK (FileInfoTest, the file info of its fixture): expiration time Instant.ofEpochMilli(3), i.e.
// 1970-01-01T00:00:00.003Z. Millisecond precision.
@@testId("a-file-info-keeps-its-expiration-time")
test "a file info keeps its expiration time" {
    // given
    let expirationTime = toZonedDateTime(text: "1970-01-01T00:00:00.003Z")

    // when
    let info = FileInfo{fileId: DEFAULT, size: 0, expirationTime: expirationTime, deleted: false, authority: null,
            fileMemo: ""}

    // then
    assertEquals(expected: toZonedDateTime(text: "1970-01-01T00:00:00.003Z"), actual: info.expirationTime)
}

// Source: this spec (the factory creates the query of the exchange rate file, without a payment limit).
@@testId("the-exchange-rates-query-is-created-by-the-file-contents-query")
test "the exchange rates query is created by the file contents query" {
    // when
    let query = FileContentsQuery.forExchangeRates()

    // then
    assertNull(actual: query.maxQueryPayment)
}

// Source: this spec (the factory creates the query of the fee schedule file, without a payment limit).
@@testId("the-fee-schedule-query-is-created-by-the-file-contents-query")
test "the fee schedule query is created by the file contents query" {
    // when
    let query = FileContentsQuery.forFeeSchedule()

    // then
    assertNull(actual: query.maxQueryPayment)
}
```

## Questions & Comments

- **`FileInfo.key` is the `Authority` authorization type.** The single write-access
  authorization requirement (HAPI's `KeyList`) is modeled as one `Authority` (single key /
  contract / m-of-n) — see [ADR-0004](../../docs/adr/0004-authority-authorization-sum-type.md)
  and [`authority.md`](../base/authority.md). This resolves the former `list<PublicKey>`
  placeholder that could not express the recursive authorization requirement HAPI returns.

- **No `ledgerId` on `FileInfo`.** HAPI's `FileGetInfoResponse.FileInfo` carries a
  `ledger_id`, but the V3 `FileInfo` (and `AccountInfo` in
  [`queries-accounts.md`](queries-accounts.md)) deliberately omit it: the caller already
  knows which ledger they queried through their `HieroClient`, and ledger-origin metadata
  belongs on the response envelope, not duplicated on every typed payload. The corresponding
  envelope-level question is opened in [`queries.md`](queries.md) *Questions & Comments*.

- **`FileInfo` carries no `autoRenewAccount` / `autoRenewPeriod`.** Matches HAPI today —
  files do not auto-renew the way accounts and tokens do. The same open question as on the
  write side (see [`transactions-files.md`](transactions-files.md) *Questions & Comments*)
  applies: stay aligned with the current protocol or anticipate a future HIP that introduces
  auto-renew for files.
