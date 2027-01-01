package com.github.tartaricacid.touhoulittlemaid.compat.tconstruct;

import java.lang.reflect.Method;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.Loader;

/** Iguana Tweaks 2.7.15 only receives player attacks and player block breaks. */
final class IguanaToolExperience {

    private static final Method ADD_XP = resolve();

    private IguanaToolExperience() {}

    private static Method resolve() {
        if (!Loader.isModLoaded("IguanaTweaksTConstruct")) {
            return null;
        }
        try {
            Object pulses = Class.forName("iguanaman.iguanatweakstconstruct.IguanaTweaksTConstruct")
                .getField("pulsar")
                .get(null);
            if (pulses == null || !(boolean) pulses.getClass()
                .getMethod("isPulseLoaded", String.class)
                .invoke(pulses, "ToolLeveling")) {
                return null;
            }
            return Class.forName("iguanaman.iguanatweakstconstruct.leveling.LevelingLogic")
                .getMethod("addXP", ItemStack.class, EntityPlayer.class, long.class);
        } catch (ReflectiveOperationException | LinkageError exception) {
            TouhouLittleMaid.LOGGER.warn("Iguana tool leveling is unavailable", exception);
            return null;
        }
    }

    static void onHit(EntityMaid maid, ItemStack stack, EntityLivingBase target, float healthBefore) {
        // Use damage actually sustained, capped by pre-hit health even on overkill.
        int xp = Math.round(healthBefore - Math.max(0, target.getHealth()));
        if (xp > 0) {
            add(maid, stack, target instanceof EntityAnimal ? Math.round(xp / 2.0F) : xp);
        }
    }

    static void onHarvest(EntityMaid maid, ItemStack stack, Block block, int meta) {
        // LevelingActiveToolMod.beforeBlockBreak reads the world before removal. Use the captured block
        // instead so failed removals cannot award XP.
        Material material = block.getMaterial();
        if (ADD_XP == null || material == Material.leaves
            || material == Material.vine
            || material == Material.circuits
            || material == Material.glass
            || material == Material.piston
            || material == Material.snow) {
            return;
        }
        Item item = Item.getItemFromBlock(block);
        if (item != null) {
            for (int id : OreDictionary.getOreIDs(new ItemStack(item, 1, meta))) {
                if (OreDictionary.getOreName(id)
                    .startsWith("ore")) {
                    add(maid, stack, 2);
                    return;
                }
            }
        }
        add(maid, stack, 1);
    }

    private static void add(EntityMaid maid, ItemStack stack, int amount) {
        if (ADD_XP == null || maid.worldObj.isRemote
            || maid.getHeldItem() != stack
            || stack.stackSize <= 0
            || !(maid.getOwner() instanceof EntityPlayer owner)
            || owner.capabilities.isCreativeMode) {
            return;
        }
        try {
            // TiC's level-up rewards and messages require a player. Only the maid's stack is passed.
            ADD_XP.invoke(null, stack, owner, (long) amount);
        } catch (ReflectiveOperationException | LinkageError exception) {
            TouhouLittleMaid.LOGGER.error("Unable to award maid tool experience", exception);
        }
    }
}
