package io.github.alextoday111.projectd.semantic;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Maintains declared identifiers across nested lexical scopes.
 *
 * <p>Each scope contains the names declared within it.
 * Identifier lookup proceeds from the innermost scope
 * to the outermost scope.
 *
 * <p>Shadowing is allowed, but duplicate declarations
 * within the same scope are rejected.
 */
public final class SymbolTable {

    private final Deque<Set<String>> scopes = new ArrayDeque<>();

    /**
     * Initializes the symbol table with an empty root scope.
     */
    public SymbolTable() {
        enterScope();
    }

    // ==================== Scope management ====================

    /**
     * Creates a new lexical scope and makes it the current scope.
     */
    public void enterScope() {
        scopes.push(new HashSet<>());
    }

    /**
     * Removes the current lexical scope and restores
     * its enclosing scope.
     *
     * @throws IllegalStateException if the current scope is the root scope
     */
    public void leaveScope() {
        if (scopes.size() == 1) {
            throw new IllegalStateException(
                    "Cannot leave the root scope"
            );
        }

        scopes.pop();
    }

    // ==================== Symbol management ====================

    /**
     * Registers an identifier in the current lexical scope.
     *
     * <p>Declarations in enclosing scopes do not prevent
     * the identifier from being declared in the current scope.
     *
     * @param name the identifier to declare
     * @return true if the declaration succeeds,
     *         false if the identifier is already declared in this scope
     * @throws NullPointerException if the name is null
     */
    public boolean declare(String name) {
        return scopes.peek().add(Objects.requireNonNull(name));
    }

    /**
     * Checks whether an identifier is declared in any
     * accessible lexical scope.
     *
     * <p>Searches from the innermost scope to the outermost scope.
     *
     * @param name the identifier to look up
     * @return true if the identifier is declared, otherwise false
     */
    public boolean isDeclared(String name) {
        for (Set<String> scope : scopes) {
            if (scope.contains(name)) {
                return true;
            }
        }

        return false;
    }
}