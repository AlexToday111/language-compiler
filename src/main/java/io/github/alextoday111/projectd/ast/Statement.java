package io.github.alextoday111.projectd.ast;

import java.util.List;
import java.util.Objects;

import io.github.alextoday111.projectd.ast.Reference.Identifier;

/**
 * A statement executed for its effect or control flow.
 */
public interface Statement extends AstNode {

    // ==================== Variable declarations ====================

    /**
     * A variable definition with an optional initializer.
     */
    public static final class VariableDeclaration implements Statement {
        private final Identifier identifier;
        private final Expression initializer;

        public VariableDeclaration(Identifier identifier, Expression initializer) {
            this.identifier = Objects.requireNonNull(identifier);
            this.initializer = initializer;
        }

        public Identifier getIdentifier() {
            return identifier;
        }

        public Expression getInitializer() {
            return initializer;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return initializer == null ? List.of(identifier) : List.of(identifier, initializer);
        }
    }

    /**
     * An ordered group of variable definitions from one declaration statement.
     */
    public static final class VariableDeclarationGroup implements Statement {
        private final List<VariableDeclaration> declarations;

        public VariableDeclarationGroup(List<VariableDeclaration> declarations) {
            this.declarations = List.copyOf(declarations);
        }

        public List<VariableDeclaration> getDeclarations() {
            return declarations;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return declarations;
        }
    }

    // ==================== Assignments ====================

    /**
     * An assignment of a value to a reference target.
     */
    public static final class Assignment implements Statement {
        private final Reference target;
        private final Expression value;

        public Assignment(Reference target, Expression value) {
            this.target = Objects.requireNonNull(target);
            this.value = Objects.requireNonNull(value);
        }

        public Reference getTarget() {
            return target;
        }

        public Expression getValue() {
            return value;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return List.of(target, value);
        }
    }

    // ==================== Conditionals ====================

    /**
     * A full or abbreviated conditional with an optional else branch.
     */
    public static final class IfStatement implements Statement {
        private final Expression condition;
        private final Block thenBranch;
        private final Else elseBranch;
        private final boolean shortForm;

        public IfStatement(Expression condition, Block thenBranch, Else elseBranch, boolean shortForm) {
            this.condition = Objects.requireNonNull(condition);
            this.thenBranch = Objects.requireNonNull(thenBranch);
            this.elseBranch = elseBranch;
            this.shortForm = shortForm;
        }

        public Expression getCondition() {
            return condition;
        }

        public Block getThenBranch() {
            return thenBranch;
        }

        public Else getElseBranch() {
            return elseBranch;
        }

        public boolean isShortForm() {
            return shortForm;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return elseBranch == null ? List.of(condition, thenBranch) : List.of(condition, thenBranch, elseBranch);
        }
    }

    /**
     * The alternative body of a conditional; this node is not a standalone
     * statement.
     */
    public static final class Else implements AstNode {
        private final Block body;

        public Else(Block body) {
            this.body = Objects.requireNonNull(body);
        }

        public Block getBody() {
            return body;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return List.of(body);
        }
    }

    // ==================== Loops ====================

    /**
     * A loop whose condition is evaluated before each iteration.
     */
    public static final class WhileLoop implements Statement {
        private final Expression condition;
        private final Block body;

        public WhileLoop(Expression condition, Block body) {
            this.condition = Objects.requireNonNull(condition);
            this.body = Objects.requireNonNull(body);
        }

        public Expression getCondition() {
            return condition;
        }

        public Block getBody() {
            return body;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return List.of(condition, body);
        }
    }

    /**
     * Iteration over a collection or range, optionally binding an iteration
     * variable.
     */
    public static final class ForLoop implements Statement {
        private final Identifier variable;
        private final Expression iterable;
        private final Expression rangeEnd;
        private final Block body;

        /**
         * Requires iterable and body; variable may be null, and a null rangeEnd
         * denotes collection iteration.
         */
        public ForLoop(Identifier variable, Expression iterable, Expression rangeEnd, Block body) {
            this.variable = variable;
            this.iterable = Objects.requireNonNull(iterable);
            this.rangeEnd = rangeEnd;
            this.body = Objects.requireNonNull(body);
        }

        public Identifier getVariable() {
            return variable;
        }

        public Expression getIterable() {
            return iterable;
        }

        public Expression getRangeEnd() {
            return rangeEnd;
        }

        public Block getBody() {
            return body;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return java.util.stream.Stream.of(variable, iterable, rangeEnd, body)
                    .filter(Objects::nonNull)
                    .collect(java.util.stream.Collectors.toUnmodifiableList());
        }
    }

    /**
     * An unconditional loop whose body may transfer control with exit or
     * return.
     */
    public static final class InfiniteLoop implements Statement {
        private final Block body;

        public InfiniteLoop(Block body) {
            this.body = Objects.requireNonNull(body);
        }

        public Block getBody() {
            return body;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return List.of(body);
        }
    }

    // ==================== Control flow ====================

    /**
     * A block executed as a statement in its own scope.
     */
    public static final class ScopedBlock implements Statement {
        private final Block body;

        public ScopedBlock(Block body) {
            this.body = Objects.requireNonNull(body);
        }

        public Block getBody() {
            return body;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return List.of(body);
        }
    }

    /**
     * A function return with an optional result expression.
     */
    public static final class ReturnStatement implements Statement {
        private final Expression value;

        public ReturnStatement(Expression value) {
            this.value = value;
        }

        public Expression getValue() {
            return value;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return value == null ? List.of() : List.of(value);
        }
    }

    /**
     * An exit from the enclosing loop.
     */
    public static final class ExitStatement implements Statement {

        public ExitStatement() {
        }
    }

    // ==================== Output ====================

    /**
     * An output statement containing expressions in source order.
     */
    public static final class PrintStatement implements Statement {
        private final List<Expression> expressions;

        public PrintStatement(List<Expression> expressions) {
            this.expressions = List.copyOf(expressions);
        }

        public List<Expression> getExpressions() {
            return expressions;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return expressions;
        }
    }
}
