package io.github.alextoday111.projectd.interpreter;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

import io.github.alextoday111.projectd.ast.Program;
import io.github.alextoday111.projectd.lexer.Lexer;
import io.github.alextoday111.projectd.lexer.LexicalException;
import io.github.alextoday111.projectd.optimization.AstOptimizer;
import io.github.alextoday111.projectd.parser.ParseException;
import io.github.alextoday111.projectd.parser.Parser;
import io.github.alextoday111.projectd.runtime.RuntimeError;
import io.github.alextoday111.projectd.semantic.SemanticAnalyzer;
import io.github.alextoday111.projectd.semantic.SemanticException;

/**
 * Provides a command-line entry point for program interpretation.
 *
 * <p>Coordinates lexical analysis, syntax analysis,
 * semantic validation, optional AST optimization
 * and program execution.
 *
 * <p>Errors are reported using stage-specific exit codes.
 */
public final class InterpreterMain {

    private InterpreterMain() {
    }

    // ==================== Entry point ====================

    /**
     * Executes the interpreter command-line interface
     * using UTF-8 output streams.
     *
     * @param args the command-line arguments
     */
    public static void main(String[] args) {
        int code = run(
                args,
                new PrintStream(
                        System.out,
                        true,
                        StandardCharsets.UTF_8
                ),
                new PrintStream(
                        System.err,
                        true,
                        StandardCharsets.UTF_8
                )
        );

        if (code != 0) {
            System.exit(code);
        }
    }

    // ==================== Pipeline execution ====================

    /**
     * Reads, validates and executes a source program.
     *
     * <p>The optional --optimize flag enables AST optimization
     * before interpretation.
     *
     * <p>Output streams are supplied explicitly to support
     * independent testing of program output and diagnostics.
     *
     * @param args the command-line arguments
     * @param out the stream for program output
     * @param err the stream for diagnostic messages
     *
     * @return execution status code:
     *         0 for success,
     *         2 for invalid arguments,
     *         3 for file access errors,
     *         4 for lexical errors,
     *         5 for syntax errors,
     *         6 for semantic errors,
     *         7 for runtime errors
     */
    public static int run(
            String[] args,
            PrintStream out,
            PrintStream err
    ) {
        boolean optimize = args.length == 2
                && args[0].equals("--optimize");

        // Validate command-line arguments.

        if ((!optimize && args.length != 1)
                || args[args.length - 1].startsWith("--")) {

            err.println(
                    "Usage: InterpreterMain [--optimize] <file.d>"
            );

            return 2;
        }

        String file = args[args.length - 1];

        try {
            // Read source code.

            String source = Files.readString(
                    Path.of(file),
                    StandardCharsets.UTF_8
            );

            // Lexical and syntax analysis.

            Program program = new Parser(
                    new Lexer(source).scanTokens()
            ).parse();

            // Semantic validation.

            new SemanticAnalyzer().analyze(program);

            // Optional AST optimization.

            if (optimize) {
                program = new AstOptimizer().optimize(program);
            }

            // Program execution.

            new Interpreter(out).execute(program);

            return 0;

        } catch (IOException | InvalidPathException exception) {
            err.println(
                    "Cannot read " + file + ": "
                            + exception.getMessage()
            );

            return 3;

        } catch (LexicalException exception) {
            err.println(exception.getMessage());
            return 4;

        } catch (ParseException exception) {
            err.println(exception.getMessage());
            return 5;

        } catch (SemanticException exception) {
            err.println(exception.getMessage());
            return 6;

        } catch (RuntimeError exception) {
            err.println(
                    "Runtime error: " + exception.getMessage()
            );

            return 7;
        }
    }
}