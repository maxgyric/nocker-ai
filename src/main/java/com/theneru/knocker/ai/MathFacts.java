package com.theneru.knocker.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A calculator the dialogue can rely on. Small models get arithmetic wrong (gemma3:4b answered
 * 17 × 23 = 481 in the eval), so exact results are computed here and handed to the model as facts.
 */
public final class MathFacts {
    private static final String NUM = "(-?\\d+(?:[.,]\\d+)?)";
    private static final Pattern EXPR = Pattern.compile(
        NUM + "\\s*(\\+|-|−|\\*|x|х|×|/|:|÷|плюс|додати|минус|мінус|умножить на|умножь на|умножить|помножити на|помножити|помножене на|разделить на|поделить на|делить на|поділити на|поділене на)\\s*" + NUM,
        Pattern.UNICODE_CASE | Pattern.CASE_INSENSITIVE
    );

    private MathFacts() {
    }

    /** Lines like "17 × 23 = 391" for every arithmetic expression in the text. */
    public static List<String> find(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) {
            return out;
        }
        Matcher m = EXPR.matcher(text.toLowerCase(Locale.ROOT));
        while (m.find() && out.size() < 3) {
            double a = Double.parseDouble(m.group(1).replace(',', '.'));
            double b = Double.parseDouble(m.group(3).replace(',', '.'));
            String op = m.group(2);
            String sym;
            double r;
            if (op.equals("+") || op.startsWith("плюс") || op.startsWith("додати")) {
                sym = "+";
                r = a + b;
            } else if (op.equals("-") || op.equals("−") || op.startsWith("минус") || op.startsWith("мінус")) {
                sym = "−";
                r = a - b;
            } else if (op.equals("*") || op.equals("x") || op.equals("х") || op.equals("×") || op.startsWith("умнож") || op.startsWith("помнож")) {
                sym = "×";
                r = a * b;
            } else {
                if (b == 0) {
                    out.add(fmt(a) + " ÷ 0 — на ноль делить нельзя");
                    continue;
                }
                sym = "÷";
                r = a / b;
            }
            out.add(fmt(a) + " " + sym + " " + fmt(b) + " = " + fmt(r));
        }
        return out;
    }

    private static String fmt(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-9 && Math.abs(v) < 1e15) {
            return String.valueOf((long) Math.rint(v));
        }
        String s = String.format(Locale.ROOT, "%.4f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
        return s.replace('.', ',');
    }
}
