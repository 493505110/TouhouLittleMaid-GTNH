package com.github.tartaricacid.touhoulittlemaid.client.gui;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.ChatAllowedCharacters;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** A 1.7.10 text field that keeps full Unicode code points intact while editing. */
@SideOnly(Side.CLIENT)
public final class UnicodeTextField extends GuiTextField {

    private boolean fieldEnabled = true;

    public UnicodeTextField(FontRenderer fontRenderer, int x, int y, int width, int height) {
        super(fontRenderer, x, y, width, height);
    }

    @Override
    public void setText(String text) {
        super.setText(fitAllowedText(text, getMaxStringLength()));
    }

    @Override
    public void setMaxStringLength(int maxLength) {
        String text = getText();
        int cursor = getCursorPosition();
        int selection = getSelectionEnd();
        super.setMaxStringLength(Math.max(0, maxLength));
        super.setText(fitAllowedText(text, getMaxStringLength()));
        setCursorPosition(Math.min(cursor, getText().length()));
        setSelectionPos(Math.min(selection, getText().length()));
    }

    @Override
    public void writeText(String insertedText) {
        String text = getText();
        int cursor = codePointBoundary(text, getCursorPosition());
        int selection = codePointBoundary(text, getSelectionEnd());
        int start = Math.min(cursor, selection);
        int end = Math.max(cursor, selection);
        String prefix = text.substring(0, start);
        String suffix = text.substring(end);
        int capacity = getMaxStringLength() - prefix.length() - suffix.length();
        String insertion = fitAllowedText(insertedText, capacity);
        super.setText(prefix + insertion + suffix);
        setCursorPosition(prefix.length() + insertion.length());
    }

    @Override
    public void setCursorPosition(int position) {
        super.setCursorPosition(codePointBoundary(getText(), position));
    }

    @Override
    public void setSelectionPos(int position) {
        super.setSelectionPos(codePointBoundary(getText(), position));
    }

    @Override
    public void setEnabled(boolean enabled) {
        this.fieldEnabled = enabled;
        super.setEnabled(enabled);
    }

    @Override
    public boolean textboxKeyTyped(char character, int keyCode) {
        if (!isFocused()) return false;
        if (!this.fieldEnabled) return super.textboxKeyTyped(character, keyCode);

        if (keyCode == Keyboard.KEY_LEFT || keyCode == Keyboard.KEY_RIGHT) {
            moveByCodePoint(keyCode == Keyboard.KEY_RIGHT, GuiScreen.isShiftKeyDown(), GuiScreen.isCtrlKeyDown());
            return true;
        }
        if (keyCode == Keyboard.KEY_BACK || keyCode == Keyboard.KEY_DELETE) {
            deleteByCodePoint(keyCode == Keyboard.KEY_BACK, GuiScreen.isCtrlKeyDown());
            return true;
        }
        return super.textboxKeyTyped(character, keyCode);
    }

    private void moveByCodePoint(boolean forward, boolean extendSelection, boolean byWord) {
        String text = getText();
        int cursor = getCursorPosition();
        int selection = getSelectionEnd();
        if (!extendSelection && cursor != selection) {
            setCursorPosition(forward ? Math.max(cursor, selection) : Math.min(cursor, selection));
            return;
        }
        int next = byWord ? wordBoundary(text, selection, forward)
            : forward ? nextBoundary(text, selection) : previousBoundary(text, selection);
        if (extendSelection) {
            setSelectionPos(next);
        } else {
            setCursorPosition(next);
        }
    }

    private void deleteByCodePoint(boolean backwards, boolean byWord) {
        int cursor = getCursorPosition();
        int selection = getSelectionEnd();
        if (cursor != selection) {
            super.deleteFromCursor(0);
            return;
        }
        String text = getText();
        int boundary = byWord ? wordBoundary(text, cursor, !backwards)
            : backwards ? previousBoundary(text, cursor) : nextBoundary(text, cursor);
        if (boundary != cursor) {
            setCursorPosition(cursor);
            super.deleteFromCursor(boundary - cursor);
        }
    }

    private static int wordBoundary(String text, int position, boolean forward) {
        int index = codePointBoundary(text, position);
        if (forward) {
            while (index < text.length() && codePointAt(text, index) != ' ') index = nextBoundary(text, index);
            while (index < text.length() && codePointAt(text, index) == ' ') index = nextBoundary(text, index);
        } else {
            while (index > 0 && codePointBefore(text, index) == ' ') index = previousBoundary(text, index);
            while (index > 0 && codePointBefore(text, index) != ' ') index = previousBoundary(text, index);
        }
        return index;
    }

    private static int previousBoundary(String text, int position) {
        int index = codePointBoundary(text, position);
        return index > 0 && Character.isLowSurrogate(text.charAt(index - 1)) ? index - 2 : Math.max(0, index - 1);
    }

    private static int nextBoundary(String text, int position) {
        int index = codePointBoundary(text, position);
        return index < text.length() && Character.isHighSurrogate(text.charAt(index)) ? index + 2
            : Math.min(text.length(), index + 1);
    }

    private static int codePointBoundary(String text, int position) {
        int index = Math.max(0, Math.min(text.length(), position));
        return index > 0 && index < text.length()
            && Character.isHighSurrogate(text.charAt(index - 1))
            && Character.isLowSurrogate(text.charAt(index)) ? index - 1 : index;
    }

    private static int codePointAt(String text, int index) {
        return text.codePointAt(index);
    }

    private static int codePointBefore(String text, int index) {
        return text.codePointBefore(index);
    }

    private static String fitAllowedText(String text, int maxLength) {
        if (text == null || maxLength <= 0) return "";
        StringBuilder result = new StringBuilder(Math.min(text.length(), maxLength));
        for (int index = 0; index < text.length();) {
            char first = text.charAt(index);
            int codePoint;
            int width;
            if (Character.isHighSurrogate(first)) {
                if (index + 1 >= text.length() || !Character.isLowSurrogate(text.charAt(index + 1))) {
                    index++;
                    continue;
                }
                codePoint = Character.toCodePoint(first, text.charAt(index + 1));
                width = 2;
            } else if (Character.isLowSurrogate(first)) {
                index++;
                continue;
            } else {
                codePoint = first;
                width = 1;
            }
            boolean allowed = ChatAllowedCharacters
                .isAllowedCharacter(width == 1 ? (char) codePoint : Character.highSurrogate(codePoint))
                && (width == 1 || ChatAllowedCharacters.isAllowedCharacter(Character.lowSurrogate(codePoint)));
            if (allowed) {
                if (result.length() + width > maxLength) break;
                result.appendCodePoint(codePoint);
            }
            index += width;
        }
        return result.toString();
    }
}
