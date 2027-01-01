package com.github.tartaricacid.touhoulittlemaid.api.event;

import java.util.function.Predicate;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Cancelable;
import cpw.mods.fml.common.eventhandler.Event;

/** PORT: upstream api/event/MaidRequestItemEvent — empty stacks use null. */
@Cancelable
public final class MaidRequestItemEvent extends Event {

    private final EntityMaid maid;
    private final Predicate<ItemStack> itemFilter;
    private final int maxCount;
    private ItemStack requestedItem;

    public MaidRequestItemEvent(EntityMaid maid, Predicate<ItemStack> itemFilter, int maxCount) {
        this.maid = maid;
        this.itemFilter = stack -> stack != null && stack.stackSize > 0 && itemFilter.test(stack);
        this.maxCount = maxCount;
    }

    public EntityMaid getMaid() {
        return this.maid;
    }

    public Predicate<ItemStack> getItemFilter() {
        return this.itemFilter;
    }

    /** Returns the maximum requested count, or -1 when the caller has no limit. */
    public int getMaxCount() {
        return this.maxCount;
    }

    public ItemStack getRequestedItem() {
        return this.requestedItem;
    }

    /**
     * Report the portion already transferred into the maid inventory. A provider
     * can then cancel the event to stop ordinary listeners from also supplying it.
     */
    public void setRequestedItem(ItemStack requestedItem) {
        this.requestedItem = requestedItem;
    }

    public boolean hasRequestedItem() {
        return this.requestedItem != null && this.requestedItem.stackSize > 0;
    }
}
