package io.github.alextoday111.projectd.runtime;

/**
 * Represents an error encountered during program execution.
 *
 * <p>Used for invalid runtime operations, type mismatches,
 * arithmetic failures, invalid references and other violations
 * of the language's runtime semantics.
 */
public final class RuntimeError extends RuntimeException {

    /**
     * Creates a runtime error with a descriptive message.
     *
     * @param message the runtime error description
     */
    public RuntimeError(String message) {
        super(message);
    }
}