package org.hiero.sdk.v3.metalang.source;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class ClassDiagramWriterTest {

    private static final String DIAGRAM = "classDiagram\n    class A\n";

    @Test
    void shouldInsertTheSectionAfterTheDescription() {
        // GIVEN
        final String markdown = "# T\n\n## Description\n\nText.\n\n## API Schema\n\n```\nnamespace a\n```\n";

        // WHEN
        final String result = ClassDiagramWriter.apply(markdown, Optional.of(DIAGRAM));

        // THEN
        assertThat(result).isEqualTo("# T\n\n## Description\n\nText.\n\n## Class Diagram\n\n```mermaid\nclassDiagram\n"
                + "    class A\n```\n\n## API Schema\n\n```\nnamespace a\n```\n");
    }

    @Test
    void shouldReplaceAnExistingSectionAndKeepTheRest() {
        // GIVEN
        final String markdown = "# T\n\n## Description\n\nText.\n\n## Class Diagram\n\n```mermaid\nold\n```\n\nnote\n\n"
                + "## API Schema\n\n```\nnamespace a\n```\n";

        // WHEN
        final String result = ClassDiagramWriter.apply(markdown, Optional.of(DIAGRAM));

        // THEN
        assertThat(result).isEqualTo("# T\n\n## Description\n\nText.\n\n## Class Diagram\n\n```mermaid\nclassDiagram\n"
                + "    class A\n```\n\n## API Schema\n\n```\nnamespace a\n```\n");
        assertThat(ClassDiagramWriter.apply(result, Optional.of(DIAGRAM))).isSameAs(result);
    }

    @Test
    void shouldRemoveTheSectionWithoutADiagram() {
        // GIVEN
        final String markdown = "# T\n\n## Description\n\n## Class Diagram\n\n```mermaid\nold\n```\n\n## API Schema\n";

        // WHEN / THEN
        assertThat(ClassDiagramWriter.apply(markdown, Optional.empty()))
                .isEqualTo("# T\n\n## Description\n\n## API Schema\n");
        assertThat(ClassDiagramWriter.apply("# T\n", Optional.empty())).isEqualTo("# T\n");
    }

    @Test
    void shouldIgnoreHeadingsInCodeBlocksAndAppendWithoutFollowingSection() {
        // GIVEN a heading inside a fence is no section, and no section follows the description
        final String markdown = "# T\n\n## Description\n\n```\n## Class Diagram\n```\n";

        // WHEN
        final String result = ClassDiagramWriter.apply(markdown, Optional.of(DIAGRAM));

        // THEN
        assertThat(result).isEqualTo("# T\n\n## Description\n\n```\n## Class Diagram\n```\n## Class Diagram\n\n"
                + "```mermaid\nclassDiagram\n    class A\n```\n\n");
    }

    @Test
    void shouldInsertBeforeTheFirstSectionWithoutDescription() {
        // WHEN
        final String result = ClassDiagramWriter.apply("# T\n\n## API Schema\n", Optional.of(DIAGRAM));

        // THEN
        assertThat(result).startsWith("# T\n\n## Class Diagram\n\n```mermaid\n").endsWith("```\n\n## API Schema\n");
    }
}
