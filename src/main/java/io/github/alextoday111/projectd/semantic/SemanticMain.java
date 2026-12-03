package io.github.alextoday111.projectd.semantic;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

import io.github.alextoday111.projectd.ast.AstPrinter;
import io.github.alextoday111.projectd.ast.Program;
import io.github.alextoday111.projectd.lexer.Lexer;
import io.github.alextoday111.projectd.lexer.LexicalException;
import io.github.alextoday111.projectd.optimization.AstOptimizer;
import io.github.alextoday111.projectd.parser.ParseException;
import io.github.alextoday111.projectd.parser.Parser;

/**
 * Provides a command-line entry point for semantic analysis
 * and AST inspection.
 *
 * <p>Coordinates lexical analysis, syntax analysis,
 * semantic validation and optional AST optimization.
 *
 * <p>Supported execution modes:
 *
 * <ul>
 *     <li>Default: validates the source program.</li>
 *     <li>--ast: validates and prints the original AST.</li>
 *     <li>--optimize: validates and prints the optimized AST.</li>
 *     <li>--compare: validates and prints both AST versions.</li>
 * </ul>
 *
 * <p>Semantic validation is performed before optimization
 * or AST output in every supported mode.
 */
public final class SemanticMain {

    private SemanticMain() {
    }

    // ==================== Entry point ====================

    /**
     * Executes the semantic analysis command-line interface.
     *
     * <p>Configures UTF-8 output streams and terminates the process
     * with a non-zero exit code if execution fails.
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

    // ==================== Command execution ====================

    /**
     * Processes command-line arguments and executes
     * the requested analysis mode.
     *
     * <p>The source file is tokenized, parsed and semantically
     * validated before optional AST optimization.
     *
     * <p>Output streams are supplied explicitly to support
     * testing without redirecting the global system streams.
     *
     * @param args the command-line arguments
     * @param out the stream for successful output
     * @param err the stream for diagnostic messages
     * @return the execution status code:
     *         0 for success,
     *         1 for lexical, syntax or semantic errors,
     *         2 for invalid command-line arguments,
     *         3 for file access errors
     */
    public static int run(
            String[] args,
            PrintStream out,
            PrintStream err
    ) {
        String mode = args.length == 2 ? args[0] : "";

        // Validate command-line arguments

        if (!(args.length == 1 && !args[0].startsWith("--"))
                && !(args.length == 2
                && (mode.equals("--ast")
                || mode.equals("--optimize")
                || mode.equals("--compare")))) {

            err.println(
                    "Usage: SemanticMain "
                            + "[--ast | --optimize | --compare] <file.d>"
            );

            return 2;
        }

        String file = args[args.length - 1];

        try {
            // Lexical and syntax analysis

            Program original = new Parser(
                    new Lexer(
                            Files.readString(
                                    Path.of(file),
                                    StandardCharsets.UTF_8
                            )
                    ).scanTokens()
            ).parse();

            // Semantic analysis

            new SemanticAnalyzer().analyze(original);

            // AST inspection and optimization

            AstPrinter printer = new AstPrinter();

            if (mode.equals("--ast")) {
                out.print(printer.print(original));

            } else if (mode.equals("--optimize")
                    || mode.equals("--compare")) {

                Program optimized =
                        new AstOptimizer().optimize(original);

                if (mode.equals("--compare")) {
                    out.print(
                            "Original AST:\n"
                                    + printer.print(original)
                                    + "Optimized AST:\n"
                    );
                }

                out.print(printer.print(optimized));

            } else {
                out.println("Semantic analysis successful.");
            }

            return 0;

        } catch (LexicalException
                 | ParseException
                 | SemanticException exception) {

            err.println(exception.getMessage());
            return 1;

        } catch (IOException | InvalidPathException exception) {

            err.println(
                    "Cannot read " + file + ": "
                            + exception.getMessage()
            );

            return 3;
        }
    }
}