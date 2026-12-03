package io.github.alextoday111.projectd.ast;

import java.util.List;
import java.util.Objects;

/**
 * An expression rooted in an identifier, optionally followed by reference
 * suffixes.
 */
public interface Reference extends Expression {

    // ==================== Identifiers ====================

    /**
     * A reference to a name in the program.
     */
    public static final class Identifier implements Reference {
        private final String name;

        public Identifier(String name) {
            this.name = Objects.requireNonNull(name);
        }

        public String getName() {
            return name;
        }
    }

    // ==================== Reference suffixes ====================

    /**
     * An indexing suffix applied to a reference target.
     */
    public static final class ArrayIndex implements Reference {
        private final Reference target;
        private final Expression index;

        public ArrayIndex(Reference target, Expression index) {
            this.target = Objects.requireNonNull(target);
            this.index = Objects.requireNonNull(index);
        }

        public Reference getTarget() {
            return target;
        }

        public Expression getIndex() {
            return index;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return List.of(target, index);
        }
    }

    /**
     * A call suffix with a reference callee and ordered arguments.
     */
    public static final class FunctionCall implements Reference {
        private final Reference callee;
        private final List<Expression> arguments;

        public FunctionCall(Reference callee, List<Expression> arguments) {
            this.callee = Objects.requireNonNull(callee);
            this.arguments = List.copyOf(arguments);
        }

        public Reference getCallee() {
            return callee;
        }

        public List<Expression> getArguments() {
            return arguments;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return java.util.stream.Stream.concat(java.util.stream.Stream.of(callee), arguments.stream())
                    .collect(java.util.stream.Collectors.toUnmodifiableList());
        }
    }

    /**
     * A tuple field selection applied to a reference target.
     */
    public static final class TupleFieldAccess implements Reference {
        private final Reference target;
        private final TupleField field;

        public TupleFieldAccess(Reference target, TupleField field) {
            this.target = Objects.requireNonNull(target);
            this.field = Objects.requireNonNull(field);
        }

        public Reference getTarget() {
            return target;
        }

        public TupleField getField() {
            return field;
        }

        @Override
        public List<? extends AstNode> getChildren() {
            return List.of(target, field);
        }
    }

    /**
     * A tuple selector containing either a name or a position; not itself a
     * reference.
     */
    public static final class TupleField implements AstNode {
        private final String name;
        private final Long position;

        public TupleField(String name) {
            this.name = Objects.requireNonNull(name);
            this.position = null;
        }

        public TupleField(long position) {
            this.name = null;
            this.position = position;
        }

        public String getName() {
            return name;
        }

        public Long getPosition() {
            return position;
        }
    }
}
