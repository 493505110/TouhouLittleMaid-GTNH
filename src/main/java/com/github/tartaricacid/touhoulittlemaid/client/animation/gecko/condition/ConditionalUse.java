package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code ConditionalUse}. 1.7.10 mobs have no item-in-use
 * state, so nothing currently drives these clips; the table is still built so
 * the moment a use state exists it works.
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
