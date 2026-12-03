package io.github.alextoday111.projectd.cli;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import io.github.alextoday111.projectd.ast.AstPrinter;
import io.github.alextoday111.projectd.ast.Program;
import io.github.alextoday111.projectd.interpreter.Interpreter;
import io.github.alextoday111.projectd.lexer.Lexer;
import io.github.alextoday111.projectd.lexer.LexicalException;
import io.github.alextoday111.projectd.lexer.Token;
import io.github.alextoday111.projectd.optimization.AstOptimizer;
import io.github.alextoday111.projectd.parser.ParseException;
import io.github.alextoday111.projectd.parser.Parser;
import io.github.alextoday111.projectd.runtime.RuntimeError;
import io.github.alextoday111.projectd.semantic.SemanticAnalyzer;
import io.github.alextoday111.projectd.semantic.SemanticException;

/**
 * Provides the unified command-line interface for Project D.
 *
 * <p>Coordinates the complete language processing pipeline:
 *
 * <ol>
 *     <li>Lexical analysis.</li>
 *     <li>Syntax analysis and AST construction.</li>
 *     <li>Semantic analysis.</li>
 *     <li>Optional AST optimization.</li>
 *     <li>Program interpretation.</li>
 * </ol>
 *
 * <p>Supports inspection modes that allow individual processing
 * stages to be executed independently without running the program.
 *
 * <p>Program output and inspection results are written to the
 * standard output stream, while diagnostic messages are written
 * to the standard error stream.
 *
 * <p>Each processing stage has a dedicated error exit code.
 */
public final class Main {

    private Main() { }

    /**
     * Starts the Project D command-line interface.
     *
     * <p>Configures UTF-8 output streams and terminates the process
     * with the corresponding exit code if execution fails.
     *
     * @param args the command-line arguments
     */
    public static void main(String[] args) {
        int code = run(args, new PrintStream(System.out, true, StandardCharsets.UTF_8),
                new PrintStream(System.err, true, StandardCharsets.UTF_8));
        if (code != 0) System.exit(code);
    }

    /**
     * Processes command-line arguments and executes the requested
     * language processing mode.
     *
     * <p>Supported modes:
     *
     * <ul>
     *     <li>Default: validates and executes the source program.</li>
     *     <li>--tokens: performs lexical analysis and prints tokens.</li>
     *     <li>--ast: parses and prints the original AST without
     *         semantic validation.</li>
     *     <li>--check: performs lexical, syntax and semantic analysis.</li>
     *     <li>--optimize: validates, optimizes and executes the program.</li>
     *     <li>--compare: validates and displays the original
     *         and optimized ASTs.</li>
     *     <li>--help: displays command-line usage information.</li>
     * </ul>
     *
     * <p>Source files are read using UTF-8 encoding.
     *
     * <p>Output streams are supplied explicitly to support
     * independent testing without redirecting global system streams.
     *
     * @param args the command-line arguments
     * @param out the stream for program output and inspection results
     * @param err the stream for diagnostic messages
     *
     * @return the execution status code:
     *         0 for successful execution,
     *         2 for invalid command-line arguments,
     *         3 for file access errors,
     *         4 for lexical errors,
     *         5 for syntax errors,
     *         6 for semantic errors,
     *         7 for runtime errors
     */
    public static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length == 1 && args[0].equals("--help")) {
            help(out);
            return 0;
        }
        String mode = args.length == 2 ? args[0] : "";
        if (!(args.length == 1 && isFileArgument(args[0])) &&
                !(args.length == 2 && List.of("--tokens", "--ast", "--check", "--optimize", "--compare")
                        .contains(mode) && isFileArgument(args[1]))) {
            err.println("Invalid command line. Use --help for available modes.");
            err.println("Usage: java -jar target/projectd.jar [--tokens | --ast | --check | --optimize | --compare] <file.d>");
            return 2;
        }
        String file = args[args.length - 1];
        try {
            List<Token> tokens = new Lexer(Files.readString(Path.of(file), StandardCharsets.UTF_8)).scanTokens();
            if (mode.equals("--tokens")) {
                out.printf("%-8s %-17s %-24s %s%n", "POSITION", "TYPE", "LEXEME", "VALUE");
                for (Token token : tokens) {
                    out.printf("%-8s %-17s %-24s %s%n", token.getLine() + ":" + token.getColumn(),
                            token.getType(), "\"" + token.lexemeForDisplay() + "\"", token.valueForDisplay());
                }
                return 0;
            }
            Program original = new Parser(tokens).parse();
            AstPrinter printer = new AstPrinter();
            if (mode.equals("--ast")) {
                out.print(printer.print(original));
                return 0;
            }
            new SemanticAnalyzer().analyze(original);
            if (mode.equals("--check")) {
                out.println("Semantic analysis successful.");
            } else if (mode.equals("--compare")) {
                Program optimized = new AstOptimizer().optimize(original);
                out.print("Original AST:\n" + printer.print(original) + "Optimized AST:\n" + printer.print(optimized));
            } else {
                Program program = mode.equals("--optimize") ? new AstOptimizer().optimize(original) : original;
                new Interpreter(out).execute(program);
            }
            return 0;
        } catch (IOException | InvalidPathException exception) {
            err.println("Cannot read " + file + ": " + exception.getMessage());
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
            err.println("Runtime error: " + exception.getMessage());
            return 7;
        }
    }

    /**
     * Checks whether a command-line argument can be treated
     * as a source file path rather than an option.
     *
     * <p>This method performs only argument classification.
     * It does not validate file existence or accessibility.
     *
     * @param argument the command-line argument to examine
     * @return true if the argument is non-empty and does not
     *         begin with a hyphen, otherwise false
     */
    private static boolean isFileArgument(String argument) {
        return !argument.isEmpty() && !argument.startsWith("-");
    }

    /**
     * Prints command-line usage information.
     *
     * <p>Describes the available execution modes, their behavior
     * and the exit codes returned by the application.
     *
     * @param out the stream to receive the help message
     */
    private static void help(PrintStream out) {
        out.println("Project D\nUsage: java -jar target/projectd.jar [mode] <file.d>");
        out.println("  (no mode)   Validate and execute the program");
        out.println("  --tokens    Print tokens and source positions (lexer only)");
        out.println("  --ast       Print the original AST (without semantic validation)");
        out.println("  --check     Validate lexical, syntax, and semantic rules");
        out.println("  --optimize  Validate, optimize, and execute");
        out.println("  --compare   Validate and display original and optimized ASTs");
        out.println("  --help      Show this help without an input file");
        out.println("Exit codes: 0 success; 2 usage; 3 file I/O; 4 lexical; 5 syntax; 6 semantic; 7 runtime.");
    }
}