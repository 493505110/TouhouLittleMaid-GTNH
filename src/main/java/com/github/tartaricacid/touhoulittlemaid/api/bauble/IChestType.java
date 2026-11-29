package com.github.tartaricacid.touhoulittlemaid.api.bauble;

import java.util.Collections;
import java.util.List;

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

    /**
     * Inventory identities backing the resolved transfer view. Composite adapters
     * must return all independently opened backing inventories, flattening nested
     * wrappers and using the same objects as their GUI slots. This is checked on
     * every transfer to pause for viewers and reject aliases of the maid's own
     * inventory; transfers still use the original view and its sided rules.
     *
     * <p>
     * Resolve only loaded inventories. A null or empty list, or a null member,
     * disables this transfer when the complete backing set is unavailable.
     * </p>
     */
    default List<IInventory> getInventoryParts(TileEntity chest, IInventory inventory) {
        return Collections.singletonList(inventory);
    }

    /** Resolve a known GUI wrapper to its backing identity; return unknown views unchanged. */
    default IInventory getInventoryIdentity(IInventory inventory) {
        return inventory;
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
