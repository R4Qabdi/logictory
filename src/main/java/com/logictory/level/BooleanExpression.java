package com.logictory.level;

import java.util.Map;

/**
 * Tiny expression evaluator used to describe campaign goal functions.
 * Supports variable names (single letters), 0/1 constants, {@code !}, {@code &}, {@code ^},
 * {@code |} and parentheses.
 */
public final class BooleanExpression {
    private final String source;
    private int position;

    private BooleanExpression(String source) {
        this.source = source;
    }

    public static boolean evaluate(String expression, Map<Character, Boolean> values) {
        BooleanExpression parser = new BooleanExpression(expression);
        boolean result = parser.parseOr(values);
        parser.skipSpaces();
        if (parser.position != expression.length()) {
            throw new IllegalArgumentException("Unexpected token in expression: " + expression);
        }
        return result;
    }

    private boolean parseOr(Map<Character, Boolean> values) {
        boolean value = parseXor(values);
        while (match('|')) {
            value = parseXor(values) | value;
        }
        return value;
    }

    private boolean parseXor(Map<Character, Boolean> values) {
        boolean value = parseAnd(values);
        while (match('^')) {
            value = parseAnd(values) ^ value;
        }
        return value;
    }

    private boolean parseAnd(Map<Character, Boolean> values) {
        boolean value = parseUnary(values);
        while (match('&')) {
            value = parseUnary(values) & value;
        }
        return value;
    }

    private boolean parseUnary(Map<Character, Boolean> values) {
        skipSpaces();
        if (match('!') || match('~')) {
            return !parseUnary(values);
        }
        if (match('(')) {
            boolean value = parseOr(values);
            if (!match(')')) {
                throw new IllegalArgumentException("Missing ')' in expression: " + source);
            }
            return value;
        }
        if (position >= source.length()) {
            throw new IllegalArgumentException("Unexpected end of expression: " + source);
        }
        char token = source.charAt(position++);
        if (token == '0') {
            return false;
        }
        if (token == '1') {
            return true;
        }
        Boolean value = values.get(token);
        if (value == null) {
            throw new IllegalArgumentException("Unknown variable '" + token + "' in expression: " + source);
        }
        return value;
    }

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
