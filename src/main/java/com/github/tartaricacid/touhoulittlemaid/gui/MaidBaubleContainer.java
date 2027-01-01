package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.BaubleManager;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.IMaidBauble;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidBaubleChangeEvent;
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
    public ItemStack slotClick(int slot, int button, int mode, EntityPlayer player) {
        if (this.maid.worldObj.isRemote || mode == 1 || !canInteractWith(player)) {
            return super.slotClick(slot, button, mode, player);
        }
        ItemStack[] before = snapshotBaubles();
        ItemStack result = super.slotClick(slot, button, mode, player);
        notifyBaubleChanges(before);
        return result;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (!canInteractWith(player) || index < 0 || index >= this.inventorySlots.size()) {
            return null;
        }
        ItemStack[] before = this.maid.worldObj.isRemote ? null : snapshotBaubles();
        ItemStack result = transferBaubleOrEquipment(player, index);
        if (before != null && result != null) {
            notifyBaubleChanges(before);
        }
        return result;
    }

    private ItemStack transferBaubleOrEquipment(EntityPlayer player, int index) {
        if (index >= PLAYER_INVENTORY_SIZE) {
            return super.transferStackInSlot(player, index);
        }
        int firstBauble = this.inventorySlots.size() - this.unlockedSlots;
        ItemStack moved = moveSlot(player, index, firstBauble, this.inventorySlots.size(), false);
        return moved != null ? moved : moveSlot(player, index, PLAYER_INVENTORY_SIZE, firstBauble, false);
    }

    private ItemStack[] snapshotBaubles() {
        BaubleInventory inventory = this.maid.getBaubleInventory();
        ItemStack[] stacks = new ItemStack[this.unlockedSlots];
        for (int slot = 0; slot < stacks.length; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            stacks[slot] = stack == null ? null : stack.copy();
        }
        return stacks;
    }

    private void notifyBaubleChanges(ItemStack[] before) {
        BaubleInventory inventory = this.maid.getBaubleInventory();
        for (int slot = 0; slot < before.length; slot++) {
            ItemStack removed = before[slot];
            ItemStack equipped = inventory.getStackInSlot(slot);
            if (ItemStack.areItemStacksEqual(removed, equipped)) {
                continue;
            }
            if (removed != null && removed.stackSize > 0 && inventory.isItemValidForSlot(slot, removed)) {
                IMaidBauble previousBehavior = BaubleManager.getBauble(removed);
                if (previousBehavior != null) {
                    previousBehavior.onTakeOff(this.maid, removed);
                }
                MinecraftForge.EVENT_BUS.post(new MaidBaubleChangeEvent.TakeOff(this.maid, removed));
            }
            if (equipped != null && equipped.stackSize > 0 && inventory.isItemValidForSlot(slot, equipped)) {
                IMaidBauble equippedBehavior = BaubleManager.getBauble(equipped);
                if (equippedBehavior != null) {
                    equippedBehavior.onPutOn(this.maid, equipped);
                }
                MinecraftForge.EVENT_BUS.post(new MaidBaubleChangeEvent.PutOn(this.maid, equipped));
            }
        }
    }
}
