package com.github.tartaricacid.touhoulittlemaid.entity.ai.brain;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraftforge.event.entity.living.LivingAttackEvent;

import com.github.tartaricacid.touhoulittlemaid.compat.battlegear.BattlegearShieldCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ToolDurability;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream MaidUseShieldTask and EntityMaid's shield handling, using the 1.7.10 equipment and damage APIs.
public final class MaidShield {

    private static final int DISABLE_TICKS = 100;
    private static final double ACTIVE_RANGE_SQ = 8.0D * 8.0D;

    private final EntityMaid maid;
    private final Map<Item, Long> disabledUntil = new HashMap<>();
    private ItemStack raisedShield;
    private int passiveTicks;

    public MaidShield(EntityMaid maid) {
        this.maid = maid;
    }

    public boolean canGuardAgainst(EntityLivingBase target) {
        return !maid.isNoAi() && TaskAttack.ID.equals(maid.getTaskId())
            && target != null
            && target.isEntityAlive()
            && maid.getDistanceSqToEntity(target) < ACTIVE_RANGE_SQ
            && usable(offhand());
    }

    public void tick() {
        if (!disabledUntil.isEmpty()) {
            long time = maid.worldObj.getTotalWorldTime();
            disabledUntil.values()
                .removeIf(end -> end <= time);
        }
        MaidActivity activity = maid.getBrain()
            .getActivity();
        boolean active = (activity == MaidActivity.WORK || activity == MaidActivity.RIDE_WORK)
            && canGuardAgainst(maid.getAttackTarget());
        if (raisedShield != null && (!isRaised() || !usable(raisedShield))) {
            lower();
        }
        if (passiveTicks > 0) {
            passiveTicks--;
        }
        if (active || passiveTicks > 0) {
            if (!isRaised()) {
                raise(offhand());
            }
        } else {
            lower();
        }
    }

    private boolean tryBlock(DamageSource source, float amount) {
        if (!(amount > 0.0F) || maid.isEntityInvulnerable()
            || (source.isFireDamage() && maid.isPotionActive(Potion.fireResistance))) {
            return false;
        }
        Entity attacker = source.getEntity();
        boolean allied = attacker instanceof EntityPlayer player && maid.isOnSameTeam(player);
        ItemStack shield = offhand();
        if (!usable(shield)) {
            return false;
        }
        if (source.isProjectile() && !allied && !isRaised() && raise(shield)) {
            int duration = (int) maid.getEntityAttribute(EntityMaid.MAID_PASSIVE_USE_SHIELD_TICK)
                .getAttributeValue();
            passiveTicks = Math.max(1, duration);
        }
        Entity direct = source.getSourceOfDamage();
        if (!isRaised() || direct == null || !isInFront(direct) || !BattlegearShieldCompat.canBlock(shield, source)) {
            return false;
        }
        damageShield(shield, amount);
        if (!source.isProjectile() && direct == attacker && attacker instanceof EntityLivingBase living) {
            repel(living, shield);
        }
        return true;
    }

    private ItemStack offhand() {
        return maid.getItemInHand(MaidInventory.OFF_HAND);
    }

    private boolean usable(ItemStack stack) {
        return maid.isEntityAlive() && !maid.isSleeping()
            && BattlegearShieldCompat.isShield(stack)
            && disabledUntil.getOrDefault(stack.getItem(), 0L) <= maid.worldObj.getTotalWorldTime();
    }

    private boolean isRaised() {
        return raisedShield == offhand() && maid.isUsingItem(raisedShield);
    }

    private boolean raise(ItemStack shield) {
        if (!maid.startHoldingItem(MaidInventory.OFF_HAND)) {
            return false;
        }
        raisedShield = shield;
        return true;
    }

    private void lower() {
        if (maid.isUsingItem(raisedShield)) {
            maid.stopUsingItem();
        }
        raisedShield = null;
        passiveTicks = 0;
    }

    private boolean isInFront(Entity source) {
        double dx = source.posX - maid.posX;
        double dz = source.posZ - maid.posZ;
        float yaw = maid.rotationYaw * (float) Math.PI / 180.0F;
        return dz * MathHelper.cos(yaw) - dx * MathHelper.sin(yaw) > 0.0D;
    }

    private void damageShield(ItemStack shield, float amount) {
        if (amount >= 3.0F) {
            int damage = 1 + (int) Math.min(amount, Integer.MAX_VALUE - (double) shield.getItemDamage() - 1.0D);
            ToolDurability.hurtAndBreak(shield, damage, maid);
            if (shield.stackSize <= 0 && maid.getItemInHand(MaidInventory.OFF_HAND) == shield) {
                maid.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.OFF_HAND, null);
                lower();
            }
        }
        maid.playSound(shield.stackSize <= 0 ? "random.break" : "battlegear2:shield", 1.0F, 1.0F);
    }

    private void repel(EntityLivingBase attacker, ItemStack shield) {
        attacker.knockBack(maid, 0.0F, maid.posX - attacker.posX, maid.posZ - attacker.posZ);
        ItemStack weapon = attacker.getHeldItem();
        if (shield.stackSize > 0 && weapon != null
            && (weapon.getItem() instanceof ItemAxe || weapon.getItem()
                .getToolClasses(weapon)
                .contains("axe"))) {
            disabledUntil.put(shield.getItem(), maid.worldObj.getTotalWorldTime() + DISABLE_TICKS);
            lower();
        }
    }

    public static final class AttackListener {

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onAttack(LivingAttackEvent event) {
            if (event.entityLiving instanceof EntityMaid maid && !maid.worldObj.isRemote
                && maid.getShield()
                    .tryBlock(event.source, event.ammount)) {
                event.setCanceled(true);
            }
        }
    }
}
