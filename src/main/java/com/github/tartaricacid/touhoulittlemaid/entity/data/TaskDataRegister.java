package com.github.tartaricacid.touhoulittlemaid.entity.data;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.github.tartaricacid.touhoulittlemaid.api.entity.data.TaskDataKey;

/** Registration point for extension-owned maid task data. */
public final class TaskDataRegister {

    public static final TaskDataRegister INSTANCE = new TaskDataRegister();

    private final Map<String, TaskDataKey<?>> keys = new LinkedHashMap<>();
    private boolean frozen;

    private TaskDataRegister() {}

    public synchronized <T> TaskDataKey<T> register(TaskDataKey<T> key) {
        if (frozen) {
            throw new IllegalStateException("Task data registration is closed");
        }
        if (key == null || !isValidKey(key.getKey())) {
            throw new IllegalArgumentException("Task data keys must use namespace:path identifiers");
        }
        TaskDataKey<?> previous = keys.putIfAbsent(key.getKey(), key);
        if (previous != null) {
            throw new IllegalArgumentException("Duplicate maid task data key: " + key.getKey());
        }
        return key;
    }

    public synchronized TaskDataKey<?> getValue(String key) {
        return keys.get(key);
    }

    public synchronized Map<String, TaskDataKey<?>> getRegisteredKeys() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(keys));
    }

    public synchronized void finishRegistration() {
        frozen = true;
    }

    private static boolean isValidKey(String key) {
        if (key == null) {
            return false;
        }
        int separator = key.indexOf(':');
        if (separator <= 0 || separator != key.lastIndexOf(':') || separator == key.length() - 1) {
            return false;
        }
        return isValidPart(key.substring(0, separator)) && isValidPart(key.substring(separator + 1));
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
