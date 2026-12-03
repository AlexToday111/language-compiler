package io.github.alextoday111.projectd.lexer;

import java.util.ArrayList;
import java.util.List;

import static io.github.alextoday111.projectd.lexer.TokenType.*;

/**
 * Lexical analyzer for the D programming language.
 *
 * <p>Transforms source code into a sequence of tokens
 * according to the lexical rules of the language.
 *
 * <p>Character navigation and source position tracking
 * are delegated to {@link CharacterStream}.
 * Reserved keywords are resolved through {@link Keywords}.
 */
public final class Lexer {

    private final CharacterStream stream;
    private final List<Token> tokens = new ArrayList<>();

    public Lexer(String source) {
        this.stream = new CharacterStream(source);
    }

    // ==================== Public API ====================

    /**
     * Scans the complete source and produces a token sequence
     * terminated by an explicit EOF token.
     *
     * <p>Each invocation starts from the beginning of the source
     * and returns an immutable snapshot of the resulting tokens.
     *
     * @return the complete token sequence
     * @throws LexicalException if an invalid lexeme is encountered
     */
    public List<Token> scanTokens() {
        stream.reset();
        tokens.clear();

        while (!stream.isAtEnd()) {
            stream.markStart();
            scanToken();
        }

        tokens.add(new Token(
                EOF,
                "",
                null,
                stream.getLine(),
                stream.getColumn()
        ));

        return List.copyOf(tokens);
    }

    // ==================== Token dispatch ====================

    /**
     * Recognizes the next lexical construct based on
     * its first character.
     *
     * <p>Simple tokens are emitted directly, while complex
     * lexemes are handled by specialized scanning methods.
     */
    private void scanToken() {
        char c = stream.advance();

        switch (c) {
            case ' ':
            case '\t':
            case '\f':
                return;

            case '\r':
            case '\n':
                scanNewline(c);
                return;

            case '(':
                addToken(LPAREN);
                return;

            case ')':
                addToken(RPAREN);
                return;

            case '[':
                addToken(LBRACKET);
                return;

            case ']':
                addToken(RBRACKET);
                return;

            case '{':
                addToken(LBRACE);
                return;

            case '}':
                addToken(RBRACE);
                return;

            case ',':
                addToken(COMMA);
                return;

            case ';':
                addToken(SEMICOLON);
                return;

            case '+':
                addToken(PLUS);
                return;

            case '-':
                addToken(MINUS);
                return;

            case '*':
                addToken(STAR);
                return;

            case ':':
                requireAndAdd(
                        '=',
                        ASSIGN,
                        "expected '=' after ':'"
                );
                return;

            case '=':
                addToken(stream.match('>') ? FAT_ARROW : EQUAL);
                return;

            case '<':
                addToken(stream.match('=') ? LESS_EQUAL : LESS);
                return;

            case '>':
                addToken(stream.match('=') ? GREATER_EQUAL : GREATER);
                return;

            case '.':
                addToken(stream.match('.') ? RANGE : DOT);
                return;

            case '/':
                scanSlash();
                return;

            case '\'':
            case '"':
                scanString(c);
                return;

            default:
                if (isDigit(c)) {
                    scanNumber();
                } else if (isIdentifierStart(c)) {
                    scanIdentifier();
                } else {
                    throw error("unexpected character '" + c + "'");
                }
        }
    }

    // ==================== Operators and delimiters ====================

    /**
     * Distinguishes division, inequality and line comments
     * after the first slash has been consumed.
     */
    private void scanSlash() {
        if (stream.match('/')) {
            skipLineComment();
        } else if (stream.match('=')) {
            addToken(NOT_EQUAL);
        } else {
            addToken(SLASH);
        }
    }

    /**
     * Recognizes LF, CRLF and standalone CR as newline tokens.
     *
     * <p>The original newline lexeme is preserved.
     */
    private void scanNewline(char first) {
        if (first == '\r') {
            stream.finishCarriageReturn();
        }

        addToken(NEWLINE);
    }

    /**
     * Requires a specific following character before
     * emitting a compound token.
     *
     * @throws LexicalException if the expected character is absent
     */
    private void requireAndAdd(
            char expected,
            TokenType type,
            String message
    ) {
        if (!stream.match(expected)) {
            throw error(message);
        }

        addToken(type);
    }

    // ==================== Identifiers and keywords ====================

    /**
     * Scans an identifier-like lexeme and determines
     * whether it represents a reserved keyword.
     *
     * <p>Boolean keywords carry their corresponding
     * Boolean values.
     */
    private void scanIdentifier() {
        while (isIdentifierPart(stream.peek())) {
            stream.advance();
        }

        String lexeme = stream.lexeme();
        TokenType type = Keywords.resolve(lexeme);

        Object value = null;

        if (type == KW_TRUE) {
            value = true;
        } else if (type == KW_FALSE) {
            value = false;
        }

        addToken(type, value);
    }

    // ==================== Numeric literals ====================

    /**
     * Scans an integer or real numeric literal.
     *
     * <p>A decimal point is included in a real literal
     * only when followed by a digit and when the previous
     * emitted token is not DOT.
     *
     * <p>This distinction preserves tuple field references
     * such as a.1.2 and range expressions such as 1..10.
     *
     * @throws LexicalException if the numeric value is invalid
     */
    private void scanNumber() {
        while (isDigit(stream.peek())) {
            stream.advance();
        }

        boolean tuplePosition = !tokens.isEmpty()
                && tokens.get(tokens.size() - 1).getType() == DOT;

        boolean isReal = !tuplePosition
                && stream.peek() == '.'
                && isDigit(stream.peekNext());

        if (isReal) {
            stream.advance();

            while (isDigit(stream.peek())) {
                stream.advance();
            }
        }

        String lexeme = stream.lexeme();

        try {
            if (isReal) {
                addToken(REAL, Double.parseDouble(lexeme));
            } else {
                addToken(INTEGER, Long.parseLong(lexeme));
            }
        } catch (NumberFormatException exception) {
            throw error("invalid numeric literal '" + lexeme + "'");
        }
    }

    // ==================== String literals ====================

    /**
     * Scans a string literal delimited by either
     * single or double quotes.
     *
     * <p>Preserves the original lexeme while decoding
     * escape sequences into the token value.
     *
     * @param quote the opening quotation character
     * @throws LexicalException if the string is unterminated
     */
    private void scanString(char quote) {
        StringBuilder value = new StringBuilder();

        while (!stream.isAtEnd() && stream.peek() != quote) {

            if (stream.peek() == '\n' || stream.peek() == '\r') {
                throw error("unterminated string literal");
            }

            char c = stream.advance();

            if (c == '\\') {
                value.append(scanEscapeSequence());
            } else {
                value.append(c);
            }
        }

        if (stream.isAtEnd()) {
            throw error("unterminated string literal");
        }

        stream.advance();

        addToken(STRING, value.toString());
    }

    /**
     * Decodes the character following an escape marker.
     *
     * <p>Unknown escape sequences preserve the escaped
     * character, matching the original lexer behavior.
     */
    private char scanEscapeSequence() {
        if (stream.isAtEnd()) {
            throw error("unterminated string literal");
        }

        char escaped = stream.advance();

        switch (escaped) {
            case 'n':
                return '\n';

            case 'r':
                return '\r';

            case 't':
                return '\t';

            case '\\':
                return '\\';

            case '\'':
                return '\'';

            case '"':
                return '"';

            default:
                return escaped;
        }
    }

    // ==================== Comments ====================

    /**
     * Skips a line comment without consuming
     * its terminating newline.
     *
     * <p>The newline is processed separately because
     * it is syntactically significant in the language.
     */
    private void skipLineComment() {
        while (!stream.isAtEnd()
                && stream.peek() != '\n'
                && stream.peek() != '\r') {

            stream.advance();
        }
    }

    // ==================== Character classification ====================

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isIdentifierStart(char c) {
        return c == '_' || Character.isLetter(c);
    }

    private static boolean isIdentifierPart(char c) {
        return c == '_' || Character.isLetterOrDigit(c);
    }

    // ==================== Token creation ====================

    private void addToken(TokenType type) {
        addToken(type, null);
    }

    /**
     * Creates a token from the current lexeme,
     * its decoded value and starting source position.
     */
    private void addToken(TokenType type, Object value) {
        tokens.add(new Token(
                type,
                stream.lexeme(),
                value,
                stream.getStartLine(),
                stream.getStartColumn()
        ));
    }

    // ==================== Diagnostics ====================

    /**
     * Creates a lexical error associated with the beginning
     * of the current lexeme.
     */
    private LexicalException error(String message) {
        return new LexicalException(
                stream.getStartLine(),
                stream.getStartColumn(),
                message
        );
    }
}