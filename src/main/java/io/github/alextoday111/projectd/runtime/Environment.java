package io.github.alextoday111.projectd.runtime;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Represents a runtime lexical environment.
 *
 * <p>Stores variable bindings and provides access to enclosing
 * lexical environments through a parent reference.
 *
 * <p>Bindings are mutable cells that may be shared between
 * environments to support lexical closures.
 */
public final class Environment {

    private final Map<String, Binding> bindings = new HashMap<>();
    private final Environment parent;

    /**
     * Creates an environment with an optional enclosing environment.
     *
     * @param parent the enclosing environment, or null for the root
     */
    public Environment(Environment parent) {
        this.parent = parent;
    }

    // ==================== Variable management ====================

    /**
     * Defines a variable in the current lexical environment.
     *
     * <p>Shadowing variables from enclosing environments is allowed.
     *
     * @throws RuntimeError if the name is already defined locally
     */
    public void define(String name, Value value) {
        if (bindings.putIfAbsent(name, new Binding(value)) != null) {
            throw new RuntimeError(
                    "Duplicate declaration '" + name + "' in this scope"
            );
        }
    }

    /**
     * Retrieves the value of the nearest accessible binding.
     *
     * @throws RuntimeError if the variable is not declared
     */
    public Value get(String name) {
        return resolve(name).value;
    }

    /**
     * Updates the nearest accessible binding.
     *
     * <p>Updates to shared binding cells are visible to closures
     * that captured the same bindings.
     *
     * @throws RuntimeError if the variable is not declared
     */
    public void assign(String name, Value value) {
        resolve(name).value = Objects.requireNonNull(value);
    }

    // ==================== Closure capture ====================

    /**
     * Captures the currently accessible lexical environments.
     *
     * <p>Environment maps are copied, but existing binding cells
     * are shared between the original and captured environments.
     *
     * <p>Subsequent assignments remain visible to the closure,
     * while newly declared variables are not automatically captured.
     *
     * @return the captured lexical environment
     */
    public Environment capture() {
        Environment captured = new Environment(
                parent == null ? null : parent.capture()
        );

        captured.bindings.putAll(bindings);

        return captured;
    }

    // ==================== Name resolution ====================

    /**
     * Searches for a binding from the current environment
     * toward the root environment.
     *
     * @throws RuntimeError if no accessible binding exists
     */
    private Binding resolve(String name) {
        for (Environment scope = this;
             scope != null;
             scope = scope.parent) {

            Binding binding = scope.bindings.get(name);

            if (binding != null) {
                return binding;
            }
        }

        throw new RuntimeError(
                "Undeclared variable '" + name + "'"
        );
    }

    // ==================== Binding representation ====================

    /**
     * Represents a mutable storage cell for a runtime variable.
     *
     * <p>Multiple captured environments may reference the same cell,
     * allowing closures to observe subsequent assignments.
     */
    private static final class Binding {

        private Value value;

        private Binding(Value value) {
            this.value = Objects.requireNonNull(value);
        }
    }
}