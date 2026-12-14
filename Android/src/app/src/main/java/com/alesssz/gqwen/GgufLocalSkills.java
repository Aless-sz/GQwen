package com.alesssz.gqwen;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Narrow, deterministic, offline routing. No code evaluation or arbitrary tool calls. */
public final class GgufLocalSkills {
    private GgufLocalSkills() {}
    private static final Pattern EXPRESSION = Pattern.compile(
        "^([+-]?[0-9]{1,12}(?:[.,][0-9]{1,8})?)\\s*([+*/×÷-])\\s*([+-]?[0-9]{1,12}(?:[.,][0-9]{1,8})?)$");
    private static final Pattern NATURAL = Pattern.compile(
        "^(?:¿?cu[aá]nto es|calcula)\\s+(.+?)\\??$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    public static String answer(String prompt) {
        if (prompt == null || prompt.length() > 256) return null;
        String q = prompt.trim();
        if (q.equalsIgnoreCase("/ayuda") || q.equalsIgnoreCase("/help"))
            return "Herramientas locales: /calc 25 * 16, /ram, /ayuda. El cálculo y el diagnóstico no cargan el modelo.";
        boolean explicit = q.equalsIgnoreCase("/calc") || q.regionMatches(true, 0, "/calc ", 0, 6);
        String expression = explicit ? q.substring(5).trim() : q;
        if (!explicit) {
            Matcher natural = NATURAL.matcher(q);
            if (natural.matches()) expression = natural.group(1).trim();
        }
        Matcher m = EXPRESSION.matcher(expression);
        if (!m.matches()) return explicit ? "Usa dos números y +, -, *, /, × o ÷. Ejemplo: /calc 25 * 16." : null;
        try {
            BigDecimal a = new BigDecimal(m.group(1).replace(',', '.'));
            BigDecimal b = new BigDecimal(m.group(3).replace(',', '.'));
            BigDecimal value;
            boolean rounded = false;
            switch (m.group(2)) {
                case "+": value = a.add(b); break;
                case "-": value = a.subtract(b); break;
                case "*": case "×": value = a.multiply(b); break;
                case "/": case "÷":
                    if (b.signum() == 0) return "No se puede dividir por cero. · Calculadora local";
                    try { value = a.divide(b); }
                    catch (ArithmeticException ex) { value = a.divide(b, MathContext.DECIMAL128); rounded = true; }
                    break;
                default: return null;
            }
            return (rounded ? "≈ " : "") + value.stripTrailingZeros().toPlainString() + " · Calculadora local (0 tokens neuronales)";
        } catch (ArithmeticException | NumberFormatException ex) {
            return "Operación no admitida. · Calculadora local";
        }
    }
}
