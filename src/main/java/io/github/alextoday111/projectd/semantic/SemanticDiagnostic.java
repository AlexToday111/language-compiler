package io.github.alextoday111.projectd.semantic;

import java.util.Objects;

import io.github.alextoday111.projectd.ast.AstNode;

/**
 * Represents an immutable semantic diagnostic.
 *
 * <p>Contains an error category, a human-readable description,
 * a structural path within the AST and the offending AST node.
 *
 * <p>Structural paths are used instead of source coordinates
 * because AST nodes do not retain token positions.
 */
public final class SemanticDiagnostic {

    /**
     * Defines the categories of semantic violations
     * detected by the semantic analyzer.
     */
    public enum Code {

        /** Use of an identifier that has not been declared. */
        UNDECLARED_VARIABLE,

        /** Repeated declaration within the same lexical scope. */
        DUPLICATE_DECLARATION,

        /** Return statement appearing outside a function. */
        RETURN_OUTSIDE_FUNCTION,

        /** Exit statement appearing outside a loop in the current context. */
        EXIT_OUTSIDE_LOOP
    }

    private final Code code;
    private final String message;
    private final String path;
    private final AstNode node;

    /**
     * Creates a structured semantic diagnostic.
     *
     * @param code the semantic error category
     * @param message the human-readable error description
     * @param path the structural location within the AST
     * @param node the AST node responsible for the violation
     * @throws NullPointerException if any argument is null
     */
    public SemanticDiagnostic(
            Code code,
            String message,
            String path,
            AstNode node
    ) {
        this.code = Objects.requireNonNull(code);
        this.message = Objects.requireNonNull(message);
        this.path = Objects.requireNonNull(path);
        this.node = Objects.requireNonNull(node);
    }

    // ==================== Accessors ====================

    public Code getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public String getPath() {
        return path;
    }

    public AstNode getNode() {
        return node;
    }

    // ==================== Diagnostic formatting ====================

    /**
     * Returns a formatted semantic error message containing
     * the error category, structural path and description.
     *
     * @return the formatted diagnostic message
     */
    @Override
    public String toString() {
        return "Semantic error [" + code + "] at "
                + path + ": " + message;
    }
}