package com.github.tartaricacid.touhoulittlemaid.config;

import java.io.File;
import java.util.HashSet;
import java.util.Set;

import net.minecraftforge.common.config.Configuration;

/**
 * Early configuration surface. More options are added as ported systems come
 * online; keeping a single loader avoids scattering file I/O across the mod.
 */
public final class GeneralConfig {

    private static final String CATEGORY_GENERAL = "general";

    /** Enables verbose logging for porting diagnostics. */
    public static boolean debugLog = false;

    /**
     * Global multiplier for maid voice frequency, in percent. Upstream
     * {@code MaidConfig.GLOBAL_MAID_SOUND_FREQUENCY}; the per-maid value is
     * multiplied by this on the server before a voice is broadcast.
     */
    public static int globalMaidSoundFrequency = 100;
    public static int ownerMaxMaidNum = Integer.MAX_VALUE;
    public static String maidTamedItem = "minecraft:cake";
    public static int maidWorkRange = 12;
    public static int maidIdleRange = 6;
    public static int maidSleepRange = 6;
    public static int bowRange = 48;
    public static int feedAnimalMaxNumber = 50;
    public static final Set<String> snackCabinetFullBlocks = new HashSet<>();
    public static final Set<String> snackCabinetHalfBlocks = new HashSet<>();
    public static int fairySpawnWeight = 70;
    public static double maidFairyPowerPoint = 0.16D;
    public static float playerDeathLossPowerPoint = 1.0F;
    public static float shrineLampEffectCost = 0.9F;
    public static float shrineLampMaxStorage = 100.0F;
    public static int shrineLampMaxRange = 6;
    public static int scarecrowRange = 48;
    public static int speedyEnchantmentId = 240;
    public static int impedingEnchantmentId = 241;
    public static int endersEnderEnchantmentId = 242;
    public static final Set<Integer> fairySpawnDimensionBlacklist = new HashSet<>();

    private GeneralConfig() {}

    public static void load(File file) {
        Configuration configuration = new Configuration(file);
        configuration.load();

        debugLog = configuration.getBoolean("debugLog", CATEGORY_GENERAL, false, "Enable verbose porting diagnostics");
        globalMaidSoundFrequency = configuration.getInt(
            "globalMaidSoundFrequency",
            CATEGORY_GENERAL,
            100,
            0,
            100,
            "Global maid voice frequency in percent (multiplied with each maid's own setting)");

        ownerMaxMaidNum = configuration.getInt(
            "ownerMaxMaidNum",
            CATEGORY_GENERAL,
            Integer.MAX_VALUE,
            0,
            Integer.MAX_VALUE,
            "Maximum cumulative survival maid acquisitions per player; death does not refund the count");
        maidTamedItem = configuration.getString(
            "maidTamedItem",
            CATEGORY_GENERAL,
            "minecraft:cake",
            "Taming item registry name, or #oreDictionaryName; vanilla cake and foodCake are always accepted");
        snackCabinetFullBlocks.clear();
        maidWorkRange = configuration.getInt("maidWorkRange", CATEGORY_GENERAL, 12, 3, 64, "Home work radius");
        maidIdleRange = configuration.getInt("maidIdleRange", CATEGORY_GENERAL, 6, 3, 32, "Home leisure radius");
        maidSleepRange = configuration.getInt("maidSleepRange", CATEGORY_GENERAL, 6, 3, 32, "Home rest radius");
        bowRange = configuration.getInt("bowRange", CATEGORY_GENERAL, 48, 8, 192, "Maid bow attack range");
        feedAnimalMaxNumber = configuration.getInt(
            "feedAnimalMaxNumber",
            CATEGORY_GENERAL,
            50,
            6,
            65536,
            "Animal population limit for feeding; armed maids cull adults near this limit");
        java.util.Collections.addAll(
            snackCabinetFullBlocks,
            configuration.getStringList(
                "snackCabinetFullBlocks",
                CATEGORY_GENERAL,
                new String[] { "minecraft:cake" },
                "Blocks enabling the cabinet's tall plate decoration (registry names)"));
        snackCabinetHalfBlocks.clear();
        java.util.Collections.addAll(
            snackCabinetHalfBlocks,
            configuration.getStringList(
                "snackCabinetHalfBlocks",
                CATEGORY_GENERAL,
                new String[0],
                "Blocks enabling the cabinet's short plate decoration (registry names)"));
        fairySpawnWeight = configuration.getInt(
            "fairySpawnWeight",
            CATEGORY_GENERAL,
            70,
            0,
            10000,
            "Fairy spawn weight in areas that can spawn zombies");
        scarecrowRange = configuration.getInt(
            "scarecrowRange",
            CATEGORY_GENERAL,
            48,
            0,
            128,
            "Scarecrow protection radius in blocks (0 disables it)");
        maidFairyPowerPoint = configuration
            .get(CATEGORY_GENERAL, "MaidFairyPowerPoint", 0.16D, "Power dropped by an adult maid fairy", 0, 5)
            .getDouble();
        playerDeathLossPowerPoint = configuration.getFloat(
            "PlayerDeathLossPowerPoint",
            CATEGORY_GENERAL,
            1.0F,
            0,
            5,
            "Power lost at death without keepInventory");
        shrineLampEffectCost = configuration.getFloat(
            "ShrineLampEffectCost",
            CATEGORY_GENERAL,
            0.9F,
            0,
            Float.MAX_VALUE,
            "Power spent per hour of effect");
        shrineLampMaxStorage = configuration
            .getFloat("ShrineLampMaxStorage", CATEGORY_GENERAL, 100, 0, Float.MAX_VALUE, "Maximum shrine lamp storage");
        shrineLampMaxRange = configuration
            .getInt("ShrineLampMaxRange", CATEGORY_GENERAL, 6, 0, Integer.MAX_VALUE, "Shrine lamp absorption range");
        fairySpawnDimensionBlacklist.clear();
        int[] blacklist = configuration
            .get(
                CATEGORY_GENERAL,
                "fairySpawnDimensionBlacklist",
                new int[] { -1, 1 },
                "Dimension IDs where fairies cannot spawn naturally")
            .getIntList();
        for (int dimension : blacklist) {
            fairySpawnDimensionBlacklist.add(dimension);
        }
        speedyEnchantmentId = configuration.getInt(
            "speedyId",
            "enchantments",
            240,
            0,
            255,
            "Enchantment ID for Speedy Danmaku; must be unique across mods");
        impedingEnchantmentId = configuration.getInt(
            "impedingId",
            "enchantments",
            241,
            0,
            255,
            "Enchantment ID for Impeding Danmaku; must be unique across mods");
        endersEnderEnchantmentId = configuration.getInt(
            "endersEnderId",
            "enchantments",
            242,
            0,
            255,
            "Enchantment ID for Ender's Ender; must be unique across mods");
        if (configuration.hasChanged()) {
            configuration.save();
        }
    }
}
