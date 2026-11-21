package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code ConditionalSwing}. The hand is fixed per instance
 * because 1.7.10 has no {@code InteractionHand}; the off hand is the maid
 * inventory slot synced by {@code MaidEquipmentMessage}.
 */
public class ConditionalSwing extends ConditionalItem {

    private final boolean offhand;

    public ConditionalSwing(boolean offhand) {
        super(
            offhand ? "swing_offhand$" : "swing$",
            offhand ? "swing_offhand#" : "swing#",
            offhand ? "swing_offhand:" : "swing:");
        this.offhand = offhand;
    }

    @Override
    protected ItemStack getItem(EntityMaid maid) {
        return this.offhand ? maid.getMaidInventory()
            .getStackInSlot(MaidInventory.OFF_HAND) : maid.getHeldItem();
    }

    @Override
    protected String emptyResult() {
        return EMPTY;
    }
}
