package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.inventory.handler.BaubleInventory;

/** PORT: upstream inventory/container/backpack/BaubleContainer — use the 1.7.10 container slot protocol. */
public final class MaidBaubleContainer extends MaidContainer {

    private final int unlockedSlots;

    public MaidBaubleContainer(InventoryPlayer playerInventory, EntityMaid maid, int unlockedSlots) {
        super(playerInventory, maid, false);
        this.unlockedSlots = unlockedSlots;
        BaubleInventory inventory = maid.getBaubleInventory();
        for (int slot = 0; slot < unlockedSlots; slot++) {
            addSlotToContainer(new MaidSlot(inventory, slot, 152 + 18 * (slot % 5), 45 + 18 * (slot / 5)));
        }
    }

    public int getUnlockedSlots() {
        return this.unlockedSlots;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return super.canInteractWith(player)
            && (this.maid.worldObj.isRemote || this.unlockedSlots == this.maid.getBaubleInventory()
                .getUnlockedSlots());
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (!canInteractWith(player) || index < 0 || index >= this.inventorySlots.size()) {
            return null;
        }
        if (index >= PLAYER_INVENTORY_SIZE) {
            return super.transferStackInSlot(player, index);
        }
        int firstBauble = this.inventorySlots.size() - this.unlockedSlots;
        ItemStack moved = moveSlot(player, index, firstBauble, this.inventorySlots.size(), false);
        return moved != null ? moved : moveSlot(player, index, PLAYER_INVENTORY_SIZE, firstBauble, false);
    }
}
