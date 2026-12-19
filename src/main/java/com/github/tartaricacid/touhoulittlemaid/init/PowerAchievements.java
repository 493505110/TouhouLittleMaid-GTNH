package com.github.tartaricacid.touhoulittlemaid.init;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.Achievement;
import net.minecraftforge.common.AchievementPage;

import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

// PORT: upstream BaseAdvancement#generateAltar uses the 1.7.10 achievement API.
public final class PowerAchievements {

    private static Achievement buildAltar;
    private static Achievement pickupPowerPoint;

    private PowerAchievements() {}

    public static void register() {
        buildAltar = new Achievement(
            "achievement.touhou_little_maid.build_altar",
            "touhou_little_maid.build_altar",
            0,
            0,
            new ItemStack(Blocks.wool, 1, 14),
            null).registerStat();
        pickupPowerPoint = new Achievement(
            "achievement.touhou_little_maid.pickup_power_point",
            "touhou_little_maid.pickup_power_point",
            2,
            0,
            ModItems.POWER_POINT,
            null).registerStat();
        List<Achievement> page = new ArrayList<>();
        page.add(buildAltar);
        page.add(pickupPowerPoint);
        MaidAchievements.registerAll(page);
        AchievementPage
            .registerAchievementPage(new AchievementPage("Touhou Little Maid", page.toArray(new Achievement[0])));
    }

    public static void onBuildAltar(EntityPlayerMP player) {
        if (player.playerNetServerHandler == null || player.func_147099_x()
            .hasAchievementUnlocked(buildAltar)) {
            return;
        }
        player.triggerAchievement(buildAltar);
        if (player.func_147099_x()
            .hasAchievementUnlocked(buildAltar)) {
            ItemStack reward = new ItemStack(ModItems.POWER_POINT, 5);
            if (!player.inventory.addItemStackToInventory(reward)) {
                player.dropPlayerItemWithRandomChoice(reward, false);
            }
        }
    }

    public static void onPickup(EntityPlayerMP player) {
        if (player.playerNetServerHandler != null && !player.func_147099_x()
            .hasAchievementUnlocked(pickupPowerPoint)) {
            player.triggerAchievement(pickupPowerPoint);
        }
    }
}
