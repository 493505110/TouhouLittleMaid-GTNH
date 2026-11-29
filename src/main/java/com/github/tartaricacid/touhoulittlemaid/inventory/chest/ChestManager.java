package com.github.tartaricacid.touhoulittlemaid.inventory.chest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.IChestType;

/** Registry of tile-entity inventory adapters available to wireless IO. */
public final class ChestManager {

    public static final ChestManager INSTANCE = new ChestManager();

    private final List<IChestType> chestTypes = new ArrayList<>();
    private boolean frozen;

    private ChestManager() {
        this.chestTypes.add(new IChestType() {

            @Override
            public boolean isChest(TileEntity chest) {
                return chest instanceof IInventory;
            }
        });
    }

    public synchronized void add(IChestType chestType) {
        if (this.frozen) {
            throw new IllegalStateException("Chest type registration is closed");
        }
        if (chestType == null) {
            throw new IllegalArgumentException("Chest type cannot be null");
        }
        this.chestTypes.add(chestType);
    }

    public synchronized IChestType find(TileEntity chest) {
        if (chest == null) {
            return null;
        }
        for (int index = this.chestTypes.size() - 1; index >= 0; index--) {
            IChestType chestType = this.chestTypes.get(index);
            if (chestType.isChest(chest)) {
                return chestType;
            }
        }
        return null;
    }

    public synchronized List<IChestType> getAllChestTypes() {
        return Collections.unmodifiableList(new ArrayList<>(this.chestTypes));
    }

    public synchronized IInventory getInventoryIdentity(IInventory inventory) {
        for (int index = this.chestTypes.size() - 1; index >= 0; index--) {
            inventory = this.chestTypes.get(index)
                .getInventoryIdentity(inventory);
        }
        return inventory;
    }

    public synchronized void finishRegistration() {
        this.frozen = true;
    }
}
