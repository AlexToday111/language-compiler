package io.github.alextoday111.projectd.parser;

import java.util.ArrayList;
import java.util.List;

import io.github.alextoday111.projectd.lexer.Token;
import io.github.alextoday111.projectd.lexer.TokenType;

import static io.github.alextoday111.projectd.lexer.TokenType.EOF;

/**
 * A validated token stream with cursor-based navigation
 * and lookahead support for recursive-descent parsing.
 */
final class TokenStream {

    private final List<Token> tokens;
    private int current;

    TokenStream(List<Token> tokens) {
        this.tokens = validate(tokens);
    }

    // ==================== Cursor navigation ====================

    void reset() {
        current = 0;
    }

    Token peek() {
        return lookahead(0);
    }

    /**
     * Returns a token relative to the current cursor position.
     * Lookahead beyond the stream returns the terminal EOF token.
     */
    Token lookahead(int offset) {
        return tokens.get(
                Math.min(current + offset, tokens.size() - 1)
        );
    }

    Token previous() {
        return tokens.get(Math.max(0, current - 1));
    }

    Token advance() {
        if (current < tokens.size()) {
            current++;
        }
        return previous();
    }

    boolean isAtEnd() {
        return check(EOF);
    }

    // ==================== Token matching ====================

    boolean check(TokenType type) {
        return peek().getType() == type;
    }

    boolean checkAny(TokenType... types) {
        for (TokenType type : types) {
            if (check(type)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Consumes the current token if it matches any expected type.
     * Otherwise, leaves the cursor unchanged.
     */
    boolean match(TokenType... types) {
        if (checkAny(types)) {
            advance();
            return true;
        }
        return false;
    }

    /**
     * Consumes a mandatory token or reports a syntax error.
     */
    Token consume(TokenType type, String expected) {
        if (check(type)) {
            return advance();
        }
        throw error(expected);
    }

    // ==================== Diagnostics ====================

    ParseException error(String expected) {
        return new ParseException("Syntax error", expected, peek());
    }

    private static ParseException invalidStream(
            String expected, Token actual
    ) {
        return new ParseException(
                "Invalid token stream", expected, actual
        );
    }

    // ==================== Stream validation ====================

    /**
     * Validates the input and creates an immutable snapshot.
     * The stream must contain exactly one EOF token at its end.
     */
    private static List<Token> validate(List<Token> tokens) {
        Token fallback = new Token(EOF, "", null, 1, 1);

        if (tokens == null || tokens.isEmpty()) {
            throw invalidStream(
                    "a nonempty token stream ending in explicit EOF",
                    fallback
            );
        }

        List<Token> snapshot = new ArrayList<>(tokens);

        for (int i = 0; i < snapshot.size(); i++) {
            Token token = snapshot.get(i);

            if (token == null
                    || token.getType() == null
                    || token.getLexeme() == null
                    || token.getLine() < 1
                    || token.getColumn() < 1) {

                throw invalidStream(
                        "a nonnull token with type, lexeme and positive source position",
                        fallback
                );
            }

            fallback = token;

            if (token.getType() == EOF && i != snapshot.size() - 1) {
                Token next = snapshot.get(i + 1);

                throw invalidStream(
                        "end of token stream immediately after EOF",
                        next == null ? token : next
                );
            }
        }

        if (snapshot.get(snapshot.size() - 1).getType() != EOF) {
            throw invalidStream(
                    "explicit EOF token at end of token stream",
                    fallback
            );
        }

        return List.copyOf(snapshot);
    }
}