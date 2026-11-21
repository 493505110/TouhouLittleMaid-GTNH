package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code ConditionalHold}.
 */
public class ConditionalHold extends ConditionalItem {

    private final boolean offhand;

    public ConditionalHold(boolean offhand) {
        super(
            offhand ? "hold_offhand$" : "hold_mainhand$",
            offhand ? "hold_offhand#" : "hold_mainhand#",
            offhand ? "hold_offhand:" : "hold_mainhand:");
        this.offhand = offhand;
    }

    @Override
    protected ItemStack getItem(EntityMaid maid) {
        return this.offhand ? maid.getMaidInventory()
            .getStackInSlot(MaidInventory.OFF_HAND) : maid.getHeldItem();
    }

    @Override
    protected String emptyResult() {
        return this.offhand ? "hold_offhand:empty" : "hold_mainhand:empty";
    }
}
