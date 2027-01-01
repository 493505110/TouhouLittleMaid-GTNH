package com.github.tartaricacid.touhoulittlemaid.entity.chatbubble;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.github.tartaricacid.touhoulittlemaid.api.chatbubble.IMaidChatBubble;

/** Registry for built-in and extension-defined chat-bubble render types. */
public final class ChatBubbleRegister {

    public static final ChatBubbleRegister INSTANCE = new ChatBubbleRegister();

    private final Map<String, IMaidChatBubble> bubbles = new LinkedHashMap<>();
    private boolean frozen;

    private ChatBubbleRegister() {
        register(new EmojiChatBubble());
    }

    public synchronized void register(IMaidChatBubble bubble) {
        if (this.frozen) {
            throw new IllegalStateException("Chat bubble registration is closed");
        }
        if (bubble == null || !isValidId(bubble.getId())) {
            throw new IllegalArgumentException("Chat bubble ids must use namespace:path identifiers");
        }
        IMaidChatBubble previous = this.bubbles.putIfAbsent(bubble.getId(), bubble);
        if (previous != null) {
            throw new IllegalArgumentException("Duplicate maid chat bubble id: " + bubble.getId());
        }
    }

    public synchronized IMaidChatBubble get(String id) {
        return this.bubbles.get(id);
    }

    public synchronized boolean contains(String id) {
        return this.bubbles.containsKey(id);
    }

    public synchronized Map<String, IMaidChatBubble> getRegisteredBubbles() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(this.bubbles));
    }

    public synchronized void finishRegistration() {
        this.frozen = true;
    }

    private static boolean isValidId(String id) {
        if (id == null) {
            return false;
        }
        int separator = id.indexOf(':');
        if (separator <= 0 || separator != id.lastIndexOf(':') || separator == id.length() - 1) {
            return false;
        }
        return isValidPart(id.substring(0, separator)) && isValidPart(id.substring(separator + 1));
    }

    private static boolean isValidPart(String value) {
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (!(character >= 'a' && character <= 'z') && !(character >= '0' && character <= '9')
                && character != '_'
                && character != '-'
                && character != '.') {
                return false;
            }
        }
        return !value.isEmpty();
    }
}
