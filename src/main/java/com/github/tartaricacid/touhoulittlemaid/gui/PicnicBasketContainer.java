package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.item.ItemPicnicBasket;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;

/**
 * PORT: upstream {@code PicnicBasketContainer}. Nine food slots come from the
 * basket item NBT, the rest is the player inventory. Like upstream, clicking
 * the hand slot that holds the open basket is blocked to prevent item
 * duplication.
 */
public class PicnicBasketContainer extends Container {

    private final PicnicBasketInventory inventory;
    private final int handSlot;

    public PicnicBasketContainer(InventoryPlayer playerInventory, ItemStack basket, int handSlot) {
        this.inventory = new PicnicBasketInventory(basket);
        this.handSlot = handSlot;
        for (int i = 0; i < ItemPicnicBasket.SLOT_COUNT; i++) {
            addSlotToContainer(new Slot(this.inventory, i, 8 + i * 18, 18) {

                @Override
                public boolean isItemValid(ItemStack stack) {
                    return TileEntityPicnicMat.isFood(stack);
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 49 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(playerInventory, col, 8 + col * 18, 107));
        }
    }

    @Override
    public ItemStack slotClick(int slotId, int clickedButton, int mode, EntityPlayer player) {
        // Block hotbar swapping and clicking the slot that holds this basket.
        if (mode == 2) {
            return null;
        }
        if (slotId == 36 + player.inventory.currentItem) {
            return null;
        }
        return super.slotClick(slotId, clickedButton, mode, player);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = this.inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack stack = slot.getStack();
        ItemStack copy = stack.copy();
        if (index < ItemPicnicBasket.SLOT_COUNT) {
            if (!mergeItemStack(stack, ItemPicnicBasket.SLOT_COUNT, this.inventorySlots.size(), true)) {
                return null;
            }
        } else
            if (!TileEntityPicnicMat.isFood(stack) || !mergeItemStack(stack, 0, ItemPicnicBasket.SLOT_COUNT, false)) {
                return null;
            }
        if (stack.stackSize == 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        return copy;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        ItemStack held = player.inventory.getStackInSlot(this.handSlot);
        return ItemPicnicBasket.isBasket(held) && held == this.inventory.getBasket();
    }
}
