package org.hiero.sdk.v3.metalang.diagram;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.hiero.sdk.v3.metalang.ast.SchemaFile;
import org.hiero.sdk.v3.metalang.parser.SchemaParser;
import org.hiero.sdk.v3.metalang.source.SchemaSource;
import org.junit.jupiter.api.Test;

class ClassDiagramTest {

    private static Optional<String> render(final String schema) {
        final SchemaFile file = new SchemaParser().parse(new SchemaSource("spec.md", schema, 0)).ast().orElseThrow();
        return ClassDiagram.render(file);
    }

    @Test
    void shouldRenderTypesMembersAndRelations() {
        // GIVEN
        final String schema = """
                namespace shop
                requires {Base} from other

                @@sealed(Card) abstraction Payment {
                    @@immutable amount: int64
                }

                @@finalType
                Card extends Payment {
                    @@immutable @@nullable holder: string
                    @@immutable @@default([]) items: list<Item>
                }

                Item extends Base {
                    @@immutable price: Page<$$T>
                    @@nullable string describe(prefix: string, values: int32...)
                    @@static Item of(name: string)
                }

                enum Color { RED, GREEN }
                """;

        // WHEN
        final String diagram = render(schema).orElseThrow();

        // THEN
        assertThat(diagram).isEqualTo("""
                classDiagram
                    %% Generated from the API schema by 'metalang diagrams'. Do not edit.
                    direction TB

                    class Payment {
                        <<sealed>>
                        +amount: int64
                    }

                    class Card {
                        +holder: string?
                        +items: list~Item~
                    }

                    class Item {
                        +price: Page~T~
                        +describe(prefix: string, values: int32...) string?
                        +of(name: string) Item$
                    }

                    class Color {
                        <<enumeration>>
                        RED
                        GREEN
                    }

                    Payment <|-- Card
                    Base <|-- Item
                    Card --> Item : items
                """);
    }

    @Test
    void shouldRenderTypeParametersAndAbstractions() {
        // WHEN
        final String diagram = render("""
                namespace a
                abstraction Page<$$T> {
                    @@immutable data: list<$$T>
                    @@immutable map: map<string, ANY>
                }
                Empty {}
                """).orElseThrow();

        // THEN
        assertThat(diagram).contains("""
                    class Page~T~ {
                        <<abstraction>>
                        +data: list~T~
                        +map: map~string, ANY~
                    }
                """).contains("    class Empty\n");
    }

    @Test
    void shouldShortenLongEnums() {
        // GIVEN
        final StringBuilder values = new StringBuilder();
        for (int i = 0; i < ClassDiagram.MAX_ENUM_VALUES + 3; i++) {
            values.append(i == 0 ? "" : ", ").append("V").append(i);
        }

        // WHEN
        final String diagram = render("namespace a\nenum Big { " + values + " }\n").orElseThrow();

        // THEN
        assertThat(diagram).contains("V11\n").doesNotContain("V12\n").contains("... 3 more\n");
    }

    @Test
    void shouldRenderNothingWithoutTypes() {
        // WHEN / THEN
        assertThat(render("namespace a\nconstant MAX: int32 = 1\n")).isEmpty();
    }
}
