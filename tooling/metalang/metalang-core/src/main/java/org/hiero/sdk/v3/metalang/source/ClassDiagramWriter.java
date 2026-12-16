package org.hiero.sdk.v3.metalang.source;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writes the generated "## Class Diagram" section into the Markdown of a spec file.
 *
 * <p>The section is generated as a whole: its content is replaced by the diagram, and it is removed when the spec
 * declares no type. A missing section is inserted after "## Description" — before the level-2 heading that follows
 * it — or, without a description, before the first level-2 heading. Everything else of the document is kept byte for
 * byte.
 */
public final class ClassDiagramWriter {

    private static final Pattern FENCE_OPEN = Pattern.compile("^ {0,3}(`{3,}|~{3,}).*$");
    private static final Pattern HEADING_2 = Pattern.compile("^ {0,3}## +(.*?)(?: +#+)? *$");

    private record Heading(String text, int index) {
    }

    private ClassDiagramWriter() {
    }

    /**
     * Returns the Markdown with the class diagram section set to the given diagram.
     *
     * @param markdown the Markdown of the spec file
     * @param diagram  the rendered diagram ({@code classDiagram ...}), or empty to remove the section
     * @return the updated Markdown; equal to the input if nothing changes
     */
    public static String apply(final String markdown, final Optional<String> diagram) {
        Objects.requireNonNull(markdown, "markdown must not be null");
        Objects.requireNonNull(diagram, "diagram must not be null");
        final List<String> lines = new ArrayList<>(markdown.lines().toList());
        final List<Heading> headings = headings(lines);
        final int existing = indexOf(headings, MarkdownSchemaExtractor.CLASS_DIAGRAM);
        if (existing >= 0) {
            final int start = headings.get(existing).index();
            final int end = existing + 1 < headings.size() ? headings.get(existing + 1).index() : lines.size();
            final List<String> replacement = diagram.map(ClassDiagramWriter::section).orElse(List.of());
            lines.subList(start, end).clear();
            lines.addAll(start, replacement);
        } else if (diagram.isPresent()) {
            final int description = indexOf(headings, MarkdownSchemaExtractor.DESCRIPTION);
            final int next = description >= 0 ? description + 1 : 0;
            final int at = next < headings.size() ? headings.get(next).index() : lines.size();
            lines.addAll(at, section(diagram.get()));
        } else {
            return markdown;
        }
        final String result = String.join("\n", lines) + (markdown.endsWith("\n") ? "\n" : "");
        return result.equals(markdown) ? markdown : result;
    }

    private static List<String> section(final String diagram) {
        final List<String> section = new ArrayList<>();
        section.add("## " + MarkdownSchemaExtractor.CLASS_DIAGRAM);
        section.add("");
        section.add("```" + MarkdownSchemaExtractor.MERMAID_INFO);
        section.addAll(diagram.lines().toList());
        section.add("```");
        section.add("");
        return section;
    }

    private static int indexOf(final List<Heading> headings, final String text) {
        for (int i = 0; i < headings.size(); i++) {
            if (headings.get(i).text().equals(text)) {
                return i;
            }
        }
        return -1;
    }

    /** The level-2 headings outside of fenced code blocks, with their 0-based line index. */
    private static List<Heading> headings(final List<String> lines) {
        final List<Heading> headings = new ArrayList<>();
        String fence = null;
        for (int i = 0; i < lines.size(); i++) {
            final String line = lines.get(i);
            if (fence == null) {
                final Matcher opening = FENCE_OPEN.matcher(line);
                final Matcher heading = HEADING_2.matcher(line);
                if (opening.matches()) {
                    fence = opening.group(1);
                } else if (heading.matches()) {
                    headings.add(new Heading(heading.group(1).strip(), i));
                }
            } else if (closes(line, fence)) {
                fence = null;
            }
        }
        return headings;
    }

    private static boolean closes(final String line, final String fence) {
        final String stripped = line.replaceFirst("^ {0,3}", "");
        int length = 0;
        while (length < stripped.length() && stripped.charAt(length) == fence.charAt(0)) {
            length++;
        }
        return length >= fence.length() && stripped.substring(length).isBlank();
    }
}
