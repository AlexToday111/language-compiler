package io.github.alextoday111.projectd.ast;

import java.util.List;

/**
 * A structural node in the abstract syntax tree.
 */
public interface AstNode {
    /**
     * Returns immutable children in traversal order, omitting absent optional nodes.
     * Leaf nodes inherit an empty list.
     */
    default List<? extends AstNode> getChildren() {
        return List.of();
    }
}
