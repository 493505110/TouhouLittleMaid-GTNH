package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.event.entity.living.LivingEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream MaidTamedEvent, fired after ownership is assigned. */
public final class MaidTamedEvent extends LivingEvent {

    private final EntityMaid maid;
    private final EntityPlayer player;
    private final boolean ownerConversion;

    public MaidTamedEvent(EntityMaid maid, EntityPlayer player, boolean ownerConversion) {
        super(maid);
        this.maid = maid;
        this.player = player;
        this.ownerConversion = ownerConversion;
    }

    public EntityMaid getMaid() {
        return this.maid;
    }

    public EntityPlayer getPlayer() {
        return this.player;
    }

    public boolean isOwnerConversion() {
        return this.ownerConversion;
    }
}
