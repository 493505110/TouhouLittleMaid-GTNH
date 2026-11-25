package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.util.DamageSource;
import net.minecraftforge.event.entity.living.LivingEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Cancelable;

/** Before damage source checks, ally scaling and shield handling. */
@Cancelable
public final class MaidAttackEvent extends LivingEvent {

    private final DamageSource source;
    private final float amount;

    public MaidAttackEvent(EntityMaid maid, DamageSource source, float amount) {
        super(maid);
        this.source = source;
        this.amount = amount;
    }

    public EntityMaid getMaid() {
        return (EntityMaid) this.entityLiving;
    }

    public DamageSource getSource() {
        return this.source;
    }

    public float getAmount() {
        return this.amount;
    }
}
