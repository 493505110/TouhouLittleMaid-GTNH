package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Event;

/**
 * PORT: upstream MaidAndItemTransformEvent — mutable 1.7.10 NBT for item conversions.
 * Forge 1.7.10 instantiates the event type when registering a listener.
 */
public class MaidAndItemTransformEvent extends Event {

    private final EntityMaid maid;
    private final ItemStack item;
    private final NBTTagCompound data;

    public MaidAndItemTransformEvent(EntityMaid maid, ItemStack item, NBTTagCompound data) {
        this.maid = maid;
        this.item = item;
        this.data = data;
    }

    public EntityMaid getMaid() {
        return this.maid;
    }

    public ItemStack getItem() {
        return this.item;
    }

    public NBTTagCompound getData() {
        return this.data;
    }

    /** The maid's serialized data can be amended before the item is delivered. */
    public static final class ToItem extends MaidAndItemTransformEvent {

        public ToItem(EntityMaid maid, ItemStack item, NBTTagCompound data) {
            super(maid, item, data);
        }
    }

    /** The maid has not yet loaded the detached copy of the item's NBT or entered the world. */
    public static final class ToMaid extends MaidAndItemTransformEvent {

        public ToMaid(EntityMaid maid, ItemStack item, NBTTagCompound data) {
            super(maid, item, data);
        }
    }
}
