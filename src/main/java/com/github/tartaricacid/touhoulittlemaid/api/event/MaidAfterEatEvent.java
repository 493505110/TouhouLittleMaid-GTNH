package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Event;

/** PORT: upstream api/event/MaidAfterEatEvent — carries the consumed item copy after food effects are applied. */
public final class MaidAfterEatEvent extends Event {

    private final EntityMaid maid;
    private final ItemStack foodAfterEat;

    public MaidAfterEatEvent(EntityMaid maid, ItemStack foodAfterEat) {
        this.maid = maid;
        this.foodAfterEat = foodAfterEat;
    }

    public EntityMaid getMaid() {
        return this.maid;
    }

    public ItemStack getFoodAfterEat() {
        return this.foodAfterEat;
    }
}
