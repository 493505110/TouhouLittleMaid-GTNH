package com.github.tartaricacid.touhoulittlemaid.entity.passive;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/** MIT. PORT: upstream EntityMaid hideInv and hand-back lifecycle, using a 1.7.10 inventory. */
final class MaidHandItemMemory {

    private static final String HIDDEN_NBT = "MaidHideInventory";
    private static final String REJECTED_NBT = "MaidRejectedHandDrops";

    private final EntityMaid maid;
    private final InventoryBasic hidden = new InventoryBasic("maid hidden hand", false, 1);
    // PORT: preserve ownership if Forge rejects an output EntityItem instead of silently losing it.
    private final List<ItemStack> rejectedDrops = new ArrayList<>();
    private final Set<ItemStack> spawning = Collections.newSetFromMap(new IdentityHashMap<>());
    private long readEpoch;

    MaidHandItemMemory(EntityMaid maid) {
        this.maid = maid;
    }

    IInventory inventory() {
        return hidden;
    }

    void remember(ItemStack stack) {
        retryRejectedDrops();
        dropOrRemember(hidden.getStackInSlotOnClosing(0));
        hidden.setInventorySlotContents(0, nonempty(stack) ? stack : null);
    }

    void finishUsingItem() {
        retryRejectedDrops();
        ItemStack offhand = maid.getItemInHand(MaidInventory.OFF_HAND);
        if (nonempty(offhand)) {
            // Upstream inserts a copy while callbacks can still observe the original offhand.
            dropOrRemember(
                maid.getMaidInventory()
                    .addItemStackToInventory(offhand.copy()));
        }
        ItemStack remembered = hidden.getStackInSlotOnClosing(0);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, nonempty(remembered) ? remembered : null);
    }

    private void retryRejectedDrops() {
        retryRejectedDrops(new ArrayList<>(rejectedDrops));
    }

    private void retryRejectedDrops(List<ItemStack> pending) {
        for (ItemStack stack : pending) {
            if (!rejectedDrops.contains(stack) || spawning.contains(stack) || !nonempty(stack)) {
                continue;
            }
            ItemStack remainder = maid.getMaidInventory()
                .addItemStackToInventory(stack);
            // Inventory insertion has no external equipment event. Keep only the actual uninserted portion.
            stack.stackSize = nonempty(remainder) ? remainder.stackSize : 0;
            if (!nonempty(stack)) {
                rejectedDrops.remove(stack);
            } else {
                attemptDrop(stack);
            }
        }
    }

    private void dropOrRemember(ItemStack stack) {
        if (!nonempty(stack)) {
            return;
        }
        // The queue owns even an in-flight spawn. A death callback can transfer and zero this same stack.
        rejectedDrops.add(stack);
        attemptDrop(stack);
    }

    private void attemptDrop(ItemStack stack) {
        if (!spawning.add(stack)) return;
        long epoch = readEpoch;
        EntityItem dropped = new EntityItem(maid.worldObj, maid.posX, maid.posY + 0.5D, maid.posZ, stack);
        boolean accepted = false;
        try {
            accepted = maid.worldObj.spawnEntityInWorld(dropped);
        } finally {
            spawning.remove(stack);
            if (epoch != readEpoch) {
                // A synchronous NBT read replaced the queue with a new authoritative snapshot.
                // Its copied stacks own the output now; this old world attempt must not also survive.
                maid.worldObj.removeEntity(dropped);
                dropped.setDead();
            } else if (!nonempty(stack)) {
                // Collection during the synchronous join event already took ownership.
                maid.worldObj.removeEntity(dropped);
                dropped.setDead();
                rejectedDrops.remove(stack);
            } else if (accepted) {
                rejectedDrops.remove(stack);
            } else {
                // An earlier synchronous listener may have indexed this entity before a later cancellation.
                // Remove that world owner before retaining the rejected output for a later attempt.
                maid.worldObj.removeEntity(dropped);
                dropped.setDead();
            }
        }
    }

    void collect(Consumer<ItemStack> collect) {
        ItemStack stack = hidden.getStackInSlotOnClosing(0);
        if (nonempty(stack)) {
            ItemStack output = stack.copy();
            stack.stackSize = 0;
            collect.accept(output);
        }
        List<ItemStack> pending = new ArrayList<>(rejectedDrops);
        rejectedDrops.clear();
        for (ItemStack rejected : pending) {
            if (nonempty(rejected)) {
                ItemStack output = rejected.copy();
                rejected.stackSize = 0;
                collect.accept(output);
            }
        }
    }

    void write(NBTTagCompound tag) {
        NBTTagCompound hiddenTag = new NBTTagCompound();
        hiddenTag.setInteger("Size", 1);
        NBTTagList items = new NBTTagList();
        ItemStack stack = hidden.getStackInSlot(0);
        if (nonempty(stack)) {
            NBTTagCompound item = new NBTTagCompound();
            item.setInteger("Slot", 0);
            stack.writeToNBT(item);
            items.appendTag(item);
        }
        hiddenTag.setTag("Items", items);
        tag.setTag(HIDDEN_NBT, hiddenTag);
        NBTTagList rejected = new NBTTagList();
        for (ItemStack pending : rejectedDrops) {
            if (nonempty(pending)) {
                NBTTagCompound item = new NBTTagCompound();
                pending.writeToNBT(item);
                rejected.appendTag(item);
            }
        }
        tag.setTag(REJECTED_NBT, rejected);
    }

    void read(NBTTagCompound tag) {
        ++readEpoch;
        hidden.setInventorySlotContents(0, null);
        rejectedDrops.clear();
        NBTTagList items = tag.getCompoundTag(HIDDEN_NBT)
            .getTagList("Items", 10);
        for (int index = 0; index < items.tagCount(); index++) {
            NBTTagCompound item = items.getCompoundTagAt(index);
            if (item.getInteger("Slot") == 0) {
                ItemStack remembered = ItemStack.loadItemStackFromNBT(item);
                hidden.setInventorySlotContents(0, nonempty(remembered) ? remembered : null);
            }
        }
        NBTTagList rejected = tag.getTagList(REJECTED_NBT, 10);
        for (int index = 0; index < rejected.tagCount(); index++) {
            ItemStack pending = ItemStack.loadItemStackFromNBT(rejected.getCompoundTagAt(index));
            if (nonempty(pending)) {
                rejectedDrops.add(pending);
            }
        }
    }

    private static boolean nonempty(ItemStack stack) {
        return stack != null && stack.stackSize > 0;
    }
}
