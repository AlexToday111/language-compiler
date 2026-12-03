package io.github.alextoday111.projectd.optimization;

import java.math.BigDecimal;

import io.github.alextoday111.projectd.ast.Expression;
import io.github.alextoday111.projectd.ast.Expression.*;
import io.github.alextoday111.projectd.ast.Literal.*;

/**
 * Performs conservative constant folding of unary
 * and binary AST expressions.
 *
 * <p>Replaces constant operations with equivalent literals
 * when their results can be safely computed at optimization time.
 *
 * <p>Operations involving overflow, division by zero,
 * uncertain rounding or unsupported operand types
 * are preserved for runtime evaluation.
 *
 * <p>This class is stateless and does not traverse the AST.
 */
final class ConstantFolder {

    private ConstantFolder() {
    }

    // ==================== Unary constant folding ====================

    /**
     * Attempts to fold a unary expression whose operand
     * has already been optimized.
     *
     * @param expression the unary expression to fold
     * @return the resulting literal or the original expression
     */
    static Expression foldUnary(UnaryExpression expression) {
        Expression operand = expression.getOperand();
        String operator = expression.getOperator();

        if (operand instanceof BooleanLiteral
                && operator.equals("not")) {

            return bool(!((BooleanLiteral) operand).getValue());
        }

        if (operand instanceof IntegerLiteral) {
            long value = ((IntegerLiteral) operand).getValue();

            if (operator.equals("+")) {
                return operand;
            }

            // Negating Long.MIN_VALUE would cause overflow.
            if (operator.equals("-") && value != Long.MIN_VALUE) {
                return integer(-value);
            }
        }

        if (operand instanceof RealLiteral) {
            double value = ((RealLiteral) operand).getValue();

            if (Double.isFinite(value)) {
                if (operator.equals("+")) {
                    return operand;
                }

                if (operator.equals("-")) {
                    return real(-value);
                }
            }
        }

        return expression;
    }

    // ==================== Binary constant folding ====================

    /**
     * Attempts to fold a binary expression based on
     * the types of its already optimized operands.
     *
     * @param expression the binary expression to fold
     * @return the resulting literal or the original expression
     */
    static Expression foldBinary(BinaryExpression expression) {
        Expression left = expression.getLeft();
        Expression right = expression.getRight();

        if (left instanceof BooleanLiteral
                && right instanceof BooleanLiteral) {

            return foldBooleanBinary(expression);
        }

        if (left instanceof IntegerLiteral
                && right instanceof IntegerLiteral) {

            return foldIntegerBinary(expression);
        }

        return foldNumericBinary(expression);
    }

    // ==================== Boolean operations ====================

    /**
     * Folds supported logical operations
     * between two Boolean literals.
     */
    private static Expression foldBooleanBinary(
            BinaryExpression expression
    ) {
        boolean left =
                ((BooleanLiteral) expression.getLeft()).getValue();

        boolean right =
                ((BooleanLiteral) expression.getRight()).getValue();

        switch (expression.getOperator()) {
            case "and":
                return bool(left && right);

            case "or":
                return bool(left || right);

            case "xor":
                return bool(left ^ right);

            default:
                return expression;
        }
    }

    // ==================== Integer operations ====================

    /**
     * Folds integer comparisons and arithmetic operations.
     *
     * <p>Checked arithmetic is used to prevent silent overflow.
     * Exceptional operations remain available for runtime evaluation.
     *
     * <p>Integer division follows floor division semantics
     * rather than Java's truncation toward zero.
     */
    private static Expression foldIntegerBinary(
            BinaryExpression expression
    ) {
        long left =
                ((IntegerLiteral) expression.getLeft()).getValue();

        long right =
                ((IntegerLiteral) expression.getRight()).getValue();

        String operator = expression.getOperator();

        Boolean comparison = compare(
                operator,
                Long.compare(left, right)
        );

        if (comparison != null) {
            return bool(comparison);
        }

        try {
            switch (operator) {
                case "+":
                    return integer(Math.addExact(left, right));

                case "-":
                    return integer(Math.subtractExact(left, right));

                case "*":
                    return integer(Math.multiplyExact(left, right));

                case "/":
                    // Preserve division by zero and overflow.
                    if (right != 0
                            && !(left == Long.MIN_VALUE
                            && right == -1)) {

                        return integer(Math.floorDiv(left, right));
                    }

                    break;

                default:
                    break;
            }

        } catch (ArithmeticException overflow) {
            // Preserve the operation so that runtime can report it.
            return expression;
        }

        return expression;
    }

    // ==================== Real and mixed numeric operations ====================

    /**
     * Attempts to fold real and mixed numeric operations.
     *
     * <p>Uses exact decimal representations of numeric operands
     * to determine whether an operation can be safely folded
     * without introducing additional rounding.
     *
     * <p>Unsupported operands, non-finite numbers,
     * signed-zero-sensitive operations and inexact results
     * are preserved.
     */
    private static Expression foldNumericBinary(
            BinaryExpression expression
    ) {
        BigDecimal left = exactNumber(expression.getLeft());
        BigDecimal right = exactNumber(expression.getRight());

        if (left == null || right == null) {
            return expression;
        }

        String operator = expression.getOperator();

        Boolean comparison = compare(
                operator,
                left.compareTo(right)
        );

        if (comparison != null) {
            return bool(comparison);
        }

        // Preserve arithmetic involving positive or negative zero.
        if (left.signum() == 0 || right.signum() == 0) {
            return expression;
        }

        try {
            BigDecimal result;

            switch (operator) {
                case "+":
                    result = left.add(right);
                    break;

                case "-":
                    result = left.subtract(right);
                    break;

                case "*":
                    result = left.multiply(right);
                    break;

                case "/":
                    result = left.divide(right);
                    break;

                default:
                    return expression;
            }

            double value = result.doubleValue();

            // Fold only exactly representable, finite,
            // non-zero double results.
            if (value != 0
                    && Double.isFinite(value)
                    && new BigDecimal(value).compareTo(result) == 0) {

                return real(value);
            }

        } catch (ArithmeticException exception) {
            // Preserve inexact divisions and exceptional operations.
            return expression;
        }

        return expression;
    }

    // ==================== Numeric representation ====================

    /**
     * Converts a numeric literal into an exact decimal representation.
     *
     * <p>Real literals are converted using their actual binary
     * floating-point values.
     *
     * <p>Integer literals are accepted only if they can also be
     * represented exactly as doubles, preserving the existing
     * conservative mixed-numeric folding policy.
     *
     * @param expression the expression to convert
     * @return the exact numeric representation,
     *         or null if conversion is unsupported or unsafe
     */
    private static BigDecimal exactNumber(Expression expression) {
        if (expression instanceof RealLiteral) {
            double value =
                    ((RealLiteral) expression).getValue();

            return Double.isFinite(value)
                    ? new BigDecimal(value)
                    : null;
        }

        if (expression instanceof IntegerLiteral) {
            long value =
                    ((IntegerLiteral) expression).getValue();

            BigDecimal exact = BigDecimal.valueOf(value);
            BigDecimal converted = new BigDecimal((double) value);

            return converted.compareTo(exact) == 0
                    ? exact
                    : null;
        }

        return null;
    }

    // ==================== Numeric comparisons ====================

    /**
     * Evaluates a comparison operator using the result
     * of a numeric comparison.
     *
     * @param operator the comparison operator
     * @param comparison a negative, zero or positive comparison result
     * @return the comparison result,
     *         or null if the operator is not a comparison
     */
    private static Boolean compare(
            String operator,
            int comparison
    ) {
        switch (operator) {
            case "<":
                return comparison < 0;

            case "<=":
                return comparison <= 0;

            case ">":
                return comparison > 0;

            case ">=":
                return comparison >= 0;

            case "=":
                return comparison == 0;

            case "/=":
                return comparison != 0;

            default:
                return null;
        }
    }

    // ==================== Literal factories ====================

    /**
     * Creates an integer literal with a generated lexeme.
     */
    private static IntegerLiteral integer(long value) {
        return new IntegerLiteral(
                value,
                Long.toString(value)
        );
    }

    /**
     * Creates a real literal with a generated lexeme.
     */
    private static RealLiteral real(double value) {
        return new RealLiteral(
                value,
                Double.toString(value)
        );
    }

    /**
     * Creates a Boolean literal with a generated lexeme.
     */
    private static BooleanLiteral bool(boolean value) {
        return new BooleanLiteral(
                value,
                Boolean.toString(value)
        );
    }
}