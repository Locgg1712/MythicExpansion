package dev.mythicexpansion.modules.targeter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Boolean expression parser for inline targeter conditions supporting
 * {@code AND}/{@code &&}, {@code OR}/{@code ||}, {@code NOT}/{@code !}, parentheses,
 * and atomic condition predicates (e.g. {@code isLiving AND (distance<=16 OR hasPermission:boss.bypass) AND !isMob}).
 */
public final class ConditionExpressionParser {

    public sealed interface ConditionNode {
        <T> boolean evaluate(T context, Predicate<AtomEval<T>> atomEvaluator);

        record And(ConditionNode left, ConditionNode right) implements ConditionNode {
            @Override
            public <T> boolean evaluate(T context, Predicate<AtomEval<T>> atomEvaluator) {
                return left.evaluate(context, atomEvaluator) && right.evaluate(context, atomEvaluator);
            }
        }

        record Or(ConditionNode left, ConditionNode right) implements ConditionNode {
            @Override
            public <T> boolean evaluate(T context, Predicate<AtomEval<T>> atomEvaluator) {
                return left.evaluate(context, atomEvaluator) || right.evaluate(context, atomEvaluator);
            }
        }

        record Not(ConditionNode child) implements ConditionNode {
            @Override
            public <T> boolean evaluate(T context, Predicate<AtomEval<T>> atomEvaluator) {
                return !child.evaluate(context, atomEvaluator);
            }
        }

        record Atom(String text) implements ConditionNode {
            @Override
            public <T> boolean evaluate(T context, Predicate<AtomEval<T>> atomEvaluator) {
                return atomEvaluator.test(new AtomEval<>(context, text));
            }
        }

        /** Fail closed even under NOT, without throwing into a Paper event or tick. */
        record Invalid(String reason) implements ConditionNode {
            @Override
            public <T> boolean evaluate(T context, Predicate<AtomEval<T>> atomEvaluator) {
                return false;
            }
        }

        record AlwaysTrue() implements ConditionNode {
            @Override
            public <T> boolean evaluate(T context, Predicate<AtomEval<T>> atomEvaluator) {
                return true;
            }
        }
    }

    public record AtomEval<T>(T context, String atom) {}

    private enum TokType { AND, OR, NOT, LPAREN, RPAREN, ATOM, EOF }
    private record Tok(TokType type, String text) {}

    private ConditionExpressionParser() {}

    public static ConditionNode parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return new ConditionNode.AlwaysTrue();
        }
        String trimmed = raw.trim();
        while (trimmed.length() >= 2
                && ((trimmed.startsWith("\"") && trimmed.endsWith("\""))
                || (trimmed.startsWith("'") && trimmed.endsWith("'")))) {
            trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
        }
        if (trimmed.isEmpty()) return new ConditionNode.Invalid("Empty quoted condition");
        // Strip optional surrounding MythicMobs bracket syntax: [cond1,cond2]
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
        }
        if (trimmed.isEmpty()) {
            return new ConditionNode.AlwaysTrue();
        }
        List<Tok> tokens = tokenize(trimmed);
        ParserState state = new ParserState(tokens);
        try {
            ConditionNode root = state.parseOr();
            if (state.peek().type() != TokType.EOF) {
                return new ConditionNode.Invalid("Unexpected token: " + state.peek().text());
            }
            return root;
        } catch (IllegalArgumentException error) {
            return new ConditionNode.Invalid(error.getMessage());
        }
    }

    private static List<Tok> tokenize(String input) {
        List<Tok> out = new ArrayList<>();
        int i = 0;
        int len = input.length();
        while (i < len) {
            char c = input.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            if (c == '(') {
                out.add(new Tok(TokType.LPAREN, "("));
                i++;
                continue;
            }
            if (c == ')') {
                out.add(new Tok(TokType.RPAREN, ")"));
                i++;
                continue;
            }
            if (c == '!') {
                out.add(new Tok(TokType.NOT, "!"));
                i++;
                continue;
            }
            if (c == '&' && i + 1 < len && input.charAt(i + 1) == '&') {
                out.add(new Tok(TokType.AND, "&&"));
                i += 2;
                continue;
            }
            if (c == '|' && i + 1 < len && input.charAt(i + 1) == '|') {
                out.add(new Tok(TokType.OR, "||"));
                i += 2;
                continue;
            }
            if (c == ',' || c == ';') {
                // Comma-separated list of conditions defaults to logical AND
                out.add(new Tok(TokType.AND, ","));
                i++;
                continue;
            }

            int start = i;
            while (i < len) {
                char ch = input.charAt(i);
                if (ch == '<' && i + 1 < len && input.charAt(i + 1) != '=') {
                    int close = input.indexOf('>', i + 1);
                    if (close > i + 1 && !containsWhitespace(input, i + 1, close)) {
                        i = close + 1;
                        continue;
                    }
                }
                if (Character.isWhitespace(ch) || ch == '(' || ch == ')' || ch == ',' || ch == ';') {
                    break;
                }
                if ((ch == '&' && i + 1 < len && input.charAt(i + 1) == '&')
                        || (ch == '|' && i + 1 < len && input.charAt(i + 1) == '|')) {
                    break;
                }
                i++;
            }
            String word = input.substring(start, i);
            String upper = word.toUpperCase(Locale.ROOT);
            switch (upper) {
                case "AND" -> out.add(new Tok(TokType.AND, word));
                case "OR" -> out.add(new Tok(TokType.OR, word));
                case "NOT" -> out.add(new Tok(TokType.NOT, word));
                default -> out.add(new Tok(TokType.ATOM, word));
            }
        }
        out.add(new Tok(TokType.EOF, ""));
        return out;
    }

    private static boolean containsWhitespace(String s, int from, int to) {
        for (int i = from; i < to; i++) {
            if (Character.isWhitespace(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static final class ParserState {
        private final List<Tok> tokens;
        private int pos;

        ParserState(List<Tok> tokens) {
            this.tokens = tokens;
        }

        ConditionNode parseOr() {
            ConditionNode left = parseAnd();
            while (peek().type() == TokType.OR) {
                consume();
                ConditionNode right = parseAnd();
                left = new ConditionNode.Or(left, right);
            }
            return left;
        }

        ConditionNode parseAnd() {
            ConditionNode left = parseUnary();
            while (peek().type() == TokType.AND) {
                consume();
                ConditionNode right = parseUnary();
                left = new ConditionNode.And(left, right);
            }
            return left;
        }

        ConditionNode parseUnary() {
            if (peek().type() == TokType.NOT) {
                consume();
                return new ConditionNode.Not(parseUnary());
            }
            if (peek().type() == TokType.LPAREN) {
                consume();
                ConditionNode inner = parseOr();
                if (peek().type() != TokType.RPAREN) {
                    throw new IllegalArgumentException("Missing closing parenthesis");
                }
                consume();
                return inner;
            }
            if (peek().type() == TokType.ATOM) {
                return new ConditionNode.Atom(consume().text());
            }
            throw new IllegalArgumentException("Expected condition at token " + (pos + 1));
        }

        private Tok peek() {
            return tokens.get(Math.min(pos, tokens.size() - 1));
        }

        private Tok consume() {
            return tokens.get(Math.min(pos++, tokens.size() - 1));
        }
    }
}
