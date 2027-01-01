package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.EntityEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Cancelable;

/** PORT: upstream InteractMaidEvent for the 1.7.10 single-main-hand API. */
@Cancelable
public final class InteractMaidEvent extends EntityEvent {

    private final World world;
    private final EntityPlayer player;
    private final EntityMaid maid;
    private final ItemStack stack;

    public InteractMaidEvent(EntityPlayer player, EntityMaid maid, ItemStack stack) {
        super(maid);
        this.world = player.worldObj;
        this.player = player;
        this.maid = maid;
        this.stack = stack;
    }

    public World getWorld() {
        return this.world;
    }

    public EntityPlayer getPlayer() {
        return this.player;
    }

    public EntityMaid getMaid() {
        return this.maid;
    }

    public ItemStack getStack() {
        return this.stack;
    }
}
