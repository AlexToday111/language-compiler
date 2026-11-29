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

public final class Main {
    private Main() { }

    public static void main(String[] args) {
        int code = run(args, new PrintStream(System.out, true, StandardCharsets.UTF_8),
                new PrintStream(System.err, true, StandardCharsets.UTF_8));
        if (code != 0) System.exit(code);
    }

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

    private static boolean isFileArgument(String argument) {
        return !argument.isEmpty() && !argument.startsWith("-");
    }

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
