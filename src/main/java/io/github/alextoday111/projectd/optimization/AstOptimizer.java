package io.github.alextoday111.projectd.optimization;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import io.github.alextoday111.projectd.ast.*;
import io.github.alextoday111.projectd.ast.Expression.*;
import io.github.alextoday111.projectd.ast.Literal.*;
import io.github.alextoday111.projectd.ast.Reference.*;
import io.github.alextoday111.projectd.ast.Statement.*;

/**
 * Performs structural optimization of an abstract syntax tree.
 *
 * <p>Supported optimizations include:
 *
 * <ul>
 *     <li>Constant folding of safe expressions.</li>
 *     <li>Selection of statically known conditional branches.</li>
 *     <li>Removal of unreachable statements.</li>
 *     <li>Recursive optimization of composite AST nodes.</li>
 * </ul>
 *
 * <p>The original AST is never modified. Composite nodes
 * are reconstructed, while immutable leaf nodes may be reused.
 *
 * <p>Constant evaluation is delegated to {@link ConstantFolder}.
 *
 * <p>Semantic validation should normally be performed
 * before optimization.
 */
public final class AstOptimizer {

    // ==================== Public API ====================

    /**
     * Produces an optimized version of the supplied program.
     *
     * <p>Optimization begins outside any function or loop.
     *
     * @param program the original abstract syntax tree
     * @return the optimized program
     * @throws NullPointerException if the program is null
     */
    public Program optimize(Program program) {
        Objects.requireNonNull(program);

        return new Program(
                optimizeStatements(
                        program.getStatements(),
                        false,
                        0
                )
        );
    }

    // ==================== Statement traversal ====================

    /**
     * Optimizes a sequence of statements in their original order.
     *
     * <p>Statements replaced with null are omitted.
     * Statements following a terminating instruction
     * are considered unreachable and are removed.
     *
     * @param original the original statement sequence
     * @param inFunction whether the sequence belongs to a function
     * @param loopDepth the number of enclosing loops
     * @return the optimized statement sequence
     */
    private List<Statement> optimizeStatements(
            List<Statement> original,
            boolean inFunction,
            int loopDepth
    ) {
        List<Statement> result = new ArrayList<>();

        for (Statement statement : original) {
            Statement replacement = optimizeStatement(
                    statement,
                    inFunction,
                    loopDepth
            );

            if (replacement == null) {
                continue;
            }

            result.add(replacement);

            if (terminatesControlFlow(
                    replacement,
                    inFunction,
                    loopDepth
            )) {
                break;
            }
        }

        return result;
    }

    /**
     * Reconstructs a block containing optimized statements.
     */
    private Block optimizeBlock(
            Block original,
            boolean inFunction,
            int loopDepth
    ) {
        return new Block(
                optimizeStatements(
                        original.getStatements(),
                        inFunction,
                        loopDepth
                )
        );
    }

    /**
     * Dispatches a statement to its corresponding
     * optimization handler.
     *
     * @return the optimized statement, or null if it can be removed
     * @throws IllegalArgumentException if the statement is unsupported
     */
    private Statement optimizeStatement(
            Statement original,
            boolean inFunction,
            int loopDepth
    ) {
        if (original instanceof VariableDeclaration) {
            return optimizeDeclaration(
                    (VariableDeclaration) original
            );
        }

        if (original instanceof VariableDeclarationGroup) {
            return optimizeDeclarationGroup(
                    (VariableDeclarationGroup) original
            );
        }

        if (original instanceof Assignment) {
            return optimizeAssignment((Assignment) original);
        }

        if (original instanceof PrintStatement) {
            return new PrintStatement(
                    optimizeExpressions(
                            ((PrintStatement) original).getExpressions()
                    )
            );
        }

        if (original instanceof ReturnStatement) {
            return new ReturnStatement(
                    optimizeOptionalExpression(
                            ((ReturnStatement) original).getValue()
                    )
            );
        }

        if (original instanceof IfStatement) {
            return optimizeIf(
                    (IfStatement) original,
                    inFunction,
                    loopDepth
            );
        }

        if (original instanceof WhileLoop) {
            return optimizeWhile(
                    (WhileLoop) original,
                    inFunction,
                    loopDepth
            );
        }

        if (original instanceof ForLoop) {
            return optimizeFor(
                    (ForLoop) original,
                    inFunction,
                    loopDepth
            );
        }

        if (original instanceof InfiniteLoop) {
            return optimizeInfiniteLoop(
                    (InfiniteLoop) original,
                    inFunction,
                    loopDepth
            );
        }

        if (original instanceof ScopedBlock) {
            return new ScopedBlock(
                    optimizeBlock(
                            ((ScopedBlock) original).getBody(),
                            inFunction,
                            loopDepth
                    )
            );
        }

        if (original instanceof ExitStatement) {
            return original;
        }

        throw new IllegalArgumentException(
                "Unsupported statement: "
                        + original.getClass().getName()
        );
    }

    // ==================== Declarations and assignments ====================

    /**
     * Optimizes a variable initializer while preserving
     * the original declared identifier.
     *
     * <p>Unused declarations are not removed because their
     * initializers may produce side effects.
     */
    private VariableDeclaration optimizeDeclaration(
            VariableDeclaration declaration
    ) {
        return new VariableDeclaration(
                declaration.getIdentifier(),
                optimizeOptionalExpression(
                        declaration.getInitializer()
                )
        );
    }

    /**
     * Optimizes grouped variable declarations
     * while preserving their original order.
     */
    private VariableDeclarationGroup optimizeDeclarationGroup(
            VariableDeclarationGroup group
    ) {
        List<VariableDeclaration> declarations =
                new ArrayList<>();

        for (VariableDeclaration declaration
                : group.getDeclarations()) {

            declarations.add(
                    optimizeDeclaration(declaration)
            );
        }

        return new VariableDeclarationGroup(declarations);
    }

    /**
     * Optimizes both the assignment target and assigned value.
     *
     * <p>The target remains a Reference, preserving the
     * structural requirements of assignment nodes.
     */
    private Assignment optimizeAssignment(
            Assignment assignment
    ) {
        return new Assignment(
                optimizeReference(assignment.getTarget()),
                optimizeExpression(assignment.getValue())
        );
    }

    // ==================== Conditional optimization ====================

    /**
     * Optimizes a conditional statement and its branches.
     *
     * <p>If the optimized condition is a Boolean literal,
     * only the selected branch is retained.
     *
     * <p>The selected branch is wrapped in a ScopedBlock
     * to preserve lexical scope, shadowing and closure capture.
     *
     * @return the optimized conditional, a selected ScopedBlock,
     *         or null if no branch is selected
     */
    private Statement optimizeIf(
            IfStatement conditional,
            boolean inFunction,
            int loopDepth
    ) {
        Expression condition = optimizeExpression(
                conditional.getCondition()
        );

        if (condition instanceof BooleanLiteral) {
            boolean value =
                    ((BooleanLiteral) condition).getValue();

            Block selected;

            if (value) {
                selected = conditional.getThenBranch();
            } else {
                selected = conditional.getElseBranch() == null
                        ? null
                        : conditional.getElseBranch().getBody();
            }

            // A false condition without an else branch
            // produces no executable statement.
            if (selected == null) {
                return null;
            }

            // Preserve the lexical scope of the selected branch.
            return new ScopedBlock(
                    optimizeBlock(
                            selected,
                            inFunction,
                            loopDepth
                    )
            );
        }

        Block thenBranch = optimizeBlock(
                conditional.getThenBranch(),
                inFunction,
                loopDepth
        );

        Else elseBranch = conditional.getElseBranch() == null
                ? null
                : new Else(
                optimizeBlock(
                        conditional.getElseBranch().getBody(),
                        inFunction,
                        loopDepth
                )
        );

        return new IfStatement(
                condition,
                thenBranch,
                elseBranch,
                conditional.isShortForm()
        );
    }

    // ==================== Loop optimization ====================

    /**
     * Optimizes a while-loop condition and body.
     *
     * <p>The loop itself is preserved. Its body is optimized
     * with an incremented loop depth.
     */
    private WhileLoop optimizeWhile(
            WhileLoop loop,
            boolean inFunction,
            int loopDepth
    ) {
        return new WhileLoop(
                optimizeExpression(loop.getCondition()),
                optimizeBlock(
                        loop.getBody(),
                        inFunction,
                        loopDepth + 1
                )
        );
    }

    /**
     * Optimizes a for-loop iterable, optional range endpoint
     * and loop body.
     *
     * <p>The loop variable and original loop structure
     * are preserved.
     */
    private ForLoop optimizeFor(
            ForLoop loop,
            boolean inFunction,
            int loopDepth
    ) {
        return new ForLoop(
                loop.getVariable(),
                optimizeExpression(loop.getIterable()),
                optimizeOptionalExpression(loop.getRangeEnd()),
                optimizeBlock(
                        loop.getBody(),
                        inFunction,
                        loopDepth + 1
                )
        );
    }

    /**
     * Optimizes the body of an unconditional loop.
     *
     * <p>The loop is not assumed to terminate
     * the surrounding statement sequence.
     */
    private InfiniteLoop optimizeInfiniteLoop(
            InfiniteLoop loop,
            boolean inFunction,
            int loopDepth
    ) {
        return new InfiniteLoop(
                optimizeBlock(
                        loop.getBody(),
                        inFunction,
                        loopDepth + 1
                )
        );
    }

    // ==================== Control flow analysis ====================

    /**
     * Determines whether a statement prevents execution
     * of subsequent statements in the current sequence.
     *
     * <p>Return and exit statements are considered terminating
     * only within their valid semantic contexts.
     *
     * <p>A conditional terminates the current sequence only
     * when both of its branches terminate.
     *
     * <p>Loop statements are conservatively treated as
     * non-terminating with respect to the enclosing sequence.
     */
    private boolean terminatesControlFlow(
            Statement statement,
            boolean inFunction,
            int loopDepth
    ) {
        if (statement instanceof ReturnStatement) {
            return inFunction;
        }

        if (statement instanceof ExitStatement) {
            return loopDepth > 0;
        }

        if (statement instanceof ScopedBlock) {
            return terminatesControlFlow(
                    ((ScopedBlock) statement).getBody(),
                    inFunction,
                    loopDepth
            );
        }

        if (statement instanceof IfStatement) {
            IfStatement conditional = (IfStatement) statement;

            return conditional.getElseBranch() != null
                    && terminatesControlFlow(
                    conditional.getThenBranch(),
                    inFunction,
                    loopDepth
            )
                    && terminatesControlFlow(
                    conditional.getElseBranch().getBody(),
                    inFunction,
                    loopDepth
            );
        }

        return false;
    }

    /**
     * Checks whether an already optimized block terminates
     * the enclosing statement sequence.
     *
     * <p>Since unreachable trailing statements have already
     * been removed, inspecting the final statement is sufficient
     * for the supported termination rules.
     */
    private boolean terminatesControlFlow(
            Block block,
            boolean inFunction,
            int loopDepth
    ) {
        List<Statement> statements = block.getStatements();

        return !statements.isEmpty()
                && terminatesControlFlow(
                statements.get(statements.size() - 1),
                inFunction,
                loopDepth
        );
    }

    // ==================== Expression traversal ====================

    /**
     * Recursively optimizes an expression.
     *
     * <p>Immutable literals and identifiers may be reused.
     * Composite expressions are reconstructed from
     * their optimized children.
     *
     * @param original the original expression
     * @return the optimized expression
     * @throws IllegalArgumentException if the expression is unsupported
     */
    private Expression optimizeExpression(Expression original) {
        if (original instanceof Literal<?>
                || original instanceof Identifier) {

            return original;
        }

        if (original instanceof BinaryExpression) {
            return optimizeBinary(
                    (BinaryExpression) original
            );
        }

        if (original instanceof UnaryExpression) {
            return optimizeUnary(
                    (UnaryExpression) original
            );
        }

        if (original instanceof ArrayLiteral) {
            return new ArrayLiteral(
                    optimizeExpressions(
                            ((ArrayLiteral) original).getElements()
                    )
            );
        }

        if (original instanceof TupleLiteral) {
            return optimizeTuple((TupleLiteral) original);
        }

        if (original instanceof ArrayIndex) {
            return optimizeArrayIndex((ArrayIndex) original);
        }

        if (original instanceof TupleFieldAccess) {
            return optimizeTupleFieldAccess(
                    (TupleFieldAccess) original
            );
        }

        if (original instanceof FunctionCall) {
            return optimizeFunctionCall(
                    (FunctionCall) original
            );
        }

        if (original instanceof TypeCheckExpression) {
            return optimizeTypeCheck(
                    (TypeCheckExpression) original
            );
        }

        if (original instanceof FunctionLiteral) {
            return optimizeFunction(
                    (FunctionLiteral) original
            );
        }

        throw new IllegalArgumentException(
                "Unsupported expression: "
                        + original.getClass().getName()
        );
    }

    /**
     * Optimizes a sequence of expressions
     * while preserving their original order.
     */
    private List<Expression> optimizeExpressions(
            List<Expression> original
    ) {
        return original.stream()
                .map(this::optimizeExpression)
                .collect(Collectors.toList());
    }

    /**
     * Optimizes an optional expression while preserving null.
     *
     * <p>Used for optional variable initializers,
     * return values and range endpoints.
     */
    private Expression optimizeOptionalExpression(
            Expression original
    ) {
        return original == null
                ? null
                : optimizeExpression(original);
    }

    /**
     * Optimizes a reference expression.
     *
     * <p>Reference optimization preserves its structural category,
     * ensuring that assignment targets and reference chains
     * remain valid AST representations.
     */
    private Reference optimizeReference(Reference original) {
        return (Reference) optimizeExpression(original);
    }

    // ==================== Operator optimization ====================

    /**
     * Optimizes both operands of a binary expression
     * before attempting constant folding.
     *
     * <p>Children are processed before their parent,
     * enabling bottom-up constant folding.
     */
    private Expression optimizeBinary(
            BinaryExpression expression
    ) {
        Expression left = optimizeExpression(
                expression.getLeft()
        );

        Expression right = optimizeExpression(
                expression.getRight()
        );

        BinaryExpression rewritten = new BinaryExpression(
                expression.getOperator(),
                left,
                right
        );

        return ConstantFolder.foldBinary(rewritten);
    }

    /**
     * Optimizes the operand of a unary expression
     * before attempting constant folding.
     */
    private Expression optimizeUnary(
            UnaryExpression expression
    ) {
        UnaryExpression rewritten = new UnaryExpression(
                expression.getOperator(),
                optimizeExpression(expression.getOperand())
        );

        return ConstantFolder.foldUnary(rewritten);
    }

    // ==================== Collection optimization ====================

    /**
     * Optimizes the value expressions of tuple elements.
     *
     * <p>Element names and their original ordering
     * are preserved.
     */
    private TupleLiteral optimizeTuple(TupleLiteral tuple) {
        List<TupleElement> elements = new ArrayList<>();

        for (TupleElement element : tuple.getElements()) {
            elements.add(
                    new TupleElement(
                            element.getName(),
                            optimizeExpression(element.getValue())
                    )
            );
        }

        return new TupleLiteral(elements);
    }

    // ==================== Reference optimization ====================

    /**
     * Optimizes an array reference and its index expression.
     */
    private ArrayIndex optimizeArrayIndex(ArrayIndex index) {
        return new ArrayIndex(
                optimizeReference(index.getTarget()),
                optimizeExpression(index.getIndex())
        );
    }

    /**
     * Optimizes the target of a tuple field access
     * while preserving the original field selector.
     */
    private TupleFieldAccess optimizeTupleFieldAccess(
            TupleFieldAccess access
    ) {
        return new TupleFieldAccess(
                optimizeReference(access.getTarget()),
                access.getField()
        );
    }

    /**
     * Optimizes the callee and arguments of a function call.
     *
     * <p>The function is not executed during optimization.
     * Argument order and potential side effects are preserved.
     */
    private FunctionCall optimizeFunctionCall(
            FunctionCall call
    ) {
        return new FunctionCall(
                optimizeReference(call.getCallee()),
                optimizeExpressions(call.getArguments())
        );
    }

    /**
     * Optimizes the reference used in a type check
     * while preserving the original type indicator.
     */
    private TypeCheckExpression optimizeTypeCheck(
            TypeCheckExpression check
    ) {
        return new TypeCheckExpression(
                optimizeReference(check.getReference()),
                check.getType()
        );
    }

    // ==================== Function optimization ====================

    /**
     * Optimizes a function literal without executing it.
     *
     * <p>Preserves the original parameters and function body form.
     *
     * <p>Statement-based function bodies begin with an independent
     * function context and a loop depth of zero.
     * This prevents enclosing loops from affecting
     * control flow optimization inside nested functions.
     */
    private FunctionLiteral optimizeFunction(
            FunctionLiteral function
    ) {
        if (function.getBody() == null) {
            return new FunctionLiteral(
                    function.getParameters(),
                    optimizeExpression(
                            function.getExpressionBody()
                    )
            );
        }

        return new FunctionLiteral(
                function.getParameters(),
                optimizeBlock(
                        function.getBody(),
                        true,
                        0
                )
        );
    }
}