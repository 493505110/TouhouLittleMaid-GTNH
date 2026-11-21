package com.github.tartaricacid.touhoulittlemaid.client.animation.molang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * Minimal Bedrock Molang expression evaluator.
 *
 * <p>
 * PORT: subset of upstream {@code geckolib3.core.molang} plus the
 * {@code ysm.*} binding from {@code client/animation/gecko/molang/YSMBinding}.
 * Supported syntax: numeric literals, {@code query.*} / {@code ysm.*} /
 * {@code math.*} names, arithmetic, comparison, ternary and parentheses.
 * winefox uses 71 distinct expressions, all inside this subset.
 * </p>
 *
 * <p>
 * Bedrock trigonometric functions take and return degrees, matching upstream
 * {@code MathBinding.Sin/Cos/Atan*}.
 * </p>
 */
public final class MolangExpression {

    private static final Map<String, MolangExpression> CACHE = new HashMap<>();

    private final Node root;

    private MolangExpression(Node root) {
        this.root = root;
    }

    /**
     * Parses and caches an expression. Returns null for unsupported syntax;
     * the caller drops the keyframe, mirroring the previous behavior.
     */
    public static MolangExpression parse(String source) {
        MolangExpression cached = CACHE.get(source);
        if (cached != null) {
            return cached;
        }
        try {
            MolangExpression expression = new MolangExpression(new Parser(source).parse());
            CACHE.put(source, expression);
            return expression;
        } catch (RuntimeException e) {
            TouhouLittleMaid.LOGGER.warn("Unsupported Molang expression '{}': {}", source, e.getMessage());
            return null;
        }
    }

    public float eval(MolangContext context) {
        return (float) root.eval(context);
    }

    @FunctionalInterface
    private interface Node {

        double eval(MolangContext context);
    }

    private static final class Parser {

        private final String src;
        private int pos;

        Parser(String src) {
            this.src = src;
        }

        Node parse() {
            Node node = ternary();
            skipWhitespace();
            if (pos < src.length()) {
                throw error("trailing input");
            }
            return node;
        }

        private Node ternary() {
            Node condition = or();
            if (match("?")) {
                Node whenTrue = ternary();
                expect(':');
                Node whenFalse = ternary();
                return context -> condition.eval(context) != 0.0 ? whenTrue.eval(context) : whenFalse.eval(context);
            }
            return condition;
        }

        private Node or() {
            Node node = and();
            while (match("||")) {
                Node left = node;
                Node right = and();
                node = context -> left.eval(context) != 0.0 || right.eval(context) != 0.0 ? 1.0 : 0.0;
            }
            return node;
        }

        private Node and() {
            Node node = equality();
            while (match("&&")) {
                Node left = node;
                Node right = equality();
                node = context -> left.eval(context) != 0.0 && right.eval(context) != 0.0 ? 1.0 : 0.0;
            }
            return node;
        }

        private Node equality() {
            Node node = comparison();
            while (true) {
                if (match("==")) {
                    Node left = node;
                    Node right = comparison();
                    node = context -> left.eval(context) == right.eval(context) ? 1.0 : 0.0;
                } else if (match("!=")) {
                    Node left = node;
                    Node right = comparison();
                    node = context -> left.eval(context) != right.eval(context) ? 1.0 : 0.0;
                } else {
                    return node;
                }
            }
        }

        private Node comparison() {
            Node node = additive();
            while (true) {
                if (match("<=")) {
                    Node left = node;
                    Node right = additive();
                    node = context -> left.eval(context) <= right.eval(context) ? 1.0 : 0.0;
                } else if (match(">=")) {
                    Node left = node;
                    Node right = additive();
                    node = context -> left.eval(context) >= right.eval(context) ? 1.0 : 0.0;
                } else if (match("<")) {
                    Node left = node;
                    Node right = additive();
                    node = context -> left.eval(context) < right.eval(context) ? 1.0 : 0.0;
                } else if (match(">")) {
                    Node left = node;
                    Node right = additive();
                    node = context -> left.eval(context) > right.eval(context) ? 1.0 : 0.0;
                } else {
                    return node;
                }
            }
        }

        private Node additive() {
            Node node = multiplicative();
            while (true) {
                if (match("+")) {
                    Node left = node;
                    Node right = multiplicative();
                    node = context -> left.eval(context) + right.eval(context);
                } else if (match("-")) {
                    Node left = node;
                    Node right = multiplicative();
                    node = context -> left.eval(context) - right.eval(context);
                } else {
                    return node;
                }
            }
        }

        private Node multiplicative() {
            Node node = unary();
            while (true) {
                if (match("*")) {
                    Node left = node;
                    Node right = unary();
                    node = context -> left.eval(context) * right.eval(context);
                } else if (match("/")) {
                    Node left = node;
                    Node right = unary();
                    node = context -> left.eval(context) / right.eval(context);
                } else if (match("%")) {
                    Node left = node;
                    Node right = unary();
                    node = context -> left.eval(context) % right.eval(context);
                } else {
                    return node;
                }
            }
        }

        private Node unary() {
            if (match("-")) {
                Node node = unary();
                return context -> -node.eval(context);
            }
            if (match("!")) {
                Node node = unary();
                return context -> node.eval(context) == 0.0 ? 1.0 : 0.0;
            }
            if (match("+")) {
                return unary();
            }
            return primary();
        }

        private Node primary() {
            skipWhitespace();
            if (pos >= src.length()) {
                throw error("unexpected end");
            }
            char c = src.charAt(pos);
            if (c == '(') {
                pos++;
                Node node = ternary();
                expect(')');
                return node;
            }
            if (Character.isDigit(c)
                || (c == '.' && pos + 1 < src.length() && Character.isDigit(src.charAt(pos + 1)))) {
                return numberLiteral();
            }
            if (isIdentifierStart(c)) {
                String name = readIdentifier();
                if (match("(")) {
                    List<Node> args = new ArrayList<>();
                    if (!match(")")) {
                        args.add(ternary());
                        while (match(",")) {
                            args.add(ternary());
                        }
                        expect(')');
                    }
                    Node[] nodes = args.toArray(new Node[0]);
                    return context -> {
                        double[] values = new double[nodes.length];
                        for (int i = 0; i < nodes.length; i++) {
                            values[i] = nodes[i].eval(context);
                        }
                        return context.call(name, values);
                    };
                }
                return context -> context.variable(name);
            }
            throw error("unexpected character '" + c + "'");
        }

        private Node numberLiteral() {
            int start = pos;
            while (pos < src.length() && (Character.isDigit(src.charAt(pos)) || src.charAt(pos) == '.')) {
                pos++;
            }
            if (pos < src.length() && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
                pos++;
                if (pos < src.length() && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) {
                    pos++;
                }
                while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                    pos++;
                }
            }
            double value = Double.parseDouble(src.substring(start, pos));
            return context -> value;
        }

        private String readIdentifier() {
            int start = pos;
            pos++;
            while (pos < src.length() && isIdentifierPart(src.charAt(pos))) {
                pos++;
            }
            return src.substring(start, pos);
        }

        private boolean match(String token) {
            skipWhitespace();
            if (src.startsWith(token, pos)) {
                pos += token.length();
                return true;
            }
            return false;
        }

        private void expect(char expected) {
            skipWhitespace();
            if (pos >= src.length() || src.charAt(pos) != expected) {
                throw error("expected '" + expected + "'");
            }
            pos++;
        }

        private void skipWhitespace() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) {
                pos++;
            }
        }

        private static boolean isIdentifierStart(char c) {
            return Character.isLetter(c) || c == '_';
        }

        private static boolean isIdentifierPart(char c) {
            return Character.isLetterOrDigit(c) || c == '_' || c == '.';
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException(message + " at " + pos + " in '" + src + "'");
        }
    }
}
