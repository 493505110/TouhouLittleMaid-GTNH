package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;

/**
 * PORT: upstream {@code item/ItemFairySpawnEgg.java} (a Forge spawn egg).
 * 1.7.10 has no data-driven spawn eggs, so this is a plain item.
 */
public class ItemFairySpawnEgg extends Item {

    public ItemFairySpawnEgg() {
        setMaxStackSize(64);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.fairy_spawn_egg");
        setTextureName(TouhouLittleMaid.MOD_ID + ":fairy_spawn_egg");
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        return SpawnEggLiquid.use(stack, world, player, getMovingObjectPositionFromPlayer(world, player, true));
    }

    // PORT: upstream ItemFairySpawnEgg#spawnOffspringFromSpawnEgg enters through native entity interaction.
    @Override
    public boolean itemInteractionForEntity(ItemStack stack, EntityPlayer player, EntityLivingBase target) {
        if (!(target instanceof EntityFairy) || SpawnEggEntityData.type(stack, EntityFairy.class) != EntityFairy.class
            || !target.isEntityAlive()
            || stack.stackSize <= 0) {
            return false;
        }
        if (target.worldObj.isRemote) {
            return true;
        }
        EntityFairy fairy = new EntityFairy(target.worldObj);
        fairy.onSpawnWithEgg(null);
        fairy.setBabyFairy(true);
        fairy.setLocationAndAngles(target.posX, target.posY, target.posZ, 0.0F, 0.0F);
        if (stack.hasDisplayName()) {
            fairy.setCustomNameTag(stack.getDisplayName());
        }
        if (!target.worldObj.spawnEntityInWorld(fairy)) {
            return false;
        }
        if (!player.capabilities.isCreativeMode) {
            --stack.stackSize;
        }
        return true;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        return SpawnEggBlockUse.use(stack, player, world, x, y, z, side, EntityFairy.class);
    }
}
