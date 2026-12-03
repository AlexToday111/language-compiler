package io.github.alextoday111.projectd.parser;

import java.util.ArrayList;
import java.util.List;

import io.github.alextoday111.projectd.ast.*;
import io.github.alextoday111.projectd.ast.Expression.*;
import io.github.alextoday111.projectd.ast.Literal.*;
import io.github.alextoday111.projectd.ast.Reference.*;
import io.github.alextoday111.projectd.ast.Statement.*;
import io.github.alextoday111.projectd.lexer.Token;
import io.github.alextoday111.projectd.lexer.TokenType;

import static io.github.alextoday111.projectd.lexer.TokenType.*;

/**
 * Recursive-descent parser for the D programming language.
 *
 * <p>Constructs an abstract syntax tree according to the
 * language grammar defined in docs/grammar.ebnf.
 *
 * <p>Operator precedence is represented by a hierarchy
 * of expression parsing methods.
 */
public final class Parser {

    private final TokenStream stream;

    public Parser(List<Token> tokens) {
        this.stream = new TokenStream(tokens);
    }

    // ==================== Program ====================

    /**
     * Parses a complete program and verifies that the entire
     * token stream has been consumed.
     *
     * @return the root AST node
     * @throws ParseException if the program is syntactically invalid
     */
    public Program parse() {
        stream.reset();

        Block body = parseStatementSequence(false, EOF);
        stream.consume(EOF, "EOF");

        return new Program(body.getStatements());
    }

    /**
     * Parses statements separated by newlines or semicolons
     * until one of the specified terminating tokens is reached.
     *
     * @param nonempty whether at least one statement is required
     * @param endings tokens terminating the statement sequence
     */
    private Block parseStatementSequence(
            boolean nonempty, TokenType... endings
    ) {
        List<Statement> statements = new ArrayList<>();

        skipSeparators();

        if (stream.isAtEnd() || stream.checkAny(endings)) {
            if (nonempty) {
                throw stream.error("statement (nonempty body)");
            }
            return new Block(statements);
        }

        statements.add(parseStatement());

        while (!stream.isAtEnd() && !stream.checkAny(endings)) {
            if (!stream.match(NEWLINE, SEMICOLON)) {
                throw stream.error(
                        "NEWLINE or SEMICOLON between statements"
                );
            }

            skipSeparators();

            if (stream.isAtEnd() || stream.checkAny(endings)) {
                break;
            }

            statements.add(parseStatement());
        }

        return new Block(statements);
    }

    // ==================== Statements ====================

    /**
     * Selects a statement grammar production based on
     * the current token.
     */
    private Statement parseStatement() {
        switch (stream.peek().getType()) {
            case KW_VAR:
                return parseDeclaration();
            case IDENT:
                return parseAssignment();
            case KW_IF:
                return parseIf();
            case KW_WHILE:
                return parseWhile();
            case KW_FOR:
                return parseFor();
            case KW_LOOP:
                return parseInfiniteLoop();
            case KW_EXIT:
                return parseExit();
            case KW_RETURN:
                return parseReturn();
            case KW_PRINT:
                return parsePrint();
            default:
                throw stream.error("statement");
        }
    }

    private Statement parseDeclaration() {
        stream.consume(KW_VAR, "KW_VAR");

        List<VariableDeclaration> declarations = new ArrayList<>();

        declarations.add(parseVariableDefinition());

        while (stream.match(COMMA)) {
            declarations.add(parseVariableDefinition());
        }

        return declarations.size() == 1
                ? declarations.get(0)
                : new VariableDeclarationGroup(declarations);
    }

    private VariableDeclaration parseVariableDefinition() {
        Identifier identifier = new Identifier(
                stream.consume(IDENT, "IDENT (variable name)")
                        .getLexeme()
        );

        Expression initializer = stream.match(ASSIGN)
                ? parseExpression()
                : null;

        return new VariableDeclaration(identifier, initializer);
    }

    private Assignment parseAssignment() {
        Reference target = parseReference();

        stream.consume(ASSIGN, "ASSIGN (:=)");

        return new Assignment(target, parseExpression());
    }

    private PrintStatement parsePrint() {
        stream.consume(KW_PRINT, "KW_PRINT");

        List<Expression> expressions = new ArrayList<>();

        expressions.add(parseExpression());

        while (stream.match(COMMA)) {
            expressions.add(parseExpression());
        }

        return new PrintStatement(expressions);
    }

    // ==================== Control flow ====================

    /**
     * Parses both full and abbreviated conditional statements.
     *
     * <pre>
     * if expression then body [else body] end
     * if expression => statement
     * </pre>
     */
    private IfStatement parseIf() {
        stream.consume(KW_IF, "KW_IF");

        Expression condition = parseExpression();

        if (stream.match(FAT_ARROW)) {
            return new IfStatement(
                    condition,
                    new Block(List.of(parseStatement())),
                    null,
                    true
            );
        }

        stream.consume(KW_THEN, "KW_THEN or FAT_ARROW");

        Block thenBranch = parseStatementSequence(
                true, KW_ELSE, KW_END
        );

        Else elseBranch = stream.match(KW_ELSE)
                ? new Else(parseStatementSequence(true, KW_END))
                : null;

        stream.consume(KW_END, "KW_END");

        return new IfStatement(
                condition, thenBranch, elseBranch, false
        );
    }

    private WhileLoop parseWhile() {
        stream.consume(KW_WHILE, "KW_WHILE");

        Expression condition = parseExpression();

        return new WhileLoop(condition, parseLoopBody());
    }

    private ForLoop parseFor() {
        stream.consume(KW_FOR, "KW_FOR");

        Identifier variable = null;

        if (stream.check(IDENT)
                && stream.lookahead(1).getType() == KW_IN) {

            variable = new Identifier(stream.advance().getLexeme());
            stream.advance();
        }

        Expression iterable = parseExpression();

        Expression rangeEnd = stream.match(RANGE)
                ? parseExpression()
                : null;

        return new ForLoop(
                variable, iterable, rangeEnd, parseLoopBody()
        );
    }

    private InfiniteLoop parseInfiniteLoop() {
        return new InfiniteLoop(parseLoopBody());
    }

    private Block parseLoopBody() {
        stream.consume(KW_LOOP, "KW_LOOP");

        Block body = parseStatementSequence(true, KW_END);

        stream.consume(KW_END, "KW_END");

        return body;
    }

    private ExitStatement parseExit() {
        stream.consume(KW_EXIT, "KW_EXIT");

        return new ExitStatement();
    }

    private ReturnStatement parseReturn() {
        stream.consume(KW_RETURN, "KW_RETURN");

        Expression value = stream.checkAny(
                NEWLINE, SEMICOLON, KW_ELSE, KW_END, EOF
        ) ? null : parseExpression();

        return new ReturnStatement(value);
    }

    // ==================== Expressions ====================

    /**
     * Parses logical expressions.
     *
     * <pre>
     * expression = relation, { logical_operator, relation };
     * </pre>
     *
     * Logical operators share the same precedence
     * and are left-associative.
     */
    private Expression parseExpression() {
        Expression expression = parseRelation();

        while (stream.match(KW_OR, KW_AND, KW_XOR)) {
            String operator = stream.previous().getLexeme();

            expression = new BinaryExpression(
                    operator, expression, parseRelation()
            );
        }

        return expression;
    }

    /**
     * Parses a relational expression containing at most
     * one comparison operator.
     */
    private Expression parseRelation() {
        Expression expression = parseAdditive();

        if (stream.match(
                LESS, LESS_EQUAL, GREATER,
                GREATER_EQUAL, EQUAL, NOT_EQUAL
        )) {
            String operator = stream.previous().getLexeme();

            expression = new BinaryExpression(
                    operator, expression, parseAdditive()
            );

            if (stream.checkAny(
                    LESS, LESS_EQUAL, GREATER,
                    GREATER_EQUAL, EQUAL, NOT_EQUAL
            )) {
                throw stream.error(
                        "at most one comparison operator per relation"
                );
            }
        }

        return expression;
    }

    /**
     * Parses left-associative addition and subtraction.
     */
    private Expression parseAdditive() {
        Expression expression = parseMultiplicative();

        while (stream.match(PLUS, MINUS)) {
            String operator = stream.previous().getLexeme();

            expression = new BinaryExpression(
                    operator, expression, parseMultiplicative()
            );
        }

        return expression;
    }

    /**
     * Parses left-associative multiplication and division.
     */
    private Expression parseMultiplicative() {
        Expression expression = parseUnary();

        while (stream.match(STAR, SLASH)) {
            String operator = stream.previous().getLexeme();

            expression = new BinaryExpression(
                    operator, expression, parseUnary()
            );
        }

        return expression;
    }

    /**
     * Parses references, optional type checks and unary
     * operators applied to primary expressions.
     */
    private Expression parseUnary() {
        if (stream.check(IDENT)) {
            Reference reference = parseReference();

            return stream.match(KW_IS)
                    ? new TypeCheckExpression(
                    reference, parseTypeIndicator()
            )
                    : reference;
        }

        if (stream.match(PLUS, MINUS, KW_NOT)) {
            String operator = stream.previous().getLexeme();

            return new UnaryExpression(operator, parsePrimary());
        }

        return parsePrimary();
    }

    private Expression parsePrimary() {
        if (stream.match(
                INTEGER, REAL, STRING, KW_TRUE, KW_FALSE, KW_NONE
        )) {
            return parseScalarLiteral(stream.previous());
        }

        if (stream.match(LPAREN)) {
            Expression expression = parseExpression();
            stream.consume(RPAREN, "RPAREN");
            return expression;
        }

        switch (stream.peek().getType()) {
            case KW_FUNC:
                return parseFunctionLiteral();
            case LBRACKET:
                return parseArray();
            case LBRACE:
                return parseTuple();
            default:
                throw stream.error(
                        "expression (literal, function, collection or parenthesized expression)"
                );
        }
    }

    // ==================== Literals ====================

    private Expression parseScalarLiteral(Token token) {
        switch (token.getType()) {
            case INTEGER:
                return new IntegerLiteral(
                        (Long) token.getValue(), token.getLexeme()
                );
            case REAL:
                return new RealLiteral(
                        (Double) token.getValue(), token.getLexeme()
                );
            case STRING:
                return new StringLiteral(
                        (String) token.getValue(), token.getLexeme()
                );
            case KW_TRUE:
                return new BooleanLiteral(true, token.getLexeme());
            case KW_FALSE:
                return new BooleanLiteral(false, token.getLexeme());
            case KW_NONE:
                return new NoneLiteral();
            default:
                throw new IllegalStateException("Unexpected literal token");
        }
    }

    /**
     * Parses an optionally empty array literal.
     * Line breaks are permitted around element separators.
     */
    private ArrayLiteral parseArray() {
        stream.consume(LBRACKET, "LBRACKET");

        List<Expression> elements = new ArrayList<>();

        skipLineBreaks();

        if (stream.match(RBRACKET)) {
            return new ArrayLiteral(elements);
        }

        elements.add(parseExpression());

        while (true) {
            skipLineBreaks();

            if (!stream.match(COMMA)) {
                break;
            }

            skipLineBreaks();
            elements.add(parseExpression());
        }

        stream.consume(RBRACKET, "COMMA or RBRACKET");

        return new ArrayLiteral(elements);
    }

    /**
     * Parses a nonempty tuple containing named
     * or positional elements.
     */
    private TupleLiteral parseTuple() {
        stream.consume(LBRACE, "LBRACE");

        skipLineBreaks();

        List<TupleElement> elements = new ArrayList<>();

        elements.add(parseTupleElement());

        while (true) {
            skipLineBreaks();

            if (!stream.match(COMMA)) {
                break;
            }

            skipLineBreaks();
            elements.add(parseTupleElement());
        }

        stream.consume(RBRACE, "COMMA or RBRACE");

        return new TupleLiteral(elements);
    }

    private TupleElement parseTupleElement() {
        Identifier name = null;

        if (stream.check(IDENT)
                && stream.lookahead(1).getType() == ASSIGN) {

            name = new Identifier(stream.advance().getLexeme());
            stream.advance();
        }

        return new TupleElement(name, parseExpression());
    }

    // ==================== Functions ====================

    /**
     * Parses a function literal with either a block body
     * or an expression body.
     */
    private FunctionLiteral parseFunctionLiteral() {
        stream.consume(KW_FUNC, "KW_FUNC");

        Parameters parameters = parseParameters();

        if (stream.match(KW_IS)) {
            Block body = parseStatementSequence(true, KW_END);

            stream.consume(KW_END, "KW_END");

            return new FunctionLiteral(parameters, body);
        }

        stream.consume(
                FAT_ARROW, "KW_IS or FAT_ARROW (function body)"
        );

        return new FunctionLiteral(parameters, parseExpression());
    }

    private Parameters parseParameters() {
        List<Identifier> parameters = new ArrayList<>();

        if (stream.match(LPAREN)) {
            parameters.add(new Identifier(
                    stream.consume(
                            IDENT, "IDENT (nonempty parameter list)"
                    ).getLexeme()
            ));

            while (stream.match(COMMA)) {
                parameters.add(new Identifier(
                        stream.consume(
                                IDENT, "IDENT (parameter name)"
                        ).getLexeme()
                ));
            }

            stream.consume(RPAREN, "RPAREN");
        }

        return new Parameters(parameters);
    }

    // ==================== References ====================

    /**
     * Parses an identifier followed by zero or more
     * reference suffixes.
     *
     * <pre>
     * reference = IDENT, { reference_suffix };
     * reference_suffix = array_index | function_call | tuple_field;
     * </pre>
     */
    private Reference parseReference() {
        Reference reference = new Identifier(
                stream.consume(IDENT, "IDENT (reference root)")
                        .getLexeme()
        );

        while (true) {
            if (stream.match(LBRACKET)) {
                reference = parseArrayIndex(reference);

            } else if (stream.match(LPAREN)) {
                reference = parseFunctionCall(reference);

            } else if (stream.match(DOT)) {
                reference = parseTupleFieldAccess(reference);

            } else {
                return reference;
            }
        }
    }

    private ArrayIndex parseArrayIndex(Reference reference) {
        Expression index = parseExpression();

        stream.consume(RBRACKET, "RBRACKET");

        return new ArrayIndex(reference, index);
    }

    private FunctionCall parseFunctionCall(Reference reference) {
        List<Expression> arguments = new ArrayList<>();

        arguments.add(parseExpression());

        while (stream.match(COMMA)) {
            arguments.add(parseExpression());
        }

        stream.consume(RPAREN, "RPAREN");

        return new FunctionCall(reference, arguments);
    }

    private TupleFieldAccess parseTupleFieldAccess(
            Reference reference
    ) {
        if (!stream.match(IDENT, INTEGER)) {
            throw stream.error("IDENT or INTEGER after DOT");
        }

        Token field = stream.previous();

        TupleField tupleField = field.getType() == IDENT
                ? new TupleField(field.getLexeme())
                : new TupleField((Long) field.getValue());

        return new TupleFieldAccess(reference, tupleField);
    }

    // ==================== Type indicators ====================

    private TypeIndicator parseTypeIndicator() {
        if (stream.match(
                KW_INT, KW_REAL, KW_BOOL,
                KW_STRING, KW_NONE, KW_FUNC
        )) {
            return TypeIndicator.valueOf(
                    stream.previous().getType().name().substring(3)
            );
        }

        if (stream.match(LBRACKET)) {
            stream.consume(
                    RBRACKET, "RBRACKET in array type indicator"
            );
            return TypeIndicator.ARRAY;
        }

        if (stream.match(LBRACE)) {
            stream.consume(
                    RBRACE, "RBRACE in tuple type indicator"
            );
            return TypeIndicator.TUPLE;
        }

        throw stream.error(
                "type indicator (int, real, bool, string, none, [], {}, func)"
        );
    }

    // ==================== Grammar utilities ====================

    private void skipSeparators() {
        while (stream.match(NEWLINE, SEMICOLON)) {
        }
    }

    private void skipLineBreaks() {
        while (stream.match(NEWLINE)) {
        }
    }
}