package com.logictory.level;

import java.util.Map;

/**
 * Tiny expression evaluator used to describe campaign goal functions.
 * Supports variable names (single letters), 0/1 constants, {@code !} (or {@code ~}),
 * {@code &}, {@code ^}, {@code |} and parentheses.
 *
 * <p>It is a recursive-descent parser that evaluates while it parses. Precedence, from
 * tightest to loosest, is: negation, {@code &}, {@code ^}, {@code |}. Whitespace is
 * ignored between tokens.</p>
 */
public final class BooleanExpression {
    private final String source;
    private final Map<Character, Boolean> values;
    /** Index of the next unread character in {@link #source}. */
    private int position;

    private BooleanExpression(String source, Map<Character, Boolean> values) {
        this.source = source;
        this.values = values;
    }

    /**
     * Evaluates {@code expression} with the given variable assignment.
     *
     * @throws IllegalArgumentException if the expression is malformed or uses an
     *                                  unassigned variable
     */
    public static boolean evaluate(String expression, Map<Character, Boolean> values) {
        BooleanExpression parser = new BooleanExpression(expression, values);
        boolean result = parser.parseOr();
        parser.skipSpaces();
        if (parser.position != expression.length()) {
            throw new IllegalArgumentException("Unexpected token in expression: " + expression);
        }
        return result;
    }

    // Each binary level parses its right operand before combining with the non
    // short-circuit operator, so the whole sub-expression is always consumed.

    private boolean parseOr() {
        boolean value = parseXor();
        while (match('|')) {
            value = parseXor() | value;
        }
        return value;
    }

    private boolean parseXor() {
        boolean value = parseAnd();
        while (match('^')) {
            value = parseAnd() ^ value;
        }
        return value;
    }

    private boolean parseAnd() {
        boolean value = parseUnary();
        while (match('&')) {
            value = parseUnary() & value;
        }
        return value;
    }

    /** Parses a negation, a parenthesised group, a constant or a variable. */
    private boolean parseUnary() {
        skipSpaces();
        if (match('!') || match('~')) {
            return !parseUnary();
        }
        if (match('(')) {
            boolean value = parseOr();
            if (!match(')')) {
                throw new IllegalArgumentException("Missing ')' in expression: " + source);
            }
            return value;
        }
        if (position >= source.length()) {
            throw new IllegalArgumentException("Unexpected end of expression: " + source);
        }
        return parseAtom(source.charAt(position++));
    }

    /** Resolves a single-character constant ({@code 0}/{@code 1}) or variable. */
    private boolean parseAtom(char token) {
        return switch (token) {
            case '0' -> false;
            case '1' -> true;
            default -> {
                Boolean value = values.get(token);
                if (value == null) {
                    throw new IllegalArgumentException("Unknown variable '" + token + "' in expression: " + source);
                }
                yield value;
            }
        };
    }

    /** Consumes {@code expected} if it is the next non-space character. */
    private boolean match(char expected) {
        skipSpaces();
        if (position < source.length() && source.charAt(position) == expected) {
            position++;
            return true;
        }
        return false;
    }

    private void skipSpaces() {
        while (position < source.length() && Character.isWhitespace(source.charAt(position))) {
            position++;
        }
    }
}
