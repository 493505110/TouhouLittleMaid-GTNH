package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code inventory/container/config/MaidConfigContainer}. The
 * config page only shows the player inventory; the toggles are widgets.
 */
public class MaidConfigContainer extends AbstractMaidContainer {

    private static final int HOTBAR_START = PLAYER_INVENTORY_SIZE - 9;

    public MaidConfigContainer(InventoryPlayer playerInventory, EntityMaid maid) {
        super(playerInventory, maid);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        ItemStack result = null;
        Slot slot = this.inventorySlots.get(index);
        if (slot != null && slot.getHasStack()) {
            ItemStack stack = slot.getStack();
            result = stack.copy();
            boolean fromMainInventory = index < HOTBAR_START;
            if (!mergeItemStack(
                stack,
                fromMainInventory ? HOTBAR_START : 0,
                fromMainInventory ? PLAYER_INVENTORY_SIZE : HOTBAR_START,
                !fromMainInventory)) {
                return null;
            }
            if (stack.stackSize == 0) {
                slot.putStack(null);
            } else {
                slot.onSlotChanged();
            }
            if (stack.stackSize == result.stackSize) {
                return null;
            }
            slot.onPickupFromSlot(player, stack);
        }
        return result;
    }
}
