package io.github.alextoday111.projectd.lexer;

/**
 * Provides sequential access to source characters,
 * tracks lexeme boundaries and maintains source positions.
 *
 * <p>This class is independent of the lexical rules
 * and token types of the language.
 */
final class CharacterStream {

    private final String source;

    private int start;
    private int current;

    private int line = 1;
    private int column = 1;

    private int startLine = 1;
    private int startColumn = 1;

    CharacterStream(String source) {
        this.source = source == null ? "" : source;
    }

    // ==================== State management ====================

    /**
     * Resets the stream to the beginning of the source.
     */
    void reset() {
        start = 0;
        current = 0;

        line = 1;
        column = 1;

        startLine = 1;
        startColumn = 1;
    }

    // ==================== Lexeme boundaries ====================

    /**
     * Marks the current position as the beginning
     * of the next lexeme.
     */
    void markStart() {
        start = current;
        startLine = line;
        startColumn = column;
    }

    /**
     * Returns the source text between the marked start
     * and the current cursor position.
     */
    String lexeme() {
        return source.substring(start, current);
    }

    // ==================== Character navigation ====================

    /**
     * Consumes the current character and updates
     * the source position.
     *
     * @return the consumed character
     */
    char advance() {
        char c = source.charAt(current++);

        if (c == '\n') {
            line++;
            column = 1;
        } else {
            column++;
        }

        return c;
    }

    /**
     * Returns the current character without consuming it,
     * or the null character if the stream is exhausted.
     */
    char peek() {
        return isAtEnd() ? '\0' : source.charAt(current);
    }

    /**
     * Returns the next character without moving the cursor.
     */
    char peekNext() {
        return current + 1 >= source.length()
                ? '\0'
                : source.charAt(current + 1);
    }

    /**
     * Consumes the current character if it matches
     * the expected character.
     *
     * @return true if the character was consumed
     */
    boolean match(char expected) {
        if (isAtEnd() || peek() != expected) {
            return false;
        }

        advance();
        return true;
    }

    boolean isAtEnd() {
        return current >= source.length();
    }

    // ==================== Position tracking ====================

    /**
     * Completes a newline sequence after a carriage return
     * has already been consumed.
     *
     * <p>Both CRLF and standalone CR are treated
     * as a single line break.
     */
    void finishCarriageReturn() {
        if (!match('\n')) {
            line++;
            column = 1;
        }
    }

    int getLine() {
        return line;
    }

    int getColumn() {
        return column;
    }

    int getStartLine() {
        return startLine;
    }

    int getStartColumn() {
        return startColumn;
    }
}