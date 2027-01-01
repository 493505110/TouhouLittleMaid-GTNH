package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Event;

// MIT. PORT: upstream EntityMaid#pickupXPOrb and #pickupPowerPoint — 1.7.10 lacks ItemStack#getXpRepairRatio.
/** Fired on the Forge bus for the selected stack. The ratio controls durability, not the XP debit. */
public final class MaidMendingEvent extends Event {

    private final EntityMaid maid;
    private final ItemStack stack;
    private float ratio = 2.0F;

    public MaidMendingEvent(EntityMaid maid, ItemStack stack) {
        this.maid = maid;
        this.stack = stack;
    }

    public EntityMaid getMaid() {
        return maid;
    }

    public ItemStack getStack() {
        return stack;
    }

    public float getRatio() {
        return ratio;
    }

    /** Zero disables repair for this pickup. Invalid values leave the previous ratio unchanged. */
    public void setRatio(float ratio) {
        if (Float.isFinite(ratio) && ratio >= 0) {
            this.ratio = ratio;
        }
    }
}
