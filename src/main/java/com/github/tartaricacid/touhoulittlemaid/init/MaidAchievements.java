package com.github.tartaricacid.touhoulittlemaid.init;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.Achievement;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.item.ItemEntityPlaceholder;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

// PORT: upstream MaidBaseAdvancement, FavorabilityAdvancement and ChallengeAdvancement — Forge 1.7.10 achievements.
public enum MaidAchievements {

    CRAFT_GOHEI(0, -2, () -> new ItemStack(ModItems.HAKUREI_GOHEI), 50),
    KILL_MAID_FAIRY(2, -2, () -> new ItemStack(ModItems.FAIRY_SPAWN_EGG)),
    ANY_EQUIPMENT(4, -2, () -> new ItemStack(Items.iron_helmet)),
    ALL_NETHERITE_EQUIPMENT(6, -2, () -> new ItemStack(ModItems.ALL_NETHERITE_EQUIPMENT), 50),
    MAID_SIT_JOY(8, -2, () -> new ItemStack(ModBlocks.BOOKSHELF), 50),
    FAVORABILITY_INCREASED(0, 2, () -> new ItemStack(ModItems.FAVORABILITY_TOOL_ADD)),
    FAVORABILITY_INCREASED_MAX(2, 2, () -> new ItemStack(ModItems.FAVORABILITY_TOOL_FULL)),
    LIGHTNING_BOLT(0, 4, () -> altarRecipeIcon("spawn_lightning_bolt")),
    MAID_100_HEALTHY(2, 4, () -> new ItemStack(ModItems.MAID_100_HEALTHY)),
    MAID_PICNIC_EAT(4, 0, () -> new ItemStack(ModItems.PICNIC_BASKET)),
    MAID_SLEEP(4, 2, () -> new ItemStack(ModBlocks.MAID_BED)),
    WIN_GOMOKU(6, 0, () -> new ItemStack(ModBlocks.GOMOKU)),
    WIN_CCHESS(6, 2, () -> new ItemStack(ModBlocks.CCHESS)),
    WIN_WCHESS(6, 4, () -> new ItemStack(ModBlocks.WCHESS)),
    MAID_KILL_MOB(8, 0, () -> new ItemStack(Items.diamond_sword)),
    KILL_100(10, 0, () -> new ItemStack(ModItems.KILL_100), 50),
    KILL_SLIME_300(10, 2, () -> new ItemStack(ModItems.KILL_SLIME_300), 50),
    KILL_WITHER(12, 0, () -> new ItemStack(ModItems.KILL_WITHER)),
    KILL_DRAGON(12, 2, () -> new ItemStack(ModItems.KILL_DRAGON)),
    MAID_FISHING(8, 2, () -> new ItemStack(Items.fishing_rod)),
    MAID_FISHING_ENCHANTED_BOOK(8, 4, () -> new ItemStack(Items.enchanted_book)),
    MAID_FEED_PLAYER(6, 6, () -> new ItemStack(Items.cooked_beef)),
    MAID_FARM(2, 6, () -> new ItemStack(Items.iron_hoe)),
    MAID_FEED_ANIMAL(4, 6, () -> new ItemStack(Items.wheat)),
    SWITCH_TASK(0, 6, () -> new ItemStack(Items.feather)),
    SWITCH_SCHEDULE(0, 8, () -> new ItemStack(Items.clock)),
    CLEAR_MAID_EFFECTS(2, 8, () -> new ItemStack(Items.milk_bucket)),
    TAKE_MAID_XP(4, 8, () -> new ItemStack(Items.experience_bottle)),
    PICKUP_MAID(6, 8, () -> new ItemStack(Items.saddle)),
    EAT_ENCHANTED_GOLDEN_APPLE(8, 8, () -> new ItemStack(Items.golden_apple, 1, 1)),
    MAID_BACKPACK(10, 8, () -> new ItemStack(ModItems.MAID_BACKPACK_BIG)),
    USE_WIRELESS_IO(12, 8, () -> new ItemStack(ModItems.WIRELESS_IO)),
    USE_ITEM_MAGNET_BAUBLE(12, 6, () -> new ItemStack(ModItems.ITEM_MAGNET_BAUBLE)),
    USE_PROTECT_BAUBLE(10, 6, () -> new ItemStack(ModItems.FIRE_PROTECT_BAUBLE)),
    USE_NIMBLE_FABRIC(10, 4, () -> new ItemStack(ModItems.NIMBLE_FABRIC)),
    USE_UNDEAD_BAUBLE(12, 4, () -> new ItemStack(ModItems.ULTRAMARINE_ORB_ELIXIR)),
    USE_TRUMPET(14, 0, () -> new ItemStack(ModItems.TRUMPET)),
    USE_SERVANT_BELL(14, 2, () -> new ItemStack(ModItems.SERVANT_BELL)),
    USE_RED_FOX_SCROLL(14, 4, () -> new ItemStack(ModItems.RED_FOX_SCROLL)),
    USE_WHITE_FOX_SCROLL(14, 6, () -> new ItemStack(ModItems.WHITE_FOX_SCROLL)),
    PHOTO_MAID(14, 8, () -> new ItemStack(ModItems.CAMERA)),
    CHISEL_STATUE(16, 8, () -> new ItemStack(ModItems.CHISEL)),
    SHRINE_REBORN_MAID(16, 6, () -> new ItemStack(ModBlocks.SHRINE)),
    REBORN_MAID(16, 4, () -> altarRecipeIcon("reborn_maid")),
    PICKUP_GARAGE_KIT(18, 8, () -> new ItemStack(ModBlocks.GARAGE_KIT)),
    SPAWN_MAID(16, 2, () -> altarRecipeIcon("spawn_box"), 0, () -> new ItemStack(Items.cake)),
    TAMED_MAID(16, 0, () -> new ItemStack(Items.cake)),
    CHANGE_MAID_MODEL(18, 0, () -> new ItemStack(ModItems.CHANGE_MAID_MODEL)),
    CHANGE_MAID_SOUND(18, 2, () -> new ItemStack(Blocks.jukebox)),
    CRAFT_CHAIR(18, 4, () -> new ItemStack(ModItems.CHAIR)),
    CHANGE_CHAIR_MODEL(18, 6, () -> new ItemStack(ModItems.CHANGE_CHAIR_MODEL));

    private final int column;
    private final int row;
    private final Supplier<ItemStack> icon;
    private final int experienceReward;
    private final Supplier<ItemStack> itemReward;
    private Achievement achievement;

    MaidAchievements(int column, int row, Supplier<ItemStack> icon) {
        this(column, row, icon, 0);
    }

    MaidAchievements(int column, int row, Supplier<ItemStack> icon, int experienceReward) {
        this(column, row, icon, experienceReward, null);
    }

    MaidAchievements(int column, int row, Supplier<ItemStack> icon, int experienceReward,
        Supplier<ItemStack> itemReward) {
        this.column = column;
        this.row = row;
        this.icon = icon;
        this.experienceReward = experienceReward;
        this.itemReward = itemReward;
    }

    static void registerAll(List<Achievement> page) {
        for (MaidAchievements entry : values()) {
            String name = "touhou_little_maid." + entry.name()
                .toLowerCase(Locale.ROOT);
            entry.achievement = new Achievement(
                "achievement." + name,
                name,
                entry.column,
                entry.row,
                entry.icon.get(),
                null);
            switch (entry) {
                case ALL_NETHERITE_EQUIPMENT, KILL_SLIME_300, KILL_WITHER, KILL_DRAGON -> entry.achievement
                    .setSpecial();
                default -> {}
            }
            entry.achievement.registerStat();
            page.add(entry.achievement);
        }
    }

    public void award(Entity owner) {
        if (this.achievement != null && owner instanceof EntityPlayerMP player
            && player.playerNetServerHandler != null
            && !player.func_147099_x()
                .hasAchievementUnlocked(this.achievement)) {
            player.triggerAchievement(this.achievement);
            if (!player.func_147099_x()
                .hasAchievementUnlocked(this.achievement)) {
                return;
            }
            if (experienceReward > 0) {
                player.addExperience(experienceReward);
            }
            if (itemReward != null) {
                ItemStack reward = itemReward.get();
                // Creative inventories can report a successful insert while discarding an unstackable item.
                if ((reward.getMaxStackSize() == 1 && player.inventory.getFirstEmptyStack() < 0)
                    || !player.inventory.addItemStackToInventory(reward)) {
                    player.dropPlayerItemWithRandomChoice(reward, false);
                }
            }
        }
    }

    private static ItemStack altarRecipeIcon(String recipeId) {
        ItemStack stack = new ItemStack(ModItems.ENTITY_PLACEHOLDER);
        ItemEntityPlaceholder.setRecipeId(stack, recipeId);
        return stack;
    }
}
