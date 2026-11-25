package com.github.tartaricacid.touhoulittlemaid.init;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.Achievement;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.item.ItemEntityPlaceholder;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

// PORT: upstream FavorabilityAdvancement and ChallengeAdvancement — Forge 1.7.10 achievement page.
public enum MaidAchievements {

    FAVORABILITY_INCREASED(0, 2, () -> new ItemStack(ModItems.FAVORABILITY_TOOL_ADD)),
    FAVORABILITY_INCREASED_MAX(2, 2, () -> new ItemStack(ModItems.FAVORABILITY_TOOL_FULL)),
    LIGHTNING_BOLT(0, 4, MaidAchievements::lightningIcon),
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
    MAID_FISHING_ENCHANTED_BOOK(8, 4, () -> new ItemStack(Items.enchanted_book));

    private final int column;
    private final int row;
    private final Supplier<ItemStack> icon;
    private final int experienceReward;
    private Achievement achievement;

    MaidAchievements(int column, int row, Supplier<ItemStack> icon) {
        this(column, row, icon, 0);
    }

    MaidAchievements(int column, int row, Supplier<ItemStack> icon, int experienceReward) {
        this.column = column;
        this.row = row;
        this.icon = icon;
        this.experienceReward = experienceReward;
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
                null).registerStat();
            page.add(entry.achievement);
        }
    }

    public void award(Entity owner) {
        if (this.achievement != null && owner instanceof EntityPlayerMP player
            && player.playerNetServerHandler != null
            && !player.func_147099_x()
                .hasAchievementUnlocked(this.achievement)) {
            player.triggerAchievement(this.achievement);
            if (experienceReward > 0 && player.func_147099_x()
                .hasAchievementUnlocked(this.achievement)) {
                player.addExperience(experienceReward);
            }
        }
    }

    private static ItemStack lightningIcon() {
        ItemStack stack = new ItemStack(ModItems.ENTITY_PLACEHOLDER);
        ItemEntityPlaceholder.setRecipeId(stack, "spawn_lightning_bolt");
        return stack;
    }
}
