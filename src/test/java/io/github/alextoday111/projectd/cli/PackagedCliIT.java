package io.github.alextoday111.projectd.cli;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

/** Runs after packaging during mvn verify, using the actual manifest entry point. */
class PackagedCliIT {
    @TempDir Path directory;

    static Stream<Arguments> programs() {
        return Stream.of(
                Arguments.of("examples/demo/pipeline.d", "11\n"),
                Arguments.of("examples/demo/example.d", "4\n9\n16\n"),
                Arguments.of("examples/valid/basic/arithmetic.d", "11\n16\n3 3.5\n"),
                Arguments.of("examples/valid/basic/variables.d", "none true\n42 true\nProject D true\n"),
                Arguments.of("examples/valid/basic/conditions.d", "pass\nexcellent\n"),
                Arguments.of("examples/valid/basic/loops.d", "10\n8\n"),
                Arguments.of("examples/valid/intermediate/functions.d", "25 25\n"),
                Arguments.of("examples/valid/intermediate/arrays.d", "10\n25\n50\n85\n60\n"),
                Arguments.of("examples/valid/intermediate/tuples.d", "30\n1\n3\n60\n2.5\nbeta\n9\n"),
                Arguments.of("examples/valid/intermediate/recursion.d", "120\n"),
                Arguments.of("examples/valid/advanced/calculator.d", "25\n15\n100\n4\n"),
                Arguments.of("examples/valid/advanced/bubble-sort.d", "1 2 4 5 8\n"),
                Arguments.of("examples/valid/advanced/higher-order.d", "25\n7\n25 16 34\n11\n"),
                Arguments.of("examples/valid/advanced/closures.d", "12 15 101\n11 12 13\n"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("programs")
    void executesEveryPublicProgramWithAndWithoutOptimization(String file, String expected) throws Exception {
        assertEquals(expected, invoke(0, file)[0]);
        assertEquals(expected, invoke(0, "--optimize", file)[0]);
    }

    @Test
    void everyPublicProgramHasAnExpectedOutput() throws Exception {
        Set<String> tested = programs().map(a -> (String) a.get()[0]).collect(Collectors.toSet());
        try (Stream<Path> files = Files.walk(Path.of("examples"))) {
            Set<String> actual = files.filter(p -> p.toString().endsWith(".d"))
                    .map(p -> p.toString().replace('\\', '/'))
                    .filter(p -> !p.startsWith("examples/invalid/")).collect(Collectors.toSet());
            assertEquals(actual, tested);
        }
    }

    @Test
    void everyInvalidExampleHasAnExpectedDiagnostic() throws Exception {
        Set<String> tested = Set.of("unexpected-character.d", "missing-expression.d", "undeclared-variable.d",
                "out-of-scope-variable.d", "duplicate-declaration.d", "return-outside-function.d",
                "exit-outside-loop.d", "exit-across-function.d", "division-by-zero.d", "missing-array-element.d");
        try (Stream<Path> files = Files.list(Path.of("examples/invalid"))) {
            assertEquals(tested, files.map(p -> p.getFileName().toString()).collect(Collectors.toSet()));
        }
    }

    @ParameterizedTest
    @CsvSource({
            "unexpected-character, 4, Lexical error",
            "missing-expression, 5, Syntax error",
            "undeclared-variable, 6, UNDECLARED_VARIABLE",
            "out-of-scope-variable, 6, UNDECLARED_VARIABLE",
            "duplicate-declaration, 6, DUPLICATE_DECLARATION",
            "return-outside-function, 6, RETURN_OUTSIDE_FUNCTION",
            "exit-outside-loop, 6, EXIT_OUTSIDE_LOOP",
            "exit-across-function, 6, EXIT_OUTSIDE_LOOP",
            "division-by-zero, 7, Division by zero",
            "missing-array-element, 7, Missing array element"
    })
    void invalidExamplesFailOnlyAtTheirIntendedStage(String name, int stage, String diagnostic) throws Exception {
        String file = "examples/invalid/" + name + ".d";
        for (String mode : List.of("", "--tokens", "--ast", "--check", "--compare", "--optimize")) {
            int lastStage = mode.equals("--tokens") ? 4 : mode.equals("--ast") ? 5
                    : mode.equals("--check") || mode.equals("--compare") ? 6 : 7;
            int expected = lastStage >= stage ? stage : 0;
            String[] streams = invoke(expected, MainTest.args(mode, file));
            if (expected != 0) {
                assertEquals("", streams[0]);
                assertTrue(streams[1].contains(diagnostic), streams[1]);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"--tokens", "--ast", "--check", "--compare", "--help"})
    void packagedModesProduceTheirDocumentedOutput(String mode) throws Exception {
        String[] result = mode.equals("--help") ? invoke(0, mode)
                : invoke(0, mode, "examples/demo/pipeline.d");
        switch (mode) {
            case "--tokens":
                assertTrue(result[0].contains("POSITION"));
                assertTrue(result[0].contains("KW_VAR"));
                assertTrue(result[0].contains("1:1"));
                assertTrue(result[0].contains("EOF"));
                break;
            case "--ast": assertTrue(result[0].contains("BinaryExpression: *")); break;
            case "--check": assertEquals("Semantic analysis successful.\n", result[0]); break;
            case "--compare":
                assertTrue(result[0].contains("Original AST:"));
                assertTrue(result[0].contains("Optimized AST:"));
                assertTrue(result[0].contains("IntegerLiteral: 11"));
                break;
            default: assertTrue(result[0].contains("Usage: java -jar target/projectd.jar"));
        }
    }

    @Test
    void packagedUsageAndIoErrorsReturnNonzeroProcessCodes() throws Exception {
        assertTrue(invoke(2)[1].contains("Usage:"));
        invoke(2, "--bad", "input.d");
        invoke(2, "--ast", "--check");
        invoke(2, "--help", "input.d");
        assertTrue(invoke(3, directory.resolve("missing.d").toString())[1].contains("Cannot read"));
    }

    private String[] invoke(int expectedCode, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target/projectd.jar").toAbsolutePath().toString()));
        command.addAll(List.of(args));
        Path stdout = directory.resolve("stdout.txt"), stderr = directory.resolve("stderr.txt");
        ProcessBuilder builder = new ProcessBuilder(command)
                .redirectOutput(stdout.toFile()).redirectError(stderr.toFile());
        builder.environment().keySet().removeAll(List.of("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS"));
        Process process = builder.start();
        try {
            assertTrue(process.waitFor(10, TimeUnit.SECONDS), "CLI did not terminate");
            String out = Files.readString(stdout, StandardCharsets.UTF_8).replace("\r\n", "\n");
            String err = Files.readString(stderr, StandardCharsets.UTF_8);
            assertEquals(expectedCode, process.exitValue(), err);
            assertFalse(err.contains("\tat "), err);
            if (expectedCode == 0) assertEquals("", err);
            return new String[]{out, err};
        } finally {
            process.destroyForcibly();
        }
    }
}
