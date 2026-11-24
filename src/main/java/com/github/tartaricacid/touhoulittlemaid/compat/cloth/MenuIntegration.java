package com.github.tartaricacid.touhoulittlemaid.compat.cloth;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.event.client.AddClothConfigEvent;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.AbstractConfigListEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigBuilder;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigEntryBuilder;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream compat/cloth/MenuIntegration.java — keep the upstream menu order and bind available 1.7.10 settings.
@SideOnly(Side.CLIENT)
public final class MenuIntegration {

    private static final String KEY = "config.touhou_little_maid.";

    private MenuIntegration() {}

    public static ConfigBuilder getConfigBuilder(GuiScreen parent) {
        Minecraft minecraft = Minecraft.getMinecraft();
        Configuration configuration = GeneralConfig.getConfiguration();
        ConfigBuilder builder = ConfigBuilder.create()
            .setParentScreen(parent)
            .setTitle(new ChatComponentText(TouhouLittleMaid.MOD_NAME))
            .setEditable(minecraft.theWorld == null || minecraft.isIntegratedServerRunning())
            .setSavingRunnable(configuration::save);
        builder.setGlobalized(true);
        builder.setGlobalizedExpanded(true);
        ConfigEntryBuilder entries = builder.entryBuilder();
        ConfigCategory general = configuration.getCategory("general");
        maidOptions(builder, entries, general);
        chairOptions(builder, entries, configuration.getCategory("chair"));
        miscOptions(builder, entries, general);
        vanillaOptions(builder, entries);
        renderOptions(builder, entries);
        GlobalAIIntegration.aiChat(builder, entries);
        MinecraftForge.EVENT_BUS.post(new AddClothConfigEvent(builder, entries));
        return builder;
    }

    private static void maidOptions(ConfigBuilder builder, ConfigEntryBuilder entries, ConfigCategory config) {
        var maid = builder.getOrCreateCategory(label("maid"));
        maid.addEntry(live(entries, "maid.global_maid_sound_frequency", config.get("globalMaidSoundFrequency"), true));
        maid.addEntry(
            placeholder(
                "maid.global_maid_show_chat_bubble",
                entries.startBooleanToggle(label("maid.global_maid_show_chat_bubble"), true)
                    .build()));
        maid.addEntry(live(entries, "maid.maid_tamed_item", config.get("maidTamedItem"), false));
        maid.addEntry(
            live(
                entries,
                "maid.maid_tamed_item",
                config.get("maidTemptationItem"),
                false,
                "maid.maid_temptation_item.tooltip"));
        maid.addEntry(
            placeholder(
                "maid.enable_maid_curios",
                entries.startBooleanToggle(label("maid.enable_maid_curios"), true)
                    .build()));
        maid.addEntry(live(entries, "maid.maid_work_range", config.get("maidWorkRange"), true));
        maid.addEntry(live(entries, "maid.maid_idle_range", config.get("maidIdleRange"), true));
        maid.addEntry(live(entries, "maid.maid_sleep_range", config.get("maidSleepRange"), true));
        maid.addEntry(live(entries, "maid.maid_non_home_range", config.get("maidNonHomeRange"), true));
        maid.addEntry(live(entries, "maid.bow_range", config.get("bowRange"), true));
        maid.addEntry(
            placeholder(
                "maid.cross_bow_range",
                entries.startIntSlider(label("maid.cross_bow_range"), 64, 8, 192)
                    .build()));
        maid.addEntry(live(entries, "maid.danmaku_range", config.get("maidDanmakuRange"), true));
        maid.addEntry(
            placeholder(
                "maid.trident_range",
                entries.startIntSlider(label("maid.trident_range"), 48, 8, 192)
                    .build()));
        maid.addEntry(live(entries, "maid.feed_animal_max_number", config.get("feedAnimalMaxNumber"), false));
        maid.addEntry(live(entries, "maid.maid_change_model", config.get("maidChangeModel"), false));
        maid.addEntry(live(entries, "maid.maid_gomoku_owner_limit", config.get("maidGomokuOwnerLimit"), false));
        maid.addEntry(live(entries, "maid.owner_max_maid_num", config.get("ownerMaxMaidNum"), false));
        maid.addEntry(
            placeholder(
                "maid.replace_allay_percent",
                entries.startDoubleField(label("maid.replace_allay_percent"), 0.2)
                    .setMin(0)
                    .setMax(1)
                    .build()));
        maid.addEntry(
            placeholder(
                "maid.enable_emoji",
                entries.startBooleanToggle(label("maid.enable_emoji"), true)
                    .build()));
        maid.addEntry(
            placeholder(
                "maid.emoji_check_rate",
                entries.startIntField(label("maid.emoji_check_rate"), 1200)
                    .setMin(20)
                    .setMax(24000)
                    .build()));
        maid.addEntry(
            placeholder(
                "maid.image_emoji_weight",
                entries.startIntField(label("maid.image_emoji_weight"), 10)
                    .setMin(0)
                    .setMax(100)
                    .build()));
        maid.addEntry(
            placeholder(
                "maid.kaomoji_emoji_weight",
                entries.startIntField(label("maid.kaomoji_emoji_weight"), 10)
                    .setMin(0)
                    .setMax(100)
                    .build()));
        maid.addEntry(live(entries, "maid.maid_backpack_blacklist", config.get("maidBackpackBlacklist"), false));
        maid.addEntry(live(entries, "maid.maid_attack_ignore", config.get("maidAttackIgnore"), false));
        maid.addEntry(
            placeholder(
                "maid.maid_ranged_attack_ignore",
                entries.startStrList(label("maid.maid_ranged_attack_ignore"), List.of())
                    .build()));
        maid.addEntry(live(entries, "maid.maid_work_meals_block_list", config.get("maidWorkMealsBlockList"), false));
        maid.addEntry(live(entries, "maid.maid_home_meals_block_list", config.get("maidHomeMealsBlockList"), false));
        maid.addEntry(live(entries, "maid.maid_heal_meals_block_list", config.get("maidHealMealsBlockList"), false));
        maid.addEntry(
            mealRegexList(entries, "maid.maid_work_meals_block_list_regex", config.get("maidWorkMealsBlockListRegEx")));
        maid.addEntry(
            mealRegexList(entries, "maid.maid_home_meals_block_list_regex", config.get("maidHomeMealsBlockListRegEx")));
        maid.addEntry(
            mealRegexList(entries, "maid.maid_heal_meals_block_list_regex", config.get("maidHealMealsBlockListRegEx")));
        maid.addEntry(
            live(entries, "maid.maid_eaten_return_container_list", config.get("maidEatenReturnContainerList"), false));
        maid.addEntry(
            placeholder(
                "maid.maid_gun_long_distance",
                entries.startIntField(label("maid.maid_gun_long_distance"), 64)
                    .setMin(0)
                    .setMax(512)
                    .build()));
        maid.addEntry(
            placeholder(
                "maid.maid_gun_medium_distance",
                entries.startIntField(label("maid.maid_gun_medium_distance"), 48)
                    .setMin(0)
                    .setMax(512)
                    .build()));
        maid.addEntry(
            placeholder(
                "maid.maid_gun_near_distance",
                entries.startIntField(label("maid.maid_gun_near_distance"), 32)
                    .setMin(0)
                    .setMax(512)
                    .build()));
    }

    private static void chairOptions(ConfigBuilder builder, ConfigEntryBuilder entries, ConfigCategory config) {
        var chair = builder.getOrCreateCategory(label("chair"));
        chair.addEntry(live(entries, "chair.chair_change_model", config.get("chairChangeModel"), false));
        chair.addEntry(
            live(entries, "chair.chair_can_destroyed_by_anyone", config.get("chairCanDestroyedByAnyone"), false));
    }

    private static void miscOptions(ConfigBuilder builder, ConfigEntryBuilder entries, ConfigCategory config) {
        var misc = builder.getOrCreateCategory(label("misc"));
        misc.addEntry(live(entries, "misc.maid_fairy_power_point", config.get("MaidFairyPowerPoint"), false));
        misc.addEntry(live(entries, "misc.maid_fairy_spawn_probability", config.get("fairySpawnWeight"), false));
        misc.addEntry(
            live(entries, "misc.maid_fairy_blacklist_dimension", config.get("fairySpawnDimensionBlacklist"), false));
        misc.addEntry(
            live(entries, "misc.player_death_loss_power_point", config.get("PlayerDeathLossPowerPoint"), false));
        misc.addEntry(
            placeholder(
                "misc.give_smart_slab",
                entries.startBooleanToggle(label("misc.give_smart_slab"), true)
                    .build()));
        misc.addEntry(live(entries, "misc.give_patchouli_book", config.get("GivePatchouliBook"), false));
        misc.addEntry(live(entries, "misc.shrine_lamp_effect_cost", config.get("ShrineLampEffectCost"), false));
        misc.addEntry(live(entries, "misc.shrine_lamp_max_storage", config.get("ShrineLampMaxStorage"), false));
        misc.addEntry(live(entries, "misc.shrine_lamp_max_range", config.get("ShrineLampMaxRange"), false));
        misc.addEntry(
            placeholder(
                "misc.close_optifine_warning",
                entries.startBooleanToggle(label("misc.close_optifine_warning"), false)
                    .build()));
        misc.addEntry(live(entries, "misc.scarecrow_range", config.get("scarecrowRange"), false));
        misc.addEntry(
            placeholder(
                "misc.use_new_maid_fairy_model",
                entries.startBooleanToggle(label("misc.use_new_maid_fairy_model"), true)
                    .build()));
        misc.addEntry(live(entries, "misc.enable_model_icon_cache", config.get("EnableModelIconCache"), false));
        misc.addEntry(
            placeholder(
                "misc.invulnerable_particle_effect",
                entries.startBooleanToggle(label("misc.invulnerable_particle_effect"), true)
                    .build()));
    }

    private static void vanillaOptions(ConfigBuilder builder, ConfigEntryBuilder entries) {
        var vanilla = builder.getOrCreateCategory(label("vanilla"));
        vanilla.addEntry(
            placeholder(
                "vanilla.replace_slime_model",
                entries.startBooleanToggle(label("vanilla.replace_slime_model"), true)
                    .build()));
        vanilla.addEntry(
            placeholder(
                "vanilla.replace_xp_texture",
                entries.startBooleanToggle(label("vanilla.replace_xp_texture"), true)
                    .build()));
        vanilla.addEntry(
            placeholder(
                "vanilla.replace_totem_texture",
                entries.startBooleanToggle(label("vanilla.replace_totem_texture"), true)
                    .build()));
        vanilla.addEntry(
            placeholder(
                "vanilla.replace_xp_bottle_texture",
                entries.startBooleanToggle(label("vanilla.replace_xp_bottle_texture"), true)
                    .build()));
    }

    private static void renderOptions(ConfigBuilder builder, ConfigEntryBuilder entries) {
        var render = builder.getOrCreateCategory(label("render"));
        render.addEntry(
            placeholder(
                "render.enable_compass_tip",
                entries.startBooleanToggle(label("render.enable_compass_tip"), true)
                    .build()));
        render.addEntry(
            placeholder(
                "render.enable_golden_apple_tip",
                entries.startBooleanToggle(label("render.enable_golden_apple_tip"), true)
                    .build()));
        render.addEntry(
            placeholder(
                "render.enable_potion_tip",
                entries.startBooleanToggle(label("render.enable_potion_tip"), true)
                    .build()));
        render.addEntry(
            placeholder(
                "render.enable_milk_bucket_tip",
                entries.startBooleanToggle(label("render.enable_milk_bucket_tip"), true)
                    .build()));
        render.addEntry(
            placeholder(
                "render.enable_glass_bottle_tip",
                entries.startBooleanToggle(label("render.enable_glass_bottle_tip"), true)
                    .build()));
        render.addEntry(
            placeholder(
                "render.enable_name_tag_tip",
                entries.startBooleanToggle(label("render.enable_name_tag_tip"), true)
                    .build()));
        render.addEntry(
            placeholder(
                "render.enable_lead_tip",
                entries.startBooleanToggle(label("render.enable_lead_tip"), true)
                    .build()));
        render.addEntry(
            placeholder(
                "render.enable_saddle_tip",
                entries.startBooleanToggle(label("render.enable_saddle_tip"), true)
                    .build()));
        render.addEntry(
            placeholder(
                "render.enable_shears_tip",
                entries.startBooleanToggle(label("render.enable_shears_tip"), true)
                    .build()));
    }

    static IChatComponent label(String key) {
        return new ChatComponentTranslation(KEY + key);
    }

    static <E extends AbstractConfigListEntry<?>> E placeholder(String key, E entry) {
        entry.setEditable(false);
        IChatComponent explanation = label("placeholder");
        entry.setTooltip(
            StatCollector.canTranslate(KEY + key + ".tooltip") ? List.of(label(key + ".tooltip"), explanation)
                : List.of(explanation));
        return entry;
    }

    private static AbstractConfigListEntry<?> live(ConfigEntryBuilder entries, String key, Property property,
        boolean slider) {
        return live(entries, key, property, slider, key + ".tooltip");
    }

    private static AbstractConfigListEntry<?> live(ConfigEntryBuilder entries, String key, Property property,
        boolean slider, String tooltipKey) {
        IChatComponent label = label(key);
        IChatComponent tooltip = StatCollector.canTranslate(KEY + tooltipKey) ? label(tooltipKey)
            : new ChatComponentText(property.comment == null ? "" : property.comment);
        if (property.isList()) {
            String adaptation = switch (property.getName()) {
                case "fairySpawnDimensionBlacklist" -> "dimension_ids";
                case "maidAttackIgnore" -> "legacy_entity_ids";
                case "maidBackpackBlacklist", "maidWorkMealsBlockList", "maidHomeMealsBlockList", "maidHealMealsBlockList" -> "legacy_item_ids";
                default -> null;
            };
            return entries.startStrList(label, Arrays.asList(property.getStringList()))
                .setDefaultValue(Arrays.asList(property.getDefaults()))
                .setTooltip(
                    adaptation == null ? new IChatComponent[] { tooltip }
                        : new IChatComponent[] { tooltip, label(adaptation) })
                .requireRestart()
                .setSaveConsumer(value -> property.set(value.toArray(String[]::new)))
                .build();
        }
        return switch (property.getType()) {
            case BOOLEAN -> entries.startBooleanToggle(label, property.getBoolean())
                .setDefaultValue(Boolean.parseBoolean(property.getDefault()))
                .setTooltip(tooltip)
                .requireRestart()
                .setSaveConsumer(property::set)
                .build();
            case INTEGER -> {
                int min = Integer.parseInt(property.getMinValue());
                int max = Integer.parseInt(property.getMaxValue());
                int fallback = Integer.parseInt(property.getDefault());
                int value = Math.max(min, Math.min(max, property.getInt(fallback)));
                var field = slider ? entries.startIntSlider(label, value, min, max)
                    : entries.startIntField(label, value)
                        .setMin(min)
                        .setMax(max);
                yield field.setDefaultValue(fallback)
                    .setTooltip(tooltip)
                    .requireRestart()
                    .setSaveConsumer(property::setValue)
                    .build();
            }
            case DOUBLE -> {
                double min = Double.parseDouble(property.getMinValue());
                double max = Double.parseDouble(property.getMaxValue());
                double fallback = Double.parseDouble(property.getDefault());
                double current = property.getDouble(fallback);
                double value = Double.isFinite(current) ? Math.max(min, Math.min(max, current)) : fallback;
                yield entries.startDoubleField(label, value)
                    .setMin(min)
                    .setMax(max)
                    .setDefaultValue(fallback)
                    .setTooltip(tooltip)
                    .requireRestart()
                    .setSaveConsumer(property::set)
                    .build();
            }
            default -> entries.startStrField(label, property.getString())
                .setDefaultValue(property.getDefault())
                .setTooltip(tooltip, label("ore_dictionary"))
                .requireRestart()
                .setSaveConsumer(property::set)
                .build();
        };
    }

    private static AbstractConfigListEntry<?> mealRegexList(ConfigEntryBuilder entries, String key, Property property) {
        IChatComponent tooltip = StatCollector.canTranslate(KEY + key + ".tooltip") ? label(key + ".tooltip")
            : new ChatComponentText(property.comment == null ? "" : property.comment);
        return entries.startStrList(label(key), Arrays.asList(property.getStringList()))
            .setDefaultValue(Arrays.asList(property.getDefaults()))
            .setTooltip(tooltip)
            .setCellErrorSupplier(value -> {
                try {
                    Pattern.compile(value);
                    return Optional.empty();
                } catch (PatternSyntaxException exception) {
                    return Optional.of(new ChatComponentText(exception.getDescription()));
                }
            })
            .setSaveConsumer(values -> {
                property.set(values.toArray(String[]::new));
                GeneralConfig.reloadMealRegexBlocklists();
            })
            .build();
    }
}
