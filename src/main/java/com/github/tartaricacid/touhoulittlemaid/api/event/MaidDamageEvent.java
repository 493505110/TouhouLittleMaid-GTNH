package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.util.DamageSource;
import net.minecraftforge.event.entity.living.LivingEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Cancelable;

/** After absorption and bauble effects, immediately before health is removed. */
@Cancelable
public final class MaidDamageEvent extends LivingEvent {

    private final DamageSource source;
    private float amount;

    public MaidDamageEvent(EntityMaid maid, DamageSource source, float amount) {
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

    public void setAmount(float amount) {
        this.amount = amount;
    }
}
