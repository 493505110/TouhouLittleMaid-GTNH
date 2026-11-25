package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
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

    // PORT: upstream MaidTaskConfigGui#onClose and RefreshMaidBrainMessage.
    // The server already receives a close event for this container.
    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        if (this.maid.worldObj.isRemote || player.openContainer != this
            || player.worldObj != this.maid.worldObj
            || !this.maid.isEntityAlive()
            || !this.maid.isOwnedBy(player)) {
            return;
        }
        this.maid.refreshTaskAI();
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return transferWithinPlayerInventory(player, index);
    }
}
