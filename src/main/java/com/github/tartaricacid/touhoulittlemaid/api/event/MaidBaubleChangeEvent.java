package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream api/event/MaidBaubleChangeEvent — Forge 1.7.10 instantiates the subscribed event class. */
public class MaidBaubleChangeEvent extends LivingEvent {

    private final EntityMaid maid;
    private final ItemStack baubleItem;

    protected MaidBaubleChangeEvent(EntityMaid maid, ItemStack baubleItem) {
        super(maid);
        this.maid = maid;
        this.baubleItem = baubleItem;
    }

    public EntityMaid getMaid() {
        return maid;
    }

    public ItemStack getBaubleItem() {
        return baubleItem;
    }

    public static final class PutOn extends MaidBaubleChangeEvent {

        public PutOn(EntityMaid maid, ItemStack baubleItem) {
            super(maid, baubleItem);
        }
    }

    public static final class TakeOff extends MaidBaubleChangeEvent {

        public TakeOff(EntityMaid maid, ItemStack baubleItem) {
            super(maid, baubleItem);
        }
    }
}
