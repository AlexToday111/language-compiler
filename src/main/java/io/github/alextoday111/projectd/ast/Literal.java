package io.github.alextoday111.projectd.ast;

import java.util.Objects;

/**
 * A scalar literal retaining its typed value and original source lexeme.
 */
public abstract class Literal<T> implements Expression {
    private final T value;
    private final String lexeme;

    /**
     * Allows a null value for none; the source lexeme must be non-null.
     */
    protected Literal(T value, String lexeme) {
        this.value = value;
        this.lexeme = Objects.requireNonNull(lexeme);
    }

    public T getValue() {
        return value;
    }

    public String getLexeme() {
        return lexeme;
    }

    // ==================== Scalar literals ====================

    /**
     * An integer literal represented by a Long value.
     */
    public static final class IntegerLiteral extends Literal<Long> {
        public IntegerLiteral(Long value, String lexeme) {
            super(Objects.requireNonNull(value), lexeme);
        }
    }

    /**
     * A real literal represented by a Double value.
     */
    public static final class RealLiteral extends Literal<Double> {
        public RealLiteral(Double value, String lexeme) {
            super(Objects.requireNonNull(value), lexeme);
        }
    }

    /**
     * A boolean literal represented by a Boolean value.
     */
    public static final class BooleanLiteral extends Literal<Boolean> {
        public BooleanLiteral(Boolean value, String lexeme) {
            super(Objects.requireNonNull(value), lexeme);
        }
    }

    /**
     * A string literal retaining its decoded value and source lexeme.
     */
    public static final class StringLiteral extends Literal<String> {
        public StringLiteral(String value, String lexeme) {
            super(Objects.requireNonNull(value), lexeme);
        }
    }

    /**
     * The none literal, represented by a null Void value and the lexeme none.
     */
    public static final class NoneLiteral extends Literal<Void> {
        public NoneLiteral() {
            super(null, "none");
        }
    }
}
