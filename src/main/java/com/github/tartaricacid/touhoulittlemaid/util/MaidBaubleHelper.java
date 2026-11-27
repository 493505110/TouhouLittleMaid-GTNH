package com.github.tartaricacid.touhoulittlemaid.util;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;

import org.apache.commons.lang3.mutable.MutableFloat;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.BaubleManager;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.IMaidBauble;
import com.github.tartaricacid.touhoulittlemaid.api.task.IRangedAttackTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.inventory.handler.BaubleInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.network.ItemBreakMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.network.NetworkRegistry.TargetPoint;

/**
 * PORT: upstream {@code item/bauble/*Bauble.java} and {@code BaubleManager}.
 * Applies the effects of equipped maid accessories.
 */
public final class MaidBaubleHelper {

    private static final int MAGNET_INTERVAL = 60;
    private static final double MAGNET_RANGE = 6.0D;

    private MaidBaubleHelper() {}

    public static void onMeleeAttack(EntityMaid maid, Entity target) {
        forEachEquipped(maid, (bauble, stack) -> bauble.onMeleeAttack(maid, stack, target));
    }

    public static void onRangedAttack(EntityMaid maid, IRangedAttackTask task) {
        forEachEquipped(maid, (bauble, stack) -> bauble.onRangedAttack(maid, stack, task));
    }

    public static void onMaidEat(EntityMaid maid, ItemStack meal, MaidMealType mealType) {
        forEachEquipped(maid, (bauble, stack) -> bauble.onMaidEat(maid, stack, meal, mealType));
    }

    public static void onFavorabilityLevelChange(EntityMaid maid, int oldLevel, int newLevel) {
        forEachEquipped(maid, (bauble, stack) -> bauble.onFavorabilityLevelChange(maid, stack, oldLevel, newLevel));
    }

    private static void forEachEquipped(EntityMaid maid, BiConsumer<IMaidBauble, ItemStack> callback) {
        anyEquipped(maid, (bauble, stack) -> {
            callback.accept(bauble, stack);
            return false;
        });
    }

    private static boolean anyEquipped(EntityMaid maid, BiPredicate<IMaidBauble, ItemStack> callback) {
        if (!BaubleManager.hasBindings()) {
            return false;
        }
        BaubleInventory inventory = maid.getBaubleInventory();
        int slots = inventory.getUnlockedSlots();
        for (int slot = 0; slot < slots; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            IMaidBauble bauble = BaubleManager.getBauble(stack);
            if (bauble != null && callback.test(bauble, stack)) {
                return true;
            }
        }
        return false;
    }

    public static float modifyInjury(EntityMaid maid, DamageSource source, float amount) {
        if (!BaubleManager.hasBindings()) {
            return amount;
        }
        MutableFloat damage = new MutableFloat(amount);
        boolean cancelled = anyEquipped(maid, (bauble, stack) -> bauble.onInjured(maid, stack, source, damage));
        return cancelled ? 0.0F : damage.floatValue();
    }

    public static boolean onDeath(EntityMaid maid, DamageSource source) {
        return anyEquipped(maid, (bauble, stack) -> bauble.onDeath(maid, stack, source));
    }

    /**
     * Called before damage is applied. Returns {@code true} when a bauble
     * cancelled the hit (damage is not applied).
     */
    public static boolean onInjured(EntityMaid maid, DamageSource source) {
        if (maid.isEntityInvulnerable()) {
            return false;
        }
        int slot = findProtectSlot(maid, source);
        if (slot >= 0) {
            damageBauble(maid, slot);
            MaidAchievements.USE_PROTECT_BAUBLE.award(maid.getOwner());
            return true;
        }
        int nimble = maid.getBaubleInventory()
            .findEquipped(ModItems.NIMBLE_FABRIC);
        if (nimble >= 0 && source.isProjectile()) {
            damageBauble(maid, nimble);
            teleportRandomly(maid);
            return true;
        }
        return false;
    }

    public static boolean canPreventDeath(EntityMaid maid, DamageSource source) {
        return source != null && !source.canHarmInCreative()
            && maid.getBaubleInventory()
                .findEquipped(ModItems.ULTRAMARINE_ORB_ELIXIR) >= 0;
    }

    /** PORT: upstream item/bauble/ExtraLifeBauble — trigger after armor and potion reductions. */
    public static boolean preventDeath(EntityMaid maid, DamageSource source) {
        if (!canPreventDeath(maid, source)) {
            return false;
        }
        damageBauble(
            maid,
            maid.getBaubleInventory()
                .findEquipped(ModItems.ULTRAMARINE_ORB_ELIXIR));
        maid.setHealth(maid.getMaxHealth());
        if (maid.worldObj instanceof WorldServer server) {
            server.func_147487_a("heart", maid.posX, maid.posY + 1.0D, maid.posZ, 5, 0.3D, 0.4D, 0.3D, 0.0D);
        }
        maid.worldObj.playSoundEffect(maid.posX, maid.posY, maid.posZ, "dig.glass", 1.0F, 1.0F);
        return true;
    }

    public static void tick(EntityMaid maid) {
        forEachEquipped(maid, (bauble, stack) -> bauble.onTick(maid, stack));
        if (maid.ticksExisted % MAGNET_INTERVAL != 0 || !maid.isPickupEnabled() || !maid.isTamed()
            || !maid.isEntityAlive()) {
            return;
        }
        if (maid.getBaubleInventory()
            .findEquipped(ModItems.ITEM_MAGNET_BAUBLE) < 0) {
            return;
        }
        // PORT: upstream item/bauble/ItemMagnetBauble#handlePickup.
        List<Entity> nearby = maid.worldObj.getEntitiesWithinAABBExcludingEntity(
            maid,
            maid.boundingBox.expand(MAGNET_RANGE, MAGNET_RANGE, MAGNET_RANGE));
        boolean hadTarget = false;
        for (Entity entity : nearby) {
            switch (entity) {
                case EntityItem item when maid.canPickupItem(item) -> maid.pickupItem(item);
                case EntityXPOrb orb when maid.canPickupExperience(orb) -> maid.pickupExperience(orb);
                case EntityPowerPoint point when maid.canPickupPowerPoint(point) -> maid.pickupPowerPoint(point);
                case EntityArrow arrow when maid.canPickupArrow(arrow) -> maid.pickupArrow(arrow);
                default -> {
                    continue;
                }
            }
            hadTarget = true;
        }
        if (hadTarget) {
            MaidAchievements.USE_ITEM_MAGNET_BAUBLE.award(maid.getOwner());
        }
    }

    public static boolean isMuted(EntityMaid maid) {
        return maid.getBaubleInventory()
            .findEquipped(ModItems.MUTE_BAUBLE) >= 0;
    }

    private static int findProtectSlot(EntityMaid maid, DamageSource source) {
        BaubleInventory inventory = maid.getBaubleInventory();
        if (source.isExplosion()) {
            return inventory.findEquipped(ModItems.EXPLOSION_PROTECT_BAUBLE);
        }
        if (source.isFireDamage()) {
            return inventory.findEquipped(ModItems.FIRE_PROTECT_BAUBLE);
        }
        if (source.isProjectile()) {
            return inventory.findEquipped(ModItems.PROJECTILE_PROTECT_BAUBLE);
        }
        if (source.isMagicDamage()) {
            return inventory.findEquipped(ModItems.MAGIC_PROTECT_BAUBLE);
        }
        if (source == DamageSource.fall) {
            return inventory.findEquipped(ModItems.FALL_PROTECT_BAUBLE);
        }
        if (source == DamageSource.drown) {
            return inventory.findEquipped(ModItems.DROWN_PROTECT_BAUBLE);
        }
        return -1;
    }

    private static void damageBauble(EntityMaid maid, int slot) {
        BaubleInventory inventory = maid.getBaubleInventory();
        ItemStack stack = inventory.getStackInSlot(slot);
        if (stack == null) {
            return;
        }
        stack.attemptDamageItem(1, maid.getRNG());
        // Modern ItemStack breaks at max damage; 1.7.10 only breaks past it.
        if (stack.getItemDamage() >= stack.getMaxDamage()) {
            if (!maid.worldObj.isRemote) {
                CommonProxy.NETWORK.sendToAllAround(
                    new ItemBreakMessage(maid.getEntityId(), stack),
                    new TargetPoint(maid.worldObj.provider.dimensionId, maid.posX, maid.posY, maid.posZ, 192.0D));
            }
            inventory.setInventorySlotContents(slot, null);
        }
    }

    /** PORT: {@code TeleportHelper.teleport} — up to 16 random spots nearby. */
    private static void teleportRandomly(EntityMaid maid) {
        for (int i = 0; i < 16; i++) {
            double x = maid.posX + (maid.worldObj.rand.nextDouble() - 0.5D) * 8.0D;
            double y = maid.posY + maid.worldObj.rand.nextInt(5) - 2;
            double z = maid.posZ + (maid.worldObj.rand.nextDouble() - 0.5D) * 8.0D;
            if (maid.worldObj
                .getBlock(
                    net.minecraft.util.MathHelper.floor_double(x),
                    net.minecraft.util.MathHelper.floor_double(y),
                    net.minecraft.util.MathHelper.floor_double(z))
                .isAir(
                    maid.worldObj,
                    net.minecraft.util.MathHelper.floor_double(x),
                    net.minecraft.util.MathHelper.floor_double(y),
                    net.minecraft.util.MathHelper.floor_double(z))) {
                maid.setPositionAndUpdate(x, y, z);
                return;
            }
        }
    }
}
