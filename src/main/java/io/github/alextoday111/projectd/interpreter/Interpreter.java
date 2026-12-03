package io.github.alextoday111.projectd.interpreter;

import java.io.PrintStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.StringJoiner;
import java.util.function.Consumer;

import io.github.alextoday111.projectd.ast.*;
import io.github.alextoday111.projectd.ast.Expression.*;
import io.github.alextoday111.projectd.ast.Literal.*;
import io.github.alextoday111.projectd.ast.Reference.*;
import io.github.alextoday111.projectd.ast.Statement.*;

import io.github.alextoday111.projectd.runtime.Environment;
import io.github.alextoday111.projectd.runtime.RuntimeError;
import io.github.alextoday111.projectd.runtime.Value;
import io.github.alextoday111.projectd.runtime.Value.Array;
import io.github.alextoday111.projectd.runtime.Value.Function;
import io.github.alextoday111.projectd.runtime.Value.Scalar;
import io.github.alextoday111.projectd.runtime.Value.Tuple;

/**
 * Executes programs directly from their abstract syntax trees.
 *
 * <p>Implements a tree-walking interpreter supporting:
 *
 * <ul>
 *     <li>Variable declarations and assignments.</li>
 *     <li>Lexical scopes and closures.</li>
 *     <li>Conditional statements and loops.</li>
 *     <li>Expression evaluation and dynamic type checking.</li>
 *     <li>Mutable arrays and tuples.</li>
 *     <li>First-class functions and recursion.</li>
 * </ul>
 *
 * <p>Runtime state is represented by {@link Environment}
 * and {@link Value}.
 *
 * <p>Non-local control flow is implemented using internal
 * {@link ControlFlow} signals.
 */
public final class Interpreter {

    private final PrintStream output;

    /**
     * Creates an interpreter with the supplied output stream.
     *
     * @param output the destination for program output
     */
    public Interpreter(PrintStream output) {
        this.output = Objects.requireNonNull(output);
    }

    // ==================== Public API ====================

    /**
     * Executes a program in a fresh root environment.
     *
     * <p>Semantic validation should normally be performed
     * before invoking this method.
     *
     * <p>Control flow signals escaping the program boundary
     * are converted into runtime errors.
     *
     * @param program the program to execute
     * @throws RuntimeError if execution violates runtime rules
     */
    public void execute(Program program) {
        try {
            executeStatements(
                    program.getStatements(),
                    new Environment(null)
            );

        } catch (ControlFlow.Return signal) {
            throw new RuntimeError(
                    "return is only valid inside a function"
            );

        } catch (ControlFlow.Exit signal) {
            throw new RuntimeError(
                    "exit is only valid inside a loop in the current function"
            );
        }
    }

    // ==================== Statement execution ====================

    /**
     * Executes a sequence of statements in their original order.
     */
    private void executeStatements(
            List<? extends Statement> statements,
            Environment environment
    ) {
        for (Statement statement : statements) {
            executeStatement(statement, environment);
        }
    }

    /**
     * Dispatches a statement to its corresponding execution handler.
     */
    private void executeStatement(
            Statement statement,
            Environment environment
    ) {
        if (statement instanceof VariableDeclaration) {
            executeDeclaration(
                    (VariableDeclaration) statement,
                    environment
            );

        } else if (statement instanceof VariableDeclarationGroup) {
            executeStatements(
                    ((VariableDeclarationGroup) statement)
                            .getDeclarations(),
                    environment
            );

        } else if (statement instanceof Assignment) {
            executeAssignment(
                    (Assignment) statement,
                    environment
            );

        } else if (statement instanceof PrintStatement) {
            executePrint(
                    (PrintStatement) statement,
                    environment
            );

        } else if (statement instanceof IfStatement) {
            executeIf(
                    (IfStatement) statement,
                    environment
            );

        } else if (statement instanceof ScopedBlock) {
            executeBlock(
                    ((ScopedBlock) statement).getBody(),
                    environment
            );

        } else if (statement instanceof ReturnStatement) {
            executeReturn(
                    (ReturnStatement) statement,
                    environment
            );

        } else if (statement instanceof ExitStatement) {
            throw ControlFlow.Exit.INSTANCE;

        } else {
            executeLoop(statement, environment);
        }
    }

    /**
     * Executes a block inside a new child lexical environment.
     */
    private void executeBlock(
            Block block,
            Environment environment
    ) {
        executeStatements(
                block.getStatements(),
                new Environment(environment)
        );
    }

    // ==================== Variable declarations ====================

    /**
     * Declares a variable and evaluates its optional initializer.
     *
     * <p>The variable is initially bound to none before its
     * initializer is evaluated. This supports self-references,
     * recursive functions and closure capture.
     */
    private void executeDeclaration(
            VariableDeclaration declaration,
            Environment environment
    ) {
        String name = declaration.getIdentifier().getName();

        environment.define(name, Value.NONE);

        if (declaration.getInitializer() != null) {
            Value value = evaluate(
                    declaration.getInitializer(),
                    environment
            );

            environment.assign(name, value);
        }
    }

    // ==================== Assignment ====================

    /**
     * Executes an assignment.
     *
     * <p>The assignment target is prepared before the right-hand
     * expression is evaluated.
     */
    private void executeAssignment(
            Assignment assignment,
            Environment environment
    ) {
        Consumer<Value> target = assignmentTarget(
                assignment.getTarget(),
                environment
        );

        Value value = evaluate(
                assignment.getValue(),
                environment
        );

        target.accept(value);
    }

    /**
     * Prepares a writable assignment target.
     *
     * <p>Array receivers, indices and tuple field locations
     * are evaluated before the assigned expression.
     *
     * <p>The returned consumer performs the final write without
     * reevaluating these target expressions. Identifier targets
     * resolve their binding when the consumer performs the write.
     *
     * @throws RuntimeError if the target is not assignable
     */
    private Consumer<Value> assignmentTarget(
            Reference target,
            Environment environment
    ) {
        if (target instanceof Identifier) {
            String name = ((Identifier) target).getName();

            return value -> environment.assign(name, value);
        }

        if (target instanceof ArrayIndex) {
            ArrayIndex index = (ArrayIndex) target;

            Array array = array(
                    evaluate(index.getTarget(), environment)
            );

            long key = arrayKey(
                    evaluate(index.getIndex(), environment)
            );

            return value -> array.set(key, value);
        }

        if (target instanceof TupleFieldAccess) {
            TupleFieldAccess access = (TupleFieldAccess) target;

            Tuple tuple = tuple(
                    evaluate(access.getTarget(), environment)
            );

            int index = tupleIndex(tuple, access);

            return value -> tuple.set(index, value);
        }

        throw new RuntimeError(
                "Invalid assignment target: "
                        + target.getClass().getSimpleName()
        );
    }

    // ==================== Conditional execution ====================

    /**
     * Evaluates a conditional statement and executes
     * only its selected branch.
     *
     * <p>The condition must produce a Boolean value.
     * Each executed branch receives a child environment.
     */
    private void executeIf(
            IfStatement conditional,
            Environment environment
    ) {
        boolean condition = booleanValue(
                evaluate(conditional.getCondition(), environment),
                "if condition"
        );

        if (condition) {
            executeBlock(
                    conditional.getThenBranch(),
                    environment
            );

        } else if (conditional.getElseBranch() != null) {
            executeBlock(
                    conditional.getElseBranch().getBody(),
                    environment
            );
        }
    }

    // ==================== Output ====================

    /**
     * Evaluates print arguments from left to right
     * and writes their textual representations on one line.
     */
    private void executePrint(
            PrintStatement statement,
            Environment environment
    ) {
        StringJoiner line = new StringJoiner(" ");

        for (Expression expression : statement.getExpressions()) {
            line.add(
                    evaluate(expression, environment).toString()
            );
        }

        output.println(line);
    }

    // ==================== Control flow ====================

    /**
     * Evaluates an optional return expression and transfers
     * control to the current function invocation.
     *
     * <p>A return without an expression produces none.
     */
    private void executeReturn(
            ReturnStatement statement,
            Environment environment
    ) {
        Expression expression = statement.getValue();

        Value result = expression == null
                ? Value.NONE
                : evaluate(expression, environment);

        throw new ControlFlow.Return(result);
    }

    // ==================== Loop execution ====================

    /**
     * Dispatches loop statements and handles loop termination.
     *
     * <p>Only exit signals are intercepted here.
     * Return signals propagate to the enclosing function.
     */
    private void executeLoop(
            Statement statement,
            Environment environment
    ) {
        try {
            if (statement instanceof WhileLoop) {
                executeWhile(
                        (WhileLoop) statement,
                        environment
                );

            } else if (statement instanceof InfiniteLoop) {
                executeInfiniteLoop(
                        (InfiniteLoop) statement,
                        environment
                );

            } else if (statement instanceof ForLoop) {
                executeFor(
                        (ForLoop) statement,
                        environment
                );

            } else {
                throw new RuntimeError(
                        "Unsupported statement "
                                + statement.getClass().getSimpleName()
                );
            }

        } catch (ControlFlow.Exit signal) {
            // The nearest enclosing loop consumes the exit signal.
        }
    }

    /**
     * Executes a while-loop while its condition remains true.
     *
     * <p>The condition is reevaluated before each iteration.
     * Every iteration receives a new lexical environment.
     */
    private void executeWhile(
            WhileLoop loop,
            Environment environment
    ) {
        while (booleanValue(
                evaluate(loop.getCondition(), environment),
                "while condition"
        )) {
            executeBlock(loop.getBody(), environment);
        }
    }

    /**
     * Executes an unconditional loop until a control flow
     * signal or runtime error interrupts execution.
     */
    private void executeInfiniteLoop(
            InfiniteLoop loop,
            Environment environment
    ) {
        while (true) {
            executeBlock(loop.getBody(), environment);
        }
    }

    /**
     * Executes a for-loop over an inclusive integer range,
     * an array or a tuple.
     *
     * <p>Range endpoints are evaluated once.
     * Collection iteration uses a shallow snapshot of values.
     */
    private void executeFor(
            ForLoop loop,
            Environment environment
    ) {
        Value iterable = evaluate(
                loop.getIterable(),
                environment
        );

        if (loop.getRangeEnd() != null) {
            executeRangeLoop(loop, iterable, environment);
            return;
        }

        List<Value> values;

        if (iterable instanceof Array) {
            values = ((Array) iterable).values();

        } else if (iterable instanceof Tuple) {
            values = ((Tuple) iterable).values();

        } else {
            throw new RuntimeError(
                    "for requires an integer range, array or tuple, found "
                            + type(iterable)
            );
        }

        for (Value value : values) {
            executeIteration(loop, environment, value);
        }
    }

    /**
     * Executes an inclusive ascending integer range.
     *
     * <p>The explicit termination check prevents overflow
     * when the range ends at Long.MAX_VALUE.
     */
    private void executeRangeLoop(
            ForLoop loop,
            Value iterable,
            Environment environment
    ) {
        long start = integerValue(
                iterable,
                "for range start"
        );

        long end = integerValue(
                evaluate(loop.getRangeEnd(), environment),
                "for range end"
        );

        for (long index = start; index <= end; index++) {
            executeIteration(
                    loop,
                    environment,
                    Value.integer(index)
            );

            if (index == end) {
                break;
            }
        }
    }

    /**
     * Executes one for-loop iteration.
     *
     * <p>The iteration variable and loop body share a fresh
     * lexical environment, allowing closures created during
     * different iterations to capture independent bindings.
     */
    private void executeIteration(
            ForLoop loop,
            Environment environment,
            Value value
    ) {
        Environment iteration = new Environment(environment);

        if (loop.getVariable() != null) {
            iteration.define(
                    loop.getVariable().getName(),
                    value
            );
        }

        executeStatements(
                loop.getBody().getStatements(),
                iteration
        );
    }

    // ==================== Expression evaluation ====================

    /**
     * Evaluates an expression in the supplied environment.
     *
     * <p>Simple literals are converted directly to runtime values,
     * while composite expressions are delegated to specialized
     * evaluation methods.
     *
     * @return the evaluated runtime value
     */
    private Value evaluate(
            Expression expression,
            Environment environment
    ) {
        if (expression instanceof IntegerLiteral) {
            return Value.integer(
                    ((IntegerLiteral) expression).getValue()
            );
        }

        if (expression instanceof RealLiteral) {
            return finiteReal(
                    ((RealLiteral) expression).getValue(),
                    "real literal"
            );
        }

        if (expression instanceof BooleanLiteral) {
            return Value.bool(
                    ((BooleanLiteral) expression).getValue()
            );
        }

        if (expression instanceof StringLiteral) {
            return Value.string(
                    ((StringLiteral) expression).getValue()
            );
        }

        if (expression instanceof NoneLiteral) {
            return Value.NONE;
        }

        if (expression instanceof Identifier) {
            return environment.get(
                    ((Identifier) expression).getName()
            );
        }

        if (expression instanceof UnaryExpression) {
            return evaluateUnary(
                    (UnaryExpression) expression,
                    environment
            );
        }

        if (expression instanceof BinaryExpression) {
            return evaluateBinary(
                    (BinaryExpression) expression,
                    environment
            );
        }

        if (expression instanceof TypeCheckExpression) {
            return evaluateTypeCheck(
                    (TypeCheckExpression) expression,
                    environment
            );
        }

        if (expression instanceof ArrayLiteral) {
            return evaluateArrayLiteral(
                    (ArrayLiteral) expression,
                    environment
            );
        }

        if (expression instanceof TupleLiteral) {
            return evaluateTupleLiteral(
                    (TupleLiteral) expression,
                    environment
            );
        }

        if (expression instanceof ArrayIndex) {
            return evaluateArrayIndex(
                    (ArrayIndex) expression,
                    environment
            );
        }

        if (expression instanceof TupleFieldAccess) {
            return evaluateTupleField(
                    (TupleFieldAccess) expression,
                    environment
            );
        }

        if (expression instanceof FunctionLiteral) {
            return new Function(
                    (FunctionLiteral) expression,
                    environment
            );
        }

        if (expression instanceof FunctionCall) {
            return call(
                    (FunctionCall) expression,
                    environment
            );
        }

        throw new RuntimeError(
                "Unsupported expression "
                        + expression.getClass().getSimpleName()
        );
    }

    // ==================== Dynamic type checking ====================

    /**
     * Evaluates a runtime type-check expression.
     *
     * <p>The actual value type is compared with the
     * requested AST type indicator.
     */
    private Value evaluateTypeCheck(
            TypeCheckExpression check,
            Environment environment
    ) {
        Value value = evaluate(
                check.getReference(),
                environment
        );

        return Value.bool(
                value.getType() == check.getType()
        );
    }

    // ==================== Collection evaluation ====================

    /**
     * Evaluates array elements from left to right
     * and creates a new one-based runtime array.
     */
    private Array evaluateArrayLiteral(
            ArrayLiteral literal,
            Environment environment
    ) {
        Array array = new Array();

        long key = 1;

        for (Expression element : literal.getElements()) {
            array.set(
                    key++,
                    evaluate(element, environment)
            );
        }

        return array;
    }

    /**
     * Evaluates tuple fields in their original order.
     *
     * <p>Optional field names are preserved as structural labels.
     */
    private Tuple evaluateTupleLiteral(
            TupleLiteral literal,
            Environment environment
    ) {
        List<String> names = new ArrayList<>();
        List<Value> fields = new ArrayList<>();

        for (TupleElement element : literal.getElements()) {
            names.add(
                    element.getName() == null
                            ? null
                            : element.getName().getName()
            );

            fields.add(
                    evaluate(element.getValue(), environment)
            );
        }

        return new Tuple(names, fields);
    }

    // ==================== Reference evaluation ====================

    /**
     * Evaluates an array receiver and index,
     * then retrieves the referenced element.
     */
    private Value evaluateArrayIndex(
            ArrayIndex index,
            Environment environment
    ) {
        Array array = array(
                evaluate(index.getTarget(), environment)
        );

        long key = arrayKey(
                evaluate(index.getIndex(), environment)
        );

        return array.get(key);
    }

    /**
     * Evaluates a tuple receiver and resolves
     * the requested named or positional field.
     */
    private Value evaluateTupleField(
            TupleFieldAccess access,
            Environment environment
    ) {
        Tuple tuple = tuple(
                evaluate(access.getTarget(), environment)
        );

        return tuple.get(tupleIndex(tuple, access));
    }

    // ==================== Function invocation ====================

    /**
     * Invokes a first-class function value.
     *
     * <p>The callee is evaluated in the caller's environment.
     * Function arity is checked before argument evaluation.
     *
     * <p>Arguments are evaluated from left to right in the caller's
     * environment, then bound in a new invocation environment.
     *
     * <p>The invocation environment inherits from the captured
     * lexical closure rather than the caller's environment.
     *
     * <p>Return signals are consumed at this boundary, while exit
     * signals escaping a function are treated as runtime errors.
     */
    private Value call(
            FunctionCall call,
            Environment caller
    ) {
        Value callee = evaluate(
                call.getCallee(),
                caller
        );

        if (!(callee instanceof Function)) {
            throw new RuntimeError(
                    "Cannot call value of type " + type(callee)
            );
        }

        Function function = (Function) callee;
        FunctionLiteral literal = function.getLiteral();

        List<Identifier> parameters =
                literal.getParameters().getIdentifiers();

        List<Expression> arguments =
                call.getArguments();

        if (parameters.size() != arguments.size()) {
            throw new RuntimeError(
                    "Function expects "
                            + parameters.size()
                            + " argument(s), got "
                            + arguments.size()
            );
        }

        Environment invocation = new Environment(
                function.getClosure()
        );

        for (int i = 0; i < arguments.size(); i++) {
            invocation.define(
                    parameters.get(i).getName(),
                    evaluate(arguments.get(i), caller)
            );
        }

        // Expression-bodied functions return their evaluated result.
        if (literal.getExpressionBody() != null) {
            return evaluate(
                    literal.getExpressionBody(),
                    invocation
            );
        }

        // Statement-bodied functions use explicit return signals.
        try {
            executeStatements(
                    literal.getBody().getStatements(),
                    invocation
            );

        } catch (ControlFlow.Return signal) {
            return signal.value;

        } catch (ControlFlow.Exit signal) {
            throw new RuntimeError(
                    "exit is only valid inside a loop in the current function"
            );
        }

        // Implicit return when the function body completes normally.
        return Value.NONE;
    }

    // ==================== Unary operations ====================

    /**
     * Evaluates a unary operation.
     *
     * <p>Supports logical negation and numeric unary signs.
     * Integer negation is checked for overflow.
     */
    private Value evaluateUnary(
            UnaryExpression unary,
            Environment environment
    ) {
        Value operand = evaluate(
                unary.getOperand(),
                environment
        );

        String operator = unary.getOperator();

        if (operator.equals("not")) {
            return Value.bool(
                    !booleanValue(operand, "'not'")
            );
        }

        if (isNumeric(operand)) {
            if (operator.equals("+")) {
                return operand;
            }

            if (operator.equals("-")) {
                if (operand.getType() == TypeIndicator.REAL) {
                    return Value.real(
                            -number(operand).doubleValue()
                    );
                }

                try {
                    return Value.integer(
                            Math.negateExact(
                                    number(operand).longValue()
                            )
                    );

                } catch (ArithmeticException overflow) {
                    throw new RuntimeError(
                            "Integer overflow for unary '-'"
                    );
                }
            }
        }

        throw new RuntimeError(
                "Invalid operand for unary '"
                        + operator + "': " + type(operand)
        );
    }

    // ==================== Binary operations ====================

    /**
     * Evaluates a binary operation from left to right.
     *
     * <p>Logical and/or use short-circuit evaluation.
     * Logical xor evaluates both Boolean operands.
     *
     * <p>Other operators delegate to applyBinary()
     * after both operands have been evaluated.
     */
    private Value evaluateBinary(
            BinaryExpression binary,
            Environment environment
    ) {
        String operator = binary.getOperator();

        Value left = evaluate(
                binary.getLeft(),
                environment
        );

        switch (operator) {
            case "and":
                return Value.bool(
                        booleanValue(left, "'and'")
                                && booleanValue(
                                evaluate(
                                        binary.getRight(),
                                        environment
                                ),
                                "'and'"
                        )
                );

            case "or":
                return Value.bool(
                        booleanValue(left, "'or'")
                                || booleanValue(
                                evaluate(
                                        binary.getRight(),
                                        environment
                                ),
                                "'or'"
                        )
                );

            case "xor":
                return Value.bool(
                        booleanValue(left, "'xor'")
                                ^ booleanValue(
                                evaluate(
                                        binary.getRight(),
                                        environment
                                ),
                                "'xor'"
                        )
                );

            default:
                return applyBinary(
                        operator,
                        left,
                        evaluate(binary.getRight(), environment)
                );
        }
    }

    /**
     * Applies a non-short-circuit binary operator
     * to two already evaluated runtime values.
     *
     * <p>Supports arithmetic, comparisons, string concatenation,
     * collection concatenation and scalar equality.
     *
     * @throws RuntimeError if the operand combination is unsupported
     */
    private Value applyBinary(
            String operator,
            Value left,
            Value right
    ) {
        if (left == Value.NONE || right == Value.NONE) {
            throw invalidOperands(operator, left, right);
        }

        if (operator.equals("+")) {
            if (left.getType() == TypeIndicator.STRING
                    || right.getType() == TypeIndicator.STRING) {

                return Value.string(left.toString() + right);
            }

            if (left instanceof Array && right instanceof Array) {
                return ((Array) left).concat((Array) right);
            }

            if (left instanceof Tuple && right instanceof Tuple) {
                return ((Tuple) left).concat((Tuple) right);
            }
        }

        if (isNumeric(left) && isNumeric(right)) {
            switch (operator) {
                case "+":
                case "-":
                case "*":
                case "/":
                    return arithmetic(operator, left, right);

                case "<":
                    return Value.bool(
                            compareNumbers(left, right) < 0
                    );

                case "<=":
                    return Value.bool(
                            compareNumbers(left, right) <= 0
                    );

                case ">":
                    return Value.bool(
                            compareNumbers(left, right) > 0
                    );

                case ">=":
                    return Value.bool(
                            compareNumbers(left, right) >= 0
                    );

                case "=":
                    return Value.bool(
                            compareNumbers(left, right) == 0
                    );

                case "/=":
                    return Value.bool(
                            compareNumbers(left, right) != 0
                    );

                default:
                    break;
            }
        }

        if ((operator.equals("=") || operator.equals("/="))
                && left.getType() == right.getType()
                && left instanceof Scalar<?>) {

            boolean equal = ((Scalar<?>) left).getValue()
                    .equals(((Scalar<?>) right).getValue());

            return Value.bool(
                    operator.equals("=") == equal
            );
        }

        throw invalidOperands(operator, left, right);
    }

    // ==================== Numeric arithmetic ====================

    /**
     * Dispatches arithmetic operations according to operand types.
     *
     * <p>Two integer operands produce integer arithmetic.
     * Operations involving a real operand use double arithmetic.
     */
    private Value arithmetic(
            String operator,
            Value left,
            Value right
    ) {
        if (left.getType() == TypeIndicator.INT
                && right.getType() == TypeIndicator.INT) {

            return integerArithmetic(operator, left, right);
        }

        return realArithmetic(operator, left, right);
    }

    /**
     * Performs checked integer arithmetic.
     *
     * <p>Division rounds toward negative infinity.
     * Overflow and division by zero are reported as runtime errors.
     */
    private Value integerArithmetic(
            String operator,
            Value left,
            Value right
    ) {
        long a = number(left).longValue();
        long b = number(right).longValue();

        try {
            switch (operator) {
                case "+":
                    return Value.integer(Math.addExact(a, b));

                case "-":
                    return Value.integer(Math.subtractExact(a, b));

                case "*":
                    return Value.integer(Math.multiplyExact(a, b));

                case "/":
                    if (b == 0) {
                        throw new RuntimeError("Division by zero");
                    }

                    if (a == Long.MIN_VALUE && b == -1) {
                        throw new ArithmeticException();
                    }

                    return Value.integer(Math.floorDiv(a, b));

                default:
                    throw invalidOperands(operator, left, right);
            }

        } catch (ArithmeticException overflow) {
            throw new RuntimeError(
                    "Integer overflow for '" + operator + "'"
            );
        }
    }

    /**
     * Performs real or mixed numeric arithmetic.
     *
     * <p>Operands are converted to double.
     * Division by zero and non-finite results are rejected.
     */
    private Value realArithmetic(
            String operator,
            Value left,
            Value right
    ) {
        double a = number(left).doubleValue();
        double b = number(right).doubleValue();

        double result;

        switch (operator) {
            case "+":
                result = a + b;
                break;

            case "-":
                result = a - b;
                break;

            case "*":
                result = a * b;
                break;

            case "/":
                if (b == 0) {
                    throw new RuntimeError("Division by zero");
                }

                result = a / b;
                break;

            default:
                throw invalidOperands(operator, left, right);
        }

        return finiteReal(result, "'" + operator + "'");
    }

    // ==================== Numeric comparison ====================

    /**
     * Compares two numeric values.
     *
     * <p>Mixed integer/real comparisons use exact decimal
     * representations to avoid losing precision when converting
     * large integers to double.
     *
     * <p>Positive and negative floating-point zero
     * are considered equal.
     */
    private static int compareNumbers(
            Value left,
            Value right
    ) {
        Number a = number(left);
        Number b = number(right);

        if (left.getType() != right.getType()) {
            return exactNumber(a).compareTo(exactNumber(b));
        }

        if (left.getType() == TypeIndicator.INT) {
            return Long.compare(
                    a.longValue(),
                    b.longValue()
            );
        }

        return a.doubleValue() == b.doubleValue()
                ? 0
                : Double.compare(
                a.doubleValue(),
                b.doubleValue()
        );
    }

    /**
     * Obtains an exact decimal representation of a numeric value.
     *
     * <p>Integer values retain their full precision.
     * Real values retain their actual binary floating-point value.
     */
    private static BigDecimal exactNumber(Number number) {
        return number instanceof Long
                ? BigDecimal.valueOf(number.longValue())
                : new BigDecimal(number.doubleValue());
    }

    /**
     * Creates a real runtime value after validating finiteness.
     *
     * @throws RuntimeError if the result is NaN or infinite
     */
    private static Value finiteReal(
            double value,
            String operation
    ) {
        if (!Double.isFinite(value)) {
            throw new RuntimeError(
                    "Non-finite real value for " + operation
            );
        }

        return Value.real(value);
    }

    // ==================== Runtime type validation ====================

    /**
     * Checks whether a value has an integer or real runtime type.
     */
    private static boolean isNumeric(Value value) {
        return value.getType() == TypeIndicator.INT
                || value.getType() == TypeIndicator.REAL;
    }

    /**
     * Extracts the underlying Java numeric value.
     *
     * <p>The caller must ensure that the value is numeric.
     */
    private static Number number(Value value) {
        return (Number) ((Scalar<?>) value).getValue();
    }

    /**
     * Extracts an integer value after validating its runtime type.
     */
    private static long integerValue(
            Value value,
            String operation
    ) {
        if (value.getType() != TypeIndicator.INT) {
            throw new RuntimeError(
                    operation + " requires int, found " + type(value)
            );
        }

        return number(value).longValue();
    }

    /**
     * Extracts a Boolean value after validating its runtime type.
     */
    private static boolean booleanValue(
            Value value,
            String operation
    ) {
        if (value.getType() != TypeIndicator.BOOL) {
            throw new RuntimeError(
                    operation + " requires bool, found " + type(value)
            );
        }

        return (Boolean) ((Scalar<?>) value).getValue();
    }

    // ==================== Collection validation ====================

    /**
     * Validates that a runtime value is an array.
     */
    private static Array array(Value value) {
        if (!(value instanceof Array)) {
            throw new RuntimeError(
                    "Array indexing requires [], found " + type(value)
            );
        }

        return (Array) value;
    }

    /**
     * Validates and extracts a positive integer array index.
     */
    private static long arrayKey(Value value) {
        long key = integerValue(value, "Array index");

        if (key < 1) {
            throw new RuntimeError(
                    "Array index must be positive, found " + key
            );
        }

        return key;
    }

    /**
     * Validates that a runtime value is a tuple.
     */
    private static Tuple tuple(Value value) {
        if (!(value instanceof Tuple)) {
            throw new RuntimeError(
                    "Tuple field access requires {}, found " + type(value)
            );
        }

        return (Tuple) value;
    }

    /**
     * Resolves an AST tuple field selector
     * to its internal runtime index.
     */
    private static int tupleIndex(
            Tuple tuple,
            TupleFieldAccess access
    ) {
        return tuple.index(
                access.getField().getName(),
                access.getField().getPosition()
        );
    }

    // ==================== Diagnostics ====================

    /**
     * Returns the language-level spelling of a runtime type.
     */
    private static String type(Value value) {
        return value.getType().getSpelling();
    }

    /**
     * Creates a diagnostic for an unsupported binary operation.
     */
    private static RuntimeError invalidOperands(
            String operator,
            Value left,
            Value right
    ) {
        return new RuntimeError(
                "Invalid operands for '"
                        + operator + "': "
                        + type(left) + " and " + type(right)
        );
    }
}