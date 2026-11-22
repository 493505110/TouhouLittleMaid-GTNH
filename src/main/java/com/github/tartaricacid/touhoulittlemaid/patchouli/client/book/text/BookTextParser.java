package com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.client.gui.FontRenderer;

// PORT: Patchouli client/book/text/BookTextParser.java — adapt $(...) spans to the 1.7.10
// FontRenderer. Keep link targets on wrapped fragments, including CJK text.
public final class BookTextParser {

    private static final Pattern COMMAND = Pattern.compile("\\$\\(([^)]*)\\)");
    private static final int TEXT_COLOR = 0x392C25;
    private static final int LINK_COLOR = 0x244987;
    private static final int[] LEGACY_COLORS = { 0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00,
        0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF };

    private BookTextParser() {}

    public static List<Line> layout(String content, FontRenderer font, int width) {
        Layout layout = new Layout(font, width);
        Matcher commands = COMMAND.matcher(content);
        int offset = 0;
        while (commands.find()) {
            layout.append(content.substring(offset, commands.start()));
            layout.command(commands.group(1));
            offset = commands.end();
        }
        layout.append(content.substring(offset));
        layout.lineBreak();
        return layout.lines;
    }

    public record Span(String text, int x, int width, int color, String link) {}

    public record Line(List<Span> spans) {}

    private static final class Layout {

        private final List<Line> lines = new ArrayList<>();
        private final FontRenderer font;
        private final int width;
        private List<Span> spans = new ArrayList<>();
        private int x;
        private int color = TEXT_COLOR;
        private boolean bold;
        private String link;

        private Layout(FontRenderer font, int width) {
            this.font = font;
            this.width = width;
        }

        private void command(String command) {
            switch (command) {
                case "br" -> lineBreak();
                case "br2", "2br", "p" -> {
                    lineBreak();
                    lineBreak();
                }
                case "li" -> {
                    if (x != 0) {
                        lineBreak();
                    }
                    append("\u2022 ");
                }
                case "l", "bold" -> bold = true;
                case "", "reset", "clear", "/l" -> {
                    color = TEXT_COLOR;
                    link = null;
                    bold = false;
                }
                default -> {
                    int code = command.length() == 1 ? Character.digit(command.charAt(0), 16) : -1;
                    if (code >= 0) {
                        color = LEGACY_COLORS[code];
                    } else if (command.startsWith("l:")) {
                        link = command.substring(2);
                        color = LINK_COLOR;
                    } else if (command.matches("#[\\da-fA-F]{3}|#[\\da-fA-F]{6}")) {
                        String hex = command.substring(1);
                        if (hex.length() == 3) {
                            hex = "" + hex.charAt(
                                0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
                        }
                        color = Integer.parseInt(hex, 16);
                    }
                }
            }
        }

        private void append(String text) {
            BreakIterator words = BreakIterator.getLineInstance(Locale.ROOT);
            words.setText(text);
            for (int start = words.first(), end = words.next(); end
                != BreakIterator.DONE; start = end, end = words.next()) {
                appendWord(text.substring(start, end));
            }
        }

        private void appendWord(String word) {
            String format = bold ? "\u00a7l" : "";
            if (x > 0 && font.getStringWidth(format + word.stripTrailing()) > width - x) {
                lineBreak();
            }
            while (!word.isEmpty()) {
                if (x == 0) {
                    word = word.stripLeading();
                    if (word.isEmpty()) {
                        return;
                    }
                }
                int count = word.length();
                if (font.getStringWidth(format + word) > width - x) {
                    String fit = font.trimStringToWidth(format + word, width - x);
                    count = Math.max(Character.charCount(word.codePointAt(0)), fit.length() - format.length());
                    // A trailing space at the right margin must not consume a whole extra line.
                    if (font.getStringWidth(format + word.stripTrailing()) <= width - x) {
                        count = word.length();
                    }
                }
                String fragment = format + word.substring(0, count);
                int size = font.getStringWidth(fragment);
                spans.add(new Span(fragment, x, size, color, link));
                x += size;
                word = word.substring(count);
                if (!word.isEmpty()) {
                    lineBreak();
                }
            }
        }

        private void lineBreak() {
            lines.add(new Line(spans));
            spans = new ArrayList<>();
            x = 0;
        }
    }
}
