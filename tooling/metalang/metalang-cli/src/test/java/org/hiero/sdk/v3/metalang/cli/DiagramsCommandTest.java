package org.hiero.sdk.v3.metalang.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Tests of {@code metalang diagrams}. */
class DiagramsCommandTest {

    private static final String SPEC = """
            # T

            ## Description

            Text.

            ## API Schema

            ```
            namespace a
            Point { @@immutable x: int32 }
            ```

            ## Testing

            ## Questions & Comments
            """;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();
    private final MetaLangCli cli = new MetaLangCli(new PrintStream(out, true, StandardCharsets.UTF_8),
            new PrintStream(err, true, StandardCharsets.UTF_8));

    @TempDir
    Path temp;

    @Test
    void shouldWriteTheDiagramsAndLeaveOtherFilesAlone() throws Exception {
        // GIVEN a spec, a document without schema and a file that is not UTF-8
        final Path spec = temp.resolve("spec.md");
        Files.writeString(spec, SPEC, StandardCharsets.UTF_8);
        final Path readme = temp.resolve("readme.md");
        Files.writeString(readme, "# Readme\n", StandardCharsets.UTF_8);
        Files.write(temp.resolve("latin1.md"), new byte[] {(byte) 0xE4, '\n'});

        // WHEN
        final int exit = cli.run("diagrams", temp.toString());

        // THEN
        assertThat(exit).isEqualTo(MetaLangCli.EXIT_OK);
        assertThat(Files.readString(spec, StandardCharsets.UTF_8)).contains("## Class Diagram\n\n```mermaid\n")
                .contains("+x: int32");
        assertThat(Files.readString(readme, StandardCharsets.UTF_8)).isEqualTo("# Readme\n");
        assertThat(out.toString(StandardCharsets.UTF_8)).contains("1 of 1 spec(s) updated");
        assertThat(err.toString(StandardCharsets.UTF_8)).contains("not valid UTF-8");
        out.reset();

        // WHEN run again on the single file
        cli.run("diagrams", spec.toString());

        // THEN nothing changes
        assertThat(out.toString(StandardCharsets.UTF_8)).contains("0 of 1 spec(s) updated");
        assertThat(cli.run("validate", spec.toString())).isEqualTo(MetaLangCli.EXIT_OK);
    }

    @Test
    void shouldRejectWrongArguments() {
        // WHEN / THEN
        assertThat(cli.run("diagrams")).isEqualTo(MetaLangCli.EXIT_USAGE);
        assertThat(cli.run("diagrams", "--check", temp.toString())).isEqualTo(MetaLangCli.EXIT_USAGE);
        assertThat(cli.run("diagrams", temp.resolve("missing").toString())).isEqualTo(MetaLangCli.EXIT_USAGE);
    }
}
