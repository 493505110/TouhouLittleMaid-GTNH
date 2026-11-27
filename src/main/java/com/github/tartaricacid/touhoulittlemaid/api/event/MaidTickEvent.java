package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraftforge.event.entity.living.LivingEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Cancelable;

/**
 * PORT: upstream api/event/MaidTickEvent — cancel the native maid update on either logical side.
 * The 1.7.10 world increments ticksExisted before calling the entity, independently of this event.
 */
@Cancelable
public final class MaidTickEvent extends LivingEvent {

    public MaidTickEvent(EntityMaid maid) {
        super(maid);
    }

    public EntityMaid getMaid() {
        return (EntityMaid) this.entityLiving;
    }
}
