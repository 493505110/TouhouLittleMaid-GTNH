package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.StatCrafting;
import net.minecraft.stats.StatList;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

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
            // PORT: upstream ItemPowerPoint#use consumes and awards use even when Forge rejects the projectile.
            world.spawnEntityInWorld(projectile);
            player.addStat(useStat, 1);
        }
        if (!player.capabilities.isCreativeMode) {
            --stack.stackSize;
        }
        return stack;
    }
}
