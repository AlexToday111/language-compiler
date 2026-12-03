package io.github.alextoday111.projectd.lexer;

import java.util.Map;

import static java.util.Map.entry;
import static io.github.alextoday111.projectd.lexer.TokenType.*;

/**
 * Defines reserved keywords of the D programming language
 * and maps their textual representations to token types.
 */
final class Keywords {

    private static final Map<String, TokenType> KEYWORDS =
            Map.ofEntries(
                    // Declarations
                    entry("var", KW_VAR),
                    entry("func", KW_FUNC),

                    // Conditional statements
                    entry("if", KW_IF),
                    entry("then", KW_THEN),
                    entry("else", KW_ELSE),
                    entry("end", KW_END),

                    // Loops
                    entry("while", KW_WHILE),
                    entry("for", KW_FOR),
                    entry("in", KW_IN),
                    entry("loop", KW_LOOP),

                    // Control flow
                    entry("exit", KW_EXIT),
                    entry("return", KW_RETURN),

                    // Built-in operations
                    entry("print", KW_PRINT),
                    entry("is", KW_IS),

                    // Type indicators
                    entry("int", KW_INT),
                    entry("real", KW_REAL),
                    entry("bool", KW_BOOL),
                    entry("string", KW_STRING),
                    entry("none", KW_NONE),

                    // Boolean literals
                    entry("true", KW_TRUE),
                    entry("false", KW_FALSE),

                    // Logical operators
                    entry("and", KW_AND),
                    entry("or", KW_OR),
                    entry("xor", KW_XOR),
                    entry("not", KW_NOT)
            );

    private Keywords() {
    }

    /**
     * Resolves an identifier-like lexeme to its keyword type.
     *
     * @param lexeme the complete source lexeme
     * @return the corresponding keyword type, or IDENT
     *         if the lexeme is not reserved
     */
    static TokenType resolve(String lexeme) {
        return KEYWORDS.getOrDefault(lexeme, IDENT);
    }
}