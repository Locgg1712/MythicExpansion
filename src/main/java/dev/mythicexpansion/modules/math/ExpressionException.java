package dev.mythicexpansion.modules.math;

/**
 * Thrown when a mathematical expression cannot be tokenized, parsed, or safely evaluated.
 */
public final class ExpressionException extends RuntimeException {

    private final String expression;
    private final int position;

    public ExpressionException(String message, String expression, int position) {
        super(message + " (at index " + position + " in \"" + expression + "\")");
        this.expression = expression;
        this.position = position;
    }

    public ExpressionException(String message, String expression) {
        this(message, expression, -1);
    }

    public String getExpression() {
        return expression;
    }

    public int getPosition() {
        return position;
    }
}
