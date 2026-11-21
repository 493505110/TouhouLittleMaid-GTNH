package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code inventory/container/task/TaskConfigContainer}. Only
 * the player inventory is present; task specific configs add their own slots.
 */
public class MaidTaskConfigContainer extends AbstractMaidContainer {

    public MaidTaskConfigContainer(InventoryPlayer playerInventory, EntityMaid maid) {
        super(playerInventory, maid);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        ItemStack result = null;
        Slot slot = this.inventorySlots.get(index);
        if (slot != null && slot.getHasStack()) {
            ItemStack stack = slot.getStack();
            result = stack.copy();
            if (!mergeItemStack(stack, 0, PLAYER_INVENTORY_SIZE, false)) {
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
