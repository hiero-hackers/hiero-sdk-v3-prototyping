# Title

## Description

Text.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class Signer {
        <<abstraction>>
        +sign(data: bytes) bytes
    }

    class Client {
        +signer: Signer
    }

    Client --> Signer : signer
```

## API Schema

```
namespace a
// signs with a key that is not held in memory
abstraction Signer { bytes sign(data: bytes) }
Client { @@immutable signer: Signer }
```

## Testing

Nothing.

## Questions & Comments
