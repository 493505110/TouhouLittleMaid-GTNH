package com.github.tartaricacid.touhoulittlemaid.util;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import org.apache.commons.lang3.mutable.MutableFloat;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.BaubleManager;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.IMaidBauble;
import com.github.tartaricacid.touhoulittlemaid.api.task.IRangedAttackTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityExtinguishingAgent;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.inventory.handler.BaubleInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.item.bauble.UndyingTotemBauble;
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
        if (amount <= 0.0F) {
            return amount;
        }
        MutableFloat damage = new MutableFloat(amount);
        BaubleInventory inventory = maid.getBaubleInventory();
        // PORT: upstream MaidLivingEntityEvent#onLivingDamage uses the unlocked inventory's slot order.
        for (int slot = 0; slot < inventory.getUnlockedSlots(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            IMaidBauble bauble = BaubleManager.getBauble(stack);
            if (bauble != null) {
                if (bauble.onInjured(maid, stack, source, damage)) {
                    return 0.0F;
                }
            } else if (protects(stack.getItem(), source)) {
                Item item = stack.getItem();
                damageBauble(maid, slot);
                applyProtectionResponse(maid, item);
                MaidAchievements.USE_PROTECT_BAUBLE.award(maid.getOwner());
                return 0.0F;
            }
        }
        return damage.floatValue();
    }

    public static boolean onDeath(EntityMaid maid, DamageSource source) {
        BaubleInventory inventory = maid.getBaubleInventory();
        int slots = inventory.getUnlockedSlots();
        boolean canUseElixir = source != null && !source.canHarmInCreative();
        for (int slot = 0; slot < slots; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            IMaidBauble bauble = BaubleManager.getBauble(stack);
            if (bauble != null && bauble.onDeath(maid, stack, source)) {
                return true;
            }
            if (canUseElixir && stack != null
                && stack.stackSize > 0
                && stack.getItem() == ModItems.ULTRAMARINE_ORB_ELIXIR) {
                useElixir(maid, slot);
                return true;
            }
        }
        return false;
    }

    /**
     * Called before damage is applied. Returns {@code true} when a bauble
     * cancelled the hit (damage is not applied).
     */
    public static boolean onInjured(EntityMaid maid, DamageSource source) {
        if (maid.isEntityInvulnerable()) {
            return false;
        }
        // Upstream NimbleFabricBauble intercepts the attack before the injury protection hooks run.
        if (source.isProjectile()) {
            int nimble = maid.getBaubleInventory()
                .findEquipped(ModItems.NIMBLE_FABRIC);
            if (nimble >= 0) {
                damageBauble(maid, nimble);
                if (teleportRandomly(maid)) {
                    MaidAchievements.USE_NIMBLE_FABRIC.award(maid.getOwner());
                }
                return true;
            }
        }
        return false;
    }

    public static boolean canPreventDeath(EntityMaid maid, DamageSource source) {
        BaubleInventory inventory = maid.getBaubleInventory();
        return source != null && !source.canHarmInCreative()
            && (inventory.findEquipped(ModItems.ULTRAMARINE_ORB_ELIXIR) >= 0
                || UndyingTotemBauble.isEquipped(inventory));
    }

    /** PORT: upstream item/bauble/ExtraLifeBauble — trigger after armor and potion reductions. */
    private static void useElixir(EntityMaid maid, int slot) {
        damageBauble(maid, slot);
        maid.setHealth(maid.getMaxHealth());
        if (maid.worldObj instanceof WorldServer server) {
            server.func_147487_a("heart", maid.posX, maid.posY + 1.0D, maid.posZ, 5, 0.3D, 0.4D, 0.3D, 0.0D);
        }
        maid.worldObj.playSoundEffect(maid.posX, maid.posY, maid.posZ, "dig.glass", 1.0F, 1.0F);
        MaidAchievements.USE_UNDEAD_BAUBLE.award(maid.getOwner());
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

    private static boolean protects(Item item, DamageSource source) {
        return item == ModItems.EXPLOSION_PROTECT_BAUBLE && source.isExplosion()
            || item == ModItems.FIRE_PROTECT_BAUBLE && source.isFireDamage()
            || item == ModItems.PROJECTILE_PROTECT_BAUBLE && source.isProjectile()
            || item == ModItems.MAGIC_PROTECT_BAUBLE && source.isMagicDamage()
            || item == ModItems.FALL_PROTECT_BAUBLE && source == DamageSource.fall
            || item == ModItems.DROWN_PROTECT_BAUBLE && source == DamageSource.drown;
    }

    // PORT: upstream FireProtectBauble, DrownProtectBauble and MagicProtectBauble injury responses.
    private static void applyProtectionResponse(EntityMaid maid, Item item) {
        if (item == ModItems.FIRE_PROTECT_BAUBLE) {
            maid.addPotionEffect(new PotionEffect(Potion.fireResistance.id, 300));
            maid.worldObj
                .spawnEntityInWorld(new EntityExtinguishingAgent(maid.worldObj, maid.posX, maid.posY, maid.posZ));
        } else if (item == ModItems.DROWN_PROTECT_BAUBLE) {
            // EntityLivingBase resets native 1.7.10 air to 300; there is no maximum-air attribute.
            maid.setAir(300);
            spawnProtectionParticle(maid, "bubble");
        } else if (item == ModItems.MAGIC_PROTECT_BAUBLE) {
            maid.clearPotionEffectsFromProtection();
            spawnProtectionParticle(maid, "cloud");
        } else if (item == ModItems.FALL_PROTECT_BAUBLE || item == ModItems.PROJECTILE_PROTECT_BAUBLE) {
            spawnProtectionParticle(maid, "cloud");
        }
    }

    private static void spawnProtectionParticle(EntityMaid maid, String particle) {
        if (maid.worldObj instanceof WorldServer server) {
            server.func_147487_a(
                particle,
                maid.posX,
                maid.posY + maid.height * 0.5D,
                maid.posZ,
                "bubble".equals(particle) ? 8 : 20,
                maid.width * 0.5D,
                maid.height * 0.5D,
                maid.width * 0.5D,
                0.02D);
        }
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

    /** PORT: {@code TeleportHelper.teleport} — up to 16 safe local spots for accessories and portal avoidance. */
    public static boolean teleportRandomly(EntityMaid maid) {
        World world = maid.worldObj;
        if (world.isRemote || !maid.isEntityAlive()) {
            return false;
        }
        double oldX = maid.posX;
        double oldY = maid.posY;
        double oldZ = maid.posZ;
        for (int i = 0; i < 16; i++) {
            double x = oldX + (maid.getRNG()
                .nextDouble() - 0.5D) * 16.0D;
            int y = MathHelper.floor_double(maid.boundingBox.minY) + maid.getRNG()
                .nextInt(16) - 8;
            double z = oldZ + (maid.getRNG()
                .nextDouble() - 0.5D) * 16.0D;
            int blockX = MathHelper.floor_double(x);
            int blockZ = MathHelper.floor_double(z);
            if (!world.blockExists(blockX, y, blockZ)) {
                continue;
            }
            while (y > 0 && !world.getBlock(blockX, y - 1, blockZ)
                .getMaterial()
                .blocksMovement()) {
                y--;
            }
            if (y == 0) {
                continue;
            }
            AxisAlignedBB box = maid.boundingBox.getOffsetBoundingBox(x - oldX, y - maid.boundingBox.minY, z - oldZ);
            if (box.maxY > world.getHeight()
                || !world.checkChunksExist(
                    MathHelper.floor_double(box.minX) - 1,
                    y,
                    MathHelper.floor_double(box.minZ) - 1,
                    MathHelper.floor_double(box.maxX),
                    MathHelper.floor_double(box.maxY),
                    MathHelper.floor_double(box.maxZ))
                || !world.getCollidingBoundingBoxes(maid, box)
                    .isEmpty()
                || world.isAnyLiquid(box)) {
                continue;
            }
            maid.ySize = 0.0F;
            maid.setPositionAndUpdate(x, y, z);
            maid.getNavigator()
                .clearPathEntity();
            world.playSoundEffect(oldX, oldY, oldZ, "mob.endermen.portal", 1.0F, 1.0F);
            maid.playSound("mob.endermen.portal", 1.0F, 1.0F);
            return true;
        }
        return false;
    }
}
