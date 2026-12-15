# Test Language Guideline

This document defines the **test language**: a small, language-neutral language for writing tests inside a spec file,
from which every target language gets deterministically generated unit tests. It is the counterpart of
[`api-guideline.md`](api-guideline.md) for tests: the API guideline defines how an API is *described*, this document
defines how its behaviour is *checked*.

> **Status: draft.** Parser, type checking with the `test.*` rules and the Java generator are implemented (see
> "Tests in the specs" in `tooling/metalang/README.md`); the other languages are not yet. The analysis that led to it is
> [`docs/archive/spec-defined-tests.md`](../docs/archive/spec-defined-tests.md). Open decisions are marked in the text and collected
> under [Questions & Comments](#questions--comments).

## Goals and limits

- **Write a test once, get it in every language.** A test in a spec is translated into an idiomatic unit test of
  every target language (JUnit, `node:test`, `#[test]`, `go test`, pytest, …). The generated test is a normal test of
  that language: it runs in the IDE, it can be debugged, and its failure report names the spec test.
- **The same test means the same thing everywhere.** That is the hard part. Strings, integers, division and equality
  behave differently in Java, TypeScript, Rust, Go and Python. This document therefore defines the **semantics** of
  every construct, not only its syntax, and a generator has to reproduce that semantics — where the target language
  behaves differently, through a helper of its test support module (see
  [Translation into the languages](#translation-into-the-languages)).
- **Checked before any language exists.** Every test is parsed and type-checked against the API model by the spec
  validator. A test that calls a method that does not exist, passes an argument of the wrong type or expects an error
  the method does not declare is a validation error in the spec build.
- **A closed language.** The language has variables, arithmetic, conditions, loops and a fixed list of built-in
  functions. It has **no user-defined functions, no mutable variables, no `while` and no access to anything outside
  the API** (files, clock, randomness, environment). What does not fit is written by hand as a test of the SDK of one
  language.
- **Unit tests only.** A test checks local behaviour — parsing, formatting, encoding, conversion, validation, signing —
  and must not need a network. Network behaviour is tested by the Hiero TCK and by the scenarios of
  [`testing-guideline.md`](testing-guideline.md).

## Where tests live

Tests are written in the `## Testing` section of a spec, in one or more code blocks of the info string `tests`.
Prose around the blocks is allowed and is not part of the tests.

````markdown
## Testing

Parsing of account ids.

```tests
test "fromString reads shard, realm and number" {
    // given
    let text = "0.0.1234"

    // when
    let id = AccountId.fromString(value: text)

    // then
    assertEquals(expected: 1234, actual: id.num)
}
```
````

Like the `## Default Instances for Testing` block, a `tests` block uses the namespace and the imports of the file's API schema; it
has no `namespace` or `requires` statement of its own. Types of other namespaces are referenced as in the schema:
imported, or qualified to resolve a name collision.

A test may use the API of every namespace the file imports, and the default instances of every type
(`DEFAULT(PrivateKey)`). Tests should test the types of their own spec; using other types to *obtain* values is
expected.

## Named test values

Inputs that several tests share — typically the lists of text that a parser must reject — are declared once, with a
name, in the spec's `## Default Instances for Testing` block:

```
// HIP-15, section "Specification": the inputs that must be rejected.
values HIP15_REJECTED_IDS: list<string> = ["0.00.123", "0.0.0123-vfmkw", "0.0.123-VFMKW"]
```

A test reads them by their name like a variable:

```tests
test "the inputs that HIP-15 rejects are rejected" {
    for text in HIP15_REJECTED_IDS {
        @@expectThrows(illegal-format)
        AccountId.fromString(value: text)
    }
}
```

- The name is `UPPER_SNAKE_CASE`, the type is written out, and the value is an expression of the test language
  without variables: literals, `DEFAULT(T)`, calls of the API and of the built-in functions. It must not be `null`.
- Named test values belong to their spec: only the tests of the same spec file see them. A test cannot bind a variable
  of the same name.
- The comment above the declaration documents the values and names their source, as the comment of a test does.
- Every generator turns them into a method or function of the spec's test file that creates them where a test uses
  them, not into a constant created when the file is loaded: a value that cannot be created (e.g. because a method it
  calls is not implemented yet) then fails only the tests that use it, with its own cause (see each language's
  `api-best-practices-*.md`).

## Tests

```
test "name" {
    statements
}
```

- **Name.** A string that describes the behaviour in one sentence, written like a method comment: `"fromString
  rejects text that is no account id"`. It is the display name of the generated test.
- **Id.** `<namespace>/<test id>`, where the test id is the value of `@@testId("…")` (lowercase words of letters and
  digits joined by hyphens), e.g. `ledger/fromstring-rejects-text-that-is-no-account-id`. Without `@@testId` the name
  in kebab-case is the test id — the id then changes when the test is renamed, so every test of the specs of this
  repository has a `@@testId` (a tooling test checks it). Ids are unique per namespace, across all spec files of the
  namespace (`test.duplicate-id`). The id identifies the test across languages: the generators write it into the
  results of a test run as the tag `testId:<id>` (Open Test Reporting, ADR-0012). Generators derive the test's
  identifier from the name (`fromStringRejects…` in Java, `from_string_rejects_…` in Rust and Python,
  `TestFromStringRejects…` in Go); an identifier that becomes unusable in a language (too long, collides) is shortened
  by the generator, never by the author.
- **Annotations** precede `test`:

| Annotation | Meaning |
|---|---|
| `@@testId("id")` | The stable id of the test within its namespace (see **Id**); the name may change, the id stays. |
| `@@hip("869"[, ...])` | The Hiero Improvement Proposal(s) the tested behaviour comes from (see [HIP references](api-guideline.md#hip-references)). The generators tag the test with `hip:<number>`, so that a test run can be filtered by a proposal. |
| `@@rule("node-choice"[, ...])` | The [behavior rule(s)](api-guideline.md#behavior-rules) the test checks: the id of a rule of the test's namespace, or `<namespace>/<id>` for a rule of another one (`rule.unknown` if no spec defines it). The generators tag the test with `rule:<namespace>/<id>`, so that the results of a test run show which rules are checked in which language. |
| `@@deprecated("reason")` | The test still runs but is scheduled for removal, e.g. together with a deprecated method. |
| `@@disabled("reason")` | The test is generated but not run (`@Disabled`, `test.skip`, `#[ignore]`, `t.Skip`, `pytest.mark.skip`). The reason is mandatory. |

A test passes when all its statements run without a failed assertion and without an unexpected error.

### Given, when, then

Every test is written in three parts, each introduced by a comment of its own:

```tests
test "a signature verifies with the public key" {
    // given
    let message = utf8(text: "hello")

    // when
    let signature = DEFAULT(PrivateKey).sign(message: message)

    // then
    assertTrue(condition: DEFAULT(PublicKey).verify(message: message, signature: signature))
}
```

- **`// given`** — the values the test needs: `let` with default instances, literals and calls that prepare.
- **`// when`** — the one behaviour the test is about, usually a call whose result is bound with `let`.
- **`// then`** — the assertions on that result.

A part without statements is left out; a test that needs no values starts with `// when`. Where the call is the check
itself — `@@expectThrows` — the two parts are one: `// when / then`. A loop or a condition may contain the parts
(`for format in … { // when … // then … }`). A comment may say more than the name of the part
(`// when / then: a format for public keys rejects a private key`).

## Statements

| Statement | Meaning |
|---|---|
| `let name = expression` | Evaluates the expression once and binds the value to `name`. The binding cannot change; a name cannot be bound twice in a test, also not in a nested block (`test.duplicate-name`). The type is inferred. |
| `let name: Type = expression` | The same with a declared type, for a value whose type is not obvious or must be a supertype. |
| `call(…)` | Calls a function or method and ignores its result; typically an [assertion](#assertions) such as `assertEquals(expected: 1234, actual: id.num)`. |
| `@@expectThrows(error-id) call(…)` | Fails the test unless the call fails with the error `error-id`, see [Errors](#errors). |
| `@@expectThrows(invalid-argument-error) Type{…}` | Fails the test unless creating the value fails because a value violates a validation annotation, see [Errors](#errors). |
| `if condition { … } else if condition { … } else { … }` | Runs one of the blocks. |
| `for name in expression { … }` | Runs the block once per element of a list or a set (in an unspecified order, so the block must not depend on it); `range(start: 0, end: 10)` gives a list of integers. |

Statements are written one after another, usually one per line; a `;` after a statement is allowed but not needed.
An expression on its own is only a statement if it is a call, or a construction `Type{…}` with `@@expectThrows` —
`a + b` or a bare name is a syntax error, so that a broken statement cannot silently turn into several harmless
ones.

Comments (`// …` and `/* … */`) may stand anywhere. A comment inside a test is part of it: the generated test of every
language carries it at the same place, so the given / when / then parts stay visible there. A comment directly above
`test` is the documentation of the test.

There is no assignment, no `while`, no `break`/`continue` and no `return`. A loop always ends: it iterates a finite
collection, and the collection is computed before the first iteration. A value only changes through `clear` and `mix`
(see [Mutation](#mutation)).

`for` is for checks over the elements of a value (`for key in keys { … }`); it does not create separate test cases.

### Assertions

Checks are not statements of the language but functions of the namespace `testing`, like the other
[built-in functions](#built-in-functions): `assertEquals`, `assertNotEquals`, `assertTrue`, `assertFalse`,
`assertNull`, `assertNotNull`, `assertInstanceOf`, `assertApprox` and `fail`. Each has an optional `message` for the
failure report. They are declared, type-checked and called like every other function, and every generator maps each
of them onto one assertion of its test framework.

```
let id = AccountId.fromString(value: "0.0.1234")
assertEquals(expected: 0, actual: id.shard)
assertNull(actual: id.evmAddress, message: "an id by number has no EVM address")
assertTrue(condition: length(value: id.toString()) > 4)
```

The one check that is no function is the expectation of an error: the annotation `@@expectThrows(error-id)` on a
call statement. As a function it would need the call as a function value, because the arguments of a function are
evaluated before the function runs and the error would fail the test before the assertion could catch it. The
meta-language has function types, but the test language would need a lambda syntax to create one. An annotation needs
no new syntax: it is written like the annotations of the API, and its error id like the one of `@@throws`.

```
@@expectThrows(illegal-format)
AccountId.fromString(value: "account")
```

## Expressions

The test language extends the expression language of the default instances (see "Default instances" in
[`api-guideline.md`](api-guideline.md)): everything that is valid there is valid here, with the same meaning.

| Expression | Meaning |
|---|---|
| `DEFAULT`, `DEFAULT(Type)` | The default instance of the expected type or of the given type. |
| `Type{attribute: value, ...}` | Creates a complex type. |
| `function(parameter: value, ...)`, `Type.method(...)`, `value.method(...)` | Calls a namespace function, a `@@static` method or a method. Arguments are **always named**. |
| `value.attribute` | Reads an attribute. |
| `Enum.VALUE`, `CONSTANT` | Enum constants and constants. |
| `"text"`, `42`, `-7`, `1.5`, `true`, `false`, `null` | Literals. |
| `[a, b, c]` | A list (or a set, where a set is expected). |
| `{key: value, ...}` | A map. Keys are literals or constants. |
| `name` | A variable bound with `let` or `for`. |
| `a[i]` | The element of a list at index `i`, or the value of a map for key `i`. |
| `a op b`, `-a` | Operators, see below. Negation of a `bool` is the function `not(value: a)`. |
| `(a)` | Grouping. |

The [built-in functions](#built-in-functions) are functions of their own namespace and are called like any other
function.

### Operators

Precedence, from the highest to the lowest; operators of the same line are left-associative:

```
highest   a.b   a.m(…)   a[i]
          -a
          a * b   a / b   a % b
          a + b   a - b
          a < b   a <= b   a > b   a >= b
          a is null   a is not null   a is Type   a is not Type
          a == b   a != b
          a && b
lowest    a || b
```

Operands and results:

| Operator | Operands | Result |
|---|---|---|
| `-a` | a number | a number of the same kind |
| `a * b`, `a / b`, `a % b` | two numbers of the same kind | a number of the same kind |
| `a + b`, `a - b` | two numbers of the same kind | a number of the same kind |
| `a + b` | two strings, two `bytes` or two lists | the concatenation, of the same type |
| `a < b`, `a <= b`, `a > b`, `a >= b` | two numbers of the same kind, or two values of the same type out of `date`, `time`, `dateTime`, `seconds`, `duration` | `bool` |
| `a == b`, `a != b` | two values of compatible types (see [Equality](#equality)) | `bool` |
| `a is null`, `a is not null` | a value of a nullable type | `bool` |
| `a is Type`, `a is not Type` | a value of a supertype of `Type` | `bool` |

The logical operators `&&` and `||` take two `bool` values and evaluate their right operand only if needed. There is
no conditional operator (`a ? b : c`); use `if`.

A binary `-` between two lowercase names or a name and a number needs spaces around it: `n-1` is read as one token,
because error ids such as `illegal-format` have that form. Write `n - 1`.

## Values

### Types

Values have the types of the API guideline. The test language adds no own types except:

- **Integer and decimal literals have no fixed width.** `1234` is an integer literal that fits every integer type
  that can hold its value; `1.5` fits `double` and `decimal`. A literal that fits no expected type is an error
  (`test.out-of-range`).

## Semantics

This section is binding for generators: a generated test must behave exactly as described here, whatever the target
language does natively.

### Evaluation order

Expressions are evaluated from left to right, **arguments in the order in which they are written** — not in the order
of the parameters. `f(b: x(), a: y())` calls `x()` before `y()`. A generator for a language that passes arguments by
position binds such arguments to temporary variables first, if the order differs and an argument has an effect.

### Integers

- **Arithmetic is exact.** `+`, `-`, `*` on integers never overflow: the test language computes with unlimited
  precision. A value is checked against its type only where it leaves the test language: as an argument of an API
  call, as an attribute of a `Type{…}`. A value that does not fit the parameter's type fails the test (statically,
  where the validator can compute it: `test.out-of-range`).
- **Division truncates towards zero**: `-7 / 2 == -3`. `%` has the sign of the dividend: `-7 % 2 == -1`. (Java, Rust,
  Go, C++ and TypeScript `bigint` behave like this; Python's `//` and `%` do not.)
- **Division by zero fails the test.**
- Integers of different API types (`int32`, `uint64`, …) mix freely; an integer does not mix with `double` or
  `decimal` without a conversion (`toDouble`, `toDecimal`).

### `double` and `decimal`

- `double` follows IEEE 754 binary64. `==` on `double` is exact; use `assertApprox(expected: a, actual: b, tolerance: t)` or
  `approx(actual: b, expected: a, tolerance: t)` for computed values.
  `NaN` is not equal to itself; a test that needs `NaN` checks it with `isNaN(value: a)`.
- `decimal` is exact, with unlimited precision. Division of decimals is only allowed through
  `divide(dividend: a, divisor: b, scale: n)`, which rounds half-even to `scale` digits; `/` on decimals is an error (`test.invalid`).

### Strings

- A string is a sequence of **Unicode code points**. `length`, indexes and `substring` count code points — not UTF-16
  units (Java, JavaScript), not bytes (Rust, Go). `length(value: "ℏ") == 1`.
- `==` compares code point by code point. There is no Unicode normalization, no locale, no case folding.
- String literals use the escapes `\"`, `\\`, `\n`, `\t` and `\u{1F600}` (a code point in hex).

### `bytes`

- `bytes` values compare element by element.
- Values: `hex(text: "0a1b")` (case-insensitive, whitespace between bytes allowed: `hex(text: "0a 1b")`),
  `base64(text: "Chs=")`, `utf8(text: "text")`, or a list of integers `[10, 27]` where `bytes` is expected. Each byte is between 0 and 255.

### Equality

`a == b` is **value equality** in every case. It is never identity, and the test language has no identity operator:
the meta-language has no notion of object identity, and several target languages have none for these types.

| Type | Equal when |
|---|---|
| numbers, `bool`, `string`, `bytes`, `uuid`, date and time types, durations | the values are equal as described above |
| enum constants | they are the same constant |
| `list<T>` | same size, and equal elements in the same order |
| `set<T>` | same size, and every element of one is equal to an element of the other |
| `map<K, V>` | same keys, and equal values per key |
| complex types | the same concrete type, and all attributes (including inherited ones) are equal |
| `null` | `null == null`; `null` is equal to no other value |

The two operands must have compatible types: one must be assignable to the other (`test.incomparable`). Comparing an
`AccountId` with a `string` is an error, not `false`.

Generators must not translate `==` into the target's `==` operator where that operator means identity (objects in
Java, JavaScript and TypeScript) or does not compare contents (Go slices and maps).

### Mutation

`bytes`, lists, sets and maps are mutable in several target languages (Java arrays and collections, JavaScript
`Uint8Array` and arrays). An immutable type that hands out such a value must not share its own state through it:
otherwise a caller can change the object from outside. The built-in functions `clear` and `mix` let a test check
that. They are the only functions with an effect: they change the value they are given **in place**.

| Function | `bytes` | `list<T>` | `set<T>` | `map<K, V>` |
|---|---|---|---|---|
| `clear` | every byte becomes 0 (the length stays) | no element left | no element left | no entry left |
| `mix` | every byte inverted (`~b`) | reversed order | — | — |

`mix` changes the content but not the size; sets and maps have no order to change, so `clear` is their only
mutation. A value that cannot be changed in the target language — an unmodifiable Java collection, a frozen
JavaScript array, Python `bytes`, an owned Rust `Vec` returned by value — stays as it is, and the call does nothing:
the API then shares nothing that can be changed, which is what the test checks. A test therefore changes a value it
got from the API and asserts that the object still returns the original value:

```
let raw = key.toRawBytes()
clear(value: raw)
assertEquals(expected: hex(text: "d3671a1e98bb22f011c0e4bcf5125590e15d8f21a7017309bb558852039bc75c"),
        actual: key.toRawBytes())
```

The same holds for a value passed **into** the API: a test changes it after the call and asserts that the object
did not change with it. A test that uses `mix` uses a value that `mix` changes (a list of at least two different
elements).

### `null`

- An expression of a `@@nullable` type cannot be used as the operand of an operator other than `==`, `!=` and `is`,
  as the receiver of a method call or attribute access, or as an argument of a non-nullable parameter
  (`test.nullable`).
- **Narrowing:** after `assertNotNull(actual: x)`, the variable `x` has the non-null type in the rest of its block. The
  same holds inside `if x is not null { … }`. Narrowing applies to variables only, not to expressions like `a.b`;
  bind such an expression with `let` first.

### Errors

- A call statement annotated with `@@expectThrows(error-id)` passes if the call fails with `error-id`, and fails the
  test if it completes normally or fails with another error. The annotation is allowed on call statements and
  constructions only — not on `let`, `if` or `for` (`test.invalid`) — and at most once per statement. The error must be
  declared by at least one call in the statement (`@@throws`) — otherwise the validator reports
  `test.undeclared-error`.
- **Violated validation annotations.** A value that violates a validation annotation (`@@min`, `@@max`, `@@multipleOf`,
  `@@minLength`, `@@maxLength`, `@@maxBytes`, `@@minSize`, `@@maxSize`, `@@pattern`, `@@urlPattern`) or a `@@oneOf` /
  `@@oneOrNoneOf` group of immutable attributes is rejected with `invalid-argument-error` (see "Validation annotations"
  in `api-guideline.md`). So `@@expectThrows(invalid-argument-error)` is declared by every construction of a type
  with such an annotation or group, and by every call with an annotated parameter:

  ```tests
  test "a token name longer than 100 characters is rejected" {
      // when / then
      @@expectThrows(invalid-argument-error)
      TokenCreateParams{name: repeat(value: "a", count: 101), symbol: "T"}
  }
  ```

  The error of the language is fixed by the mapping of `invalid-argument-error` (Java `IllegalArgumentException`,
  TypeScript `RangeError`), so a method stub ("not implemented yet") never makes such a test pass. A group of
  mutable attributes is set one by one and is not checked on creation; expecting its error is
  `test.undeclared-error`.
- Every other error, anywhere in the test, fails the test with that error.
- An error that the test language itself raises (division by zero, an index out of range, a value out of range for a
  parameter, a failed assertion) is always a test failure and cannot be expected with `@@expectThrows`.

### Date, time and durations

There are no literals for them; the built-in functions `toZonedDateTime`, `toDateTime`, `toDate`, `toTime` and
`toDuration` read ISO 8601 text, `toSeconds` takes a number of seconds:

```tests
test "a transaction id keeps its valid start" {
    // given
    let validStart = toZonedDateTime(text: "2022-01-02T02:00:01.000000002Z")

    // then
    assertTrue(condition: validStart < toZonedDateTime(text: "2022-01-02T02:00:02Z"))
    assertTrue(condition: toSeconds(value: 7776000) > toSeconds(value: 0))
}
```

A test that needs fixed points in time declares them as named test values
(`values TIMES: list<zonedDateTime> = [toZonedDateTime(text: "…"), …]`); a test that needs just some valid value uses
`DEFAULT(zonedDateTime)`. There is no current time: a value that depends on the clock cannot be an expected value.
Precision is that of the target language's type: a value with more precision than the target can hold (nanoseconds
where the target has milliseconds) fails the test there, and the test states its precision in its source comment.

### `@@async` and `@@streaming`

- A call of an `@@async` method is awaited implicitly; the expression has the type of the result. A test that contains
  such a call becomes an asynchronous test where the language needs that.
- A `@@streaming` method cannot be called in a test yet (`test.invalid`). — *open, see
  [Questions & Comments](#questions--comments).*

## Built-in functions

The built-in functions — the [assertions](#assertions) and the helpers for strings, bytes, collections and numbers —
are namespace-level functions of the namespace `testing`, declared in the meta-language like any API. Every `tests` block imports them implicitly (`requires {*} from testing`), and they are called like every
other function: unqualified, with **named arguments** — `length(value: publicKey.bytes)`. Where a name of the spec's
own namespace or of an import collides with a built-in function, the call is qualified (`testing.length(value: s)`);
an unqualified call that fits both is an error (`test.ambiguous-call`).

The namespace is **closed**: a function that is not declared here does not exist, and adding one requires a change of
this document and of every generator. The namespace exists only in tests; generators implement it in the test support
module of their language and never generate it into the SDK.

What the declarations do not express, and what holds for all of them:

- An assertion reports the expected and the actual value and its `message` when it fails. Equality in
  `assertEquals` and `assertNotEquals` is the value equality of [Equality](#equality).
- Positions and lengths count code points for `string`, bytes for `bytes` and elements for lists (see
  [Strings](#strings)).
- `clear` and `mix` change their argument in place, see [Mutation](#mutation); every other function leaves its
  arguments unchanged.
- A position out of range, an integer argument that does not fit its parameter type (see [Integers](#integers)) and
  text that `hex`, `base64` or `toInt` cannot read fail the test. They are not errors in the sense of `@@throws` and
  cannot be expected with `@@expectThrows`.

```
namespace testing

// --- assertions ------------------------------------------------------------------------------

// Fails the test unless actual is equal to expected (value equality).
@@static void assertEquals<$$T>(@@nullable expected: $$T, @@nullable actual: $$T, @@nullable message: string)

// Fails the test if actual is equal to unexpected (value equality).
@@static void assertNotEquals<$$T>(@@nullable unexpected: $$T, @@nullable actual: $$T, @@nullable message: string)

// Fails the test unless the condition is true.
@@static void assertTrue(condition: bool, @@nullable message: string)

// Fails the test unless the condition is false.
@@static void assertFalse(condition: bool, @@nullable message: string)

// Fails the test unless the value is null.
@@static void assertNull<$$T>(@@nullable actual: $$T, @@nullable message: string)

// Fails the test if the value is null.
@@static void assertNotNull<$$T>(@@nullable actual: $$T, @@nullable message: string)

// Fails the test unless actual is an instance of the expected type.
@@static void assertInstanceOf<$$T, $$V>(expected: type<$$T>, @@nullable actual: $$V, @@nullable message: string)

// Fails the test unless actual differs from expected by at most tolerance.
@@static void assertApprox(expected: double, actual: double, tolerance: double, @@nullable message: string)

// Fails the test unconditionally.
@@static void fail(message: string)

// --- booleans --------------------------------------------------------------------------------

// The negation of the value.
@@static bool not(value: bool)

// --- strings ---------------------------------------------------------------------------------

// Number of code points of the string.
@@static int64 length(value: string)

// The code points from start (inclusive) to end (exclusive).
@@static string substring(value: string, start: int64, end: int64)

// Whether the string contains the part.
@@static bool contains(value: string, part: string)

// Whether the string starts with the prefix.
@@static bool startsWith(value: string, prefix: string)

// Whether the string ends with the suffix.
@@static bool endsWith(value: string, suffix: string)

// The string repeated count times, for boundary tests.
@@static string repeat(value: string, count: int64)

// --- bytes -----------------------------------------------------------------------------------

// Number of bytes.
@@static int64 length(value: bytes)

// The bytes from start (inclusive) to end (exclusive).
@@static bytes slice(value: bytes, start: int64, end: int64)

// Whether the bytes contain the sequence part.
@@static bool contains(value: bytes, part: bytes)

// Whether the bytes start with the prefix.
@@static bool startsWith(value: bytes, prefix: bytes)

// Whether the bytes end with the suffix.
@@static bool endsWith(value: bytes, suffix: bytes)

// The bytes repeated count times.
@@static bytes repeat(value: bytes, count: int64)

// Bytes from hex text: case-insensitive, whitespace between bytes allowed.
@@static bytes hex(text: string)

// Bytes from Base64 text (RFC 4648, with padding).
@@static bytes base64(text: string)

// The UTF-8 encoding of the text.
@@static bytes utf8(text: string)

// Lowercase hex of the bytes, without separators.
@@static string toHex(value: bytes)

// --- collections -----------------------------------------------------------------------------

// Number of elements.
@@static int64 length<$$T>(value: list<$$T>)

// Number of elements.
@@static int64 length<$$T>(value: set<$$T>)

// Number of entries.
@@static int64 length<$$K, $$V>(value: map<$$K, $$V>)

// The elements from start (inclusive) to end (exclusive).
@@static list<$$T> slice<$$T>(value: list<$$T>, start: int64, end: int64)

// Whether the list contains an element equal to the given one.
@@static bool contains<$$T>(value: list<$$T>, element: $$T)

// Whether the set contains an element equal to the given one.
@@static bool contains<$$T>(value: set<$$T>, element: $$T)

// Whether the map contains the key.
@@static bool containsKey<$$K, $$V>(value: map<$$K, $$V>, key: $$K)

// The keys of the map, in an unspecified order.
@@static list<$$K> keys<$$K, $$V>(value: map<$$K, $$V>)

// The values of the map, in an unspecified order.
@@static list<$$V> values<$$K, $$V>(value: map<$$K, $$V>)

// The integers from start (inclusive) to end (exclusive).
@@static list<int64> range(start: int64, end: int64)

// --- mutation --------------------------------------------------------------------------------

// Overwrites every byte with 0, in place.
@@static void clear(value: bytes)

// Removes every element, in place.
@@static void clear<$$T>(value: list<$$T>)

// Removes every element, in place.
@@static void clear<$$T>(value: set<$$T>)

// Removes every entry, in place.
@@static void clear<$$K, $$V>(value: map<$$K, $$V>)

// Inverts every byte, in place.
@@static void mix(value: bytes)

// Reverses the order of the elements, in place.
@@static void mix<$$T>(value: list<$$T>)

// --- numbers ---------------------------------------------------------------------------------

// The absolute value.
@@static int256 abs(value: int256)

// The absolute value.
@@static double abs(value: double)

// The absolute value.
@@static decimal abs(value: decimal)

// The smaller of the two values.
@@static int256 min(a: int256, b: int256)

// The smaller of the two values.
@@static double min(a: double, b: double)

// The smaller of the two values.
@@static decimal min(a: decimal, b: decimal)

// The larger of the two values.
@@static int256 max(a: int256, b: int256)

// The larger of the two values.
@@static double max(a: double, b: double)

// The larger of the two values.
@@static decimal max(a: decimal, b: decimal)

// Whether actual differs from expected by at most tolerance.
@@static bool approx(actual: double, expected: double, tolerance: double)

// Whether the value is NaN.
@@static bool isNaN(value: double)

// The quotient, rounded half-even to scale digits after the point.
@@static decimal divide(dividend: decimal, divisor: decimal, scale: int32)

// --- conversions -----------------------------------------------------------------------------

// Decimal text without grouping, e.g. "-1234".
@@static string toString(value: int256)

// Decimal text without grouping, e.g. "0.5".
@@static string toString(value: decimal)

// Parses decimal text; text that is no integer fails the test.
@@static int256 toInt(text: string)

// The nearest double.
@@static double toDouble(value: int256)

// The nearest double.
@@static double toDouble(value: decimal)

// The exact value.
@@static decimal toDecimal(value: int256)

// The exact value.
@@static decimal toDecimal(value: double)

// --- date, time and durations ----------------------------------------------------------------

// The instant with its zone or offset, from ISO 8601 text (e.g. "2022-01-02T02:00:01.000000002Z"); text that is no
// such instant fails the test.
@@static zonedDateTime toZonedDateTime(text: string)

// The local date and time, from ISO 8601 text (e.g. "2022-01-02T02:00:01"); text that is no such value fails the
// test.
@@static dateTime toDateTime(text: string)

// The date, from ISO 8601 text (e.g. "2022-01-02"); text that is no date fails the test.
@@static date toDate(text: string)

// The time of day, from ISO 8601 text (e.g. "02:00:01.5"); text that is no time fails the test.
@@static time toTime(text: string)

// The duration, from ISO 8601 text (e.g. "PT1.5S", "P1DT2H"); text that is no duration fails the test.
@@static duration toDuration(text: string)

// The duration of the number of seconds.
@@static seconds toSeconds(value: int64)
```

## Validation

The spec validator parses and checks every `tests` block. The rules (all ERROR unless noted):

| Rule | Reported when |
|---|---|
| `syntax.error` | the block cannot be parsed |
| `test.invalid` | an expression does not resolve: unknown method, attribute or variable, missing or unknown argument, no matching overload, wrong type |
| `test.duplicate-id` | two tests of one namespace have the same id |
| `test.duplicate-name` | a variable is bound twice in a test, or has the name of named test values |
| `test.undeclared-error` | `@@expectThrows` names an error that no call in the statement declares (for `invalid-argument-error`: and no validation annotation checks a value of the statement) |
| `test.nullable` | a nullable value is used where it may not be (see [`null`](#null)) |
| `test.incomparable` | `==`/`!=` on incompatible types |
| `test.out-of-range` | a constant value does not fit its type |
| `test.ambiguous-call` | an unqualified call fits a built-in function and a function of the spec's namespaces |
| `test.empty` (WARNING) | a test calls no assertion function and has no `@@expectThrows` |
| `test.duplicate-values` | two named test values of one spec have the same name |
| `test.unused-values` (WARNING) | no test of the spec uses the named test values |
| `rule.unknown` | `@@rule` names a rule that no spec of the namespace defines (see [behavior rules](api-guideline.md#behavior-rules)) |

## Translation into the languages

What every generator has to guarantee:

- **Determinism.** The same specs and the same generator produce byte-identical test files. Tests are emitted in the
  order of the spec; nothing depends on hash order, time or environment.
- **One generated test per spec test.** The generated test carries the spec test's id
  (as display name, doc comment or tag), so a failure can be traced back to the spec.
- **The semantics above, not the target's.** Where the target language behaves differently, the generated code calls
  a helper of the language's **test support module** instead of inlining a workaround: code-point string functions,
  exact integer arithmetic with range checks, value equality of sets and of Go structs. These modules are written by
  hand, once per language, and the generated tests depend on them — the same arrangement as the support modules of
  the API ([ADR-0007](../docs/adr/0007-separate-generated-and-hand-written-modules.md)).
- **Assertions map onto the test framework.** `assertEquals` becomes `assertEquals` in JUnit,
  `assert.deepStrictEqual` in `node:test`, `assert_eq!` in Rust, a comparison with `t.Errorf` in Go, `assert a == b`
  in pytest — through a support-module helper where the native equality differs from [Equality](#equality).
- **Idiomatic output.** Where the target's native behaviour already equals the defined semantics, the generated code
  uses it directly (`assertEquals` on Java records, `assert_eq!` on Rust structs, `==` on Python dataclasses), so that
  most generated tests read like hand-written ones.

How each construct is written in a language — test framework, assertions, async tests, the name of the support module
— is part of each language's `api-best-practices-<language>.md`, like the mapping of the API.

## Example

An excerpt of `spec/base/keys.md` with a `## Testing` section. The tests use `DEFAULT(PrivateKey)` and
`DEFAULT(PublicKey)`, which are not test-language constructs of their own: they are the default instances that the same
spec declares in its `## Default Instances for Testing` section, shown here for context.

Every expected value comes from the spec itself: the raw bytes of the default key are those of its default instance,
and the PKCS#8 DER encoding is the one listed under "Key examples" in `keys.md`. A value the spec does not state — the
public key derived from the private key, a signature — is not written as a literal; the tests check the properties the
API promises instead (a signature verifies, a key survives a round trip).

````markdown
## Default Instances for Testing

```
// An ED25519 key with known bytes, so that tests can check encodings against fixed values.
instance PrivateKey = createPrivateKey(algorithm: KeyAlgorithm.ED25519, encoding: ByteImportEncoding.HEX,
        value: "d3671a1e98bb22f011c0e4bcf5125590e15d8f21a7017309bb558852039bc75c")

// The public key of the default private key.
instance PublicKey = DEFAULT(PrivateKey).createPublicKey()
```

## Testing

```tests
test "a private key imported from hex has these raw bytes" {
    // given
    let hexText = "d3671a1e98bb22f011c0e4bcf5125590e15d8f21a7017309bb558852039bc75c"

    // when
    let key = createPrivateKey(algorithm: KeyAlgorithm.ED25519, encoding: ByteImportEncoding.HEX, value: hexText)

    // then
    assertEquals(expected: hex(text: hexText), actual: key.bytes)
    assertEquals(expected: KeyAlgorithm.ED25519, actual: key.algorithm)
    assertEquals(expected: KeyType.PRIVATE, actual: key.type)
}

test "the default private key encodes as PKCS#8 DER" {
    // given
    let key = DEFAULT(PrivateKey)

    // when
    let der = key.toBytes(container: KeyFormat.PKCS8_WITH_DER)

    // then
    assertEquals(
            expected: hex(text: "302e020100300506032b657004220420d3671a1e98bb22f011c0e4bcf5125590e15d8f21a7017309bb558852039bc75c"),
            actual: der)
}

test "the public key of an Ed25519 key is a public Ed25519 key of 32 bytes" {
    // given
    let privateKey = DEFAULT(PrivateKey)

    // when
    let publicKey = privateKey.createPublicKey()

    // then
    assertEquals(expected: KeyType.PUBLIC, actual: publicKey.type)
    assertEquals(expected: KeyAlgorithm.ED25519, actual: publicKey.algorithm)
    assertEquals(expected: 32, actual: length(value: publicKey.bytes))
    assertEquals(expected: publicKey, actual: createPublicKey(algorithm: KeyAlgorithm.ED25519, rawBytes: publicKey.bytes))
}

test "a signature verifies with the public key and only for its message" {
    // given
    let message = utf8(text: "hello")

    // when
    let signature = DEFAULT(PrivateKey).sign(message: message)

    // then
    assertEquals(expected: 64, actual: length(value: signature))
    assertTrue(condition: DEFAULT(PublicKey).verify(message: message, signature: signature))
    assertFalse(condition: DEFAULT(PublicKey).verify(message: utf8(text: "hello!"), signature: signature))
}

test "a key survives every format that supports its type" {
    // given
    let key = DEFAULT(PrivateKey)

    for format in [KeyFormat.PKCS8_WITH_DER, KeyFormat.SPKI_WITH_DER, KeyFormat.PKCS8_WITH_PEM,
            KeyFormat.SPKI_WITH_PEM] {
        if not(value: format.supportsType(type: KeyType.PRIVATE)) {
            // when / then: a format for public keys rejects a private key
            @@expectThrows(illegal-format)
            key.toBytes(container: format)
        } else if format.encoding == KeyEncoding.DER {
            // when
            let der = key.toBytes(container: format)

            // then
            assertEquals(expected: key, actual: createPrivateKey(container: format, value: der))
        } else {
            // when
            let pem = key.toString(container: format)

            // then
            assertTrue(condition: startsWith(value: pem, prefix: "-----BEGIN PRIVATE KEY-----"))
            assertEquals(expected: key, actual: createPrivateKey(container: format, value: pem))
        }
    }
}

test "a hex key of the wrong length is rejected" {
    // given
    let tooShort = "d3671a1e"
    let tooLong = repeat(value: "ab", count: 33)

    for hexText in [tooShort, tooLong] {
        // when / then
        @@expectThrows(illegal-format)
        createPrivateKey(algorithm: KeyAlgorithm.ED25519, encoding: ByteImportEncoding.HEX, value: hexText)
    }
}
```
````

## Questions & Comments

- **Checking the structure.** Given / when / then is a convention of this guideline, not checked by the validator. A
  warning for a test without `// then` (or with assertions before `// when`) would enforce it. — open
- **Table-driven tests.** A test repeated over rows of values, each row its own generated test case (a parameterized
  test, a subtest), is postponed. Until then a `for` loop inside a test covers several values, but stops at the first
  failing one. — open
- **Mutable variables.** Without assignment a loop cannot accumulate (a sum, a counter). The built-in functions cover
  the common cases; if real tests need more, a `var` with assignment would be the next step — at the cost of
  closures over mutable state in some languages. — open
- **Streaming.** How a test consumes a `@@streaming` result is open: a built-in function cannot take one, because a
  stream is no type of the meta-language but an annotation of a method. A language construct (e.g. "the first n
  items, with a timeout") would be needed. — open
- **Integer parameters of the built-in functions.** The meta-language has no integer type of unlimited precision, so
  the declarations use `int64` for positions and `int256` for arithmetic; a `uint256` value above the `int256` range
  cannot be passed to `abs`, `min` or `max`. — open
- **Verbosity of named arguments.** `hex(text: "…")` and `length(value: s)` are longer than positional calls, in
  exchange for one calling convention for API and built-in functions. — open
- **Equality of complex types.** "All attributes are equal" presumes that every generated type implements value
  equality. Abstractions without a sealed set of subtypes, and types whose API defines its own `equals`, need a
  decision. — open
- **Relation to `## Examples`.** Examples written as tests would be checked instead of drifting; they would lose their
  narrative form. — open
- **The SPKI examples in `spec/base/keys.md` do not belong to the default key.** The SPKI DER and PEM examples show a
  different key than the one derived from the default private key, and the DER example is three bytes short (41
  instead of 44). Once fixed, they could serve as the expected public key in the tests. — open, to be fixed in
  `keys.md`
- **Where do known answers come from?** A literal expected value needs a source a reviewer can check: the spec itself
  (as above), or a published test vector (RFC 8032 for Ed25519, for example). Values computed with a tool by the
  author are not reviewable. Should the guideline require a source comment for every known-answer literal? — open
