package io.github.alextoday111.projectd.ast;

import java.util.List;

/**
 * The root of a program, containing statements in source order.
 */
public final class Program implements AstNode {
    private final List<Statement> statements;

    public Program(List<Statement> statements) {
        this.statements = List.copyOf(statements);
    }

    public List<Statement> getStatements() {
        return statements;
    }

    @Override
    public List<? extends AstNode> getChildren() {
        return statements;
    }
}
