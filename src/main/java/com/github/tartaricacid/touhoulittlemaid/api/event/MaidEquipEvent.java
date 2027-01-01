package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/** PORT: upstream api/event/MaidEquipEvent — report an item assigned to one of the maid's six equipment slots. */
public class MaidEquipEvent extends LivingEvent {

    private final int slot;
    private final ItemStack stack;

    public MaidEquipEvent(EntityMaid maid, int slot, ItemStack stack) {
        super(maid);
        this.slot = slot;
        this.stack = stack;
    }

    public EntityMaid getMaid() {
        return (EntityMaid) this.entityLiving;
    }

    /**
     * Returns a slot from {@link MaidInventory}, one of main hand, offhand, head, chest, legs or feet.
     */
    public int getSlot() {
        return this.slot;
    }

    /** Returns the assigned item, or {@code null} when the slot was cleared. */
    public ItemStack getStack() {
        return this.stack;
    }
}
