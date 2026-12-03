package io.github.alextoday111.projectd.interpreter;

import io.github.alextoday111.projectd.runtime.Value;

/**
 * Represents internal non-local control flow signals
 * used during program execution.
 *
 * <p>These exceptions are not runtime errors. They transfer
 * execution across nested interpreter calls to the appropriate
 * function or loop boundary.
 *
 * <p>Stack trace generation and exception suppression are disabled
 * because these signals represent normal execution behavior.
 */
abstract class ControlFlow extends RuntimeException {

    private ControlFlow() {
        super(null, null, false, false);
    }

    // ==================== Loop termination ====================

    /**
     * Transfers control to the nearest enclosing loop.
     *
     * <p>A singleton instance is reused because the signal
     * does not carry any execution-specific data.
     */
    static final class Exit extends ControlFlow {

        static final Exit INSTANCE = new Exit();

        private Exit() {
        }
    }

    // ==================== Function termination ====================

    /**
     * Transfers control to the current function invocation
     * and carries its return value.
     */
    static final class Return extends ControlFlow {

        final Value value;

        /**
         * Creates a return signal carrying the evaluated result.
         *
         * @param value the function's return value
         */
        Return(Value value) {
            this.value = value;
        }
    }
}