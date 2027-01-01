package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code ConditionalUse}, driven by the maid's synchronized item-use state.
 */
public class ConditionalUse extends ConditionalItem {

    private final boolean offhand;

    public ConditionalUse(boolean offhand) {
        super(
            offhand ? "use_offhand$" : "use_mainhand$",
            offhand ? "use_offhand#" : "use_mainhand#",
            offhand ? "use_offhand:" : "use_mainhand:");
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
