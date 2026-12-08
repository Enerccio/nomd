package com.github.enerccio.nomd.ui.components;

/**
 * A number typed as a calculation: {@code 144/30}, {@code 3*60}, {@code (250-12)/2}, {@code 2,5*4}. The operators are
 * {@code + - * /} (also {@code × x · ÷ :}) with parentheses and a leading minus; a decimal separator is a point or a comma.
 * Spaces do not matter.
 */
public final class Formula {

    private final String text;
    private int at;

    private Formula(String text) {
        this.text = text;
    }

    /** The value of the text, {@code null} when it is blank or not a calculation (or divides by zero). */
    public static Double evaluate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        Formula formula = new Formula(text.replaceAll("\\s+", ""));
        try {
            double value = formula.sum();
            if (formula.at != formula.text.length() || Double.isNaN(value) || Double.isInfinite(value)) {
                return null;
            }
            return value;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Whether the text is a calculation rather than a plain number. */
    public static boolean isCalculation(String text) {
        if (text == null) {
            return false;
        }
        String plain = text.strip();
        return !plain.matches("-?[0-9]*[.,]?[0-9]*");
    }

    private double sum() {
        double value = product();
        while (at < text.length()) {
            char c = text.charAt(at);
            if (c == '+') {
                at++;
                value += product();
            } else if (c == '-') {
                at++;
                value -= product();
            } else {
                break;
            }
        }
        return value;
    }

    private double product() {
        double value = factor();
        while (at < text.length()) {
            char c = text.charAt(at);
            if (c == '*' || c == '×' || c == 'x' || c == 'X' || c == '·') {
                at++;
                value *= factor();
            } else if (c == '/' || c == '÷' || c == ':') {
                at++;
                double divisor = factor();
                if (divisor == 0) {
                    throw new IllegalArgumentException("division by zero");
                }
                value /= divisor;
            } else {
                break;
            }
        }
        return value;
    }

    private double factor() {
        if (at >= text.length()) {
            throw new IllegalArgumentException("missing number");
        }
        char c = text.charAt(at);
        if (c == '-' || c == '+') {
            at++;
            double value = factor();
            return c == '-' ? -value : value;
        }
        if (c == '(') {
            at++;
            double value = sum();
            if (at >= text.length() || text.charAt(at) != ')') {
                throw new IllegalArgumentException("missing )");
            }
            at++;
            return value;
        }
        int start = at;
        boolean separator = false;
        while (at < text.length()) {
            char d = text.charAt(at);
            if (Character.isDigit(d)) {
                at++;
            } else if ((d == '.' || d == ',') && !separator) {
                separator = true;
                at++;
            } else {
                break;
            }
        }
        String number = text.substring(start, at).replace(',', '.');
        if (number.isEmpty() || number.equals(".")) {
            throw new IllegalArgumentException("not a number");
        }
        return Double.parseDouble(number);
    }
}
