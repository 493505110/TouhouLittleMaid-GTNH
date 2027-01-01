package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.network.MaidStatusMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

/**
 * PORT: upstream {@code inventory/container/AbstractMaidContainer}. Player
 * inventory slots come first (same as upstream), maid slots are appended by
 * subclasses. Upstream slot x starts at 88 because the 256px sheet centres the
 * player inventory.
 */
public abstract class AbstractMaidContainer extends Container {

    public static final int PLAYER_INVENTORY_SIZE = 36;

    protected final EntityMaid maid;
    private long nextStatusSync;

    protected AbstractMaidContainer(InventoryPlayer playerInventory, EntityMaid maid) {
        this.maid = maid;
        addPlayerInv(playerInventory);
    }

    protected void addPlayerInv(InventoryPlayer playerInventory) {
        for (int row = 0; row < 3; ++row) {
            for (int col = 0; col < 9; ++col) {
                addSlotToContainer(new Slot(playerInventory, col + row * 9 + 9, 88 + col * 18, 174 + row * 18));
            }
        }
        for (int col = 0; col < 9; ++col) {
            addSlotToContainer(new Slot(playerInventory, col, 88 + col * 18, 232));
        }
    }

    public EntityMaid getMaid() {
        return this.maid;
    }

    protected ItemStack transferWithinPlayerInventory(EntityPlayer player, int index) {
        if (index < 0 || index >= PLAYER_INVENTORY_SIZE || !canInteractWith(player)) {
            return null;
        }
        Slot slot = this.inventorySlots.get(index);
        ItemStack stack = slot.getStack();
        if (stack == null) {
            return null;
        }
        int hotbarStart = PLAYER_INVENTORY_SIZE - 9;
        boolean fromMain = index < hotbarStart;
        ItemStack original = stack.copy();
        if (!mergeItemStack(
            stack,
            fromMain ? hotbarStart : 0,
            fromMain ? PLAYER_INVENTORY_SIZE : hotbarStart,
            !fromMain)) {
            return null;
        }
        if (stack.stackSize == 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        slot.onPickupFromSlot(player, stack);
        return original;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (this.maid == null || this.maid.worldObj.isRemote) {
            return;
        }
        long now = this.maid.worldObj.getTotalWorldTime();
        if (now < this.nextStatusSync) {
            return;
        }
        for (ICrafting crafter : this.crafters) {
            if (crafter instanceof EntityPlayerMP player && player.openContainer == this && canInteractWith(player)) {
                this.nextStatusSync = now + 20;
                CommonProxy.NETWORK.sendTo(new MaidStatusMessage(this.windowId, this.maid), player);
            }
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return this.maid != null && this.maid.isEntityAlive()
            && !this.maid.isSleeping()
            && this.maid.isOwnedBy(player)
            && player.getDistanceSqToEntity(this.maid) <= 64.0D;
    }
}
