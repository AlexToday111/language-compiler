package io.github.alextoday111.projectd.cli;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.*;

class MainTest {
    @TempDir Path directory;

    static Stream<Arguments> invalidArguments() {
        return Stream.of(new String[0], new String[]{"--tokens"}, new String[]{"--ast"},
                new String[]{"--check"}, new String[]{"--optimize"}, new String[]{"--compare"},
                new String[]{"--unknown"}, new String[]{"--unknown", "input.d"},
                new String[]{"--help", "input.d"}, new String[]{"one.d", "two.d"},
                new String[]{"--ast", "--check", "input.d"}, new String[]{"--ast", "--optimize"},
                new String[]{"input.d", "--check"}, new String[]{"-x"}, new String[]{""})
                .map(args -> Arguments.of((Object) args));
    }

    @ParameterizedTest
    @MethodSource("invalidArguments")
    void rejectsInvalidArgumentsBeforeReadingFiles(String[] args) {
        String[] streams = invoke(2, args);
        assertEquals("", streams[0]);
        assertTrue(streams[1].contains("Usage:"));
    }

    @Test
    void helpSucceedsWithoutAFile() {
        String[] streams = invoke(0, "--help");
        for (String flag : List.of("--tokens", "--ast", "--check", "--optimize", "--compare", "--help"))
            assertTrue(streams[0].contains(flag));
        assertEquals("", streams[1]);
    }

    @Test
    void reportsIoFailuresConsistentlyAcrossModes() {
        for (String mode : List.of("", "--tokens", "--ast", "--check", "--compare", "--optimize")) {
            for (String file : List.of(directory.resolve("missing.d").toString(), "bad\u0000path.d")) {
                String[] streams = invoke(3, args(mode, file));
                assertEquals("", streams[0]);
                assertTrue(streams[1].contains("Cannot read"));
            }
        }
    }

    @Test
    void presentationAstPreservesPrecedenceAndFoldsToEleven() throws Exception {
        String file = "examples/demo/pipeline.d";
        assertEquals("var x := 5 + 3 * 2\nprint x\n", Files.readString(Path.of(file)));
        String original = invoke(0, "--ast", file)[0];
        assertTrue(original.contains("BinaryExpression: +\n"
                + "│       ├── IntegerLiteral: 5\n"
                + "│       └── BinaryExpression: *\n"
                + "│           ├── IntegerLiteral: 3\n"
                + "│           └── IntegerLiteral: 2\n"), original);
        String comparison = invoke(0, "--compare", file)[0];
        assertTrue(comparison.startsWith("Original AST:\n" + original + "Optimized AST:\n"));
        String optimized = comparison.split("Optimized AST:\n", 2)[1];
        assertTrue(optimized.contains("IntegerLiteral: 11"));
        assertFalse(optimized.contains("BinaryExpression"));
    }

    static String[] args(String mode, String file) {
        return mode.isEmpty() ? new String[]{file} : new String[]{mode, file};
    }

    private static String[] invoke(int expectedCode, String... args) {
        ByteArrayOutputStream output = new ByteArrayOutputStream(), errors = new ByteArrayOutputStream();
        int code = Main.run(args, new PrintStream(output, true, StandardCharsets.UTF_8),
                new PrintStream(errors, true, StandardCharsets.UTF_8));
        String err = errors.toString(StandardCharsets.UTF_8);
        assertEquals(expectedCode, code, err);
        assertFalse(err.contains("\tat "), err);
        if (code == 0) assertEquals("", err);
        return new String[]{output.toString(StandardCharsets.UTF_8).replace("\r\n", "\n"), err};
    }
}
