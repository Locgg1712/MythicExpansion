package dev.mythicexpansion.modules.math;

import java.util.ArrayList;
import java.util.List;

/**
 * Recursive-descent parser enforcing operator precedence, right-associative exponentiation,
 * function calls, and maximum AST depth protection.
 */
final class MathParser {

    private final String source;
    private final List<MathTokenizer.Token> tokens;
    private final int maxDepth;
    private int index;

    MathParser(String source, List<MathTokenizer.Token> tokens, int maxDepth) {
        this.source = source;
        this.tokens = tokens;
        this.maxDepth = maxDepth;
    }

    AstNode parse() {
        AstNode node = parseAddSub(0);
        MathTokenizer.Token end = peek();
        if (end.type() != MathTokenizer.TokenType.EOF) {
            throw new ExpressionException("Unexpected token '" + end.text() + "'", source, end.position());
        }
        return node;
    }

    private AstNode parseAddSub(int depth) {
        checkDepth(depth);
        AstNode left = parseMulDiv(depth + 1);
        while (true) {
            MathTokenizer.TokenType t = peek().type();
            if (t == MathTokenizer.TokenType.PLUS || t == MathTokenizer.TokenType.MINUS) {
                char op = consume().text().charAt(0);
                AstNode right = parseMulDiv(depth + 1);
                left = new AstNode.BinaryOp(op, left, right);
            } else {
                break;
            }
        }
        return left;
    }

    private AstNode parseMulDiv(int depth) {
        checkDepth(depth);
        AstNode left = parseUnary(depth + 1);
        while (true) {
            MathTokenizer.TokenType t = peek().type();
            if (t == MathTokenizer.TokenType.STAR
                    || t == MathTokenizer.TokenType.SLASH
                    || t == MathTokenizer.TokenType.PERCENT) {
                char op = consume().text().charAt(0);
                AstNode right = parseUnary(depth + 1);
                left = new AstNode.BinaryOp(op, left, right);
            } else {
                break;
            }
        }
        return left;
    }

    private AstNode parseUnary(int depth) {
        checkDepth(depth);
        MathTokenizer.TokenType t = peek().type();
        if (t == MathTokenizer.TokenType.PLUS || t == MathTokenizer.TokenType.MINUS) {
            char op = consume().text().charAt(0);
            AstNode operand = parseUnary(depth + 1);
            return new AstNode.UnaryOp(op, operand);
        }
        return parsePower(depth + 1);
    }

    private AstNode parsePower(int depth) {
        checkDepth(depth);
        AstNode base = parsePrimary(depth + 1);
        if (peek().type() == MathTokenizer.TokenType.CARET) {
            consume();
            // Right-associative: 2^3^2 == 2^(3^2) == 512, and 2^-3 works via parseUnary
            AstNode exponent = parseUnary(depth + 1);
            return new AstNode.BinaryOp('^', base, exponent);
        }
        return base;
    }

    private AstNode parsePrimary(int depth) {
        checkDepth(depth);
        MathTokenizer.Token tok = peek();
        switch (tok.type()) {
            case NUMBER -> {
                consume();
                try {
                    return new AstNode.NumberLiteral(Double.parseDouble(tok.text()));
                } catch (NumberFormatException ex) {
                    throw new ExpressionException("Invalid number '" + tok.text() + "'", source, tok.position());
                }
            }
            case IDENTIFIER -> {
                consume();
                if (peek().type() == MathTokenizer.TokenType.LPAREN) {
                    consume(); // '('
                    MathFunctions.MathFunction fn = MathFunctions.function(tok.text());
                    if (fn == null) {
                        throw new ExpressionException("Unknown function '" + tok.text() + "'", source, tok.position());
                    }
                    List<AstNode> args = new ArrayList<>();
                    if (peek().type() != MathTokenizer.TokenType.RPAREN) {
                        args.add(parseAddSub(depth + 1));
                        while (peek().type() == MathTokenizer.TokenType.COMMA) {
                            consume();
                            args.add(parseAddSub(depth + 1));
                        }
                    }
                    if (peek().type() != MathTokenizer.TokenType.RPAREN) {
                        throw new ExpressionException("Expected ')' after function arguments", source, peek().position());
                    }
                    consume(); // ')'
                    return new AstNode.FunctionCall(tok.text(), fn, List.copyOf(args));
                }
                return new AstNode.VariableRef(tok.text());
            }
            case LPAREN -> {
                consume();
                AstNode inner = parseAddSub(depth + 1);
                if (peek().type() != MathTokenizer.TokenType.RPAREN) {
                    throw new ExpressionException("Missing closing ')'", source, peek().position());
                }
                consume();
                return inner;
            }
            default -> throw new ExpressionException(
                    "Expected number, variable, or '(' but found '" + tok.text() + "'",
                    source,
                    tok.position()
            );
        }
    }

    private void checkDepth(int depth) {
        if (depth > maxDepth) {
            throw new ExpressionException("Expression nesting exceeds maximum depth " + maxDepth, source, peek().position());
        }
    }

    private MathTokenizer.Token peek() {
        return tokens.get(index);
    }

    private MathTokenizer.Token consume() {
        return tokens.get(index++);
    }
}
