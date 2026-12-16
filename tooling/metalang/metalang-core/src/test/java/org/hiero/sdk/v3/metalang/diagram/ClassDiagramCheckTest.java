package org.hiero.sdk.v3.metalang.diagram;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.hiero.sdk.v3.metalang.MetaLang;
import org.hiero.sdk.v3.metalang.TestSpecs;
import org.hiero.sdk.v3.metalang.diagnostic.Diagnostic;
import org.hiero.sdk.v3.metalang.diagnostic.Rule;
import org.junit.jupiter.api.Test;

/** The check {@code doc.class-diagram} and {@link MetaLang#withClassDiagram(String, String)}. */
class ClassDiagramCheckTest {

    private static final String SCHEMA = "namespace a\nPoint { @@immutable x: int32 }\n";

    private static List<Diagnostic> findings(final String markdown) {
        return new MetaLang().validate(Map.of("spec.md", markdown)).diagnostics().stream()
                .filter(d -> d.ruleId().equals(Rule.DOC_CLASS_DIAGRAM.id())).toList();
    }

    private static String withoutDiagram(final String schema) {
        return "# T\n\n## Description\n\nText.\n\n## API Schema\n\n```\n" + schema + "```\n\n## Testing\n\n"
                + "## Questions & Comments\n";
    }

    @Test
    void shouldAcceptTheGeneratedDiagram() {
        // WHEN / THEN
        assertThat(findings(TestSpecs.markdown(SCHEMA))).isEmpty();
    }

    @Test
    void shouldReportAMissingDiagram() {
        // WHEN
        final List<Diagnostic> findings = findings(withoutDiagram(SCHEMA));

        // THEN
        assertThat(findings).singleElement().satisfies(d -> assertThat(d.message()).contains("is missing"));
    }

    @Test
    void shouldReportAnOutdatedDiagram() {
        // GIVEN the diagram of an older schema
        final String markdown = TestSpecs.markdown(SCHEMA).replace("Point { @@immutable x: int32 }",
                "Point { @@immutable x: int32\n @@immutable y: int32 }");

        // WHEN / THEN
        assertThat(findings(markdown)).singleElement()
                .satisfies(d -> assertThat(d.message()).contains("does not match"));
    }

    @Test
    void shouldReportASectionWithoutMermaidBlock() {
        // GIVEN
        final String markdown = withoutDiagram(SCHEMA).replace("## API Schema", "## Class Diagram\n\nNo block.\n\n"
                + "## API Schema");

        // WHEN / THEN
        assertThat(findings(markdown)).hasSize(1);
    }

    @Test
    void shouldReportADiagramOfASpecWithoutTypes() {
        // GIVEN
        final String markdown = withoutDiagram("namespace a\nconstant MAX: int32 = 1\n")
                .replace("## API Schema", "## Class Diagram\n\n```mermaid\nclassDiagram\n```\n\n## API Schema");

        // WHEN / THEN
        assertThat(findings(markdown)).singleElement()
                .satisfies(d -> assertThat(d.message()).contains("declares no type"));
        assertThat(findings(withoutDiagram("namespace a\nconstant MAX: int32 = 1\n"))).isEmpty();
    }

    @Test
    void shouldWriteTheDiagramIntoASpec() {
        // WHEN
        final String updated = new MetaLang().withClassDiagram("spec.md", withoutDiagram(SCHEMA)).orElseThrow();

        // THEN
        assertThat(updated).contains("## Class Diagram\n\n```mermaid\nclassDiagram\n").contains("+x: int32");
        assertThat(findings(updated)).isEmpty();
        assertThat(new MetaLang().withClassDiagram("spec.md", "# Not a spec\n")).isEmpty();
        assertThat(new MetaLang().withClassDiagram("spec.md", withoutDiagram("namespace a\nX {"))).isEmpty();
    }
}
