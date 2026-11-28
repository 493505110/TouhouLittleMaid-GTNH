package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.entity.EntityLiving;

import com.github.tartaricacid.touhoulittlemaid.api.entity.IMaid;

import cpw.mods.fml.common.eventhandler.Event;

// PORT: upstream api/event/ConvertMaidEvent — Forge 1.7.10 dispatches against EntityLiving.
public class ConvertMaidEvent extends Event {

    private final EntityLiving entity;
    private IMaid maid;

    public ConvertMaidEvent(EntityLiving entity) {
        this.entity = entity;
    }

    public EntityLiving getEntity() {
        return this.entity;
    }

    public IMaid getMaid() {
        return this.maid;
    }

    public void setMaid(IMaid maid) {
        this.maid = maid;
    }
}
