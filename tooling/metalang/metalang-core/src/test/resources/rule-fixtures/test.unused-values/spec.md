# Title

## Description

Text.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class Point {
        +x: int32
    }
```

## API Schema

```
namespace a

Point {
    @@immutable x: int32
}
```

## Default Instances for Testing

```
values NUMBERS: list<int32> = [1, 2]
```

## Testing

```tests
test "checks something" {
    assertEquals(expected: 1, actual: 1)
}
```

## Questions & Comments
