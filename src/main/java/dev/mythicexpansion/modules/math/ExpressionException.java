package dev.mythicexpansion.modules.math;

/**
 * Thrown when a mathematical expression cannot be tokenized, parsed, or safely evaluated.
 * Distinguishes {@link ErrorPhase#PARSE} errors from {@link ErrorPhase#EVAL} runtime errors.
 */
public class ExpressionException extends RuntimeException {

    public enum ErrorPhase {
        PARSE,
        EVAL
    }

    private final String expression;
    private final int position;
    private final ErrorPhase phase;

    public ExpressionException(String message, String expression, int position) {
        this(message, expression, position, position >= 0 ? ErrorPhase.PARSE : ErrorPhase.EVAL);
    }

    public ExpressionException(String message, String expression) {
        this(message, expression, -1, ErrorPhase.EVAL);
    }

    public ExpressionException(String message, String expression, int position, ErrorPhase phase) {
        super(message + " (at index " + position + " in \"" + expression + "\")");
        this.expression = expression;
        this.position = position;
        this.phase = phase != null ? phase : ErrorPhase.EVAL;
    }

    public String getExpression() {
        return expression;
    }

    public int getPosition() {
        return position;
    }

    public ErrorPhase getPhase() {
        return phase;
    }

    public boolean isParseError() {
        return phase == ErrorPhase.PARSE;
    }

    public boolean isEvalError() {
        return phase == ErrorPhase.EVAL;
    }
}
