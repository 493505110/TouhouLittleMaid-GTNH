package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;
import java.util.Random;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.StatCrafting;
import net.minecraft.stats.StatList;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;
import net.minecraft.util.WeightedRandom;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraft.util.WeightedRandomFishable;
import net.minecraft.world.World;
import net.minecraftforge.common.ChestGenHooks;
import net.minecraftforge.common.FishingHooks;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityThrowPowerPoint;

/**
 * PORT: upstream {@code item/ItemPowerPoint}. Throws a power point orb 20
 * degrees above the player's look direction.
 */
public class ItemPowerPoint extends Item {

    private static StatCrafting useStat;

    public ItemPowerPoint() {
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.power_point");
        setTextureName(TouhouLittleMaid.MOD_ID + ":power_point");
    }

    public static void registerLoot() {
        String[] categories = { ChestGenHooks.MINESHAFT_CORRIDOR, ChestGenHooks.PYRAMID_DESERT_CHEST,
            ChestGenHooks.PYRAMID_JUNGLE_CHEST, ChestGenHooks.PYRAMID_JUNGLE_DISPENSER,
            ChestGenHooks.STRONGHOLD_CORRIDOR, ChestGenHooks.STRONGHOLD_LIBRARY, ChestGenHooks.STRONGHOLD_CROSSING,
            ChestGenHooks.VILLAGE_BLACKSMITH, ChestGenHooks.DUNGEON_CHEST, ChestGenHooks.BONUS_CHEST };
        Random random = new Random(0);
        for (String category : categories) {
            ChestGenHooks chest = ChestGenHooks.getInfo(category);
            int totalWeight = WeightedRandom.getTotalWeight(chest.getItems(random));
            double rolls = (chest.getMin() + Math.max(chest.getMin(), chest.getMax() - 1)) / 2.0;
            // Approximate the upstream one-in-three chance per chest with the 1.7.10 weighted pool.
            int weight = Math.max(1, (int) Math.round(totalWeight * Math.expm1(Math.log(1.5D) / Math.max(1, rolls))));
            boolean bonus = ChestGenHooks.BONUS_CHEST.equals(category);
            chest.addItem(
                new WeightedRandomChestContent(
                    new ItemStack(ModItems.POWER_POINT),
                    bonus ? 3 : 1,
                    bonus ? 9 : 2,
                    weight));
        }
        int junkWeight = WeightedRandom.getTotalWeight(EntityFishHook.field_146039_d);
        FishingHooks.addJunk(
            new WeightedRandomFishable(
                new ItemStack(ModItems.POWER_POINT),
                Math.max(1, Math.round(junkWeight / 9.0F))));
    }

    public static void registerUseStat() {
        useStat = new StatCrafting(
            "stat.touhou_little_maid.usePowerPoint",
            new ChatComponentTranslation("stat.useItem", new ItemStack(ModItems.POWER_POINT).func_151000_E()),
            ModItems.POWER_POINT);
        useStat.registerStat();
        StatList.itemStats.add(useStat);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        tooltip.add(StatCollector.translateToLocal("tooltips.touhou_little_maid.power_point.desc"));
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote) {
            world
                .playSoundAtEntity(player, "random.bow", 0.5F, 0.4F / (player.worldObj.rand.nextFloat() * 0.4F + 0.8F));
            EntityThrowPowerPoint projectile = new EntityThrowPowerPoint(world, player);
            projectile.motionX += player.motionX;
            projectile.motionZ += player.motionZ;
            if (!player.onGround) {
                projectile.motionY += player.motionY;
            }
            if (!world.spawnEntityInWorld(projectile)) {
                return stack;
            }
            player.addStat(useStat, 1);
        }
        if (!player.capabilities.isCreativeMode) {
            --stack.stackSize;
        }
        return stack;
    }
}
