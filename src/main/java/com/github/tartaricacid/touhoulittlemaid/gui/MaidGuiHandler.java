package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.network.IGuiHandler;

/**
 * 1.7.10 replacement for upstream's MenuProvider/NetworkHooks.openScreen.
 * The maid entity id travels in the x coordinate, the GUI id selects the tab
 * (main / task config / maid config) like upstream {@code TabIndex}.
 */
public class MaidGuiHandler implements IGuiHandler {

    public static final int MAIN = 0;
    public static final int TASK_CONFIG = 1;
    public static final int MAID_CONFIG = 2;
    /** Kept for older call sites. */
    public static final int MAID_GUI = MAIN;

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        EntityMaid maid = findMaid(world, x);
        if (maid == null) {
            return null;
        }
        switch (id) {
            case MAIN:
                return new MaidContainer(player.inventory, maid);
            case TASK_CONFIG:
                return new MaidTaskConfigContainer(player.inventory, maid);
            case MAID_CONFIG:
                return new MaidConfigContainer(player.inventory, maid);
            default:
                return null;
        }
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        EntityMaid maid = findMaid(world, x);
        if (maid == null) {
            return null;
        }
        switch (id) {
            case MAIN:
                return new GuiMaid(player.inventory, maid);
            case TASK_CONFIG:
                return new GuiMaidTaskConfig(player.inventory, maid);
            case MAID_CONFIG:
                return new GuiMaidConfig(player.inventory, maid);
            default:
                return null;
        }
    }

    private static EntityMaid findMaid(World world, int entityId) {
        Entity entity = world.getEntityByID(entityId);
        return entity instanceof EntityMaid ? (EntityMaid) entity : null;
    }
}
