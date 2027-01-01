package com.github.tartaricacid.touhoulittlemaid.inventory.handler;

import java.util.Set;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.BaubleManager;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.IMaidBauble;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ItemMaidBauble;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;
import com.github.tartaricacid.touhoulittlemaid.network.MaidBaubleMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

/** PORT: upstream inventory/handler/BaubleItemHandler — 1.7.10 uses IInventory and nullable stacks. */
public final class BaubleInventory extends InventoryBasic {

    public static final String NBT_KEY = "MaidBaubleInventory";
    public static final int SIZE = 30;

    private final EntityMaid maid;
    private final ItemStack[] displayStacks = new ItemStack[SIZE];

    public BaubleInventory(EntityMaid maid) {
        super("gui.touhou_little_maid.bauble_button.open.desc", false, SIZE);
        this.maid = maid;
    }

    public int getUnlockedSlots() {
        return Math.max(1, this.maid.getFavorabilityLevel()) * 10;
    }

    /** Returns the published stack for client rendering. Treat the result as read-only. */
    public ItemStack getDisplayStackInSlot(int slot) {
        return slot >= 0 && slot < SIZE ? this.displayStacks[slot] : null;
    }

    public void applyDisplayStacks(ItemStack[] stacks) {
        System.arraycopy(stacks, 0, this.displayStacks, 0, SIZE);
    }

    public void syncDisplay(WorldServer world) {
        Set<EntityPlayer> viewers = world.getEntityTracker()
            .getTrackingPlayers(this.maid);
        if (!viewers.isEmpty() && updateDisplayStacks()) {
            broadcastDisplay(viewers);
        }
    }

    public void sendDisplayTo(EntityPlayerMP player) {
        Set<EntityPlayer> viewers = player.getServerForPlayer()
            .getEntityTracker()
            .getTrackingPlayers(this.maid);
        // StartTracking runs after the new viewer was added and sent the spawn packet.
        if (updateDisplayStacks()) {
            broadcastDisplay(viewers);
        } else {
            CommonProxy.NETWORK.sendTo(new MaidBaubleMessage(this.maid.getEntityId(), this.displayStacks), player);
        }
    }

    private void broadcastDisplay(Set<EntityPlayer> viewers) {
        MaidBaubleMessage message = new MaidBaubleMessage(this.maid.getEntityId(), this.displayStacks);
        for (EntityPlayer viewer : viewers) {
            if (viewer instanceof EntityPlayerMP player) {
                CommonProxy.NETWORK.sendTo(message, player);
            }
        }
    }

    private boolean updateDisplayStacks() {
        boolean changed = false;
        int unlockedSlots = getUnlockedSlots();
        for (int slot = 0; slot < SIZE; slot++) {
            ItemStack stack = slot < unlockedSlots ? getStackInSlot(slot) : null;
            IMaidBauble bauble = BaubleManager.getBauble(stack);
            ItemStack display = bauble != null && bauble.syncClient(this.maid, stack) ? stack : null;
            if (!ItemStack.areItemStacksEqual(this.displayStacks[slot], display)) {
                this.displayStacks[slot] = display == null ? null : display.copy();
                changed = true;
            }
        }
        return changed;
    }

    @Override
    public int getInventoryStackLimit() {
        return 1;
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot >= 0 && slot < SIZE
            && stack != null
            && (stack.getItem() instanceof ItemMaidBauble || ItemWirelessIO.isWirelessIO(stack)
                || BaubleManager.getBauble(stack) != null);
    }

    public int findEquipped(Item item) {
        for (int slot = 0; item != null && slot < getUnlockedSlots(); slot++) {
            ItemStack stack = getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0 && stack.getItem() == item) {
                return slot;
            }
        }
        return -1;
    }

    public void dropLockedSlots() {
        for (int slot = getUnlockedSlots(); slot < SIZE; slot++) {
            ItemStack stack = getStackInSlotOnClosing(slot);
            if (stack == null) {
                continue;
            }
            EntityItem drop = new EntityItem(this.maid.worldObj, this.maid.posX, this.maid.posY, this.maid.posZ, stack);
            drop.delayBeforeCanPickup = 10;
            if (!this.maid.worldObj.spawnEntityInWorld(drop)) {
                setInventorySlotContents(slot, stack);
            }
        }
    }

    public void writeToNBT(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (int slot = 0; slot < SIZE; slot++) {
            ItemStack stack = getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0) {
                NBTTagCompound item = new NBTTagCompound();
                item.setByte("Slot", (byte) slot);
                stack.writeToNBT(item);
                list.appendTag(item);
            }
        }
        tag.setTag(NBT_KEY, list);
    }

    public void readFromNBT(NBTTagCompound tag) {
        for (int slot = 0; slot < SIZE; slot++) {
            setInventorySlotContents(slot, null);
        }
        NBTTagList list = tag.getTagList(NBT_KEY, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound item = list.getCompoundTagAt(i);
            int slot = item.getByte("Slot") & 255;
            ItemStack stack = ItemStack.loadItemStackFromNBT(item);
            if (slot < SIZE && stack != null && stack.stackSize > 0) {
                setInventorySlotContents(slot, stack);
            }
        }
        if (!this.maid.worldObj.isRemote && !tag.hasKey(NBT_KEY)) {
            migrateBackpack();
        }
    }

    private void migrateBackpack() {
        MaidInventory backpack = this.maid.getMaidInventory();
        int nextSlot = 0;
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < backpack.getAvailableMaxIndex()
            && nextSlot < getUnlockedSlots(); slot++) {
            ItemStack stack = backpack.getStackInSlot(slot);
            // Preserve the first active copy of each accessory. Spares stay in storage.
            if (isItemValidForSlot(nextSlot, stack) && stack.stackSize > 0 && findEquipped(stack.getItem()) < 0) {
                setInventorySlotContents(nextSlot++, backpack.decrStackSize(slot, 1));
            }
        }
    }
}
