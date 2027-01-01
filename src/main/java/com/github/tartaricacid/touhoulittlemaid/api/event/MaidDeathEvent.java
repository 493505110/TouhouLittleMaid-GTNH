package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.util.DamageSource;
import net.minecraftforge.event.entity.living.LivingEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Cancelable;

/** Posted after bauble death protection, before favorability loss and drops. */
@Cancelable
public final class MaidDeathEvent extends LivingEvent {

    private final DamageSource source;

    public MaidDeathEvent(EntityMaid maid, DamageSource source) {
        super(maid);
        this.source = source;
    }

    public EntityMaid getMaid() {
        return (EntityMaid) this.entityLiving;
    }

    public DamageSource getSource() {
        return this.source;
    }
}
