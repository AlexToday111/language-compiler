package io.github.alextoday111.projectd.cli;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.*;

class DocumentationExamplesTest {
    @TempDir Path directory;

    static Stream<Arguments> snippets() throws IOException {
        List<Arguments> cases = new ArrayList<>();
        collect(cases, "README.md", List.of("14\n"));
        collect(cases, "docs/language-reference.md", List.of(
                "none 3 3\nhello\ntrue\n",
                "11 16\ntrue true true\nfalse\n-11 false\n",
                "true true true true\ntrue\n",
                "10 updated 40\n10\nupdated\ntrue\n40\n",
                "D 11 3\nProject D 12\n",
                "7 2\n10 20\n",
                "passed\ngood\n",
                "2\n1\n2\n3\n10\n20\nrepeat\nrepeat\nfield\nfield\nonce\n",
                "25 20 120\n",
                "7\n16\n",
                "12 15 101\n"));
        return cases.stream();
    }

    private static void collect(List<Arguments> cases, String file, List<String> expected) throws IOException {
        Matcher matcher = Pattern.compile("(?m)^```d\\r?\\n([\\s\\S]*?)^```\\s*$")
                .matcher(Files.readString(Path.of(file), StandardCharsets.UTF_8));
        int index = 0;
        while (matcher.find()) {
            assertTrue(index < expected.size(), "Add expected output for the new snippet in " + file);
            cases.add(Arguments.of(file + " snippet " + (index + 1), matcher.group(1), expected.get(index++)));
        }
        assertEquals(expected.size(), index, "Documentation snippets changed in " + file);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("snippets")
    void documentationProgramsHaveTheirExpectedOutputInBothModes(String label, String source, String expected)
            throws IOException {
        Path file = Files.writeString(directory.resolve("snippet.d"), source, StandardCharsets.UTF_8);
        for (String mode : List.of("", "--optimize")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(), err = new ByteArrayOutputStream();
            assertEquals(0, Main.run(MainTest.args(mode, file.toString()),
                    new PrintStream(out, true, StandardCharsets.UTF_8),
                    new PrintStream(err, true, StandardCharsets.UTF_8)), label + ": " + err.toString(StandardCharsets.UTF_8));
            assertEquals("", err.toString(StandardCharsets.UTF_8));
            assertEquals(expected, out.toString(StandardCharsets.UTF_8).replace("\r\n", "\n"), label);
        }
    }
}
