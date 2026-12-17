package dev.mythicexpansion.modules.math;

import java.util.ArrayList;
import java.util.List;

/**
 * Lexer for mathematical expressions supporting numbers, identifiers,
 * bracketed placeholders (e.g. {@code <caster.level>}), operators, commas, and parentheses.
 */
final class MathTokenizer {

    enum TokenType {
        NUMBER,
        IDENTIFIER,
        PLUS,
        MINUS,
        STAR,
        SLASH,
        PERCENT,
        CARET,
        LPAREN,
        RPAREN,
        COMMA,
        EOF
    }

    record Token(TokenType type, String text, int position) {}

    private MathTokenizer() {}

    static List<Token> tokenize(String input) {
        List<Token> tokens = new ArrayList<>();
        int len = input.length();
        int i = 0;
        while (i < len) {
            char c = input.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            int start = i;
            if (Character.isDigit(c) || (c == '.' && i + 1 < len && Character.isDigit(input.charAt(i + 1)))) {
                boolean hasDot = (c == '.');
                i++;
                while (i < len) {
                    char ch = input.charAt(i);
                    if (Character.isDigit(ch)) {
                        i++;
                    } else if (ch == '.' && !hasDot) {
                        hasDot = true;
                        i++;
                    } else {
                        break;
                    }
                }
                // Scientific notation e.g. 1e5 or 2.5E-3
                if (i < len && (input.charAt(i) == 'e' || input.charAt(i) == 'E')) {
                    int expPos = i++;
                    if (i < len && (input.charAt(i) == '+' || input.charAt(i) == '-')) {
                        i++;
                    }
                    int digitsStart = i;
                    while (i < len && Character.isDigit(input.charAt(i))) {
                        i++;
                    }
                    if (i == digitsStart) {
                        throw new ExpressionException("Invalid scientific notation exponent", input, expPos);
                    }
                }
                tokens.add(new Token(TokenType.NUMBER, input.substring(start, i), start));
                continue;
            }

            if (c == '<') {
                int close = input.indexOf('>', i + 1);
                if (close < 0) {
                    throw new ExpressionException("Unclosed placeholder '<'", input, start);
                }
                String placeholder = input.substring(i + 1, close).trim();
                if (placeholder.isEmpty()) {
                    throw new ExpressionException("Empty placeholder '<>'", input, start);
                }
                tokens.add(new Token(TokenType.IDENTIFIER, placeholder, start));
                i = close + 1;
                continue;
            }

            if (Character.isLetter(c) || c == '_') {
                i++;
                while (i < len) {
                    char ch = input.charAt(i);
                    if (Character.isLetterOrDigit(ch) || ch == '_' || ch == '.') {
                        i++;
                    } else {
                        break;
                    }
                }
                tokens.add(new Token(TokenType.IDENTIFIER, input.substring(start, i), start));
                continue;
            }

            switch (c) {
                case '+' -> tokens.add(new Token(TokenType.PLUS, "+", start));
                case '-' -> tokens.add(new Token(TokenType.MINUS, "-", start));
                case '*' -> tokens.add(new Token(TokenType.STAR, "*", start));
                case '/' -> tokens.add(new Token(TokenType.SLASH, "/", start));
                case '%' -> tokens.add(new Token(TokenType.PERCENT, "%", start));
                case '^' -> tokens.add(new Token(TokenType.CARET, "^", start));
                case '(' -> tokens.add(new Token(TokenType.LPAREN, "(", start));
                case ')' -> tokens.add(new Token(TokenType.RPAREN, ")", start));
                case ',' -> tokens.add(new Token(TokenType.COMMA, ",", start));
                default -> throw new ExpressionException("Unexpected character '" + c + "'", input, start);
            }
            i++;
        }
        tokens.add(new Token(TokenType.EOF, "", len));
        return tokens;
    }
}
