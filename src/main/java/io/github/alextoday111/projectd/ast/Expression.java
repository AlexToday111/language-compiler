package io.github.alextoday111.projectd.ast;

import java.util.List;
import java.util.Objects;

import io.github.alextoday111.projectd.ast.Reference.Identifier;

/**
 * An expression that produces a runtime value.
 */
public interface Expression extends AstNode {

    // ==================== Operators ====================

    /**
     * A binary operator applied to ordered left and right operands.
     */
    public static final class BinaryExpression implements Expression {
        private final String operator;
        private final Expression left;
        private final Expression right;

        public BinaryExpression(String operator, Expression left, Expression right) {
            this.operator = Objects.requireNonNull(operator);
            this.left = Objects.requireNonNull(left);
            this.right = Objects.requireNonNull(right);
        }

        public String getOperator() {
            return operator;
        }

        public Expression getLeft() {
            return left;
        }

        public Expression getRight() {
            return right;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return List.of(left, right);
        }
    }

    /**
     * A unary operator applied to one operand.
     */
    public static final class UnaryExpression implements Expression {
        private final String operator;
        private final Expression operand;

        public UnaryExpression(String operator, Expression operand) {
            this.operator = Objects.requireNonNull(operator);
            this.operand = Objects.requireNonNull(operand);
        }

        public String getOperator() {
            return operator;
        }

        public Expression getOperand() {
            return operand;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return List.of(operand);
        }
    }

    // ==================== Type checking ====================

    /**
     * An is-expression testing a reference against a language type indicator.
     */
    public static final class TypeCheckExpression implements Expression {
        private final Reference reference;
        private final TypeIndicator type;

        public TypeCheckExpression(Reference reference, TypeIndicator type) {
            this.reference = Objects.requireNonNull(reference);
            this.type = Objects.requireNonNull(type);
        }

        public Reference getReference() {
            return reference;
        }

        public TypeIndicator getType() {
            return type;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return List.of(reference, type);
        }
    }

    // ==================== Collection literals ====================

    /**
     * An array literal with elements in source order.
     */
    public static final class ArrayLiteral implements Expression {
        private final List<Expression> elements;

        public ArrayLiteral(List<Expression> elements) {
            this.elements = List.copyOf(elements);
        }

        public List<Expression> getElements() {
            return elements;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return elements;
        }
    }

    /**
     * A tuple literal containing named or positional elements in source order.
     */
    public static final class TupleLiteral implements Expression {
        private final List<TupleElement> elements;

        public TupleLiteral(List<TupleElement> elements) {
            this.elements = List.copyOf(elements);
        }

        public List<TupleElement> getElements() {
            return elements;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return elements;
        }
    }

    /**
     * A tuple entry with an optional name and a required value; not itself an
     * expression.
     */
    public static final class TupleElement implements AstNode {
        private final Identifier name;
        private final Expression value;

        public TupleElement(Identifier name, Expression value) {
            this.name = name;
            this.value = Objects.requireNonNull(value);
        }

        public Identifier getName() {
            return name;
        }

        public Expression getValue() {
            return value;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return name == null ? List.of(value) : List.of(name, value);
        }
    }

    // ==================== Functions ====================

    /**
     * A function value with parameters and exactly one block or expression
     * body.
     */
    public static final class FunctionLiteral implements Expression {
        private final Parameters parameters;
        private final Block body;
        private final Expression expressionBody;

        public FunctionLiteral(Parameters parameters, Block body) {
            this.parameters = Objects.requireNonNull(parameters);
            this.body = Objects.requireNonNull(body);
            this.expressionBody = null;
        }

        public FunctionLiteral(Parameters parameters, Expression expressionBody) {
            this.parameters = Objects.requireNonNull(parameters);
            this.expressionBody = Objects.requireNonNull(expressionBody);
            this.body = null;
        }

        public Parameters getParameters() {
            return parameters;
        }

        public Block getBody() {
            return body;
        }

        public Expression getExpressionBody() {
            return expressionBody;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return List.of(parameters, body == null ? expressionBody : body);
        }
    }

    /**
     * An ordered function parameter list; not itself an expression.
     */
    public static final class Parameters implements AstNode {
        private final List<Identifier> identifiers;

        public Parameters(List<Identifier> identifiers) {
            this.identifiers = List.copyOf(identifiers);
        }

        public List<Identifier> getIdentifiers() {
            return identifiers;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return identifiers;
        }
    }
}
