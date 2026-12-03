package io.github.alextoday111.projectd.runtime;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeMap;

import io.github.alextoday111.projectd.ast.Expression.FunctionLiteral;
import io.github.alextoday111.projectd.ast.TypeIndicator;

/**
 * Represents a dynamically typed runtime value.
 *
 * <p>Supported value categories include scalar values,
 * arrays, tuples, functions and the special none value.
 *
 * <p>Scalar values are immutable, while arrays and tuples
 * support mutation of their contents.
 */
public abstract class Value {

    // ==================== Common value contract ====================

    /**
     * Singleton representing the absence of a value.
     */
    public static final Value NONE = new Value(TypeIndicator.NONE) {

        @Override
        String render(Set<Value> active) {
            return "none";
        }
    };

    private final TypeIndicator type;

    private Value(TypeIndicator type) {
        this.type = type;
    }

    /**
     * Returns the runtime type of this value.
     */
    public final TypeIndicator getType() {
        return type;
    }

    /**
     * Produces a textual representation of this value.
     *
     * <p>An identity-based set tracks values currently being rendered
     * to prevent infinite recursion in cyclic collections.
     */
    @Override
    public final String toString() {
        return render(
                Collections.newSetFromMap(new IdentityHashMap<>())
        );
    }

    /**
     * Renders this value while tracking active collection references.
     *
     * @param active values currently being rendered
     * @return the textual representation
     */
    abstract String render(Set<Value> active);

    // ==================== Scalar values ====================

    /**
     * Represents an immutable scalar runtime value.
     *
     * @param <T> the underlying Java value type
     */
    public static final class Scalar<T> extends Value {

        private final T value;

        private Scalar(TypeIndicator type, T value) {
            super(type);
            this.value = value;
        }

        public T getValue() {
            return value;
        }

        @Override
        String render(Set<Value> active) {
            return value.toString();
        }
    }

    // ==================== Scalar factories ====================

    /** Creates an integer runtime value. */
    public static Scalar<Long> integer(long value) {
        return new Scalar<>(TypeIndicator.INT, value);
    }

    /** Creates a real runtime value. */
    public static Scalar<Double> real(double value) {
        return new Scalar<>(TypeIndicator.REAL, value);
    }

    /** Creates a Boolean runtime value. */
    public static Scalar<Boolean> bool(boolean value) {
        return new Scalar<>(TypeIndicator.BOOL, value);
    }

    /** Creates a string runtime value. */
    public static Scalar<String> string(String value) {
        return new Scalar<>(TypeIndicator.STRING, value);
    }

    // ==================== Array values ====================

    /**
     * Represents a mutable sparse array.
     *
     * <p>Elements are stored in a sorted map, allowing non-contiguous
     * indices and deterministic ascending-index iteration.
     *
     * <p>The language uses positive, one-based array indices.
     * Index validation is performed by the interpreter.
     */
    public static final class Array extends Value {

        private final NavigableMap<Long, Value> elements =
                new TreeMap<>();

        public Array() {
            super(TypeIndicator.ARRAY);
        }

        /**
         * Retrieves an existing element at the specified index.
         *
         * @throws RuntimeError if the element does not exist
         */
        public Value get(long key) {
            Value value = elements.get(key);

            if (value == null) {
                throw new RuntimeError(
                        "Missing array element at index " + key
                );
            }

            return value;
        }

        /**
         * Inserts or replaces an element at the specified index.
         */
        public void set(long key, Value value) {
            elements.put(key, value);
        }

        /**
         * Returns a shallow snapshot of array values
         * in ascending index order.
         *
         * <p>Subsequent changes to the array structure do not affect
         * the returned list, but nested values remain shared.
         */
        public List<Value> values() {
            return new ArrayList<>(elements.values());
        }

        /**
         * Concatenates two arrays into a new outer container.
         *
         * <p>Indices of the right array are shifted by the largest
         * index of the left array. Existing gaps are preserved.
         *
         * <p>Nested values are shared rather than deeply copied.
         *
         * @throws RuntimeError if an resulting array index overflows
         */
        public Array concat(Array right) {
            Array result = new Array();
            result.elements.putAll(elements);

            long offset = elements.isEmpty()
                    ? 0
                    : elements.lastKey();

            for (Map.Entry<Long, Value> entry
                    : right.elements.entrySet()) {

                try {
                    result.set(
                            Math.addExact(offset, entry.getKey()),
                            entry.getValue()
                    );

                } catch (ArithmeticException overflow) {
                    throw new RuntimeError(
                            "Array index overflow for '+'"
                    );
                }
            }

            return result;
        }

        /**
         * Renders array elements in ascending index order.
         *
         * <p>Sparse arrays display explicit indices.
         * Recursive references are represented using an ellipsis.
         */
        @Override
        String render(Set<Value> active) {
            if (!active.add(this)) {
                return "[...]";
            }

            StringJoiner result = new StringJoiner(", ", "[", "]");

            boolean sparse = !elements.isEmpty()
                    && elements.lastKey() != elements.size();

            elements.forEach((key, value) ->
                    result.add(
                            (sparse ? key + " := " : "")
                                    + value.render(active)
                    )
            );

            active.remove(this);

            return result.toString();
        }
    }

    // ==================== Tuple values ====================

    /**
     * Represents a mutable ordered collection of tuple fields.
     *
     * <p>Fields can be accessed by name or by one-based position.
     * Named fields must be unique.
     *
     * <p>The number and names of fields remain fixed after
     * construction, but their values may be updated.
     */
    public static final class Tuple extends Value {

        private final List<String> names;
        private final List<Value> fields;

        private final Map<String, Integer> positions =
                new HashMap<>();

        /**
         * Creates a tuple from corresponding field names and values.
         *
         * @param names field names, including null for unnamed fields
         * @param fields corresponding field values
         * @throws RuntimeError if a field name is duplicated
         */
        public Tuple(List<String> names, List<Value> fields) {
            super(TypeIndicator.TUPLE);

            this.names = new ArrayList<>(names);
            this.fields = new ArrayList<>(fields);

            for (int i = 0; i < names.size(); i++) {
                String name = names.get(i);

                if (name != null
                        && positions.putIfAbsent(name, i) != null) {

                    throw new RuntimeError(
                            "Duplicate tuple field '" + name + "'"
                    );
                }
            }
        }

        /**
         * Resolves a field selector to its zero-based internal index.
         *
         * <p>A named selector takes precedence over a positional
         * selector when a name is supplied.
         *
         * @throws RuntimeError if the requested field does not exist
         */
        public int index(String name, Long position) {
            if (name != null) {
                Integer index = positions.get(name);

                if (index == null) {
                    throw new RuntimeError(
                            "Missing tuple field '" + name + "'"
                    );
                }

                return index;
            }

            if (position < 1 || position > fields.size()) {
                throw new RuntimeError(
                        "Missing tuple field at position " + position
                );
            }

            return position.intValue() - 1;
        }

        /**
         * Retrieves a field using its zero-based internal index.
         */
        public Value get(int index) {
            return fields.get(index);
        }

        /**
         * Updates an existing field using its internal index.
         */
        public void set(int index, Value value) {
            fields.set(index, value);
        }

        /**
         * Returns a shallow snapshot of the field values
         * in their original order.
         */
        public List<Value> values() {
            return new ArrayList<>(fields);
        }

        /**
         * Concatenates two tuples while preserving field order.
         *
         * <p>The result is a new outer container that shares
         * references to nested values.
         *
         * @throws RuntimeError if field names conflict
         */
        public Tuple concat(Tuple right) {
            List<String> combinedNames = new ArrayList<>(names);
            combinedNames.addAll(right.names);

            List<Value> combinedFields = values();
            combinedFields.addAll(right.fields);

            return new Tuple(combinedNames, combinedFields);
        }

        /**
         * Renders tuple fields in their original order,
         * preserving optional field names and detecting cycles.
         */
        @Override
        String render(Set<Value> active) {
            if (!active.add(this)) {
                return "{...}";
            }

            StringJoiner result = new StringJoiner(", ", "{", "}");

            for (int i = 0; i < fields.size(); i++) {
                String name = names.get(i);

                result.add(
                        (name == null ? "" : name + " := ")
                                + fields.get(i).render(active)
                );
            }

            active.remove(this);

            return result.toString();
        }
    }

    // ==================== Function values ====================

    /**
     * Represents a first-class function value.
     *
     * <p>Stores the function's AST representation together
     * with its captured lexical environment.
     *
     * <p>The captured environment provides lexical scoping,
     * closure semantics and access to recursive bindings.
     */
    public static final class Function extends Value {

        private final FunctionLiteral literal;
        private final Environment closure;

        /**
         * Creates a function and captures its defining environment.
         *
         * @param literal the function's AST representation
         * @param environment the environment at function creation
         */
        public Function(
                FunctionLiteral literal,
                Environment environment
        ) {
            super(TypeIndicator.FUNC);

            this.literal = literal;
            this.closure = environment.capture();
        }

        public FunctionLiteral getLiteral() {
            return literal;
        }

        public Environment getClosure() {
            return closure;
        }

        @Override
        String render(Set<Value> active) {
            return "<func>";
        }
    }
}