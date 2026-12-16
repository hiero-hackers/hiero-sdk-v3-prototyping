# Shop

## Description

Small spec that uses every element of the linked model.

## Class Diagram

```mermaid
classDiagram
    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
    direction TB

    class Entity~Id~ {
        <<abstraction>>
        +id: Id?
        +sameAs(other: Entity~O~) bool
    }

    class Product {
        +id: int64
        +name: string
        +price: Money
        +related(limit: int32) list~Product~
    }

    class Coded {
        <<abstraction>>
        +code: int8
    }

    class Priced {
        <<abstraction>>
        +price: Money
        +gross(taxRate: double) Money
    }

    class Labelled~Self~ {
        <<abstraction>>
        +label: string?
    }

    class Shape {
        <<sealed>>
        +size: int32?
        +unit() Shape$
    }

    class Circle {
        +size: int32
    }

    class Square

    class Category {
        <<enumeration>>
        FOOD
        OTHER
        LEGACY
        MISC
        +isFood() bool
        +byCode(code: int8) Category$
    }

    class Flag {
        <<enumeration>>
        ON
        OFF
    }

    class Address {
        +street: string
        +zip: string?
        +website: string?
        +map: string
    }

    class Cart~Item~ {
        +items: list~Item~
        +coupons: set~string~
        +notes: map~string, string~
        +quantity: int32
        +discount: int32?
        +legacy: bool
        +category: Category
        +total: Money
        +sum() Money
        +empty() Cart~string~$
    }

    class Attachment {
        +content: bytes
        +checksum: bytes?
        +weight: double
        +count: int32?
    }

    class Hash {
        +value: bytes
        +toString() string
    }

    class Counter {
        +value: int32
    }

    class Printer {
        +print() void
    }

    class Base {
        +a: int32
    }

    class Derived {
        +b: int32
    }

    class Listing {
        +entity: Entity~string~
    }

    Entity <|-- Product
    Shape <|-- Circle
    Shape <|-- Square
    Priced <|-- Square
    Coded <|-- Category
    Base <|-- Derived
    Cart --> Category : category
    Listing --> Entity : entity
```

## API Schema

```
namespace shop
requires {Money} from shop.money

// Something with an id.
abstraction Entity<$$Id> {
    @@immutable @@nullable id: $$Id
    @@finalMethod bool sameAs<$$O>(other: Entity<$$O>)
}

// A product.
@@finalType
Product extends Entity<int64> {
    @@immutable @@override id: int64
    @@immutable @@maxLength(40) name: string
    @@immutable price: Money
    @@async @@throws(not-found-error) @@hip("869") list<Product> related(@@min(1) @@hip("1046") limit: int32)
}

// Something with a numeric code.
abstraction Coded {
    @@immutable code: int8
}

// Something with a price.
@@hip("869")
abstraction Priced {
    @@immutable price: Money

    // Total including tax.
    @@throws(pricing-error, timeout-error) Money gross(@@min(0) taxRate: double)
}

// Something with a label that can change.
abstraction Labelled<$$Self extends Labelled<$$Self>> {
    @@nullable label: string   // the label, if any
}

// A shape; the set of shapes is closed.
@@sealed(Circle, Square)
abstraction Shape {
    @@immutable @@nullable size: int32

    @@static Shape unit()
}

// A circle always has a size.
Circle extends Shape {
    @@immutable @@override size: int32
}

// A square with a price.
Square extends Shape, Priced {
}

// A product category.
@@hip("17")
enum Category(code: int8, @@nullable label: string) extends Coded {
    FOOD(1, "Food") // things to eat
    OTHER(2, null)
    @@deprecated LEGACY(3, "Legacy \"old\"")
    // The former catch-all category.
    //
    // Deprecated because it was never assigned; use `OTHER` instead.
    @@deprecated MISC(4, "Misc")

    // Whether this category is about food.
    bool isFood()

    @@static @@throws(not-found-error) Category byCode(code: int8)
}

enum Flag(default: bool) {
    ON(true)
    OFF(false)
}

// A postal address.
Address {
    @@immutable @@minLength(1) @@maxLength(80) street: string   // street and house number
    @@immutable @@nullable @@pattern("^[0-9]{5}$") zip: string
    @@immutable @@nullable @@urlPattern website: string
    @@immutable @@urlPattern map: string
}

// A shopping cart.
Cart<$$Item> {
    // the items in the cart;
    // never more than 100
    @@immutable @@minSize(1) @@maxSize(100) items: list<$$Item>
    @@immutable @@default([]) @@hip("540") coupons: set<string>
    @@immutable notes: map<string, string>
    @@immutable @@default(1) @@min(1) @@max(10) quantity: int32
    @@immutable @@nullable @@min(0) discount: int32
    @@immutable @@deprecated legacy: bool
    @@immutable category: Category
    @@immutable total: Money

    // Total price of the cart.
    Money sum()

    @@static Cart<string> empty()
}

// A file attachment.
Attachment {
    @@immutable @@minSize(1) content: bytes
    @@immutable @@nullable checksum: bytes
    @@immutable weight: double
    @@immutable @@nullable count: int32
}

// A hash; prints itself.
Hash {
    @@immutable value: bytes

    // Hex representation.
    string toString()
}

// Not a record: the attribute is mutable.
Counter {
    @@hip("1046") value: int32
}

// Not a record: no attributes.
Printer {
    void print()
}

// Neither a record nor its subtype: records cannot be extended.
Base {
    @@immutable a: int32
}

Derived extends Base {
    @@immutable b: int32
}

// Deferred: refers to an abstraction.
Listing {
    @@immutable entity: Entity<string>
}

@@hip("540")
constant MAX_PRODUCTS: int32 = 1_000

@@static @@hip("869") Product create(@@hip("1046") name: string, tags: string...)
```

## Testing

Nothing to test.

## Questions & Comments
