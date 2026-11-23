package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraftforge.event.entity.living.LivingEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream MaidFavorabilityLevelChangeEvent. */
public final class MaidFavorabilityLevelChangeEvent extends LivingEvent {

    private final EntityMaid maid;
    private final int oldLevel;
    private final int newLevel;

    public MaidFavorabilityLevelChangeEvent(EntityMaid maid, int oldLevel, int newLevel) {
        super(maid);
        this.maid = maid;
        this.oldLevel = oldLevel;
        this.newLevel = newLevel;
    }

    public EntityMaid getMaid() {
        return this.maid;
    }

    public int getOldLevel() {
        return this.oldLevel;
    }

    public int getNewLevel() {
        return this.newLevel;
    }
}
