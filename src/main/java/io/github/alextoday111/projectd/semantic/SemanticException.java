package io.github.alextoday111.projectd.semantic;

/**
 * Indicates a semantic violation detected during AST analysis.
 *
 * <p>Encapsulates a structured {@link SemanticDiagnostic}
 * containing detailed information about the violation.
 *
 * <p>Used to terminate the current semantic analysis invocation
 * when an invalid construct is encountered.
 */
public final class SemanticException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final SemanticDiagnostic diagnostic;

    /**
     * Creates an exception from a structured semantic diagnostic.
     *
     * <p>The formatted diagnostic is used as the exception message.
     *
     * @param diagnostic the semantic violation details
     * @throws NullPointerException if the diagnostic is null
     */
    public SemanticException(SemanticDiagnostic diagnostic) {
        super(diagnostic.toString());
        this.diagnostic = diagnostic;
    }

    /**
     * Returns the structured diagnostic associated
     * with this exception.
     *
     * @return the semantic diagnostic
     */
    public SemanticDiagnostic getDiagnostic() {
        return diagnostic;
    }
}