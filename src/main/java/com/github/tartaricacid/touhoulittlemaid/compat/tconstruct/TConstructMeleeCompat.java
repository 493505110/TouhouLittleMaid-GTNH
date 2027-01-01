package com.github.tartaricacid.touhoulittlemaid.compat.tconstruct;

import java.lang.reflect.Method;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.Loader;

/** GTNH TConstruct 1.14.123 stores damage in InfiTool instead of vanilla equipment attributes. */
public final class TConstructMeleeCompat {

    private static final TConstructMeleeCompat API = resolve();

    private final Class<?> weapon;
    private final Class<?> battleaxe;
    private final Method attack;

    private TConstructMeleeCompat() throws ReflectiveOperationException {
        weapon = Class.forName("tconstruct.library.tools.Weapon");
        // Battleaxe is a harvest tool in TiC's class hierarchy.
        battleaxe = Class.forName("tconstruct.items.tools.Battleaxe");
        attack = Class.forName("tconstruct.library.tools.AbilityHelper")
            .getMethod(
                "onLeftClickEntity",
                ItemStack.class,
                EntityLivingBase.class,
                Entity.class,
                Class.forName("tconstruct.library.tools.ToolCore"));
    }

    private static TConstructMeleeCompat resolve() {
        if (!Loader.isModLoaded("TConstruct")) {
            return null;
        }
        try {
            return new TConstructMeleeCompat();
        } catch (ReflectiveOperationException | LinkageError exception) {
            TouhouLittleMaid.LOGGER.warn("TConstruct melee compatibility is unavailable", exception);
            return null;
        }
    }

    public static boolean isWeapon(ItemStack stack) {
        return API != null && stack != null
            && (API.weapon.isInstance(stack.getItem()) || API.battleaxe.isInstance(stack.getItem()));
    }

    public static boolean isUsable(ItemStack stack) {
        if (stack.stackSize <= 0 || !stack.hasTagCompound()) {
            return false;
        }
        NBTTagCompound tool = stack.getTagCompound()
            .getCompoundTag("InfiTool");
        return tool.hasKey("Attack", 99) && !tool.getBoolean("Broken");
    }

    public static boolean attack(ItemStack stack, EntityMaid attacker, Entity target) {
        // TiC casts the attacker to EntityPlayer for PvP exhaustion.
        if (attacker.worldObj.isRemote || !(target instanceof EntityLivingBase living)
            || target instanceof EntityPlayer
            || !isUsable(stack)) {
            return false;
        }
        try {
            float health = living.getHealth();
            boolean hit = (boolean) API.attack.invoke(null, stack, attacker, target, stack.getItem());
            if (hit) {
                IguanaToolExperience.onHit(attacker, stack, living, health);
            }
            return hit;
        } catch (ReflectiveOperationException | LinkageError exception) {
            // Never retry as a vanilla hit. TiC may already have applied damage.
            TouhouLittleMaid.LOGGER.error("TConstruct maid attack failed", exception);
            return false;
        }
    }
}
