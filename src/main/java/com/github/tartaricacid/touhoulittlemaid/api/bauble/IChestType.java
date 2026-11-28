package com.github.tartaricacid.touhoulittlemaid.api.bauble;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.World;

/** Adapts a tile entity to the inventory used by maid wireless IO. */
public interface IChestType {

    boolean isChest(TileEntity chest);

    /**
     * Resolve the inventory for this tile entity. Override this to expose an
     * inventory that is not implemented directly by the tile entity.
     */
    default IInventory getInventory(World world, int x, int y, int z, TileEntity chest) {
        return chest instanceof IInventory inventory ? inventory : null;
    }

    /** Whether the binding player is allowed to use this chest type. */
    default boolean canOpenByPlayer(TileEntity chest, EntityPlayer player) {
        return true;
    }

    /** Current vanilla-style viewer count, if the chest type has one. */
    default int getOpenCount(TileEntity chest) {
        return chest instanceof TileEntityChest vanillaChest ? vanillaChest.numPlayersUsing : 0;
    }
}
