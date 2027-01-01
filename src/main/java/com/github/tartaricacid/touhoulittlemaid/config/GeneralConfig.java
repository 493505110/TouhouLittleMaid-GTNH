package com.github.tartaricacid.touhoulittlemaid.config;

import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

/**
 * Early configuration surface. More options are added as ported systems come
 * online; keeping a single loader avoids scattering file I/O across the mod.
 */
public final class GeneralConfig {

    private static String[] pathRules = new String[0];
    private static String[] foodRules = new String[0];
    private static final String CATEGORY_GENERAL = "general";
    private static final String TWILIGHT_FOREST_DIMENSION = "twilightforest:twilight_forest";
    public static final List<String> DEFAULT_MEAL_BLACKLIST = List
        .of("minecraft:poisonous_potato", "minecraft:rotten_flesh", "minecraft:spider_eye", "minecraft:fish:3");
    public static final List<String> DEFAULT_MAID_ATTACK_IGNORE = List.of("mekanism:robit");
    // PORT: upstream TagEntity.MAID_FAIRY_ATTACK_GOAL; vanilla iron golems use this legacy entity ID.
    public static final List<String> DEFAULT_FAIRY_ATTACK_TARGETS = List.of(
        "VillagerGolem",
        "guardvillagers:guard",
        "earthtojavamobs:furnace_golem",
        "earthmobsmod:furnace_golem",
        "mutantmonsters:mutant_snow_golem",
        "alexscaves:gingerbread_man",
        "alexsmobs:bunfungus");
    public static final List<String> DEFAULT_MAID_MENDING_BLOCKLIST = List
        .of("touhou_little_maid:ultramarine_orb_elixir");

    /** Enables verbose logging for porting diagnostics. */
    public static boolean debugLog = false;
    /** PORT: upstream ServerConfig.MAID_AI_TIME_DEBUG — server-side Brain calls slower than 50 ms. */
    public static boolean maidAiTimeDebug = false;

    /**
     * Global multiplier for maid voice frequency, in percent. Upstream
     * {@code MaidConfig.GLOBAL_MAID_SOUND_FREQUENCY}; the per-maid value is
     * multiplied by this on each client before a voice is played.
     */
    public static int globalMaidSoundFrequency = 100;
    public static boolean globalMaidShowChatBubble = true;
    public static boolean enableEmoji = true;
    public static int emojiCheckRate = 1200;
    public static int imageEmojiWeight = 10;
    public static int kaomojiEmojiWeight = 10;
    public static boolean replaceSlimeModel = true;
    public static boolean replaceXpTexture = true;
    public static boolean replaceTotemTexture = true;
    public static boolean replaceXpBottleTexture = true;
    public static boolean useNewMaidFairyModel = true;
    public static boolean invulnerableParticleEffect = true;
    public static int ownerMaxMaidNum = Integer.MAX_VALUE;
    public static String maidTamedItem = "minecraft:cake";
    public static String maidTemptationItem = "minecraft:cake";
    public static int maidNonHomeRange = 8;
    public static int maidWorkRange = 12;
    public static int maidIdleRange = 6;
    public static int maidSleepRange = 6;
    public static int bowRange = 48;
    public static int maidDanmakuRange = 64;
    public static boolean maidChangeModel = true;
    public static boolean enableModelIconCache;
    public static boolean maidGomokuOwnerLimit = true;
    public static boolean chairChangeModel = true;
    public static boolean chairCanDestroyedByAnyone = true;
    public static Set<String> maidBackpackBlacklist = Set.of();
    public static Set<String> maidMendingBlocklist = Set.copyOf(DEFAULT_MAID_MENDING_BLOCKLIST);
    public static Set<String> maidAttackIgnore = Set.copyOf(DEFAULT_MAID_ATTACK_IGNORE);
    public static Set<String> maidRangedAttackIgnore = Set.of();
    public static Set<String> fairyAttackTargets = Set.copyOf(DEFAULT_FAIRY_ATTACK_TARGETS);
    public static Set<String> maidWorkMealsBlockList = Set.copyOf(DEFAULT_MEAL_BLACKLIST);
    public static Set<String> maidHomeMealsBlockList = Set.copyOf(DEFAULT_MEAL_BLACKLIST);
    public static Set<String> maidHealMealsBlockList = Set.copyOf(DEFAULT_MEAL_BLACKLIST);
    public static List<Pattern> maidWorkMealsBlockListRegex = List.of();
    public static List<Pattern> maidHomeMealsBlockListRegex = List.of();
    public static List<Pattern> maidHealMealsBlockListRegex = List.of();
    public static List<String> maidEatenReturnContainerList = List.of();
    public static int feedAnimalMaxNumber = 50;
    public static final Set<String> snackCabinetFullBlocks = new HashSet<>();
    public static final Set<String> snackCabinetHalfBlocks = new HashSet<>();
    public static int fairySpawnWeight = 70;
    public static boolean giveSmartSlab = true;
    public static boolean givePatchouliBook = true;
    public static double maidFairyPowerPoint = 0.16D;
    public static float playerDeathLossPowerPoint = 1.0F;
    public static double shrineLampEffectCost = 0.9D;
    public static double shrineLampMaxStorage = 100.0D;
    public static int shrineLampMaxRange = 6;
    public static int scarecrowRange = 48;
    public static int speedyEnchantmentId = 240;
    public static int impedingEnchantmentId = 241;
    public static int endersEnderEnchantmentId = 242;
    public static int multishotEnchantmentId = 243;
    public static int quickChargeEnchantmentId = 244;
    public static int maidBackupIntervalSeconds = 180;
    public static int maidBackupMaxCount = 3;
    public static final Set<Integer> fairySpawnDimensionBlacklist = new HashSet<>();

    private static boolean blockFairySpawnsInTwilightForest;
    private static Configuration configuration;

    private GeneralConfig() {}

    public static Configuration getConfiguration() {
        return configuration;
    }

    public static void registerCompatibilityRules() {
        MaidCompatibilityRules.paths(pathRules);
        MaidCompatibilityRules.foods(foodRules);
    }

    public static void load(File file) {
        configuration = new Configuration(file);
        configuration.load();
        MaidTipConfig.load(configuration);

        debugLog = configuration.getBoolean("debugLog", CATEGORY_GENERAL, false, "Enable verbose porting diagnostics");
        maidAiTimeDebug = configuration.getBoolean(
            "MaidAITimeDebug",
            CATEGORY_GENERAL,
            false,
            "Log maid Brain updates taking more than 50 ms, including position, task and search range");
        globalMaidSoundFrequency = configuration.getInt(
            "globalMaidSoundFrequency",
            CATEGORY_GENERAL,
            100,
            0,
            100,
            "Global maid voice frequency in percent (multiplied with each maid's own setting)");
        globalMaidShowChatBubble = configuration
            .getBoolean("GlobalMaidShowChatBubble", CATEGORY_GENERAL, true, "Display maid chat bubbles on this client");
        enableEmoji = configuration.getBoolean("EnableEmoji", CATEGORY_GENERAL, true, "Generate maid emoji bubbles");
        emojiCheckRate = configuration
            .getInt("EmojiCheckRate", CATEGORY_GENERAL, 1200, 20, 24000, "Ticks between routine emoji checks");
        imageEmojiWeight = configuration
            .getInt("ImageEmojiWeight", CATEGORY_GENERAL, 10, 0, 100, "Weight of routine image emojis");
        kaomojiEmojiWeight = configuration
            .getInt("KaomojiEmojiWeight", CATEGORY_GENERAL, 10, 0, 100, "Weight of routine text emojis");
        replaceSlimeModel = configuration
            .getBoolean("ReplaceSlimeModel", "vanilla", true, "Use maid models for vanilla slimes and magma cubes");
        replaceXpTexture = configuration
            .getBoolean("ReplaceXPTexture", "vanilla", true, "Use the maid texture for experience orbs");
        replaceTotemTexture = configuration
            .getBoolean("ReplaceTotemTexture", "vanilla", true, "Use the maid icon for Et Futurum's totem of undying");
        replaceXpBottleTexture = configuration
            .getBoolean("ReplaceXPBottleTexture", "vanilla", true, "Use the maid icon for experience bottles");
        useNewMaidFairyModel = configuration
            .getBoolean("UseNewMaidFairyModel", CATEGORY_GENERAL, true, "Use the new adult and baby fairy models");
        invulnerableParticleEffect = configuration.getBoolean(
            "InvulnerableParticleEffect",
            CATEGORY_GENERAL,
            true,
            "Show portal particles on invulnerable maids");

        ownerMaxMaidNum = configuration.getInt(
            "ownerMaxMaidNum",
            CATEGORY_GENERAL,
            Integer.MAX_VALUE,
            0,
            Integer.MAX_VALUE,
            "Maximum cumulative survival maid acquisitions per player; death does not refund the count");
        maidBackupIntervalSeconds = configuration.getInt(
            "MaidBackupIntervalSeconds",
            "backup",
            180,
            5,
            Integer.MAX_VALUE,
            "Seconds between automatic snapshots of each owned maid");
        maidBackupMaxCount = configuration
            .getInt("MaidBackupMaxCount", "backup", 3, 1, 64, "Maximum snapshots retained for each maid");
        maidTamedItem = configuration.getString(
            "maidTamedItem",
            CATEGORY_GENERAL,
            "minecraft:cake",
            "Taming item registry name, or #oreDictionaryName; vanilla cake and foodCake are always accepted");
        maidTemptationItem = configuration.getString(
            "maidTemptationItem",
            CATEGORY_GENERAL,
            "minecraft:cake",
            "Item the owner can hold to attract a nearby maid; use a registry name or #oreDictionaryName");
        maidNonHomeRange = configuration
            .getInt("maidNonHomeRange", CATEGORY_GENERAL, 8, 3, 32, "Maid activity radius in follow mode");
        maidChangeModel = configuration
            .getBoolean("maidChangeModel", CATEGORY_GENERAL, true, "Allow owners to change a maid's model in survival");
        enableModelIconCache = configuration
            .getBoolean("EnableModelIconCache", CATEGORY_GENERAL, false, "Cache maid model thumbnails on the client");
        maidGomokuOwnerLimit = configuration.getBoolean(
            "maidGomokuOwnerLimit",
            CATEGORY_GENERAL,
            true,
            "Only the seated maid's owner can play against her");
        chairChangeModel = configuration
            .getBoolean("chairChangeModel", "chair", true, "Allow players to change a chair's model in survival");
        chairCanDestroyedByAnyone = configuration
            .getBoolean("chairCanDestroyedByAnyone", "chair", true, "Allow any player to break and collect a chair");
        maidBackpackBlacklist = readList(
            "maidBackpackBlacklist",
            "Item registry names rejected by maid backpack slots and pickups",
            List.of());
        maidMendingBlocklist = readList(
            "maidMendingBlocklist",
            "Item registry names excluded from maid Mending repair (1.7.10 equivalent of the upstream item tag)",
            DEFAULT_MAID_MENDING_BLOCKLIST);
        maidAttackIgnore = readList(
            "maidAttackIgnore",
            "Entity IDs from the Entity ID Copy item to ignore as attack targets",
            DEFAULT_MAID_ATTACK_IGNORE);
        maidRangedAttackIgnore = readList(
            "maidRangedAttackIgnore",
            "Entity IDs from the Entity ID Copy item to protect from maid danmaku impacts",
            List.of());
        fairyAttackTargets = readList(
            "fairyAttackTargets",
            "Entity IDs attacked by maid fairies after players (1.7.10 equivalent of the upstream entity type tag)",
            DEFAULT_FAIRY_ATTACK_TARGETS);
        pathRules = configuration.getStringList(
            "maidPathRules",
            CATEGORY_GENERAL,
            new String[0],
            "One per line: mod:block metadata|* AVOID|HOT|SLOW|STICKY. Later lines override. Restart required.");
        foodRules = configuration.getStringList(
            "maidFoodEffects",
            CATEGORY_GENERAL,
            new String[0],
            "One per line: mod:item metadata|* potionId ticks amplifier probability(0..1). Use 0 ticks to remove. Effects stack in order. Restart required.");
        maidWorkMealsBlockList = readList(
            "maidWorkMealsBlockList",
            "Item registry names skipped when the maid takes a work meal",
            DEFAULT_MEAL_BLACKLIST);
        maidHomeMealsBlockList = readList(
            "maidHomeMealsBlockList",
            "Item registry names skipped when the maid eats at home",
            DEFAULT_MEAL_BLACKLIST);
        maidHealMealsBlockList = readList(
            "maidHealMealsBlockList",
            "Item registry names skipped when the maid heals with food",
            DEFAULT_MEAL_BLACKLIST);
        reloadMealRegexBlocklists();
        maidEatenReturnContainerList = List.of(
            configuration.getStringList(
                "maidEatenReturnContainerList",
                CATEGORY_GENERAL,
                new String[0],
                "Food and returned container item registry names, separated by a comma"));
        snackCabinetFullBlocks.clear();
        maidWorkRange = configuration.getInt("maidWorkRange", CATEGORY_GENERAL, 12, 3, 64, "Home work radius");
        maidIdleRange = configuration.getInt("maidIdleRange", CATEGORY_GENERAL, 6, 3, 32, "Home leisure radius");
        maidSleepRange = configuration.getInt("maidSleepRange", CATEGORY_GENERAL, 6, 3, 32, "Home rest radius");
        bowRange = configuration.getInt("bowRange", CATEGORY_GENERAL, 48, 8, 192, "Maid bow attack range");
        maidDanmakuRange = configuration
            .getInt("maidDanmakuRange", CATEGORY_GENERAL, 64, 8, 192, "Maid danmaku target search radius");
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
            Integer.MAX_VALUE,
            "Fairy spawn weight in areas that can spawn zombies");
        scarecrowRange = configuration.getInt(
            "scarecrowRange",
            CATEGORY_GENERAL,
            48,
            0,
            Integer.MAX_VALUE,
            "Scarecrow horizontal protection radius in blocks");
        giveSmartSlab = configuration
            .getBoolean("GiveSoulSpell", CATEGORY_GENERAL, true, "Give an owner-bound soul spell once per player");
        givePatchouliBook = configuration
            .getBoolean("GivePatchouliBook", CATEGORY_GENERAL, true, "Give Memorizable Gensokyo once per player");
        maidFairyPowerPoint = readNonnegativeDouble(
            "MaidFairyPowerPoint",
            0.16D,
            5,
            "Power dropped by an adult maid fairy");
        normalizeNumericProperty("PlayerDeathLossPowerPoint", null, Property.Type.DOUBLE);
        playerDeathLossPowerPoint = (float) readNonnegativeDouble(
            "PlayerDeathLossPowerPoint",
            1.0,
            5,
            "Power lost at death without keepInventory");
        normalizeNumericProperty("ShrineLampEffectCost", "shrineLampEffectCost", Property.Type.DOUBLE);
        normalizeNumericProperty("ShrineLampMaxStorage", "shrineLampMaxStorage", Property.Type.DOUBLE);
        normalizeNumericProperty("ShrineLampMaxRange", "shrineLampMaxRange", Property.Type.INTEGER);
        shrineLampEffectCost = readNonnegativeDouble(
            "ShrineLampEffectCost",
            0.9,
            Double.MAX_VALUE,
            "Power spent per hour of effect");
        shrineLampMaxStorage = readNonnegativeDouble(
            "ShrineLampMaxStorage",
            100,
            Double.MAX_VALUE,
            "Maximum shrine lamp storage");
        shrineLampMaxRange = configuration
            .getInt("ShrineLampMaxRange", CATEGORY_GENERAL, 6, 0, Integer.MAX_VALUE, "Shrine lamp absorption range");
        loadFairySpawnDimensionBlacklist();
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
        multishotEnchantmentId = configuration.getInt(
            "multishotId",
            "enchantments",
            243,
            0,
            255,
            "Enchantment ID for Gohei Multishot; must be unique across mods");
        quickChargeEnchantmentId = configuration.getInt(
            "quickChargeId",
            "enchantments",
            244,
            0,
            255,
            "Enchantment ID for Gohei Quick Charge; must be unique across mods");
        if (configuration.hasChanged()) {
            configuration.save();
        }
    }

    private static void loadFairySpawnDimensionBlacklist() {
        String key = "fairySpawnDimensionBlacklist";
        String[] defaults = { "-1", "1", "7" };
        ConfigCategory general = configuration.getCategory(CATEGORY_GENERAL);
        Property previous = general.get(key);
        if (previous != null) {
            String[] values = previous.getStringList();
            boolean oldDefaults = Arrays.equals(values, new String[] { "-1", "1", TWILIGHT_FOREST_DIMENSION })
                || (previous.getType() == Property.Type.INTEGER && Arrays.equals(values, new String[] { "-1", "1" }));
            if (!previous.isList() || previous.getType() != Property.Type.STRING || oldDefaults) {
                general.put(
                    key,
                    new Property(key, !previous.isList() || oldDefaults ? defaults : values, Property.Type.STRING));
            }
        }
        Property property = configuration.get(
            CATEGORY_GENERAL,
            key,
            defaults,
            "Dimensions where fairies cannot spawn naturally: numeric IDs or " + TWILIGHT_FOREST_DIMENSION);
        fairySpawnDimensionBlacklist.clear();
        for (int dimension : property.getIntList()) {
            fairySpawnDimensionBlacklist.add(dimension);
        }
        blockFairySpawnsInTwilightForest = Arrays.asList(property.getStringList())
            .contains(TWILIGHT_FOREST_DIMENSION);
    }

    public static boolean isFairySpawnDimensionBlocked(WorldProvider provider) {
        return fairySpawnDimensionBlacklist.contains(provider.dimensionId)
            || (blockFairySpawnsInTwilightForest && provider.getClass()
                .getName()
                .equals("twilightforest.world.WorldProviderTwilightForest"));
    }

    private static void normalizeNumericProperty(String key, String previousKey, Property.Type type) {
        ConfigCategory general = configuration.getCategory(CATEGORY_GENERAL);
        Property current = general.get(key);
        Property previous = previousKey == null ? null : general.get(previousKey);
        Property value = current == null ? previous : current;
        if (value != null && !value.isList() && (current == null || current.getType() != type)) {
            general.put(key, new Property(key, value.getString(), type));
        }
        if (previous != null) {
            general.remove(previousKey);
        }
    }

    private static double readNonnegativeDouble(String name, double fallback, double max, String comment) {
        double value = configuration.get(CATEGORY_GENERAL, name, fallback, comment, 0.0, max)
            .getDouble(fallback);
        return Double.isFinite(value) ? Math.max(0, Math.min(max, value)) : fallback;
    }

    private static Set<String> readList(String name, String comment, List<String> defaults) {
        return Set.copyOf(
            Arrays
                .asList(configuration.getStringList(name, CATEGORY_GENERAL, defaults.toArray(String[]::new), comment)));
    }

    private static List<Pattern> readRegexList(String name, String comment) {
        return Arrays.stream(configuration.getStringList(name, CATEGORY_GENERAL, new String[0], comment))
            .map(Pattern::compile)
            .toList();
    }

    public static void reloadMealRegexBlocklists() {
        List<Pattern> work = readRegexList(
            "maidWorkMealsBlockListRegEx",
            "Full-match regular expressions for item registry names blocked as work meals");
        List<Pattern> home = readRegexList(
            "maidHomeMealsBlockListRegEx",
            "Full-match regular expressions for item registry names blocked as home meals");
        List<Pattern> heal = readRegexList(
            "maidHealMealsBlockListRegEx",
            "Full-match regular expressions for item registry names blocked as healing meals");
        maidWorkMealsBlockListRegex = work;
        maidHomeMealsBlockListRegex = home;
        maidHealMealsBlockListRegex = heal;
    }

    public static boolean matchesMealBlacklist(ItemStack stack, Set<String> itemIds, List<Pattern> patterns) {
        if (stack == null) {
            return true;
        }
        String itemId = Item.itemRegistry.getNameForObject(stack.getItem());
        if (itemId == null || itemIds.contains(itemId) || itemIds.contains(itemId + ":" + stack.getItemDamage())) {
            return true;
        }
        for (Pattern pattern : patterns) {
            if (pattern.matcher(itemId)
                .matches()) {
                return true;
            }
        }
        return false;
    }

    public static boolean containsItem(Set<String> names, ItemStack stack) {
        if (names.isEmpty() || stack == null) {
            return false;
        }
        String id = Item.itemRegistry.getNameForObject(stack.getItem());
        return id != null && names.contains(id);
    }

    public static Item findConfiguredEatenReturnContainer(ItemStack food) {
        if (food == null) {
            return null;
        }
        String foodId = Item.itemRegistry.getNameForObject(food.getItem());
        if (foodId == null) {
            return null;
        }
        for (String entry : maidEatenReturnContainerList) {
            String[] itemIds = entry.split(",", -1);
            if (itemIds.length == 2 && foodId.equals(itemIds[0].trim())) {
                Object item = Item.itemRegistry.getObject(itemIds[1].trim());
                return item instanceof Item ? (Item) item : null;
            }
        }
        return null;
    }

    public static boolean ignoresMaidTarget(Entity target) {
        return containsEntityId(maidAttackIgnore, target);
    }

    public static boolean ignoresMaidRangedHit(Entity target) {
        return containsEntityId(maidRangedAttackIgnore, target);
    }

    public static boolean isFairyAttackTarget(Entity target) {
        return containsEntityId(fairyAttackTargets, target);
    }

    private static boolean containsEntityId(Set<String> ids, Entity target) {
        if (ids.isEmpty()) {
            return false;
        }
        String id = EntityList.getEntityString(target);
        return id != null && ids.stream()
            .anyMatch(configured -> entityIdsEqual(configured, id));
    }

    /** Forge 1.7.10 uses {@code modid.EntityName}; upstream config uses {@code namespace:path}. */
    private static boolean entityIdsEqual(String configured, String actual) {
        return normalizeEntityId(configured).equals(normalizeEntityId(actual));
    }

    private static String normalizeEntityId(String id) {
        return id.trim()
            .replace(':', '.')
            .toLowerCase(Locale.ROOT);
    }
}
