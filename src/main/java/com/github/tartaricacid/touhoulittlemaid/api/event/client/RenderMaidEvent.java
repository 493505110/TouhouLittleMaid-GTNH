package com.github.tartaricacid.touhoulittlemaid.api.event.client;

import net.minecraftforge.event.entity.EntityEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Cancelable;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Posted before the native maid model is rendered. Cancelling suppresses the
 * native model, name tag, and chat bubble for this render pass.
 */
@Cancelable
@SideOnly(Side.CLIENT)
public final class RenderMaidEvent extends EntityEvent {

    private final EntityMaid maid;

    public RenderMaidEvent(EntityMaid maid) {
        super(maid);
        this.maid = maid;
    }

    public EntityMaid getMaid() {
        return this.maid;
    }
}
