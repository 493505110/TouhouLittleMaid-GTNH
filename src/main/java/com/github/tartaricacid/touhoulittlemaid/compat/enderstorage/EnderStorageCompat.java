package com.github.tartaricacid.touhoulittlemaid.compat.enderstorage;

import java.lang.reflect.Method;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.IChestType;
import com.github.tartaricacid.touhoulittlemaid.inventory.chest.ChestManager;

import cpw.mods.fml.common.Loader;

/** MIT. EnderStorage 1.8.9 shared-frequency inventories, including remote chest and pouch viewers. */
public final class EnderStorageCompat implements IChestType {

    private final Class<?> chest;
    private final Method getStorage;
    private final Method getNumOpen;

    private EnderStorageCompat() throws ReflectiveOperationException {
        chest = Class.forName("codechicken.enderstorage.storage.item.TileEnderChest");
        getStorage = chest.getMethod("getStorage");
        getNumOpen = Class.forName("codechicken.enderstorage.storage.item.EnderItemStorage")
            .getMethod("getNumOpen");
    }

    public static void register(ChestManager manager) {
        if (Loader.isModLoaded("EnderStorage")) {
            try {
                manager.add(new EnderStorageCompat());
            } catch (ReflectiveOperationException | LinkageError exception) {
                throw new IllegalStateException("Unsupported EnderStorage inventory API", exception);
            }
        }
    }

    @Override
    public boolean isChest(TileEntity tile) {
        return chest.isInstance(tile);
    }

    @Override
    public boolean canOpenByPlayer(TileEntity tile, EntityPlayer player) {
        return ((IInventory) tile).isUseableByPlayer(player);
    }

    @Override
    public List<IInventory> getInventoryParts(TileEntity tile, IInventory inventory) {
        return List.of(getInventoryIdentity(inventory));
    }

    @Override
    public IInventory getInventoryIdentity(IInventory inventory) {
        try {
            return chest.isInstance(inventory) ? (IInventory) getStorage.invoke(inventory) : inventory;
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Unable to resolve EnderStorage frequency", exception);
        }
    }

    @Override
    public int getOpenCount(TileEntity tile) {
        try {
            return ((Number) getNumOpen.invoke(getInventoryIdentity((IInventory) tile))).intValue();
        } catch (ReflectiveOperationException exception) {
            return Integer.MAX_VALUE;
        }
    }
}
