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
        +label: string?
        +parse(text: string) Point$
    }
```

## API Schema

```
namespace a

Point {
    @@immutable x: int32
    @@immutable @@nullable label: string

    @@throws(illegal-format) @@static Point parse(text: string)
}
```

## Testing

```tests
test "a number too large" {
    assertEquals(expected: 1, actual: Point{x: 3000000000}.x)
}
```

## Questions & Comments
