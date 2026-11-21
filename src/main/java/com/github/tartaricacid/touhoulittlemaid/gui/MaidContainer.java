package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code inventory/container/MaidMainContainer}. Slot
 * coordinates copied verbatim: hands at (87,77)/(121,77), armour at
 * (94,37)/(114,37)/(94,57)/(114,57) (head, chest, legs, feet), six backpack
 * slots starting at (143,37).
 */
public class MaidContainer extends AbstractMaidContainer {

    private final MaidInventory inventory;

    public MaidContainer(InventoryPlayer playerInventory, EntityMaid maid) {
        super(playerInventory, maid);
        this.inventory = maid.getMaidInventory();

        // Hands.
        addSlotToContainer(new MaidSlot(inventory, MaidInventory.MAIN_HAND, 87, 77));
        addSlotToContainer(new MaidSlot(inventory, MaidInventory.OFF_HAND, 121, 77));
        // Armour: upstream loop maps SLOT_IDS[2*i+j] to the reversed handler index.
        addSlotToContainer(new MaidSlot(inventory, MaidInventory.HEAD, 94, 37));
        addSlotToContainer(new MaidSlot(inventory, MaidInventory.CHEST, 114, 37));
        addSlotToContainer(new MaidSlot(inventory, MaidInventory.LEGS, 94, 57));
        addSlotToContainer(new MaidSlot(inventory, MaidInventory.FEET, 114, 57));
        // Six visible backpack slots.
        for (int i = 0; i < 6; i++) {
            addSlotToContainer(new MaidSlot(inventory, MaidInventory.EQUIPMENT_SLOTS + i, 143 + 18 * i, 37));
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        ItemStack result = null;
        Slot slot = this.inventorySlots.get(index);
        if (slot != null && slot.getHasStack()) {
            ItemStack stack = slot.getStack();
            result = stack.copy();
            if (index < PLAYER_INVENTORY_SIZE) {
                if (!mergeItemStack(stack, PLAYER_INVENTORY_SIZE, this.inventorySlots.size(), false)) {
                    return null;
                }
            } else if (!mergeItemStack(stack, 0, PLAYER_INVENTORY_SIZE, true)) {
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

    private static class MaidSlot extends Slot {

        MaidSlot(IInventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return this.inventory.isItemValidForSlot(this.getSlotIndex(), stack);
        }
    }
}
