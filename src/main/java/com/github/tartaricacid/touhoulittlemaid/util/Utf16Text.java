package com.github.tartaricacid.touhoulittlemaid.util;

/** Utilities for validating Java strings that will be stored or sent as Unicode text. */
public final class Utf16Text {

    private Utf16Text() {}

    /** Returns true when every UTF-16 surrogate is part of a complete pair. */
    public static boolean isWellFormed(String text) {
        if (text == null) return false;
        for (int index = 0; index < text.length(); index++) {
            char current = text.charAt(index);
            if (Character.isHighSurrogate(current)) {
                if (index + 1 >= text.length() || !Character.isLowSurrogate(text.charAt(index + 1))) return false;
                index++;
            } else if (Character.isLowSurrogate(current)) {
                return false;
            }
        }
        return true;
    }
}
