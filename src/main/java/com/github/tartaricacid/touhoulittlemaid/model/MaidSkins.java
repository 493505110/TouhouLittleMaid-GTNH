package com.github.tartaricacid.touhoulittlemaid.model;

/** Model IDs shared with the server; selectable models come exclusively from model packs. */
public final class MaidSkins {

    // PORT: upstream entity/passive/EntityMaid.java — keep the same default without client dependencies.
    public static final String DEFAULT = "touhou_little_maid:hakurei_reimu";

    private MaidSkins() {}

    /** Preserve models saved by early port versions without registering duplicate selectable entries. */
    public static String resolve(String id) {
        if (id == null || id.isEmpty()) {
            return DEFAULT;
        }
        return switch (id) {
            case "winefox", "winefox_blue", "winefox_matured", "winefox_jk", "winefox_hanfu" -> "geckolib:" + id;
            default -> id;
        };
    }
}
