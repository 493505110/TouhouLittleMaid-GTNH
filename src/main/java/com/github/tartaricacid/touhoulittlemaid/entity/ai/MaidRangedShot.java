package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGohei;
import com.github.tartaricacid.touhoulittlemaid.item.enchantment.ModEnchantments;

// PORT: upstream MaidShootTargetTask — use the maid's synchronized 1.7.10 item-use state.
final class MaidRangedShot {

    private static final int CHARGE_TICKS = 20;

    private final EntityMaid maid;
    private ItemStack chargingWeapon;
    private int cooldown;

    MaidRangedShot(EntityMaid maid) {
        this.maid = maid;
    }

    void tick(EntityLivingBase target, int hand, boolean canShoot) {
        if (cooldown > 0) {
            cooldown--;
        }
        if (!canShoot) {
            stopCharging();
            return;
        }
        ItemStack held = maid.getItemInHand(hand);
        if (chargingWeapon != null) {
            if (held != chargingWeapon || maid.getUsedItemHand() != hand || !maid.isUsingItem(chargingWeapon)) {
                stopCharging();
            } else if (maid.getTicksUsingItem() >= getChargeTicks(held)) {
                stopCharging();
                maid.performRangedAttack(target, 1.0F);
                cooldown = (int) maid.getEntityAttribute(EntityMaid.MAID_SHOOT_COOLDOWN)
                    .getAttributeValue();
            }
        } else if (cooldown == 0 && maid.startChargingItem(hand, CHARGE_TICKS + 1)) {
            chargingWeapon = held;
        }
    }

    private int getChargeTicks(ItemStack weapon) {
        int quickCharge = ItemGohei.isGohei(weapon) ? ModEnchantments.level(weapon, ModEnchantments.QUICK_CHARGE) : 0;
        return CHARGE_TICKS - 5 * Math.max(0, quickCharge);
    }

    private void stopCharging() {
        if (chargingWeapon != null && maid.isUsingItem(chargingWeapon)) {
            maid.stopUsingItem();
        }
        chargingWeapon = null;
    }

    void reset() {
        stopCharging();
        cooldown = 0;
    }
}
