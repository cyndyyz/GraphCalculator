package com.cyndyy.graphcalculator.calc;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Calc {

    public static final class CalcException extends RuntimeException {
        public CalcException(String message) {
            super(message);
        }
    }

    private record UserFunc(List<String> params, String body) {}

    private enum T { NUM, ID, OP, LP, RP, COMMA, END }

    private record Token(T type, String text, double num, int pos) {}

    private static final Pattern FUNC_DEF = Pattern.compile(
            "^\\s*([A-Za-z_][A-Za-z0-9_]*)\\s*\\(\\s*"
                    + "([A-Za-z_][A-Za-z0-9_]*(?:\\s*[,;]\\s*[A-Za-z_][A-Za-z0-9_]*)*)"
                    + "\\s*\\)\\s*=(?!=)\\s*(.+)$");

    private static final Pattern VAR_DEF = Pattern.compile(
            "^\\s*([A-Za-z_][A-Za-z0-9_]*)\\s*=(?!=)\\s*(.+)$");

    private static final Map<String, Double> CONSTANTS = Map.of(
            "pi", Math.PI,
            "e", Math.E,
            "tau", Math.PI * 2.0,
            "phi", (1.0 + Math.sqrt(5.0)) / 2.0);

    private static final Set<String> BUILTINS = Set.of(
            "sin", "cos", "tan", "asin", "acos", "atan", "atan2", "sinh", "cosh", "tanh",
            "sqrt", "cbrt", "abs", "sign", "floor", "ceil", "round", "trunc",
            "ln", "log", "log2", "exp", "pow", "min", "max", "sum", "avg", "hypot",
            "gcd", "lcm", "deg", "rad", "fact", "clamp", "mod");

    private static final int MAX_DEPTH = 40;

    private final Map<String, Double> vars = new HashMap<>();
    private final Map<String, UserFunc> funcs = new HashMap<>();
    private double ans = 0.0;
    private int depth = 0;

    public String run(String input) {
        String text = input == null ? "" : input.trim();
        if (text.isEmpty()) {
            throw new CalcException("Nothing to calculate");
        }

        Matcher fm = FUNC_DEF.matcher(text);
        if (fm.matches()) {
            String name = fm.group(1);
            checkNameFree(name);
            List<String> params = new ArrayList<>(Arrays.asList(fm.group(2).trim().split("\\s*[,;]\\s*")));
            if (params.stream().distinct().count() != params.size()) {
                throw new CalcException("Two inputs have the same name");
            }
            funcs.put(name, new UserFunc(params, fm.group(3).trim()));
            return name + "(" + String.join(", ", params) + ") saved";
        }

        Matcher vm = VAR_DEF.matcher(text);
        if (vm.matches()) {
            String name = vm.group(1);
            checkNameFree(name);
            double value = finish(evaluate(vm.group(2), Map.of()));
            vars.put(name, value);
            ans = value;
            return name + " = " + format(value);
        }

        double value = finish(evaluate(text, Map.of()));
        ans = value;
        return text + " = " + format(value);
    }

    public double evaluate(String expr, Map<String, Double> scope) {
        Parser parser = new Parser(tokenize(expr), scope);
        return parser.parseAll();
    }

    public void clear() {
        vars.clear();
        funcs.clear();
        ans = 0.0;
    }

    public List<String> describeSaved() {
        List<String> out = new ArrayList<>();
        vars.forEach((k, v) -> out.add(k + " = " + format(v)));
        funcs.forEach((k, f) -> out.add(k + "(" + String.join(", ", f.params()) + ") = " + f.body()));
        java.util.Collections.sort(out);
        return out;
    }

    public static String format(double v) {
        if (Double.isNaN(v)) {
            return "NaN";
        }
        if (Double.isInfinite(v)) {
            return v > 0 ? "Infinity" : "-Infinity";
        }
        if (v == 0) {
            return "0";
        }
        double abs = Math.abs(v);
        if (abs >= 1e15 || abs < 1e-6) {
            String s = String.format(Locale.ROOT, "%.9e", v);
            s = s.replaceAll("(\\.\\d*?)0+e", "$1e").replace(".e", "e");
            return s;
        }
        BigDecimal bd = new BigDecimal(v).round(new MathContext(12, RoundingMode.HALF_EVEN)).stripTrailingZeros();
        return bd.toPlainString();
    }

    private double finish(double value) {
        if (Double.isNaN(value)) {
            throw new CalcException("Not a real number");
        }
        return value;
    }

    private void checkNameFree(String name) {
        if (CONSTANTS.containsKey(name) || BUILTINS.contains(name) || name.equals("ans")) {
            throw new CalcException("'" + name + "' is built in and cannot be changed");
        }
    }

    private static List<Token> tokenize(String s) {
        List<Token> out = new ArrayList<>();
        int i = 0;
        int n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            if (Character.isDigit(c) || (c == '.' && i + 1 < n && Character.isDigit(s.charAt(i + 1)))) {
                int start = i;
                while (i < n && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) {
                    i++;
                }
                if (i < n && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
                    int j = i + 1;
                    if (j < n && (s.charAt(j) == '+' || s.charAt(j) == '-')) {
                        j++;
                    }
                    if (j < n && Character.isDigit(s.charAt(j))) {
                        while (j < n && Character.isDigit(s.charAt(j))) {
                            j++;
                        }
                        i = j;
                    }
                }
                String txt = s.substring(start, i);
                try {
                    out.add(new Token(T.NUM, txt, Double.parseDouble(txt), start));
                } catch (NumberFormatException ex) {
                    throw new CalcException("Bad number '" + txt + "'");
                }
                continue;
            }
            if (Character.isLetter(c) || c == '_') {
                int start = i;
                while (i < n && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_')) {
                    i++;
                }
                out.add(new Token(T.ID, s.substring(start, i), 0, start));
                continue;
            }
            switch (c) {
                case '(' -> out.add(new Token(T.LP, "(", 0, i));
                case ')' -> out.add(new Token(T.RP, ")", 0, i));
                case ',', ';' -> out.add(new Token(T.COMMA, String.valueOf(c), 0, i));
                case '+', '-', '/', '%', '^', '!' -> out.add(new Token(T.OP, String.valueOf(c), 0, i));
                case '*' -> {
                    if (i + 1 < n && s.charAt(i + 1) == '*') {
                        out.add(new Token(T.OP, "^", 0, i));
                        i++;
                    } else {
                        out.add(new Token(T.OP, "*", 0, i));
                    }
                }
                default -> throw new CalcException("Unexpected '" + c + "' at position " + (i + 1));
            }
            i++;
        }
        out.add(new Token(T.END, "end", 0, n));
        return out;
    }

    private static double factorial(double v) {
        if (v < 0 || v > 170 || v != Math.rint(v)) {
            throw new CalcException("Factorial needs a whole number from 0 to 170");
        }
        double r = 1;
        for (int i = 2; i <= (int) v; i++) {
            r *= i;
        }
        return r;
    }

    private static long wholeNumber(String fn, double v) {
        if (v != Math.rint(v) || Math.abs(v) > 9e15) {
            throw new CalcException(fn + " needs whole numbers");
        }
        return (long) v;
    }

    private static long gcd(long a, long b) {
        a = Math.abs(a);
        b = Math.abs(b);
        while (b != 0) {
            long t = a % b;
            a = b;
            b = t;
        }
        return a;
    }


    private final class Parser {
        private final List<Token> toks;
        private final Map<String, Double> scope;
        private int p = 0;

        Parser(List<Token> toks, Map<String, Double> scope) {
            this.toks = toks;
            this.scope = scope;
        }

        private Token peek() {
            return toks.get(p);
        }

        private Token next() {
            Token t = toks.get(p);
            if (t.type() != T.END) {
                p++;
            }
            return t;
        }

        private boolean isOp(String s) {
            Token t = peek();
            return t.type() == T.OP && t.text().equals(s);
        }

        private void expectRightBracket() {
            Token t = next();
            if (t.type() != T.RP) {
                throw new CalcException(t.type() == T.END
                        ? "Missing ')'"
                        : "Expected ')' at position " + (t.pos() + 1));
            }
        }

        double parseAll() {
            double v = expr();
            Token t = peek();
            if (t.type() != T.END) {
                throw new CalcException("Unexpected '" + t.text() + "' at position " + (t.pos() + 1));
            }
            return v;
        }

        private double expr() {
            double v = term();
            while (true) {
                if (isOp("+")) {
                    next();
                    v += term();
                } else if (isOp("-")) {
                    next();
                    v -= term();
                } else {
                    return v;
                }
            }
        }

        private double term() {
            double v = unary();
            while (true) {
                if (isOp("*")) {
                    next();
                    v *= unary();
                } else if (isOp("/")) {
                    next();
                    double d = unary();
                    if (d == 0) {
                        throw new CalcException("Division by zero");
                    }
                    v /= d;
                } else if (isOp("%")) {
                    next();
                    double d = unary();
                    if (d == 0) {
                        throw new CalcException("Division by zero");
                    }
                    v = v % d;
                } else if (peek().type() == T.ID || peek().type() == T.LP) {
                    v *= unary();
                } else {
                    return v;
                }
            }
        }

        private double unary() {
            if (isOp("-")) {
                next();
                return -unary();
            }
            if (isOp("+")) {
                next();
                return unary();
            }
            return power();
        }

        private double power() {
            double base = postfix();
            if (isOp("^")) {
                next();
                double exp = unary();
                return Math.pow(base, exp);
            }
            return base;
        }

        private double postfix() {
            double v = primary();
            while (isOp("!")) {
                next();
                v = factorial(v);
            }
            return v;
        }

        private double primary() {
            Token t = next();
            switch (t.type()) {
                case NUM:
                    return t.num();
                case LP: {
                    double v = expr();
                    expectRightBracket();
                    return v;
                }
                case ID: {
                    if (peek().type() == T.LP) {
                        next();
                        List<Double> args = new ArrayList<>();
                        if (peek().type() != T.RP) {
                            args.add(expr());
                            while (peek().type() == T.COMMA) {
                                next();
                                args.add(expr());
                            }
                        }
                        expectRightBracket();
                        return call(t.text(), args);
                    }
                    return variable(t.text());
                }
                default:
                    throw new CalcException(t.type() == T.END
                            ? "The expression ended too early"
                            : "Unexpected '" + t.text() + "' at position " + (t.pos() + 1));
            }
        }

        private double variable(String name) {
            Double v = scope.get(name);
            if (v != null) {
                return v;
            }
            v = vars.get(name);
            if (v != null) {
                return v;
            }
            if (name.equals("ans")) {
                return ans;
            }
            v = CONSTANTS.get(name);
            if (v != null) {
                return v;
            }
            throw new CalcException("Unknown name '" + name + "'");
        }

        private double call(String name, List<Double> a) {
            UserFunc uf = funcs.get(name);
            if (uf != null) {
                if (a.size() != uf.params().size()) {
                    throw new CalcException(name + " needs " + uf.params().size() + " value(s)");
                }
                if (depth >= MAX_DEPTH) {
                    throw new CalcException("Function calls go too deep (is there a loop?)");
                }
                Map<String, Double> local = new HashMap<>();
                for (int i = 0; i < a.size(); i++) {
                    local.put(uf.params().get(i), a.get(i));
                }
                depth++;
                try {
                    return evaluate(uf.body(), local);
                } finally {
                    depth--;
                }
            }
            if (!BUILTINS.contains(name)) {
                throw new CalcException("Unknown function '" + name + "'");
            }
            return builtin(name, a);
        }

        private void need(String name, List<Double> a, int count) {
            if (a.size() != count) {
                throw new CalcException(name + " needs " + count + " value" + (count == 1 ? "" : "s"));
            }
        }

        private void needAtLeastOne(String name, List<Double> a) {
            if (a.isEmpty()) {
                throw new CalcException(name + " needs at least 1 value");
            }
        }

        private double builtin(String name, List<Double> a) {
            switch (name) {
                case "sin": need(name, a, 1); return Math.sin(a.get(0));
                case "cos": need(name, a, 1); return Math.cos(a.get(0));
                case "tan": need(name, a, 1); return Math.tan(a.get(0));
                case "asin": need(name, a, 1); return Math.asin(a.get(0));
                case "acos": need(name, a, 1); return Math.acos(a.get(0));
                case "atan": need(name, a, 1); return Math.atan(a.get(0));
                case "atan2": need(name, a, 2); return Math.atan2(a.get(0), a.get(1));
                case "sinh": need(name, a, 1); return Math.sinh(a.get(0));
                case "cosh": need(name, a, 1); return Math.cosh(a.get(0));
                case "tanh": need(name, a, 1); return Math.tanh(a.get(0));
                case "sqrt": need(name, a, 1); return Math.sqrt(a.get(0));
                case "cbrt": need(name, a, 1); return Math.cbrt(a.get(0));
                case "abs": need(name, a, 1); return Math.abs(a.get(0));
                case "sign": need(name, a, 1); return Math.signum(a.get(0));
                case "floor": need(name, a, 1); return Math.floor(a.get(0));
                case "ceil": need(name, a, 1); return Math.ceil(a.get(0));
                case "trunc": need(name, a, 1); return a.get(0) < 0 ? Math.ceil(a.get(0)) : Math.floor(a.get(0));
                case "round": {
                    if (a.size() == 1) {
                        return Math.floor(a.get(0) + 0.5);
                    }
                    need(name, a, 2);
                    double v = a.get(0);
                    if (Double.isNaN(v) || Double.isInfinite(v)) {
                        return v;
                    }
                    int digits = (int) Math.max(-15, Math.min(15, a.get(1)));
                    return new BigDecimal(v).setScale(digits, RoundingMode.HALF_UP).doubleValue();
                }
                case "ln": need(name, a, 1); return Math.log(a.get(0));
                case "log": {
                    if (a.size() == 1) {
                        return Math.log10(a.get(0));
                    }
                    need(name, a, 2);
                    return Math.log(a.get(0)) / Math.log(a.get(1));
                }
                case "log2": need(name, a, 1); return Math.log(a.get(0)) / Math.log(2.0);
                case "exp": need(name, a, 1); return Math.exp(a.get(0));
                case "pow": need(name, a, 2); return Math.pow(a.get(0), a.get(1));
                case "hypot": need(name, a, 2); return Math.hypot(a.get(0), a.get(1));
                case "deg": need(name, a, 1); return Math.toDegrees(a.get(0));
                case "rad": need(name, a, 1); return Math.toRadians(a.get(0));
                case "fact": need(name, a, 1); return factorial(a.get(0));
                case "clamp": {
                    need(name, a, 3);
                    return Math.max(a.get(1), Math.min(a.get(2), a.get(0)));
                }
                case "mod": {
                    need(name, a, 2);
                    double d = a.get(1);
                    if (d == 0) {
                        throw new CalcException("Division by zero");
                    }
                    double r = a.get(0) % d;
                    return (r != 0 && (r < 0) != (d < 0)) ? r + d : r;
                }
                case "gcd": {
                    need(name, a, 2);
                    return gcd(wholeNumber(name, a.get(0)), wholeNumber(name, a.get(1)));
                }
                case "lcm": {
                    need(name, a, 2);
                    long x = wholeNumber(name, a.get(0));
                    long y = wholeNumber(name, a.get(1));
                    if (x == 0 || y == 0) {
                        return 0;
                    }
                    return Math.abs(x / gcd(x, y) * y);
                }
                case "min": {
                    needAtLeastOne(name, a);
                    double m = a.get(0);
                    for (double v : a) {
                        m = Math.min(m, v);
                    }
                    return m;
                }
                case "max": {
                    needAtLeastOne(name, a);
                    double m = a.get(0);
                    for (double v : a) {
                        m = Math.max(m, v);
                    }
                    return m;
                }
                case "sum": {
                    needAtLeastOne(name, a);
                    double s = 0;
                    for (double v : a) {
                        s += v;
                    }
                    return s;
                }
                case "avg": {
                    needAtLeastOne(name, a);
                    double s = 0;
                    for (double v : a) {
                        s += v;
                    }
                    return s / a.size();
                }
                default:
                    throw new CalcException("Unknown function '" + name + "'");
            }
        }
    }
}