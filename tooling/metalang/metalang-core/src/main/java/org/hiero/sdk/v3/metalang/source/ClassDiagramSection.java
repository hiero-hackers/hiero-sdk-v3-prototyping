package org.hiero.sdk.v3.metalang.source;

import org.jspecify.annotations.Nullable;

/**
 * The "## Class Diagram" section of a spec file.
 *
 * @param sectionLine 1-based line of the section heading
 * @param mermaid     the content of the first {@code mermaid} code block of the section, or {@code null} if it has
 *                    none
 */
public record ClassDiagramSection(int sectionLine, @Nullable String mermaid) {
}
