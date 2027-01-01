package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream api/event/MaidBackpackChangeEvent — Forge 1.7.10 instantiates the subscribed event class. */
public class MaidBackpackChangeEvent extends LivingEvent {

    private final EntityMaid maid;
    private final ItemStack itemStack;

    protected MaidBackpackChangeEvent(EntityMaid maid, ItemStack itemStack) {
        super(maid);
        this.maid = maid;
        this.itemStack = itemStack;
    }

    public EntityMaid getMaid() {
        return this.maid;
    }

    public ItemStack getItemStack() {
        return this.itemStack;
    }

    public static final class PutOn extends MaidBackpackChangeEvent {

        public PutOn(EntityMaid maid, ItemStack itemStack) {
            super(maid, itemStack);
        }
    }

    public static final class TakeOff extends MaidBackpackChangeEvent {

        public TakeOff(EntityMaid maid, ItemStack itemStack) {
            super(maid, itemStack);
        }
    }
}
