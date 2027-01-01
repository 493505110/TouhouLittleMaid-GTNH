package com.github.tartaricacid.touhoulittlemaid.api.event;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Cancelable;
import cpw.mods.fml.common.eventhandler.Event;

/** PORT: upstream MaidPlaySoundEvent, posted on the server before ambient, hurt, death or pickup voices. */
@Cancelable
public final class MaidPlaySoundEvent extends Event {

    private final EntityMaid maid;

    public MaidPlaySoundEvent(EntityMaid maid) {
        this.maid = maid;
    }

    public EntityMaid getMaid() {
        return this.maid;
    }
}
