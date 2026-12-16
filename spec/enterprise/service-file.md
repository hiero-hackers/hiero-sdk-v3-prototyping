# File Service API

## Description

`FileService` stores and retrieves files on a Hiero network (the File Service). A file holds an arbitrary byte payload
on the ledger together with an expiration time. The service takes care of splitting payloads that are larger than a
single transaction into chunks. Files are identified by an `Address`.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class FileCreateParams {
        +contents: bytes
        +authority: Authority?
        +expirationTime: zonedDateTime?
        +fileMemo: string?
    }

    class FileService {
        +createFile(contents: bytes) Address
        +createFile(contents: bytes, expirationTime: zonedDateTime) Address
        +createFile(params: FileCreateParams) Address
        +readFile(fileId: Address) bytes
        +updateFile(fileId: Address, contents: bytes) void
        +updateExpirationTime(fileId: Address, expirationTime: zonedDateTime) void
        +deleteFile(fileId: Address) void
        +isDeleted(fileId: Address) bool
        +getSize(fileId: Address) int32
        +getExpirationTime(fileId: Address) zonedDateTime
    }
```

## API Schema

```
namespace enterprise.service.file
requires {Address} from ledger
requires {Authority} from authority
requires {Session} from enterprise.service

// The parameters of a new file: everything that can be set when it is created. Nothing is required.
@@finalType
FileCreateParams {
    // The initial contents; more can be appended later.
    @@immutable @@default([]) contents: bytes
    // Allows to change and delete the file; an authority that all must sign is an AuthorityList.
    @@immutable @@nullable authority: Authority
    // When the file expires; the network default if absent.
    @@immutable @@nullable expirationTime: zonedDateTime
    @@immutable @@nullable @@configuredByNetwork(100, "hedera.transaction.maxMemoUtf8Bytes") fileMemo: string
}

FileService {

    // Create a new file with the given contents; returns the id of the new file. The same as createFile with
    // FileCreateParams that have only these values.
    @@throws(service-error) Address createFile(contents: bytes)

    @@throws(service-error) Address createFile(contents: bytes, expirationTime: zonedDateTime)

    // Create a new file with the given parameters; returns the id of the new file: the general form of the methods
    // above, for every option of a new file.
    @@throws(service-error) Address createFile(params: FileCreateParams)

    // Read the full contents of a file
    @@throws(service-error) bytes readFile(fileId: Address)

    // Replace the contents of a file
    @@throws(service-error) void updateFile(fileId: Address, contents: bytes)

    // Update only the expiration time of a file
    @@throws(service-error) void updateExpirationTime(fileId: Address, expirationTime: zonedDateTime)

    // Delete a file
    @@throws(service-error) void deleteFile(fileId: Address)

    // Returns true if the file has been deleted
    @@throws(service-error) bool isDeleted(fileId: Address)

    // Size of the file contents in bytes
    @@throws(service-error) int32 getSize(fileId: Address)

    // Expiration time of the file
    @@throws(service-error) zonedDateTime getExpirationTime(fileId: Address)
}

// Creates the service for the given session. With a framework integration the service is usually obtained via
// dependency injection instead.
@@static
FileService createService(session: Session)
```

## Default Instances for Testing

```
// The parameters of a file without values: empty contents and no authority.
instance FileCreateParams = FileCreateParams{}
```

## Testing

Tests of `FileCreateParams`. The methods of `FileService` talk to the network and are not unit-tested here (among them
the splitting of large contents into chunks). The length of a memo is limited by the network, not
by the SDK (`@@configuredByNetwork`).

```tests
// Source: this spec (@@default and @@nullable of FileCreateParams, "Nothing is required"); hiero-enterprise-java
// (ProtocolLayerDataCreationTests, testFileCreateRequestCreation: empty contents without an expiration time and a
// memo are accepted).
@@testId("file-parameters-without-values-have-empty-contents-and-nothing-else")
test "file parameters without values have empty contents and nothing else" {
    // when
    let params = DEFAULT(FileCreateParams)

    // then
    assertEquals(expected: 0, actual: length(value: params.contents))
    assertNull(actual: params.authority)
    assertNull(actual: params.expirationTime)
    assertNull(actual: params.fileMemo)
}

// Source: the FileCreateTransaction unit tests of the Java (FileCreateTransactionTest), Go
// (file_create_transaction_unit_test.go), C++ (FileCreateTransactionUnitTests) and Python
// (file_create_transaction_test.py, test_constructor_with_parameters) SDKs: every value that is set is read back
// unchanged. The expiration time is the one of the Java test (Instant.ofEpochSecond(1554158728), converted exactly to
// 2019-04-01T22:45:28Z).
@@testId("file-parameters-keep-the-values-they-are-created-with")
test "file parameters keep the values they are created with" {
    // given
    let contents = utf8(text: "Hello, Hiero!")
    let authority = DEFAULT(Authority)
    let expirationTime = toZonedDateTime(text: "2019-04-01T22:45:28Z")

    // when
    let params = FileCreateParams{contents: contents, authority: authority, expirationTime: expirationTime,
            fileMemo: "fileMemo"}

    // then
    assertEquals(expected: contents, actual: params.contents)
    assertEquals(expected: authority, actual: params.authority)
    assertEquals(expected: expirationTime, actual: params.expirationTime)
    assertEquals(expected: "fileMemo", actual: params.fileMemo)
}

// Source: the Python SDK (file_create_transaction_test.py, test_constructor_with_custom_expiration_time: the given
// expiration time Timestamp(1704067200, 0), "Jan 1, 2024", replaces the default); this spec (expirationTime: "the
// network default if absent").
@@testId("file-parameters-keep-an-expiration-time-given-without-other-values")
test "file parameters keep an expiration time given without other values" {
    // given
    let expirationTime = toZonedDateTime(text: "2024-01-01T00:00:00Z")

    // when
    let params = FileCreateParams{expirationTime: expirationTime}

    // then
    assertEquals(expected: expirationTime, actual: params.expirationTime)
    assertEquals(expected: 0, actual: length(value: params.contents))
    assertNull(actual: params.authority)
    assertNull(actual: params.fileMemo)
}

// Source: this spec (@@configuredByNetwork(100) of fileMemo); HAPI limits a memo to 100 bytes, which ASCII text of 100
// characters is.
@@testId("a-file-memo-of-100-characters-is-accepted")
test "a file memo of 100 characters is accepted" {
    // given
    let memo = repeat(value: "a", count: 100)

    // when
    let params = FileCreateParams{fileMemo: memo}

    // then
    assertEquals(expected: memo, actual: params.fileMemo)
}

```

## Questions & Comments

- **A failed append leaves a partial file.** Contents above the size of one transaction are written as a create (or
  update) followed by several appends. If one of the appends fails, the file exists with only part of the contents,
  and the service reports only the error. Should the service delete the file again, report how far it got, or should
  this be documented as the caller's problem?
