package com.github.tartaricacid.touhoulittlemaid.util;

import java.util.List;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

/**
 * PORT: upstream {@code item/bauble/*Bauble.java} and {@code BaubleManager}.
 * Upstream runs the bauble hooks from the accessory slots; the 1.7.10 port
 * scans the maid backpack instead.
 */
public final class MaidBaubleHelper {

    private static final int MAGNET_INTERVAL = 60;
    private static final double MAGNET_RANGE = 6.0D;

    private MaidBaubleHelper() {}

    /**
     * Called before damage is applied. Returns {@code true} when a bauble
     * cancelled the hit (damage is not applied).
     */
    public static boolean onInjured(EntityMaid maid, DamageSource source, float amount) {
        if (maid.isEntityInvulnerable()) {
            return false;
        }
        int slot = findProtectSlot(maid, source);
        if (slot >= 0) {
            damageBauble(maid, slot);
            return true;
        }
        int nimble = find(maid, ModItems.NIMBLE_FABRIC);
        if (nimble >= 0 && source.isProjectile()) {
            damageBauble(maid, nimble);
            teleportRandomly(maid);
            return true;
        }
        int extraLife = find(maid, ModItems.ULTRAMARINE_ORB_ELIXIR);
        if (extraLife >= 0 && amount >= maid.getHealth() && !source.isDamageAbsolute()) {
            damageBauble(maid, extraLife);
            maid.setHealth(maid.getMaxHealth());
            maid.worldObj.spawnParticle("heart", maid.posX, maid.posY + 1.0D, maid.posZ, 0, 0, 0);
            maid.worldObj.playSoundEffect(maid.posX, maid.posY, maid.posZ, "random.glass", 1.0F, 1.0F);
            return true;
        }
        return false;
    }

    public static void tick(EntityMaid maid) {
        if (maid.ticksExisted % MAGNET_INTERVAL != 0 || !maid.isPickupEnabled()) {
            return;
        }
        if (find(maid, ModItems.ITEM_MAGNET_BAUBLE) < 0) {
            return;
        }
        List<EntityItem> items = maid.worldObj
            .getEntitiesWithinAABB(EntityItem.class, maid.boundingBox.expand(MAGNET_RANGE, MAGNET_RANGE, MAGNET_RANGE));
        for (EntityItem item : items) {
            if (item.isDead || item.getEntityItem() == null || item.delayBeforeCanPickup > 0) {
                continue;
            }
            ItemStack remaining = maid.getMaidInventory()
                .addItemStackToInventory(item.getEntityItem());
            if (remaining == null) {
                item.setDead();
            }
        }
    }

    public static boolean isMuted(EntityMaid maid) {
        return find(maid, ModItems.MUTE_BAUBLE) >= 0;
    }

    private static int findProtectSlot(EntityMaid maid, DamageSource source) {
        if (source.isExplosion()) {
            return find(maid, ModItems.EXPLOSION_PROTECT_BAUBLE);
        }
        if (source.isFireDamage()) {
            return find(maid, ModItems.FIRE_PROTECT_BAUBLE);
        }
        if (source.isProjectile()) {
            return find(maid, ModItems.PROJECTILE_PROTECT_BAUBLE);
        }
        if (source.isMagicDamage()) {
            return find(maid, ModItems.MAGIC_PROTECT_BAUBLE);
        }
        if (source == DamageSource.fall) {
            return find(maid, ModItems.FALL_PROTECT_BAUBLE);
        }
        if (source == DamageSource.drown) {
            return find(maid, ModItems.DROWN_PROTECT_BAUBLE);
        }
        return -1;
    }

    private static int find(EntityMaid maid, Item item) {
        if (item == null) {
            return -1;
        }
        MaidInventory inventory = maid.getMaidInventory();
        int maxIndex = Math.min(inventory.getAvailableMaxIndex(), MaidInventory.SIZE);
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < maxIndex; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) {
                return slot;
            }
        }
        return -1;
    }

    private static void damageBauble(EntityMaid maid, int slot) {
        MaidInventory inventory = maid.getMaidInventory();
        ItemStack stack = inventory.getStackInSlot(slot);
        if (stack == null) {
            return;
        }
        if (stack.getItem() instanceof com.github.tartaricacid.touhoulittlemaid.item.ItemMaidBauble
            && ((com.github.tartaricacid.touhoulittlemaid.item.ItemMaidBauble) stack.getItem()).isDamageable()) {
            stack.damageItem(1, maid);
        }
        if (stack.stackSize <= 0 || stack.getItemDamage() > stack.getMaxDamage()) {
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
