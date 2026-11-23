package com.github.tartaricacid.touhoulittlemaid.entity.misc;

import java.util.Locale;

public enum MonsterType {

    FRIENDLY,
    NEUTRAL,
    HOSTILE;

    public MonsterType cycle(int direction) {
        MonsterType[] types = values();
        return types[Math.floorMod(ordinal() + direction, types.length)];
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static MonsterType fromId(String value) {
        return switch (value) {
            case "friendly" -> FRIENDLY;
            case "neutral" -> NEUTRAL;
            case "hostile" -> HOSTILE;
            default -> null;
        };
    }
}
