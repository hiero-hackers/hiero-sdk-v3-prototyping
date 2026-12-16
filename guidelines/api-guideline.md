# API Guideline

This document outlines the best practices and conventions for designing and implementing APIs for the SDKs.
Following these guidelines will help ensure that APIs are consistent, easy to use, and maintainable.
Next to that the guidelines define a syntax for documenting the APIs in a language-agnostic way for proposals.

How specs are tested — the solo test platform and the per-spec `## Testing` section — is defined in a separate
document: [Testing Guideline](testing-guideline.md).

The [proposals](../proposals) folder contains design documents of new features or changes for our SDKs.
Each proposal should include a section that documents the API in a language-agnostic way by using the guidelines defined
in this document.

## Concrete implementations

We provide concrete implementation guidelines for the following programming languages:

- [Rust API Implementation Guideline](api-best-practices-rust.md)
- [C++ API Implementation Guideline](api-best-practices-cpp.md)
- [TypeScript API Implementation Guideline](api-best-practices-ts.md)
- [Python API Implementation Guideline](api-best-practices-python.md)
- [Java API Implementation Guideline](api-best-practices-java.md)
- [Go API Implementation Guideline](api-best-practices-go.md)
- [JavaScript API Implementation Guideline](api-best-practices-js.md)
- [Swift API Implementation Guideline](api-best-practices-swift.md)

## Syntax

The following syntax should be used to document the APIs in a language-agnostic way

### Basic data types

The following basic data types should be used in the API documentation.

| Data Type                  | Description                                                           |
|----------------------------|-----------------------------------------------------------------------|
| `string`                   | A sequence of characters                                              |
| `intX`                     | A signed integer of X bits (8 <= X <= 256)                            |
| `uintX`                    | An unsigned integer of X bits (8 <= X <= 256)                         |
| `double`                   | A native floating-point number in 64-bit base-2 format                |
| `decimal`                  | A decimal number with arbitrary precision                             |
| `bool`                     | A boolean value                                                       |
| `bytes`                    | A sequence of bytes                                                   |
| `list<TYPE>`               | A list of elements of type TYPE                                       |
| `set<TYPE>`                | A set of elements of type TYPE                                        |
| `map<KEY, VALUE>`          | A map that maps KEY values to VALUE values                            |
| `type`                     | A type identity that can be used to specify a complex type at runtime |
| `type<TYPE>`               | A type identity restricted to TYPE or one of its subtypes             |
| `uuid`                     | A universally unique identifier                                       |
| `date`                     | A date value (ISO 8601 calendar date)                                 |
| `time`                     | A time value without date or timezone (nanosecond precision)          |
| `dateTime`                 | A date and time value without timezone (nanosecond precision)         |
| `zonedDateTime`            | A date and time value with timezone (nanosecond precision)            |
| `seconds`                  | A time based duration expressed in whole seconds (see note below)     |
| `duration`                 | A time based duration with millisecond precision (see note below)     |
| `streamResult<TYPE>`       | A stream item that is either a success value of TYPE or an error      |
| `function<R m(p: T, ...)>` | A function type (often called lambda/callable)                        |
| `ANY`                      | A top type — accepts any value. Use sparingly (see best practices)    |

#### Note on `seconds`

`seconds` carries only whole-second precision. The choice is deliberate: every existing
wire-format binding (e.g. HAPI's `Duration` proto = `int64 seconds`, no nanos field) drops
sub-second precision at serialization, so a higher-precision type would silently lose data
at every wire boundary.

Concrete language bindings are encouraged to map `seconds` to the most idiomatic native
duration type the language offers — for example `java.time.Duration` in Java,
`std::time::Duration` in Rust, `time.Duration` in Go, `Duration` in Swift — **but must cap
the user-visible precision to whole seconds**. A caller setting `Duration.ofMillis(1500)`
on a `seconds`-typed field is rounded (implementation-defined: truncate or round-half-up;
language guides specify their choice) to a whole-second value before serialization; bindings
SHOULD surface this as a documented contract, not a hidden behaviour. If a future spec field
genuinely needs sub-second precision, use `duration` instead of widening `seconds`.

Numeric values for a `seconds` field (e.g. in `@@default`, `@@min`, `@@max`) are given in seconds.

#### Note on `duration`

`duration` is a time based duration with **millisecond precision**. Use it where values below one second are
meaningful and no wire format restricts the precision — typically timeouts and intervals of SDK-internal
infrastructure such as HTTP connections (e.g. a connect timeout of 500 ms). For values that are serialized into HAPI
messages, use `seconds`.

Language bindings map `duration` to the most idiomatic native duration type (`java.time.Duration` in Java,
`std::time::Duration` in Rust, `time.Duration` in Go, `Duration` in Swift, a number of milliseconds in
JavaScript/TypeScript). If the native type is more precise, the binding must cap the user-visible precision to
milliseconds: sub-millisecond parts are truncated (e.g. 1.9 ms becomes 1 ms), and bindings document this as part of
their contract.

Numeric values for a `duration` field (e.g. in `@@default`, `@@min`, `@@max`) are given in milliseconds.

### Function Types

As shown in the Basic data types table function types are defined using the following syntax:
`function<R m(p: T, ...)>`.
The expression within the angle brackets is based on the syntax of a method declaration.
`R` defines that return type (that can be void).
`m` represents the function name that should be a descriptive name for the function.
The parameters are defined using the following syntax: `paramName: DataType`.
A lambda expression can have zero or more parameters.

The following example shows the typical usage of a function type to define a callback (or listener):

```
subscribe(callback: function<void onEvent(event: Event)>)
```

The following example shows a function type without any parameters that is often used for async handling:

```
execute(action: function<void run()>)
```

### Complex Types

Complex data types can be defined using the basic data types and other complex data types.
A complex data type definition can contain [attributes](#attributes) and [methods](#methods).
The following syntax should be used to define complex data types:

```
DataTypeName {
    fieldName1: DataType1
    fieldName2: DataType2
    ReturnType methodName(param1: DataType1, param2: DataType2)
}
```

#### Annotation syntax

An annotation is written as `@@name` or, if it takes arguments, as `@@name(arg1, arg2, ...)`. Annotations without
arguments (marker annotations such as `@@immutable` or `@@nullable`) are written **without** parentheses: `@@immutable`,
not `@@immutable()`. The form with empty parentheses is tolerated but should be avoided.

#### Complex Type annotations

Type annotations apply to a complex data type as a whole (as opposed to a single attribute or a method).
The following annotations should be used:

- `@@oneOf(field1, field2[, ...])`: Exactly one of the referenced fields can be non-null/non-undefined at any given
  time.
- `@@oneOrNoneOf(field1, field2[, ...])`: Exactly one of the referenced fields can be non-null/non-undefined at any
  given time or all fields are null/undefined.
- `@@sealed(type1, type2[, ...])`: Indicates that the abstraction is sealed and its permitted subtypes are strictly restricted to the listed types, forming a closed sum type for exhaustive pattern matching.
- `@@finalType`: Indicates that the type is final and cannot be extended.
- `@@deprecated`: Indicates that the type is retained for compatibility but should no longer be used. See
  [Deprecation](#deprecation) for the full semantics.
- `@@hip("869"[, ...])`: Records the Hiero Improvement Proposal(s) the type comes from. See
  [HIP references](#hip-references).
- `@@threadSafe[(groupName)]`: Indicates that **all methods** declared by the type (complex type, abstraction or
  enum) can be called concurrently by the SDK and must be implemented in a thread-safe manner. It is equivalent to
  annotating every method of the type with `@@threadSafe[(groupName)]`. See the
  [method annotation](#method-annotations) section for the full semantics and
  [Thread safety on types](#thread-safety-on-types) for the details.

Rules and recommendations for `@@oneOf`:

- The listed fields must be scalars. A `list`, `set` or `map` must never be an arm — such a choice is modelled as a
  sealed type, see [Model a choice as a type](#model-a-choice-as-a-type-not-as-a-set-of-nullable-fields).
- All listed fields must be declared with `@@nullable`
- None or all listed fields must be declared with `@@immutable`.
- If the fields are not `@@immutable` and a field is set, an SDK must unset all other fields
- If the fields are not `@@immutable` and the currently set field is unset, an SDK must throw an error.
- None or exactly one of the listed fields must be annotated by `@@default(value)`
- If the fields are not `@@immutable` and none is annotated by `@@default(value)` at least one must be set by the
  constructor to not end in an invalid state.

Rules and recommendations for `@@oneOrNoneOf`:

- All listed fields must be declared with `@@nullable`
- None or all listed fields must be declared with `@@immutable`.
- If the fields are not `@@immutable` and a field is set, an SDK must unset all other fields
- None or exactly one of the listed fields must be annotated by `@@default(value)`

Examples:

```
@@oneOf(email, phone)
ContactInfo {    
    @@nullable email: string
    @@nullable phone: string
}

```

#### Abstraction & Inheritance

Complex data types can inherit from other complex data types to reuse fields and methods.

Definition of an abstract type:

- Use `abstraction` to declare an abstract type.
- We do not define if it should be a class or an interface (that is language specific).

Syntax example:

```
abstraction Copyable {
    copy(): Copyable
}
```

Definition of a sealed abstract type (sum type):

- Use `@@sealed(Child1, Child2, ...)` before `abstraction` to restrict which types can extend it.
- This creates a closed sum type, allowing consumers to exhaustively pattern-match the variants without a fallback case.
- **Language mappings:** Java uses `sealed` classes/interfaces with `permits`, Rust maps this to an `enum`, and TypeScript maps this to a discriminated union type.

Syntax example:

```
@@sealed(Circle, Square) abstraction Shape {}
```

Definition of a child type:

- Use `extends` to declare a child type.
- Multiple inheritance is supported but should be avoided in general.
- Inherited members: All fields and methods from the parent are inherited by the child (since we only define public API)

Syntax examples:

```
Person {
    name: string
}

Employee extends Person {
    employeeNumber: string
}
```

#### Narrowing inherited nullability

A child type that inherits a field declared with `@@nullable` MAY re-declare that field
**without** `@@nullable` to express that, on instances of the child, the field is always
set. The re-declaration must:

- Carry the `@@override` annotation, so readers see at a glance that the child is
  *tightening* an inherited contract — not introducing a new field with a colliding name.
- Keep the field's type identical to the parent's.
- Keep the field's `@@immutable` discipline identical to the parent's.
- Drop the `@@nullable` annotation (that is the whole point of the narrowing).

Syntax example:

```
abstraction Identifier {
    @@immutable @@nullable num: uint64
}

@@finalType
NumericIdentifier extends Identifier {
    @@immutable @@override num: uint64        // always set on instances of NumericIdentifier
}
```

**Why this is LSP-safe (and only this direction).** A consumer holding an `Identifier`
reference and reading `num` must already handle the nullable case per the parent's
contract. A `NumericIdentifier` instance whose `num` is always set satisfies every such
consumer; the null-handling branch simply never fires. Substitution still works in every
direction it worked before.

The reverse — *widening* in a child, i.e. adding `@@nullable` to a previously non-nullable
inherited field — would **weaken** the parent's contract: consumers that previously read
`num` without a null check would crash on the child's null. The meta-language does
**not** allow widening.

**When to use the narrowing.** Only when the child genuinely represents a class of
instances on which the field is always present (e.g. a concrete materialised entity vs.
a parent abstraction that allows the field to be absent). Do not use `@@override` to
"fix" a nullable field locally without a structural reason — the override should be a
deliberate statement about a tighter invariant of the child, not a workaround for
inherited inconvenience.

**Language mappings.** The per-language best-practice guides (`api-best-practices-*.md`)
spell out the idiomatic mapping. Sketches:

- **TypeScript:** `interface Parent { x?: T }` → `interface Child extends Parent { x: T }` —
  native narrowing of optional to required.
- **Kotlin / Swift / Scala:** `open val x: T?` → `override val x: T` — native narrowing.
- **Java:** covariant getter return type (`Optional<T> getX()` on the parent → `T getX()`
  on the child). For primitive payloads, the child additionally exposes an unboxed
  accessor (`long numValue()`), since `Long` is not a Java subtype of `long`.
- **Rust / Go:** no inheritance; modelled via traits / interfaces plus concrete struct
  fields. The trait method returns `Option<T>`; the concrete struct stores `T` directly
  and the trait `impl` returns `Some(self.x)`. Consumers of the concrete type read the
  field directly.
- **Python:** `num: Optional[int]` in the parent → `num: int` in the subclass; mypy and
  pyright accept the narrowing in subclass annotations.

The narrowing rule is currently scoped to nullability only. Narrowing other inherited
constraints (`@@max`, `@@maxLength`, `@@oneOf`, ...) is **not** part of the meta-language
today; extending the rule would be a separate, deliberate change.

#### Generic Type parameters

Complex types may declare generic type parameters.
Generic type parameter names must be written with a leading `$$` to distinguish them from concrete types.
The name of a generic type parameter can be any name and does not have to be related to a complex type name.
The name of a generic type parameter must be unique within the scope of the containing type.
Examples of type parameter names:

- `$$T`, `$$Product`, `$$Self`

A concrete example of the syntax looks like this:

```
abstraction Factory<$$Product> {
    $$Product create()
}
```

The `$$Product` type parameter is used in the `create` method to define the return type of the method.
A complex type that extends a generic type can use the type parameter in its own definition.
A concrete example of the syntax looks like this:

```
CarFactory extends Factory<Car> {
}
```

In that example, the `CarFactory` provides a `create` method that returns a `Car`.
`Car` must be a concrete complex type (not a generic type parameter).

Generic types with multiple parameters are written in angle brackets: `TypeName<$$T1, $$T2, ...>`.

To make a generic type more concrete, the `extends` keyword can be used to constrain the type parameter:

```
abstraction FruitFactory<$$Product extends Fruit> {
    $$Product create()
}
```

In the given example, the `FruitFactory` provides a `create` method that returns a `Fruit`.
`Fruit` must be a concrete complex type (not a generic type parameter).

#### Wildcard type arguments

Sometimes a method or field needs to reference a generic type without committing to a specific type parameter — for
example, a heterogeneous collection whose elements may be different concrete instantiations of the same generic type.
The `ANY` keyword can be used as a wildcard type argument to express this.

Syntax:

```
Type<ANY>             // unbounded — any concrete instantiation of Type
Type<ANY extends T>   // upper-bounded — any instantiation with a subtype of T
```

Example:

```
namespace contracts
requires {ContractId, FileId} from common

ContractCall {
    ContractId createContract(fileId: FileId, constructorParams: ContractParam<ANY>...)
}
```

In this example, `constructorParams` accepts a heterogeneous list of `ContractParam` instances — each element may be
a different concrete instantiation (e.g., `ContractParam<int32>`, `ContractParam<string>`).

Rules:

- `ANY` and `$$T` are distinct concepts: `$$T` is a generic type parameter that the caller binds to a single concrete
  type, while `ANY` is a wildcard meaning "an unknown concrete type" that may differ across uses.
- Languages without native wildcard support must define an idiomatic mapping in their best-practice guideline
  (e.g., `?` / `? extends T` in Java, `any Protocol` in Swift, the erased type parameter with `Arc<dyn Trait>` in Rust,
  a polymorphic base type or `std::variant` in C++, an interface type in Go).

`ANY` can also appear as a standalone type (e.g., a parameter or return type), in which case it acts as the
language's top type — see [Basic data types](#basic-data-types). Standalone use is strongly discouraged; see
[Avoid `ANY` as a standalone type](#avoid-any-as-a-standalone-type) for the rationale and alternatives.

#### Generic methods

A method (or [namespace-level function](#namespace-level-functions)) may declare its own generic type parameters.
They are written in angle brackets directly after the method name — the same position as for a type — and are in
scope for the return type and the parameters of that method:

```
ReturnType methodName<$$T, $$U extends Bound>(param: $$T, other: list<$$U>)
```

Example:

```
namespace consensusnode.queries.receipts

@@finalType
UntypedReceipt extends Receipt {
    // The caller chooses $$R by passing a transaction type; the returned receipt is typed accordingly.
    @@finalMethod $$R typed<$$R extends Receipt>(transactionType: type<Transaction<$$R, ANY>>)
}
```

Rules:

- A bound (`extends ...`) is declared only where the type parameter is declared — on the type or on the method. A
  bound must never be written where a type parameter is *used* (`Response<$$R extends Receipt> m()` is invalid; write
  `Response<$$R> m<$$R extends Receipt>()`).
- The names of a method's type parameters must be unique and must not shadow a type parameter of the enclosing type.
- `@@static` methods and namespace-level functions may declare type parameters without further restrictions.
- An instance method that declares type parameters **must** be annotated with
  [`@@finalMethod`](#method-annotations): it is implemented once by the declaring type and cannot be overridden by
  subtypes.

**Why instance methods must be `@@finalMethod`.** Generic methods that subtypes override are not portable: Go
interface methods cannot declare type parameters and cannot be implemented by generic methods (generic methods on
concrete types exist since Go 1.27), C++ member templates cannot be `virtual`, and a Rust trait method with type
parameters cannot be called on `dyn Trait`. A *non-overridable* generic method, however, maps cleanly onto every
language, because no dynamic dispatch on the generic method itself is needed:

| Language | Mapping of a `@@finalMethod` generic method `$$T convert<$$T>(x: X)` on type `Obj` |
|---|---|
| Java | `final` generic method; an abstraction declaring it maps to an abstract class |
| TypeScript, Kotlin, C#, Python | generic method |
| Swift | generic method in a protocol extension |
| C++ | non-virtual member function template |
| Rust | method of an extension trait with a blanket implementation (`impl<O: Obj + ?Sized> ObjExt for O`) |
| Go | on a concrete type: generic method (Go 1.27+); on an abstraction (interface): package-level generic function named `<TypeName><MethodName>`, receiving the instance as first parameter: `func ObjConvert[T any](o Obj, x X) T` |

**Choosing between a type parameter on the type and a generic method:**

| The type argument depends on ... | Implementation differs per subtype? | Use |
|---|---|---|
| the object (fixed for its lifetime) | yes or no | a type parameter on the type: `abstraction Codec<$$T> { $$T decode(data: bytes) }` |
| the individual call | no | a `@@finalMethod` generic method |
| the individual call | yes | not expressible — redesign with a type parameter on the type, or a `type<...>` token and a base type |
| no instance is needed | – | a `@@static` generic method or a generic namespace-level function |

### Enumerations

Enumerations can be defined using the following syntax:

```
enum EnumName {
    VALUE1
    VALUE2
}
```

If the list of values is not complete yet, mark that with a comment inside the enum (e.g. `// not complete yet:
further values are still to be added`). `...` is not valid syntax inside an enum.

Every enum implicitly provides a static method that returns all of its values, equivalent to
`@@static list<EnumName> values()`. This method is always available and must therefore not be declared explicitly.
Each language maps it to its idiomatic mechanism (see the language best-practice guides).

Enumerations can carry attributes. The attributes are declared in parentheses after the enum name — name and type, like
method parameters — and every value assigns them positionally, in the declared order:

```
enum HbarUnit(symbol: string, baseUnitFactor: int64) extends NativeTokenUnit {
    TINYBAR("tℏ", 1)
    HBAR("ℏ", 100_000_000)
}
```

The declaration works like the header of a table: the attribute list names the columns, each value is one row. Rules:

- Attributes of an enum are declared **only** in this attribute list; attribute declarations inside the enum body are
  not allowed. Enum attributes are implicitly immutable, so `@@immutable` is not written. Value annotations such as
  `@@nullable`, `@@min(...)` or `@@maxLength(...)` may be used on attributes.
- Every value passes exactly one argument per attribute, and each argument must be a valid literal of the attribute's
  type (a string, a number, `true`/`false`, `null` for `@@nullable` attributes, a value of another enum, ...).
- If the enum extends an abstraction that declares attributes (e.g. `NativeTokenUnit.symbol`), every such inherited
  attribute must be listed in the attribute list with the same type, so that the types of all values are visible in
  the enum itself.
- An enum without attributes has no attribute list and its values have no arguments (and no parentheses).

[Methods](#methods) can be added to enumerations:

```
enum EnumName {
    VALUE1
    VALUE2
    
    int32 calcPrimitiveType()
}
```

### Attributes

Attributes can be defined using the following syntax:

```
    fieldName: DataType
```

By default an attribute is mutable.
Attributes can be declared immutable by annotating them with `@@immutable`.
In general, it is best practice to make all attributes immutable unless there is a clear reason why they cannot be.

Every attribute, including immutable ones, can be accessed.
Here the access is implemented in a language-specific way. That can be a getter method or a native property access.

A mutable attribute can be changed at any time.
Here a language-specific way to change an attribute is implemented.
In most languages this is equivalent to a setter method or a native property access.

Please refer to the best practice guideline for a specific language to understand how attribute access (read/write) must
be implemented.

#### Attribute annotations

Attribute annotations can be used to provide additional information about attributes in complex data types.
The following annotations should be used:

- `@@immutable`: Indicates that the field is immutable and cannot be changed after creation.
- `@@nullable`: Indicates that the field can be null or undefined (language-specific).
- `@@deprecated`: Indicates that the attribute is retained for compatibility but should no longer be used. See
  [Deprecation](#deprecation) for the full semantics.
- `@@hip("869"[, ...])`: Records the Hiero Improvement Proposal(s) the attribute comes from. See
  [HIP references](#hip-references).
- `@@override`: Indicates that the field re-declares a field inherited from a parent type to
  tighten the parent's contract. Currently the only supported tightening is narrowing
  `@@nullable` to non-`@@nullable` — see
  [Narrowing inherited nullability](#narrowing-inherited-nullability) for the full rule and
  per-language mappings.
- `@@default(value)`: Indicates that the field has a default value.
- `@@min(value)`: Indicates the minimum value for numeric fields. Should be included if the value must be enforced at
  the SDK level.
- `@@max(value)`: Indicates the maximum value for numeric fields. Should be included if the value must be enforced at
  the SDK level.
- `@@multipleOf(value)`: Indicates that the value of an integer field must be a multiple of `value`, a positive integer
  (e.g. `@@min(8) @@max(256) @@multipleOf(8) bits: uint16` for the widths 8, 16, …, 256). Only allowed on integer
  types. Together with `@@min` and `@@max` at least one multiple must lie between the bounds
  (`annotation.contradictory-bounds`). Should be included if the value must be enforced at the SDK level.
- `@@minLength(value)`: Indicates the minimum length for string fields. Should be included if the value must be enforced
  at the SDK level. Only allowed on `string`; use `@@minSize` for collections and `bytes`.
- `@@maxLength(value)`: Indicates the maximum length for string fields. Should be included if the value must be enforced
  at the SDK level. Only allowed on `string`; use `@@maxSize` for collections and `bytes`. The length is the number of
  characters (Unicode code points); for a limit in bytes use `@@maxBytes`.
- `@@maxBytes(value)`: Indicates the maximum number of bytes of a string field. The byte length of a `string` is always
  the length of its **UTF-8** encoding — the encoding of a string on the wire (protobuf, JSON) and therefore what a
  network counts when it limits a memo or a name to "100 bytes". `ä` counts 2 bytes, `€` 3 and `😀` 4, so
  `@@maxLength(100)` would let up to 400 bytes through. `value` is a non-negative integer. Only allowed on `string`; use
  `@@maxSize` for `bytes`. Should be included if the value must be enforced at the SDK level.
- `@@minSize(value)`: Indicates the minimum number of elements of a `list`, `set` or `map` (number of entries) or the
  minimum number of bytes of a `bytes` value. `value` is a non-negative integer. Should be included if the value must
  be enforced at the SDK level.
- `@@maxSize(value)`: Indicates the maximum number of elements of a `list`, `set` or `map` (number of entries) or the
  maximum number of bytes of a `bytes` value. `value` is a non-negative integer. Should be included if the value must
  be enforced at the SDK level.
- `@@pattern(regex)`: Indicates a regex pattern that the string field must match. Should be included if the value must
  be enforced at the SDK level.
- `@@urlPattern`: Indicates that the string field must hold a syntactically valid, absolute URL (scheme + authority).
  Deliberately **not** expressed as `@@pattern(regex)`: RFC 3986 URL syntax has no regex form that is both correct and
  readable, and the few that circulate behave differently across regex flavours. Every target language already ships a
  URL parser — `java.net.URI` (Java), the WHATWG `URL` (JS/TS), `url::Url` (Rust), `net/url` (Go), `URL` (Swift),
  `urllib.parse` (Python) — that is far better tested than any expression we could write, so a binding enforces this
  annotation by delegating to its native parser rather than by matching a pattern. Should be included if the value must
  be enforced at the SDK level.

- `@@configuredByNetwork(default[, "setting"])`: Indicates a limit that the **network configures** and may change - the
  UTF-8 length of a `string`, the size of `bytes`, the number of entries of a `list`, `set` or `map` (or of varargs),
  the maximum of an integer. `default` (a non-negative integer) is the value of the setting by default; the optional
  string names the setting (e.g. `"tokens.maxMetadataBytes"`). The SDK does **not** check it: the network rejects a
  value that exceeds the limit with its own status. Every generated SDK documents the limit with one sentence, e.g.
  "The network limits the length to a configurable number of UTF-8 bytes; the default is 100." Such a limit is
  **never** written as `@@max`, `@@maxLength`, `@@maxBytes` or `@@maxSize` - an SDK that checks it fixes a value the
  network can change, and a read model that carries it fails on a valid answer of a network with a higher limit. The two
  together on one element are reported (`annotation.contradictory-bounds`). Lower bounds stay validation annotations
  (`@@min(1) @@configuredByNetwork(100) limit: int32`). The same holds for a limit that a mirror node operator configures.

  ```
  Example {
      @@immutable @@nullable @@configuredByNetwork(100) memo: string
      @@immutable @@default([]) @@configuredByNetwork(100, "tokens.maxMetadataBytes") metadata: bytes
  }
  ```

A value that violates one of these validation annotations (`@@min`, `@@max`, `@@multipleOf`, `@@minLength`,
`@@maxLength`, `@@maxBytes`, `@@minSize`, `@@maxSize`, `@@pattern`, `@@urlPattern`) is rejected with the standard error `invalid-argument-error`, without a
`@@throws` for it: when a value of the type is created, and when a parameter with such an annotation is passed. The
same holds for a `@@oneOf` or `@@oneOrNoneOf` group of immutable attributes. Each language maps the error once (Java
`IllegalArgumentException`, TypeScript `RangeError`, Rust `InvalidArgumentError`), so a test can expect it
(`@@expectThrows(invalid-argument-error)`, see `test-language.md`).
- `@@threadSafe[(groupName)]`: Indicates that the attribute's accessor (getter and, if mutable, setter) can be called
  concurrently by the SDK and must be implemented in a thread-safe manner. The optional `groupName` parameter groups
  attributes (and methods) whose accessors can be called concurrently with each other. See the
  [method annotation](#method-annotations) section for the full semantics of `@@threadSafe`.

### Methods

Methods can be defined using the following syntax:

```
ReturnType methodName(param1: DataType1, param2: DataType2)
```

If a method has no return type, the return type should be `void`.
An example of a method with no return type:

```
void resetCache()
```

#### Variable arguments (varargs)

A method may declare its last parameter as a variable-arguments parameter by appending `...` to the parameter type.
This allows callers to pass an arbitrary number of arguments without explicitly constructing a collection.

Syntax:

```
methodName(paramName: DataType...)
```

Example:

```
addSigners(signers: Key...)
```

Rules:

- A method can have at most one varargs parameter.
- The varargs parameter must always be the last parameter of the method.
- A varargs parameter must not be annotated with `@@nullable`. If no arguments are passed, the implementation must
  treat it as an empty collection (consistent with
  the [Never define nullable collections](#never-define-nullable-collections)
  rule).
- Callers must also be able to pass an existing collection in place of individual arguments. The exact mechanism is
  language-specific (e.g., Go's `slice...` expansion, Java's array pass-through).
- Languages without native varargs support (e.g., Rust, C++) must define an idiomatic mapping in their respective
  best-practice guideline (e.g., `Vec<T>` in Rust, `std::initializer_list<T>` or a
  variadic template in C++).

#### Method annotations

Method annotations can be used to provide additional information about methods.
The following annotations should be used:

- `@@async`: Indicates that the method is non-blocking. The actual work is deferred and executed asynchronously — the
  method returns immediately with a future or promise that represents the eventual result. In concrete terms, a method
  declared as `@@async ReturnType doWork()` returns a language-specific future/promise wrapping `ReturnType` (e.g.,
  `CompletableFuture<ReturnType>` in Java, `Promise<ReturnType>` in TypeScript, `Future<ReturnType>` in Rust).
  To make APIs easily usable by experts and newcomers, it makes sense to often provide a synchronous version of the
  method. An API definition in the meta-language does not need to add the synchronous version explicitly.
  Note: `@@async` applies only to method declarations. It is not used on function types (`function<...>`). Callbacks
  and futures are two distinct async patterns — a callback is invoked when work completes, while a future represents
  a pending result. Combining them (e.g., a callback that returns a future) should be avoided as it creates ambiguity
  about responsibility and completion semantics.
- `@@streaming`: Indicates that the method returns an asynchronous stream of items — a pull-based sequence the
  consumer drives at its own pace. The return type specifies the element type; use `streamResult<TYPE>` when
  per-item errors are possible (non-terminal), or a plain type when all errors are terminal. `@@throws` declares
  terminal stream-level errors (connection failure, authorization revoked, etc.). See [Streaming](#streaming) for
  full semantics, per-item error handling, retry, cancellation, and language mappings.
  Note: `@@streaming` and `@@async` are mutually exclusive — streaming already implies asynchronous item production.
- `@@static`: Indicates that the method belongs to the type itself and can be called without an instance.
  Typical use cases are factory methods and deserialization methods.
  For example, `@@static Transaction fromBytes(payload: bytes)`. `@@static` is also required for every
  [namespace-level function](#namespace-level-functions).
- `@@finalMethod`: Indicates that the method is implemented by the declaring type and must not be overridden by
  subtypes. The behavior of the method must therefore be fully specified by the declaring type — typically in terms of
  its other members. A subtype must not re-declare a `@@finalMethod` method. Mandatory for
  [generic instance methods](#generic-methods), also in a `@@finalType`; allowed on every other instance method. It is
  redundant on `@@static` methods and on the non-generic methods of a `@@finalType`. Because the declaring type must carry the implementation, an abstraction
  that declares a `@@finalMethod` maps to an abstract class (not an interface) in languages that distinguish the two
  (e.g. Java, Kotlin, C#). Consequently, a type must not inherit `@@finalMethod` methods from two different
  abstractions via different direct supertypes (single class inheritance); inheriting them along one chain
  (`C extends B`, `B extends A`) is fine. TypeScript has no `final` modifier; there `@@finalMethod` is a documented
  contract that the API conformance tooling checks.
- `@@deprecated`: Indicates that the method is retained for compatibility but should no longer be used. See
  [Deprecation](#deprecation) for the full semantics.
- `@@hip("869"[, ...])`: Records the Hiero Improvement Proposal(s) the method comes from. See
  [HIP references](#hip-references).
- `@@throws(error-type-a[, ...])`: Indicates that the method can throw an exception/error.
  The error-types should be stable identifiers, not transport-specific.
  Use lowercase-kebab for error identifiers (e.g., `not-found-error`, `parse-error`).
- `@@threadSafe[(groupName)]`: Indicates that the method can be called concurrently by the SDK and must be implemented
  in a thread-safe manner. The implementation is free to choose the appropriate strategy (locks, lock-free structures,
  actors, immutable copies, etc.). The optional `groupName` parameter groups methods that can be called concurrently
  with each other — the SDK may invoke any combination of methods in the same group at the same time. Without a group
  name, the method must be safe for concurrent calls on its own. In single-threaded environments (e.g., JavaScript) the
  annotation serves as documentation of the concurrent intent.

Example:

```
DataCache {
    @@threadSafe(cache)
    void updateCache(data: bytes)

    @@threadSafe(cache)
    bytes readCache()

    @@threadSafe
    void resetStats()
}
```

In this example, `updateCache` and `readCache` are in the `cache` group, meaning the SDK may call them concurrently
with each other. `resetStats` has no group and can only be called concurrently with itself. Note that even a single
method annotated with `@@threadSafe` (without a group) is meaningful — it indicates that the SDK may invoke that method
multiple times in parallel.

**Important:** `@@threadSafe` describes concurrency requirements between the SDK and the implementation of the annotated
method — it does not define thread-safety guarantees for end users of the SDK. User-facing thread-safety is addressed
through other means: preferring immutable types (
see [Prefer immutable fields and objects](#prefer-immutable-fields-and-objects))
ensures that most objects can be shared safely across threads without synchronization. For mutable types, getters and
setters are not individually annotated with `@@threadSafe` — it is the user's responsibility to synchronize access to
mutable objects if they choose to share them across threads.

#### Thread safety on types

`@@threadSafe[(groupName)]` can also annotate a complex type, an abstraction or an enum. In that case every method
**declared by that type** is thread-safe exactly as if it carried `@@threadSafe[(groupName)]` itself:

```
@@threadSafe
abstraction Session {
    @@async void awaitConsistency()
    void close()
}
```

is equivalent to annotating `awaitConsistency()` and `close()` individually with `@@threadSafe`. With a group name,
all methods of the type belong to that group and may be called concurrently with each other.

Rules:

- The annotation covers methods only. Attribute accessors are not covered; annotate an attribute individually with
  `@@threadSafe` if its accessors can be called concurrently.
- A method of a type annotated with `@@threadSafe` must not carry its own `@@threadSafe` annotation — the type-level
  annotation is the single source of truth for the type.
- The annotation covers the methods declared by the type. A subtype inherits the thread-safety contract of every
  inherited method (as for a method-level annotation), but methods newly declared by the subtype are only covered if
  the subtype is annotated as well.

#### Method Parameter annotations

The following attribute annotations can be used on method parameters: `@@nullable`, `@@min(value)`, `@@max(value)`,
`@@minLength(value)`, `@@maxLength(value)`, `@@maxBytes(value)`, `@@minSize(value)`, `@@maxSize(value)`,
`@@pattern(regex)`, `@@urlPattern`, `@@configuredByNetwork(default[, "setting"])`, `@@hip("869"[, ...])`

On a [varargs](#variable-arguments-varargs) parameter, `@@minSize(value)` and `@@maxSize(value)` constrain the number
of passed arguments (e.g. `addSigners(@@minSize(1) signers: Key...)` requires at least one signer).

#### Method Return Types annotations

The following attribute annotations can be used on method return types: `@@nullable`

### Deprecation

The `@@deprecated` annotation marks a public API element that remains available for compatibility but should no longer
be used in new code. It is a marker annotation and takes no arguments:

```
@@deprecated
LegacyClient {
    @@deprecated endpoint: string

    @@deprecated
    void connectLegacy()
}
```

`@@deprecated` may annotate a complex type, enumeration, enum value, attribute, method, or constant. It must not annotate
a method parameter, return type, namespace, `requires` declaration, or generic type parameter.

Deprecation does not change an element's type, behavior, visibility, validation rules, or compatibility guarantees. A
deprecated element remains part of the public API and must continue to satisfy its documented contract. Removing it is a
separate, explicitly approved breaking change.

The annotation applies to the declaration on which it appears; it is not implicitly copied to a child type or an
overriding declaration. An inherited member still refers to its original deprecated declaration, while a newly declared
override must carry `@@deprecated` explicitly when that override is also deprecated.

The prose immediately preceding or following a deprecated declaration should explain why it is deprecated and identify
the preferred replacement when one exists. Put the explanation in its own paragraph that mentions the deprecation —
generators turn this paragraph into the deprecation text of the API documentation (e.g. the Javadoc `@deprecated`
tag). The validator warns about a `@@deprecated` element whose documentation does not mention the deprecation
(`doc.deprecated-without-reason`):

```
enum Category {
    FOOD
    OTHER
    // The former catch-all category.
    //
    // Deprecated because it was never assigned; use `OTHER` instead.
    @@deprecated MISC
}
```

 Versioning and removal schedules remain prose because this meta-language does
not currently define a shared SDK version model. Concrete language bindings must emit their idiomatic deprecation marker
and preserve the explanation in generated API documentation.

### HIP references

A [Hiero Improvement Proposal](https://github.com/hiero-ledger/hiero-improvement-proposals) (HIP) is the document in
which a feature of the network is specified. The `@@hip` annotation records which proposal an API element comes from.
It takes the HIP numbers as strings, in the order in which the proposals introduced the element:

```
namespace consensusnode.admin.nodes

// A consensus node of the address book.
@@hip("869")
ConsensusNodeInfo {
    @@immutable nodeId: int64
    @@immutable @@nullable @@hip("1046") grpcWebProxyEndpoint: ServiceEndpoint
}
```

`@@hip` may annotate a complex type, abstraction, enumeration, enum value, attribute, method, namespace-level
function, method parameter, constant and [test](test-language.md). It carries no behaviour: it neither changes the
contract of the element nor is it inherited by a subtype or an overriding declaration — a declaration that a later
proposal added states that proposal itself.

Generators turn the annotation into the reference of the generated API documentation (in Java a `@see` tag that links
the Markdown file of the proposal) and tag the generated tests of the element with it, so that a test run can be
filtered by a HIP. A test inherits the HIPs of the type and the member it tests. Of the generators of this repository
only the Java one maps `@@hip` so far; the others ignore it.

Write `@@hip` where the element *originates*; a proposal that is only mentioned in passing belongs in the prose of the
documentation.

### Behavior rules

Much of what an SDK does cannot be expressed by a declaration: how a request is retried, which defaults it sends, how
an answer of the network is classified. Where every SDK has to behave the same, the spec states it as a **behavior
rule**: a statement in the `## Description` that starts with the marker `` `rule:<id>` ``.

```markdown
**Node selection.**

13. `rule:node-choice` For the first attempt, and after a decision to try again on another node, the node is chosen
    among the candidates; ...
```

- **Where.** A rule is defined only in the `## Description`, because it is part of the behavior the users of the API
  rely on and is published with its documentation. The marker stands at the start of a paragraph, of a list item
  (numbered or not) or of a bold text; a marker in another section is ignored (`rule.outside-description`). In the
  middle of a sentence, in another section or in a code comment `` `rule:<id>` `` is a mere reference.
- **Id.** Lowercase words of letters and digits joined by hyphens (`rule.invalid-id`), unique per namespace across all
  spec files of the namespace (`rule.duplicate-id`). The qualified id is `<namespace>/<id>`, e.g.
  `consensusnode.client/node-choice`. The id stays when the rule is reworded, renumbered or moved; it changes only when
  the rule means something else. A numbering of the list is presentation; refer to a rule by its id.
- **Content.** A rule is normative and testable: it states what every SDK does, with concrete values ("waits 250 ms",
  "2 ℏ when the transaction sets none"), not a recommendation. A value that is not part of the API — a default the SDK
  sends, an internal timeout — is specified as a rule, not as a `constant`.
- **Tests.** A test names the rules it checks with [`@@rule`](test-language.md#tests); the generators tag it with
  `rule:<namespace>/<id>`, so that the results of a test run show which rule is checked in which language.
  Hand-written code and tests of an SDK refer to a rule by its id as well (`// rule node-choice: ...`).

### Class diagram

Every spec that declares types has a `## Class Diagram` section directly after `## Description`: a Mermaid
`classDiagram` of the types of the file. It is **generated** from the `## API Schema` and never edited by hand:

```bash
java -jar tooling/metalang/target/metalang-0.1.0-SNAPSHOT-cli.jar diagrams spec
```

writes or updates the section of every spec (and removes it from a spec that declares no type); `doc.class-diagram`
warns when the section is missing or no longer matches the schema. Run the command after every change of a schema.

The diagram shows each type of the file with its fields, methods and enum values, the inheritance (also from types of
other files) and the fields that refer to another type of the same file. A nullable field or return type ends with
`?`, a varargs parameter with `...`, a static method with `$`; type arguments use Mermaid's `~T~`, without the `$$` of
type parameters; abstractions are marked `<<abstraction>>` (`<<sealed>>` if sealed), enums `<<enumeration>>` with at
most 12 of their values. Functions and constants of the namespace are not shown.

The section is not part of the API documentation, and it does not replace a diagram that explains a design: such a
diagram, drawn by hand for one aspect, belongs to `## Design Notes` (as the address hierarchy in
[`ledger.md`](../spec/base/ledger.md)).

### Namespace

Namespaces can be used to group related data types and methods.
Namespace names must use lowerCamelCase identifiers. Dot notation can be used for sub-namespaces (for example,
`mirrornode.account`). Hyphens are not allowed in namespace identifiers.
The following syntax should be used to define namespaces:

```
namespace transactions

    Transaction {
        @@immutable id: uuid
        @@immutable amount: double
        @@immutable date: dateTime
        @@immutable status: TransactionStatus

        @@async
        @@throws(not-found-error)
        @@nullable TransactionDetails fetchDetails(apiKey: string)
    }

    enum TransactionStatus {
        PENDING
        COMPLETED
        FAILED
    }
```

If a namespace uses types from other namespaces, import them explicitly with the `requires` keyword. Each `requires`
statement imports a set of named types from exactly one namespace, using the syntax `requires {Type1, Type2} from
namespace`. Use one statement per source namespace and import only the types that are actually used. To import every
type of a namespace at once, use `requires {*} from namespace`:

```
namespace transactions
requires {AccountId} from common
requires {PublicKey, PrivateKey} from keys
...
 ```

#### Referencing imported types

A type imported with `requires {Type} from namespace` is referenced by its simple name (without the namespace
prefix), just like an import in most programming languages. Types defined in the same namespace are likewise
referenced by their simple name.

Example:

```
namespace orders
requires {AccountId} from common

OrderTransaction {
    @@immutable account: AccountId   // imported from common, used by its simple name
    @@immutable status: OrderStatus  // defined in the same namespace
}
```

If two different namespaces export a type with the same simple name, the collision is resolved by qualifying the
reference with the namespace name using dot notation: `namespace.Type`. The qualified form therefore remains valid
and is used only to disambiguate.

This rule also applies to sub-namespaces, which are imported like any other namespace: a child imports from its parent
(e.g. `consensusnode.transactions.accounts` uses `requires {Transaction} from consensusnode.transactions`), and a
parent imports from a child (e.g. `mirrornode` uses `requires {AccountRepository} from mirrornode.account`).

### Namespace-level functions

Next to types and constants, a namespace may declare functions that do not belong to any type. A namespace-level
function must be annotated with `@@static` — it is never called on an instance. Typical use cases are factories that
are not tied to a single type (or whose natural home would create a dependency cycle) and parsing helpers.

```
namespace enterprise.service
requires {Account} from consensusnode.client
requires {NetworkSetting} from ledger.config

@@static
Session createSession(networkSettings: NetworkSetting, operatorAccount: Account)
```

A namespace-level function never belongs to a type. A `@@static` method of a type is always declared **inside** that
type; attaching a method to a type from outside its declaration (`@@static EvmAddress EvmAddress.fromString(value:
string)`) is not part of the language:

```
// wrong: attached from outside
EvmAddress {
    @@immutable bytes: bytes
}
@@static EvmAddress EvmAddress.fromString(value: string)

// right: declared inside the type
EvmAddress {
    @@immutable bytes: bytes

    @@static EvmAddress fromString(value: string)
}
```

All [method annotations](#method-annotations) and [method parameter annotations](#method-parameter-annotations) can
be used on namespace-level functions, except `@@threadSafe` and `@@streaming` (both describe instances). Like methods of
a type, two functions of the same namespace must not have the same name and parameter types. Each language binding
maps namespace-level functions to its idiomatic mechanism (e.g. module-level functions in Rust, Go, Python and
TypeScript, or static methods of a dedicated class in Java); the language best-practice guides define the mapping.

### Constants

Constants can be defined within a namespace. A constant has always a fixed value and cannot be changed.

Example of a constant definition:

```
namespace transactions

constant MAX_TRANSACTIONS:int32 = 100
```

A constant may be annotated with `@@deprecated` and with `@@hip("869")`.

### Default instances

Tests need instances of the API's types. How to obtain one is often not obvious from the API schema alone: a
`TransactionSigner` is an abstraction, but `TransactionSigner.of(privateKey)` creates one for a key in memory; a
`PrivateKey` can be created from many formats, but tests must use a key whose bytes are known. The optional
`## Default Instances for Testing` section of a spec (directly after `## API Schema`) records the **standard way to
obtain an instance through the API** for the types the spec declares. The instances exist for testing: the generated
tests and the tests of the [test language](test-language.md) (`DEFAULT(Type)`) use them.

The section contains one code block. It uses the namespace and the imports of the file's API schema (no `namespace` or
`requires` statement); types of other namespaces are referenced like in the schema, imported or qualified. Each
declaration names a type and the expression that creates its instance:

```
// An ED25519 key with known bytes, so that tests can check signatures against fixed values.
instance PrivateKey = createPrivateKey(algorithm: KeyAlgorithm.ED25519, encoding: ByteImportEncoding.HEX,
        value: "d3671a1e98bb22f011c0e4bcf5125590e15d8f21a7017309bb558852039bc75c")

// The public key of the default private key.
instance PublicKey = DEFAULT(PrivateKey).createPublicKey()

// A client for the default network with the default operator account.
instance HieroClient<ANY> = createClient(networkSettings: DEFAULT, operatorAccount: DEFAULT)

// The signer of the default private key.
instance TransactionSigner = TransactionSigner.of(privateKey: DEFAULT)

// A consensus node of the testnet.
instance ConsensusNode = ConsensusNode{ip: IpAddress{bytes: [34, 94, 106, 61]}, port: 50211, account: DEFAULT}
```

| Expression | Meaning |
|---|---|
| `DEFAULT`, `DEFAULT(Type)` | The default instance of the expected type (the parameter or attribute) or of the given type. |
| `Type{attribute: value, ...}` | Creates a complex type, like a struct literal of a constant. Nullable attributes and attributes with `@@default` may be omitted. |
| `function(parameter: value, ...)`, `namespace.function(...)` | Calls a namespace-level function. |
| `Type.method(parameter: value, ...)` | Calls a `@@static` method. |
| `value.method(parameter: value, ...)` | Calls a method of a value. |
| `value.attribute` | Reads an attribute of a value. |
| `"text"`, `42`, `1.5`, `true`, `false`, `null` | Literals. |
| `Enum.VALUE` (or `VALUE` where an enum is expected), `CONSTANT`, `namespace.CONSTANT` | Enum constants and constants. |
| `[value, ...]` | The elements of a `list`, a `set` or `bytes`. |

Rules:

- Arguments are always named after the parameter or attribute. Nullable parameters may be omitted. The overload of a
  call is selected by the names and the types of its arguments; exactly one overload must fit.
- A type has at most one default instance, and it is declared in the spec of the namespace that declares the type.
- Default instances must not depend on each other in a cycle through `DEFAULT`.
- Use **concrete, valid values** wherever an implementation will check them: keys, addresses, network data. Tests use
  the default instances as they are, so a key must really be a key of its algorithm.
- Prefer the way a user of the SDK would go (a factory function, an attribute of an object the user already has) over
  constructing internals.

The same block can also declare **named test values** (`values NAME: list<string> = [...]`): inputs that several tests
of the spec share, such as the text a parser must reject. They are part of the test language, see "Named test values"
in [`test-language.md`](test-language.md).

Tools use the default instances wherever they need an instance of a type — the generated tests, for example, take them
for attributes and arguments before any other way. For every type that attributes or parameters use but that cannot be
obtained through the API at all (no default instance, no concrete subtype, no factory), the validator reports the
warning `instance.missing`: the tests that need such a value cannot be generated.

### Streaming

The meta-language supports declaring methods that return an asynchronous stream of items. A stream is a pull-based async
sequence that the consumer drives at its own pace. The SDK produces items (from a network subscription, gRPC stream,
paginated query, etc.) and the consumer pulls them one at a time using the language's idiomatic async iteration construct.

#### The `@@streaming` annotation

The `@@streaming` annotation on a method declares that the method returns an asynchronous stream of items instead of a
single value. The return type specifies the element type of the stream.

```
@@streaming
TopicMessage subscribe(topicId: string)
```

The consumer iterates over the stream using the language's native async iteration pattern (e.g., `for await...of` in
TypeScript, `async for` in Python, `while let Some(x) = s.next().await` in Rust). Breaking out of the loop cancels the
stream.

`@@streaming` applies only to method declarations. It must not be combined with `@@async` — a streaming method already
implies asynchronous production of items. `@@async` is for single-value returns; `@@streaming` is for multi-value
returns.

#### Per-item error handling with `streamResult<TYPE>`

Streams use a dedicated result wrapper to separate per-item errors (non-terminal) from stream-level errors (terminal).
The `streamResult<TYPE>` data type represents a single item in the stream that is either a success value or an error:

| Data Type             | Description                                                       |
|-----------------------|-------------------------------------------------------------------|
| `streamResult<TYPE>`  | A stream item that is either a success value of TYPE or an error  |

A streaming method that may produce per-item errors uses `streamResult` as its return type:

```
@@streaming
streamResult<TopicMessage> subscribe(topicId: string)
```

Each language maps `streamResult<TYPE>` to its idiomatic result/either type:

| Language   | Mapping                                              |
|------------|------------------------------------------------------|
| Rust       | `Result<T, E>` (standard library)                    |
| Swift      | `Result<T, Error>` (standard library)                |
| Go         | `(T, error)` multiple return / `iter.Seq2[T, error]` |
| C++        | `std::expected<T, E>` (C++23) / `absl::StatusOr<T>`  |
| Java       | Sealed `StreamItem<T>` interface                     |
| TypeScript | Discriminated union `{ ok: true, value: T } \| { ok: false, error: Error }` |
| JavaScript | Plain object with `status` field                     |
| Python     | `Success[T] \| Failure` dataclass union              |

When a streaming method does **not** use `streamResult` (i.e., the return type is a plain type), all errors are
stream-level and terminal — the stream ends and the error is delivered through the language's native error mechanism
(exception, panic, etc.).

#### Error levels in streams

Streams have two distinct error levels:

1. **Per-item errors** (non-terminal) — A single item in the stream is broken (parse error, invalid data, etc.). The
   stream continues. These are expressed by yielding an error variant of `streamResult`.
2. **Stream-level errors** (terminal) — The stream itself has failed (connection lost after retries exhausted, resource
   deleted, authorization revoked). The stream ends. These are delivered through the language's native error mechanism.

Consumer code follows a consistent two-level pattern:

```
try {
    for await (item in stream) {
        if (item is error) {
            // per-item: handle, skip, or log
        } else {
            process(item.value)
        }
    }
} catch (error) {
    // stream-level: fatal, stream is over
}
```

#### Retry strategy

Retry and reconnection logic for transient failures (network interruptions, gRPC stream resets) is an SDK-internal
concern. The SDK handles reconnection transparently — the consumer's iteration loop continues without interruption.

User-facing retry configuration is expressed as parameters on the streaming method or on the object that provides the
streaming method, not as control flow around the iteration loop:

```
@@streaming
streamResult<TopicMessage> subscribe(topicId: string, @@nullable retryPolicy: RetryPolicy)
```

If the SDK exhausts its retry budget, the failure surfaces as a terminal stream-level error.

#### Completion

A stream completes when the server closes the connection. Completion is **server-driven**: when an end condition
is set on the request (such as `endTime` or `endBlockNumber`), the server enforces it and closes the stream; the
SDK propagates that closure to the consumer. The SDK does not monitor item values client-side to detect end
conditions.

When no end condition is set, the stream runs indefinitely until the consumer cancels it or a terminal error occurs.

#### Cancellation

Cancellation is implicit: when the consumer stops iterating (breaks out of the loop, the enclosing scope ends, or the
stream handle is explicitly closed/dropped), the SDK must release the underlying resources (close the gRPC stream,
unsubscribe from the topic, etc.). Each language implements this through its native resource management:

- **Rust**: Dropping the `Stream`
- **Swift**: Task cancellation / leaving the `for await` scope
- **Go**: Cancelling the `context.Context`
- **Java**: `AutoCloseable.close()` / try-with-resources
- **TypeScript/JavaScript**: `break` / `return` from the `for await` loop
- **Python**: `break` / `return` from the `async for` loop, or async context manager
- **C++**: RAII destructor

#### Streaming annotation combinations

`@@streaming` can be combined with the following annotations:

- `@@throws(error-type)` — Declares terminal stream-level errors that the stream can produce.

`@@streaming` must **not** be combined with:

- `@@async` — Streaming already implies async item production.
- `@@static` — Streams are produced by instances, not types.

#### Full example

```
namespace topics
requires {TopicId} from common

TopicSubscription {
    @@streaming
    @@throws(topic-deleted-error, authorization-error)
    streamResult<TopicMessage> subscribe(topicId: TopicId, @@nullable retryPolicy: RetryPolicy)
}

TopicMessage {
    @@immutable sequenceNumber: int64
    @@immutable payload: bytes
    @@immutable timestamp: zonedDateTime
}

RetryPolicy {
    @@immutable @@default(3) maxAttempts: int32
    @@immutable @@default("exponential") backoffStrategy: string
}
```

### Best practices and antipatterns

The following best practices and antipatterns should be followed when defining the API.

#### Prefer immutable fields and objects

Fields should be annotated with `@@immutable` by default. Mutable fields should only be introduced when there is a
clear, justified reason why the value must change after object creation. When designing a new type, start by making
every field immutable and only relax that constraint when mutability is genuinely required.

**Why immutability matters:**

- **Thread safety** – Immutable objects can be shared freely between threads without synchronization. Mutable state
  requires careful coordination (locks, concurrent collections, atomic operations) and is a common source of race
  conditions.
- **Predictability** – When an object cannot change after creation, any code that holds a reference to it can rely on
  its state staying consistent. This eliminates an entire class of bugs where state is modified unexpectedly by another
  part of the system.
- **Simpler `equals`/`hashCode`** – Immutable objects produce stable hash codes, so they can safely be used as keys in
  hash-based collections. Mutable fields in `equals`/`hashCode` can cause objects to "disappear" from sets and maps
  after mutation.
- **Easier testing and debugging** – Immutable objects are easier to reason about in tests because their state is
  fixed at construction time. There is no need to account for intermediate mutations.
- **Safe sharing and caching** – Immutable instances can be cached, reused, and returned from public APIs without
  defensive copying. Mutable objects must be copied every time they cross a trust boundary.

**Strategies for reducing mutability:**

- **Builder or factory pattern** – If an object needs many configuration values, collect them in a mutable builder and
  produce an immutable instance at the end. This avoids mutable setters on the final object.
- **Replace setters with new instances** – Instead of mutating a field in place, provide a method that returns a new
  instance with the updated value (sometimes called a "with" method, e.g., `withName(newName)`). This keeps the
  original object unchanged.
- **Separate identity from state** – If part of an object genuinely changes over time (e.g., a status), consider
  splitting the static identity (immutable) from the changing state. The changing state can live in a separate,
  narrowly scoped mutable object or be retrieved on demand rather than stored.
- **Event-driven updates** – Instead of mutating an existing object, emit a new event or message that represents the
  change. Consumers create a new state snapshot from the event rather than modifying an existing one.
- **Reconsider the lifecycle** – Sometimes mutability exists only because an object is created too early, before all its
  data is available. Deferring construction until all values are known often removes the need for mutability entirely.

When mutability is truly necessary, limit its scope: make only the specific fields that must change mutable, keep the
rest immutable, and document clearly why the mutable fields cannot be immutable.

#### Never define nullable collections

The data types `list`, `set`, and `map` must never be nullable — as a field, as a return type and as a parameter.
Absence *is* the empty collection.

Some languages (like Go) have custom semantics for the defined behavior (like `nil` in Go).
In that case the language-specific semantics should be used in the implementation.
Such special behavior must be documented in the best-practice guidelines for the specific language.

Where absence genuinely has to be distinguished from emptiness, that is a state and not a value: model it as a type
(a sum type or a wrapper), never as `null`. Wrapping the collection in a type and making *that* `@@nullable` is the
same `null` with one indirection; it is reported as `collection.nullable-wrapper` (a warning, because such a type
can be legitimate — only the nullable reference to it is the smell). The rule knows no exception — there is no suppression annotation and no
lower severity. The reasons, the rejected alternatives and the conditions under which the decision would be
revisited are recorded in
[ADR-0010](../docs/adr/0010-collections-are-never-nullable.md); change this section only by superseding that ADR.

#### Model a choice as a type, not as a set of nullable fields

When exactly one of several fields may be set, the choice is a **state**, and a state is expressed by a type. Two
nullable fields with a rule attached ("exactly one of these") leave the illegal combinations representable, and if
one of the alternatives is a collection the declaration cannot even be written — a collection is never `@@nullable`
(see above), while every `@@oneOf` arm must be.

The pattern has two shapes. Which one applies is decided by a single question: **does the API accept the variant on
its own?**

**Shape 1 — the variants are the types.** If a caller builds, passes or submits a variant as itself, the variants
*are* the choice. A `@@sealed` abstraction above them carries what they have in common:

```
@@sealed(BulkShipment, ItemizedShipment)
abstraction Shipment<$$Self extends Shipment<$$Self>> extends Request<ShipmentReceipt, $$Self> {
    @@immutable destination: string
}

// Ships goods measured by weight.
@@finalType
BulkShipment extends Shipment<BulkShipment> {
    @@immutable @@min(1) weightInGrams: int64
}

// Ships a set of individually identified items.
@@finalType
ItemizedShipment extends Shipment<ItemizedShipment> {
    @@immutable @@minSize(1) itemIds: list<string>
}
```

Each variant is complete on its own: every field is required, nothing is nullable, and `BulkShipment` cannot carry
item ids. The abstraction is what a caller uses when it does not care which variant it holds
(`Shipment<?> shipment` → `shipment.destination`), and it is what makes handling exhaustive.

**Shape 2 — the choice is a field.** If a variant never travels alone but only ever appears inside another type,
that type keeps its shared fields and the choice becomes one of them:

```
@@sealed(PercentageDiscount, CouponDiscount) abstraction Discount {}

// A discount given as a percentage of the line total.
@@finalType
PercentageDiscount extends Discount {
    @@immutable @@min(1) @@max(100) percent: int32
}

// A discount given by one or more coupon codes.
@@finalType
CouponDiscount extends Discount {
    @@immutable @@minSize(1) codes: list<string>
}

// One line of an order; a discount only ever exists as part of one.
OrderLine {
    @@immutable articleId: string
    @@immutable @@min(1) quantity: int32
    @@immutable @@nullable discount: Discount
}
```

Here the sealed abstraction has no members of its own — it exists only to say "one of these".

**`@@oneOf` keeps its place** for a choice between two or more *scalar* fields that carry no further data, where a
pair of variant types would be heavier than the thing it describes (`num` / `evmAddress` of an address,
`ipAddress` / `domainName` of an endpoint). A `list`, `set` or `map` must never be an arm of `@@oneOf`: that case is
always one of the two shapes above.

The per-language mapping follows from `@@sealed` and is spelled out in the language guides. What decides it is not
the shape above but one question a generator can answer: **does the sealed abstraction extend another generated
type?** A sum that extends nothing can be a plain union — its members resolve on every variant — while a sum that
has a supertype cannot, because neither a union nor an enum can carry one:

| | extends another type | extends nothing |
|---|---|---|
| Java | `abstract sealed class … permits`, exhaustive `switch` | `sealed interface … permits` |
| TypeScript | `interface` the variants implement, plus an `Any…` union of them | union type |
| Rust | sealed trait (public trait, private supertrait) | `enum` |
| Go | interface with an unexported marker method | interface with an unexported marker method |
| Python | union alias (an attribute of every variant resolves on it) | union alias |

The reasoning, the rejected alternatives and the worked examples are recorded in
[ADR-0011](../docs/adr/0011-model-a-choice-as-a-sealed-type.md).

#### Avoid `ANY` as a standalone type

The `ANY` type is the API equivalent of Java's `Object` or TypeScript's `unknown`/`any` — it accepts any value but
gives up all compile-time type information. It exists in the meta-language because some legitimate use cases require
it (e.g., bridges to dynamic data, generic key/value stores, callbacks that forward opaque user data), but it should
be a last resort, not a default choice.

**Why standalone `ANY` is problematic:**

- **No type safety** — Callers cannot tell what value is expected or returned. The compiler/runtime cannot catch
  type mismatches at the API boundary.
- **Pushes complexity to callers** — Every consumer must check or cast the value before using it, leading to
  boilerplate and runtime errors.
- **Documentation drift** — The actual contract lives in prose ("this returns a `String` if X, otherwise an
  `Integer`"), which is invisible to tooling and easy to get wrong.
- **Inconsistent language semantics** — Java's `Object` boxes primitives, Rust requires explicit downcasting,
  TypeScript distinguishes `any` (unsafe) from `unknown` (safe). Behavior varies more than for typed APIs.

**Prefer instead:**

- **A generic type parameter (`$$T`)** — When the caller knows the type at the call site, expose it as a generic
  parameter so the type flows through the API.
- **A concrete base type or interface** — Model the common contract explicitly (e.g., `ContractParam` instead of
  `ANY` for smart-contract arguments).
- **A sealed/tagged union via `@@oneOf`** — When the value is one of a finite set of known types, model it as a
  union so the consumer can exhaustively handle each case.
- **`bytes` plus a documented schema** — For fully opaque payloads (serialized data, blobs), `bytes` is more honest
  than `ANY` and avoids accidental coupling.

Note that this guidance applies to `ANY` used as a standalone type. `ANY` as a wildcard type argument (e.g.,
`ContractParam<ANY>`) serves a different purpose — see
[Wildcard type arguments](#wildcard-type-arguments) — and is not subject to the same warning.

When `ANY` is genuinely the right choice, document the expected shape and the conditions under which different
runtime types may appear so consumers do not have to guess.

#### Write documentation for the users of the API

The comments in an API schema and the `## Description` section of a spec are the source of the public API
documentation in every language (Javadoc, rustdoc, TSDoc, docstrings, ...). The audience of that documentation is the
**user of the SDK**, not the author of the spec. Write it so that a developer who only sees the generated or
implemented API understands what an element is, what it does, how to use it, and which constraints and errors apply.

Do not put into API documentation — neither in the spec comments nor in documentation that tooling adds:

- references to spec files, sections or line numbers, or to the meta-language itself (namespaces, annotations such as
  `@@nullable`, error identifiers such as `not-found-error`) — every language expresses these in its own terms
  (packages, nullness annotations, exception types);
- notes about the specification process: open questions, TODOs, review discussions, alternatives that were rejected.
  Open points belong in the `## Questions & Comments` section; settled design rationale belongs in the optional
  `## Design Notes` section (after `## Description` and `## Class Diagram`) or in an ADR.

A comment placed directly above (or behind) a declaration documents that declaration; a comment separated from the
next declaration by a blank line is not part of the API documentation and can be used for remarks to spec authors.

### Naming conventions

To keep the API surface consistent and predictable, use the following naming rules:

- Types (complex types, interfaces, enums): PascalCase (e.g., UserProfile, Fetchable).
- Fields and methods: lowerCamelCase (e.g., employeeNumber, fetchById).
- Enum values: UPPER_SNAKE_CASE (e.g., PENDING, COMPLETED).
- Namespace names: lowerCamelCase (e.g., transactions).
- Error identifiers (in `@@throws`): lowercase-kebab-case (e.g., not-found-error, parse-error).
- Constant names: UPPER_SNAKE_CASE (e.g., MAX_TRANSACTIONS).

### Reserved names

Some names cannot be used for attributes and methods, because they clash with members that every type inherits in a
target language. Unlike keywords (a field called `default` simply becomes `default_` in Java), such a clash cannot be
resolved by renaming without changing the API. The validator reports these names as `naming.reserved`.

| Element | Reserved names | Reason |
|---|---|---|
| Attribute of any type | `clone`, `finalize`, `getClass`, `hashCode`, `notify`, `notifyAll`, `toString`, `wait` | The accessor (`name()`) would clash with a method of `java.lang.Object`. |
| Attribute of an enum (in addition) | `describeConstable`, `getDeclaringClass`, `name`, `ordinal`, `values` | The accessor would clash with a method of `java.lang.Enum`. |
| Method of any type | `clone`, `finalize`, `getClass`, `notify`, `notifyAll`, `wait` | Final or special methods of `java.lang.Object`. |
| Method of an enum (in addition) | `compareTo`, `describeConstable`, `equals`, `getDeclaringClass`, `hashCode`, `name`, `ordinal`, `valueOf` | Final or generated methods of `java.lang.Enum` (`values()` must not be declared at all, see enums). |

Methods named `toString()`, `hashCode()` and `equals(other: ANY)` are allowed in complex types and abstractions: they
override the corresponding methods of the target language. The list grows when mappings for further languages are
added; prefer a more specific name in any case (`displayName` instead of `name`, `statusCode` instead of `code` if the
meaning is not obvious).

## Questions & Comments

