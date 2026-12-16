package org.hiero.sdk.v3.metalang;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.hiero.sdk.v3.metalang.ast.SchemaFile;
import org.hiero.sdk.v3.metalang.ast.TestCase;
import org.hiero.sdk.v3.metalang.diagram.ClassDiagram;
import org.hiero.sdk.v3.metalang.diagnostic.Diagnostic;
import org.hiero.sdk.v3.metalang.diagnostic.DiagnosticCollector;
import org.hiero.sdk.v3.metalang.diagnostic.Rule;
import org.hiero.sdk.v3.metalang.diagnostic.SourceLocation;
import org.hiero.sdk.v3.metalang.parser.ParseResult;
import org.hiero.sdk.v3.metalang.parser.SchemaParser;
import org.hiero.sdk.v3.metalang.semantic.SpecModel;
import org.hiero.sdk.v3.metalang.source.ClassDiagramSection;
import org.hiero.sdk.v3.metalang.source.ClassDiagramWriter;
import org.hiero.sdk.v3.metalang.source.ExtractionResult;
import org.hiero.sdk.v3.metalang.source.MarkdownSchemaExtractor;
import org.hiero.sdk.v3.metalang.source.SchemaSource;
import org.hiero.sdk.v3.metalang.validation.Validator;

/**
 * Entry point of the meta-language tooling: runs extraction, parsing, model building and validation.
 */
public final class MetaLang {

    private final MarkdownSchemaExtractor extractor = new MarkdownSchemaExtractor();
    private final SchemaParser parser = new SchemaParser();
    private final Validator validator = new Validator();

    /**
     * Validates all Markdown files below a directory (or a single Markdown file). File names in the
     * report are relative to {@code root} (with {@code /} as separator), so reports do not depend on
     * the working directory.
     *
     * @param root a directory or a single {@code .md} file
     * @return the report
     */
    public ValidationReport validate(final Path root) {
        Objects.requireNonNull(root, "root must not be null");
        final SortedMap<String, String> documents = new TreeMap<>();
        final DiagnosticCollector readErrors = new DiagnosticCollector();
        try {
            final List<Path> files;
            if (Files.isDirectory(root)) {
                try (Stream<Path> walk = Files.walk(root)) {
                    files = walk.filter(p -> p.toString().endsWith(".md")).filter(Files::isRegularFile).toList();
                }
            } else {
                files = List.of(root);
            }
            for (final Path file : files) {
                final String name = Files.isDirectory(root)
                        ? root.relativize(file).toString().replace('\\', '/')
                        : root.getFileName().toString();
                try {
                    documents.put(name, decodeUtf8(Files.readAllBytes(file)));
                } catch (final CharacterCodingException e) {
                    readErrors.report(Rule.DOC_INVALID_ENCODING, "File is not valid UTF-8; it is skipped",
                            new SourceLocation(name, 1, 1));
                }
            }
        } catch (final IOException e) {
            throw new UncheckedIOException("Cannot read specs from " + root, e);
        }
        return validate(documents, readErrors.sorted());
    }

    /**
     * Strict UTF-8 decoding (malformed input is an error, not silently replaced). A leading byte order mark is
     * removed.
     */
    private static String decodeUtf8(final byte[] bytes) throws CharacterCodingException {
        final String text = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString();
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    /**
     * Validates the given Markdown documents.
     *
     * @param markdownByFile Markdown content keyed by file name
     * @return the report
     */
    public ValidationReport validate(final Map<String, String> markdownByFile) {
        return validate(markdownByFile, List.of());
    }

    private ValidationReport validate(final Map<String, String> markdownByFile, final List<Diagnostic> readErrors) {
        Objects.requireNonNull(markdownByFile, "markdownByFile must not be null");
        final DiagnosticCollector diagnostics = new DiagnosticCollector();
        diagnostics.addAll(readErrors);
        final List<SchemaFile> schemas = new ArrayList<>();
        int specCount = 0;
        for (final Map.Entry<String, String> entry : new TreeMap<>(markdownByFile).entrySet()) {
            final ExtractionResult extraction = extractor.extract(entry.getKey(), entry.getValue());
            diagnostics.addAll(extraction.diagnostics());
            if (extraction.source() == null) {
                continue;
            }
            specCount++;
            final ParseResult parsed = parser.parse(extraction.source());
            diagnostics.addAll(parsed.diagnostics());
            SchemaFile schema = parsed.ast().orElse(null);
            if (extraction.instances() != null) {
                final SchemaParser.InstancesResult instances = parser.parseInstances(extraction.instances());
                diagnostics.addAll(instances.diagnostics());
                schema = schema == null ? null : schema.withInstances(instances.instances(), instances.values());
            }
            final List<TestCase> tests = new ArrayList<>();
            for (final SchemaSource block : extraction.tests()) {
                final SchemaParser.TestsResult parsedTests = parser.parseTests(block);
                diagnostics.addAll(parsedTests.diagnostics());
                tests.addAll(parsedTests.tests());
            }
            schema = schema == null ? null : schema.withTests(tests).withRules(extraction.rules());
            if (schema != null) {
                schemas.add(schema);
                checkClassDiagram(entry.getKey(), schema, extraction, diagnostics);
            }
        }
        final SpecModel model = SpecModel.of(schemas);
        diagnostics.addAll(validator.validate(model));
        return new ValidationReport(model, diagnostics.sorted(), specCount);
    }

    /**
     * Returns the Markdown of a spec file with its "## Class Diagram" section generated from its API schema: inserted
     * after "## Description" if missing, replaced if present, removed if the spec declares no type.
     *
     * @param file     the file name, used for the parse
     * @param markdown the Markdown of the file
     * @return the updated Markdown, or empty if the file is no spec or its schema cannot be parsed
     */
    public Optional<String> withClassDiagram(final String file, final String markdown) {
        Objects.requireNonNull(file, "file must not be null");
        Objects.requireNonNull(markdown, "markdown must not be null");
        final ExtractionResult extraction = extractor.extract(file, markdown);
        if (extraction.source() == null) {
            return Optional.empty();
        }
        final ParseResult parsed = parser.parse(extraction.source());
        return parsed.ast().map(schema -> ClassDiagramWriter.apply(markdown, ClassDiagram.render(schema)));
    }

    /**
     * Compares the "## Class Diagram" section with the diagram rendered from the schema: a file that declares types
     * needs the section with exactly the rendered diagram; a file without types needs none.
     */
    private static void checkClassDiagram(final String file, final SchemaFile schema, final ExtractionResult extraction,
                                          final DiagnosticCollector diagnostics) {
        final String expected = ClassDiagram.render(schema).orElse(null);
        final ClassDiagramSection section = extraction.classDiagramSection().orElse(null);
        if (expected == null) {
            if (section != null) {
                diagnostics.report(Rule.DOC_CLASS_DIAGRAM, "The spec declares no type; remove the '## "
                        + MarkdownSchemaExtractor.CLASS_DIAGRAM + "' section",
                        new SourceLocation(file, section.sectionLine(), 1));
            }
            return;
        }
        if (section == null) {
            diagnostics.report(Rule.DOC_CLASS_DIAGRAM, "Section '## " + MarkdownSchemaExtractor.CLASS_DIAGRAM
                    + "' is missing; generate it with 'metalang diagrams'", new SourceLocation(file, 1, 1));
        } else if (section.mermaid() == null || !normalize(section.mermaid()).equals(normalize(expected))) {
            diagnostics.report(Rule.DOC_CLASS_DIAGRAM, "The class diagram does not match the API schema; regenerate "
                    + "it with 'metalang diagrams'", new SourceLocation(file, section.sectionLine(), 1));
        }
    }

    private static String normalize(final String text) {
        return text.lines().map(String::stripTrailing).collect(Collectors.joining("\n")).strip();
    }
}
