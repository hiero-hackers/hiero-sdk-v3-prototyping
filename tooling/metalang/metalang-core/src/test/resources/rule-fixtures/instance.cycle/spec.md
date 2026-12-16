# Title

## Description

Text.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class A {
        +b: B
    }

    class B {
        +a: A
    }

    A --> B : b
    B --> A : a
```

## API Schema

```
namespace a
A { @@immutable b: B }
B { @@immutable a: A }
```

## Default Instances for Testing

```
instance A = A{b: DEFAULT}
instance B = B{a: DEFAULT}
```

## Testing

Nothing.

## Questions & Comments
