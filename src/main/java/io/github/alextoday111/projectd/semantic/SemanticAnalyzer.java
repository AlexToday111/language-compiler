package io.github.alextoday111.projectd.semantic;

import java.util.List;
import java.util.Objects;

import io.github.alextoday111.projectd.ast.*;
import io.github.alextoday111.projectd.ast.Expression.*;
import io.github.alextoday111.projectd.ast.Reference.*;
import io.github.alextoday111.projectd.ast.Statement.*;

import static io.github.alextoday111.projectd.semantic.SemanticDiagnostic.Code.*;

/**
 * Performs semantic validation of a program's abstract syntax tree.
 *
 * <p>Validates variable declarations, identifier visibility,
 * lexical scopes and control flow restrictions.
 *
 * <p>The analyzer does not modify the AST, evaluate expressions
 * or perform static type inference.
 *
 * <p>Each analysis invocation uses an independent symbol table.
 */
public final class SemanticAnalyzer {

    /**
     * Validates the supplied program.
     *
     * @param program the root of the abstract syntax tree
     * @throws SemanticException if a semantic violation is detected
     * @throws NullPointerException if the program is null
     */
    public void analyze(Program program) {
        new Analysis().visit(
                Objects.requireNonNull(program),
                "Program",
                false,
                0
        );
    }

    /**
     * Represents the state and traversal logic of a single
     * semantic analysis invocation.
     */
    private static final class Analysis {

        private final SymbolTable symbols = new SymbolTable();

        // ==================== AST traversal ====================

        /**
         * Dispatches an AST node to its specialized semantic handler.
         *
         * <p>Nodes without specialized rules are analyzed
         * through their children.
         *
         * @param node the node to analyze, possibly null
         * @param path the structural path used for diagnostics
         * @param inFunction whether the node belongs to a function
         * @param loopDepth the number of enclosing loops
         *                  within the current function or program
         */
        private void visit(
                AstNode node,
                String path,
                boolean inFunction,
                int loopDepth
        ) {
            if (node == null) {
                return;
            }

            if (node instanceof Identifier) {
                visitIdentifier((Identifier) node, path);

            } else if (node instanceof VariableDeclaration) {
                visitVariableDeclaration(
                        (VariableDeclaration) node,
                        path, inFunction, loopDepth
                );

            } else if (node instanceof FunctionLiteral) {
                visitFunction((FunctionLiteral) node, path);

            } else if (node instanceof IfStatement) {
                visitIf(
                        (IfStatement) node,
                        path, inFunction, loopDepth
                );

            } else if (node instanceof ForLoop) {
                visitFor(
                        (ForLoop) node,
                        path, inFunction, loopDepth
                );

            } else if (node instanceof WhileLoop) {
                visitWhile(
                        (WhileLoop) node,
                        path, inFunction, loopDepth
                );

            } else if (node instanceof InfiniteLoop) {
                visitInfiniteLoop(
                        (InfiniteLoop) node,
                        path, inFunction, loopDepth
                );

            } else if (node instanceof ScopedBlock) {
                visitScopedBlock(
                        (ScopedBlock) node,
                        path, inFunction, loopDepth
                );

            } else if (node instanceof TupleElement) {
                visitTupleElement(
                        (TupleElement) node,
                        path, inFunction, loopDepth
                );

            } else if (node instanceof ReturnStatement) {
                visitReturn(
                        (ReturnStatement) node,
                        path, inFunction, loopDepth
                );

            } else if (node instanceof ExitStatement) {
                visitExit(
                        (ExitStatement) node,
                        path, inFunction, loopDepth
                );

            } else {
                visitChildren(node, path, inFunction, loopDepth);
            }
        }

        /**
         * Recursively analyzes child nodes in their original order.
         *
         * <p>Preserves the current semantic context and appends
         * child indices to the diagnostic path.
         */
        private void visitChildren(
                AstNode node,
                String path,
                boolean inFunction,
                int loopDepth
        ) {
            List<? extends AstNode> children = node.getChildren();

            for (int i = 0; i < children.size(); i++) {
                visit(
                        children.get(i),
                        path + ".children[" + i + "]",
                        inFunction,
                        loopDepth
                );
            }
        }

        // ==================== Name resolution ====================

        /**
         * Verifies that an identifier has been declared
         * in an accessible lexical scope.
         */
        private void visitIdentifier(
                Identifier identifier,
                String path
        ) {
            String name = identifier.getName();

            if (!symbols.isDeclared(name)) {
                fail(
                        UNDECLARED_VARIABLE,
                        "Variable '" + name
                                + "' is not declared before this use",
                        path,
                        identifier
                );
            }
        }

        /**
         * Registers a variable declaration and validates
         * its optional initializer.
         *
         * <p>The identifier is registered before its initializer
         * is analyzed, allowing recursive function declarations
         * and self-references under the current semantic rules.
         */
        private void visitVariableDeclaration(
                VariableDeclaration declaration,
                String path,
                boolean inFunction,
                int loopDepth
        ) {
            declare(
                    declaration.getIdentifier(),
                    path + ".identifier"
            );

            visit(
                    declaration.getInitializer(),
                    path + ".initializer",
                    inFunction,
                    loopDepth
            );
        }

        /**
         * Registers an identifier in the current lexical scope.
         *
         * <p>Shadowing identifiers from enclosing scopes is allowed,
         * but duplicate declarations in the same scope are rejected.
         */
        private void declare(
                Identifier identifier,
                String path
        ) {
            String name = identifier.getName();

            if (!symbols.declare(name)) {
                fail(
                        DUPLICATE_DECLARATION,
                        "Duplicate declaration '" + name
                                + "' in this scope",
                        path,
                        identifier
                );
            }
        }

        // ==================== Function analysis ====================

        /**
         * Validates a function's parameters and body.
         *
         * <p>Parameters and the function body share a lexical scope.
         * Enclosing scopes remain accessible for name resolution.
         *
         * <p>Entering a function resets the loop depth, preventing
         * exit statements from targeting loops outside the function.
         */
        private void visitFunction(
                FunctionLiteral function,
                String path
        ) {
            symbols.enterScope();

            try {
                List<Identifier> parameters =
                        function.getParameters().getIdentifiers();

                for (int i = 0; i < parameters.size(); i++) {
                    declare(
                            parameters.get(i),
                            path + ".parameters[" + i + "]"
                    );
                }

                visit(
                        function.getBody(),
                        path + ".body",
                        true,
                        0
                );

                visit(
                        function.getExpressionBody(),
                        path + ".expressionBody",
                        true,
                        0
                );

            } finally {
                symbols.leaveScope();
            }
        }

        // ==================== Conditional analysis ====================

        /**
         * Validates the condition and both branches
         * of a conditional statement.
         *
         * <p>Each branch has an independent lexical scope.
         * Both branches are analyzed regardless of the
         * condition's runtime value.
         */
        private void visitIf(
                IfStatement conditional,
                String path,
                boolean inFunction,
                int loopDepth
        ) {
            visit(
                    conditional.getCondition(),
                    path + ".condition",
                    inFunction,
                    loopDepth
            );

            visitBlock(
                    conditional.getThenBranch(),
                    path + ".then",
                    inFunction,
                    loopDepth
            );

            if (conditional.getElseBranch() != null) {
                visitBlock(
                        conditional.getElseBranch().getBody(),
                        path + ".else",
                        inFunction,
                        loopDepth
                );
            }
        }

        // ==================== Loop analysis ====================

        /**
         * Validates a for-loop header and body.
         *
         * <p>The iterable and optional range endpoint are analyzed
         * before the loop variable is declared.
         *
         * <p>The loop variable and body share a new lexical scope.
         */
        private void visitFor(
                ForLoop loop,
                String path,
                boolean inFunction,
                int loopDepth
        ) {
            visit(
                    loop.getIterable(),
                    path + ".iterable",
                    inFunction,
                    loopDepth
            );

            visit(
                    loop.getRangeEnd(),
                    path + ".rangeEnd",
                    inFunction,
                    loopDepth
            );

            symbols.enterScope();

            try {
                if (loop.getVariable() != null) {
                    declare(
                            loop.getVariable(),
                            path + ".variable"
                    );
                }

                visit(
                        loop.getBody(),
                        path + ".body",
                        inFunction,
                        loopDepth + 1
                );

            } finally {
                symbols.leaveScope();
            }
        }

        /**
         * Validates a while-loop condition and body.
         *
         * <p>The condition is analyzed in the enclosing scope.
         * The body introduces a new scope and increments loop depth.
         */
        private void visitWhile(
                WhileLoop loop,
                String path,
                boolean inFunction,
                int loopDepth
        ) {
            visit(
                    loop.getCondition(),
                    path + ".condition",
                    inFunction,
                    loopDepth
            );

            visitBlock(
                    loop.getBody(),
                    path + ".body",
                    inFunction,
                    loopDepth + 1
            );
        }

        /**
         * Validates an unconditional loop within a new lexical scope.
         */
        private void visitInfiniteLoop(
                InfiniteLoop loop,
                String path,
                boolean inFunction,
                int loopDepth
        ) {
            visitBlock(
                    loop.getBody(),
                    path + ".body",
                    inFunction,
                    loopDepth + 1
            );
        }

        // ==================== Control flow validation ====================

        /**
         * Ensures that a return statement occurs inside a function
         * and validates its optional return expression.
         */
        private void visitReturn(
                ReturnStatement statement,
                String path,
                boolean inFunction,
                int loopDepth
        ) {
            if (!inFunction) {
                fail(
                        RETURN_OUTSIDE_FUNCTION,
                        "return is only valid inside a function",
                        path,
                        statement
                );
            }

            visitChildren(
                    statement,
                    path,
                    inFunction,
                    loopDepth
            );
        }

        /**
         * Ensures that an exit statement occurs inside a loop
         * belonging to the current function or program.
         */
        private void visitExit(
                ExitStatement statement,
                String path,
                boolean inFunction,
                int loopDepth
        ) {
            if (loopDepth == 0) {
                fail(
                        EXIT_OUTSIDE_LOOP,
                        "exit is only valid inside a loop in the current function",
                        path,
                        statement
                );
            }

            visitChildren(
                    statement,
                    path,
                    inFunction,
                    loopDepth
            );
        }

        // ==================== Scope management ====================

        /**
         * Analyzes a block inside a new lexical scope.
         *
         * <p>The scope is removed even if semantic analysis fails.
         */
        private void visitBlock(
                Block block,
                String path,
                boolean inFunction,
                int loopDepth
        ) {
            symbols.enterScope();

            try {
                visit(
                        block,
                        path,
                        inFunction,
                        loopDepth
                );

            } finally {
                symbols.leaveScope();
            }
        }

        /**
         * Validates an explicit scoped block, including those
         * introduced by AST optimization.
         *
         * <p>Preserves the enclosing function and loop context.
         */
        private void visitScopedBlock(
                ScopedBlock block,
                String path,
                boolean inFunction,
                int loopDepth
        ) {
            visitBlock(
                    block.getBody(),
                    path + ".body",
                    inFunction,
                    loopDepth
            );
        }

        // ==================== Structural nodes ====================

        /**
         * Validates the value expression of a tuple element.
         *
         * <p>The optional field name is a structural label,
         * not a variable reference or declaration.
         */
        private void visitTupleElement(
                TupleElement element,
                String path,
                boolean inFunction,
                int loopDepth
        ) {
            visit(
                    element.getValue(),
                    path + ".value",
                    inFunction,
                    loopDepth
            );
        }

        // ==================== Diagnostics ====================

        /**
         * Terminates semantic analysis with a structured diagnostic.
         *
         * @param code the semantic error category
         * @param message the human-readable error description
         * @param path the structural location within the AST
         * @param node the node responsible for the violation
         * @throws SemanticException always
         */
        private void fail(
                SemanticDiagnostic.Code code,
                String message,
                String path,
                AstNode node
        ) {
            throw new SemanticException(
                    new SemanticDiagnostic(
                            code,
                            message,
                            path,
                            node
                    )
            );
        }
    }
}