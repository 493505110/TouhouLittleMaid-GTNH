package com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text;

import java.text.BreakIterator;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.StatCollector;

// PORT: Patchouli client/book/text/BookTextParser.java and SpanState.java — retain 1.20
// commands and style scopes using 1.7.10 font formatting and explicit click/tooltip metadata.
public final class BookTextParser {

    private static final Pattern COMMAND = Pattern.compile("\\$\\(([^)]*)\\)");
    private static final int TEXT_COLOR = 0x000000;
    private static final int LINK_COLOR = 0x0000EE;
    private static final int[] LEGACY_COLORS = { 0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00,
        0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF };
    private static final Map<String, Function<StyleStack, String>> COMMANDS = new ConcurrentHashMap<>();
    private static final Map<String, BiFunction<String, StyleStack, String>> FUNCTIONS = new ConcurrentHashMap<>();

    private BookTextParser() {}

    public static void registerCommand(String name, Function<StyleStack, String> command) {
        COMMANDS.put(name, command);
    }

    public static void registerFunction(String name, BiFunction<String, StyleStack, String> function) {
        FUNCTIONS.put(name, function);
    }

    public static List<Line> layout(String content, FontRenderer font, int width) {
        return layout(content, font, width, Map.of());
    }

    public static List<Line> layout(String content, FontRenderer font, int width, Map<String, String> macros) {
        Layout layout = new Layout(font, Math.max(1, width));
        String source = expandMacros(content, macros);
        Matcher commands = COMMAND.matcher(source);
        int offset = 0;
        while (commands.find()) {
            layout.append(source.substring(offset, commands.start()));
            layout.command(commands.group(1));
            offset = commands.end();
        }
        layout.append(source.substring(offset));
        layout.lineBreak();
        return List.copyOf(layout.lines);
    }

    /** Expand in insertion order, with the same ten-pass cycle guard as upstream. */
    public static String expandMacros(String content, Map<String, String> macros) {
        String text = content == null ? "[ERROR]" : content;
        Map<String, String> stable = new LinkedHashMap<>();
        stable.put("$(list", "$(li");
        stable.put("/$", "$()");
        stable.put("<br>", "$(br)");
        stable.putAll(macros);
        for (int iteration = 0; iteration < 10; iteration++) {
            String previous = text;
            for (Map.Entry<String, String> macro : stable.entrySet()) {
                if (!macro.getKey()
                    .isEmpty()) {
                    text = text.replace(macro.getKey(), macro.getValue());
                }
            }
            if (previous.equals(text)) break;
        }
        return text;
    }

    public record Span(String text, int x, int width, int color, String link, List<String> tooltip, String command) {

        public Span(String text, int x, int width, int color, String link) {
            this(text, x, width, color, link, List.of(), null);
        }

        public Span {
            tooltip = List.copyOf(tooltip);
        }
    }

    public record Line(List<Span> spans) {}

    /** Mutable style API for addon commands; formatting uses the vanilla k/l/m/n/o codes. */
    public static final class StyleStack {

        private final Deque<Style> stack = new ArrayDeque<>();
        private int color = TEXT_COLOR;
        private String format = "";
        private String link;
        private String command;
        private List<String> tooltip = List.of();

        public void push() {
            stack.push(new Style(color, format, link, command, tooltip));
        }

        public void pop() {
            if (!stack.isEmpty()) {
                Style previous = stack.pop();
                color = previous.color();
                format = previous.format();
                link = previous.link();
                command = previous.command();
                tooltip = previous.tooltip();
            }
        }

        public void reset() {
            stack.clear();
            color = TEXT_COLOR;
            format = "";
            link = null;
            command = null;
            tooltip = List.of();
        }

        public void color(int value) {
            color = value & 0xFFFFFF;
        }

        public int color() {
            return color;
        }

        public void format(char code) {
            if ("klmno".indexOf(code) >= 0 && format.indexOf(code) < 0) {
                format += "\u00a7" + code;
            }
        }

        public void link(String target) {
            link = target;
            command = null;
        }

        public void command(String value) {
            command = value;
            link = null;
        }

        public void tooltip(String value) {
            tooltip = value == null || value.isEmpty() ? List.of() : List.of(value.split("\\n", -1));
        }

        private record Style(int color, String format, String link, String command, List<String> tooltip) {}
    }

    private static final class Layout {

        private final List<Line> lines = new ArrayList<>();
        private final FontRenderer font;
        private final int width;
        private final Locale locale;
        private final StyleStack style = new StyleStack();
        private List<Span> spans = new ArrayList<>();
        private int x;
        private int indentation;

        private Layout(FontRenderer font, int width) {
            this.font = font;
            this.width = width;
            var language = Minecraft.getMinecraft()
                .getLanguageManager()
                .getCurrentLanguage();
            this.locale = language == null ? Locale.ROOT
                : Locale.forLanguageTag(
                    language.getLanguageCode()
                        .replace('_', '-'));
        }

        private void command(String command) {
            Function<StyleStack, String> custom = COMMANDS.get(command);
            if (custom != null) {
                append(custom.apply(style));
                return;
            }
            if (command.matches("li\\d?")) {
                if (!spans.isEmpty()) lineBreak();
                int level = command.length() == 2 ? 1 : Character.digit(command.charAt(2), 10);
                indentation = Math.min(width - 1, level * 4);
                x = indentation;
                append(level % 2 == 0 ? "\u25e6 " : "\u2022 ");
                return;
            }
            switch (command) {
                case "br" -> lineBreak();
                case "br2", "2br", "p" -> {
                    lineBreak();
                    lineBreak();
                    indentation = 0;
                    x = 0;
                }
                case "k", "obf" -> style.format('k');
                case "l", "bold" -> style.format('l');
                case "m", "strike" -> style.format('m');
                case "n", "underline" -> style.format('n');
                case "o", "italic", "italics" -> style.format('o');
                case "", "reset", "clear" -> style.reset();
                case "nocolor" -> style.color(TEXT_COLOR);
                case "/l", "/c", "pop" -> style.pop();
                case "push" -> style.push();
                case "/t" -> style.tooltip(null);
                case "playername" -> {
                    Minecraft mc = Minecraft.getMinecraft();
                    append(mc.thePlayer == null ? "" : mc.thePlayer.getCommandSenderName());
                }
                default -> processOther(command);
            }
        }

        private void processOther(String command) {
            int code = command.length() == 1 ? Character.digit(command.charAt(0), 16) : -1;
            if (code >= 0) {
                style.color(LEGACY_COLORS[code]);
            } else if (command.matches("#[\\da-fA-F]{3}|#[\\da-fA-F]{6}")) {
                String hex = command.substring(1);
                if (hex.length() == 3) {
                    hex = "" + hex
                        .charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
                }
                style.color(Integer.parseInt(hex, 16));
            } else {
                int separator = command.indexOf(':');
                if (separator > 0) {
                    function(command.substring(0, separator), command.substring(separator + 1));
                } else {
                    append("$(" + command + ")");
                }
            }
        }

        private void function(String name, String parameter) {
            BiFunction<String, StyleStack, String> custom = FUNCTIONS.get(name);
            if (custom != null) {
                append(custom.apply(parameter, style));
                return;
            }
            switch (name) {
                case "l" -> {
                    style.push();
                    style.color(LINK_COLOR);
                    style.link(parameter);
                    style.tooltip(parameter);
                }
                case "tooltip", "t" -> style.tooltip(parameter);
                case "command", "c" -> {
                    style.push();
                    style.color(LINK_COLOR);
                    style.command(parameter.startsWith("/") ? parameter : null);
                    style.tooltip(parameter.startsWith("/") ? parameter : "INVALID COMMAND (must begin with /)");
                }
                case "k" -> keybind(parameter);
                default -> append("[MISSING FUNCTION: " + name + "]");
            }
        }

        private void keybind(String parameter) {
            Minecraft mc = Minecraft.getMinecraft();
            for (KeyBinding key : mc.gameSettings.keyBindings) {
                if (key.getKeyDescription()
                    .equals(parameter)
                    || key.getKeyDescription()
                        .equals("key." + parameter)) {
                    List<String> previous = style.tooltip;
                    style.tooltip(StatCollector.translateToLocal(key.getKeyDescription()));
                    append(GameSettings.getKeyDisplayString(key.getKeyCode()));
                    style.tooltip = previous;
                    return;
                }
            }
            List<String> previous = style.tooltip;
            style.tooltip("Missing keybind: " + parameter);
            append("N/A");
            style.tooltip = previous;
        }

        private void append(String text) {
            if (text == null || text.isEmpty()) return;
            String[] paragraphs = text.split("\\r?\\n", -1);
            for (int i = 0; i < paragraphs.length; i++) {
                if (i > 0) lineBreak();
                BreakIterator words = BreakIterator.getLineInstance(locale);
                words.setText(paragraphs[i]);
                for (int start = words.first(), end = words.next(); end
                    != BreakIterator.DONE; start = end, end = words.next()) {
                    appendWord(paragraphs[i].substring(start, end));
                }
            }
        }

        private void appendWord(String word) {
            String format = style.format;
            if (x > indentation && font.getStringWidth(format + word.stripTrailing()) > width - x) {
                lineBreak();
            }
            while (!word.isEmpty()) {
                if (x == indentation) {
                    word = word.stripLeading();
                    if (word.isEmpty()) return;
                }
                int count = word.length();
                if (font.getStringWidth(format + word) > width - x) {
                    String fit = font.trimStringToWidth(format + word, Math.max(0, width - x));
                    count = Math.max(Character.charCount(word.codePointAt(0)), fit.length() - format.length());
                    count = Math.min(count, word.length());
                    if (count < word.length() && Character.isHighSurrogate(word.charAt(count - 1))
                        && Character.isLowSurrogate(word.charAt(count))) {
                        count--;
                    }
                    if (count == 0) count = Character.charCount(word.codePointAt(0));
                    if (font.getStringWidth(format + word.stripTrailing()) <= width - x) count = word.length();
                }
                String fragment = format + word.substring(0, count);
                int size = font.getStringWidth(fragment);
                spans.add(new Span(fragment, x, size, style.color, style.link, style.tooltip, style.command));
                x += size;
                word = word.substring(count);
                if (!word.isEmpty()) lineBreak();
            }
        }

        private void lineBreak() {
            lines.add(new Line(List.copyOf(spans)));
            spans = new ArrayList<>();
            x = indentation;
        }
    }
}
