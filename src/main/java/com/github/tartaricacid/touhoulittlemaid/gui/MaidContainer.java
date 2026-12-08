package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.inventory.SlotCrafting;
import net.minecraft.inventory.SlotFurnace;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidBackpackChangeEvent;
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
        this(playerInventory, maid, true);
    }

    protected MaidContainer(InventoryPlayer playerInventory, EntityMaid maid, boolean quickSlots) {
        super(playerInventory, maid);
        this.inventory = maid.getMaidInventory();

        // Hands.
        addSlotToContainer(new MaidSlot(inventory, MaidInventory.MAIN_HAND, 87, 77));
        addSlotToContainer(new MaidSlot(inventory, MaidInventory.OFF_HAND, 121, 77));
        // Armour: upstream loop maps SLOT_IDS[2*i+j] to the reversed handler index.
        addSlotToContainer(new MaidArmorSlot(inventory, MaidInventory.HEAD, 94, 37));
        addSlotToContainer(new MaidArmorSlot(inventory, MaidInventory.CHEST, 114, 37));
        addSlotToContainer(new MaidArmorSlot(inventory, MaidInventory.LEGS, 94, 57));
        addSlotToContainer(new MaidArmorSlot(inventory, MaidInventory.FEET, 114, 57));
        // Six visible backpack slots.
        for (int i = 0; quickSlots && i < 6; i++) {
            addSlotToContainer(new MaidBackpackSlot(maid, MaidInventory.EQUIPMENT_SLOTS + i, 143 + 18 * i, 37));
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (!canInteractWith(player)) {
            return null;
        }
        if (index < PLAYER_INVENTORY_SIZE) {
            return moveSlot(player, index, PLAYER_INVENTORY_SIZE, inventorySlots.size(), false);
        }
        return moveSlot(player, index, 0, PLAYER_INVENTORY_SIZE, true);
    }

    @Override
    public ItemStack slotClick(int slot, int button, int mode, EntityPlayer player) {
        return canInteractWith(player) ? super.slotClick(slot, button, mode, player) : null;
    }

    protected ItemStack moveSlot(EntityPlayer player, int index, int start, int end, boolean reverse) {
        Slot slot = inventorySlots.get(index);
        ItemStack stack = slot.getStack();
        if (stack == null) {
            return null;
        }
        ItemStack original = stack.copy();
        // Vanilla mergeItemStack ignores Slot#isItemValid and slot size limits in 1.7.10.
        for (int pass = 0; pass < 2 && stack.stackSize > 0; pass++) {
            for (int i = 0; i < end - start && stack.stackSize > 0; i++) {
                Slot target = inventorySlots.get(reverse ? end - 1 - i : start + i);
                ItemStack existing = target.getStack();
                if (!target.isItemValid(stack) || (pass == 0) != (existing != null)
                    || (existing != null
                        && (!existing.isItemEqual(stack) || !ItemStack.areItemStackTagsEqual(existing, stack)))) {
                    continue;
                }
                int free = Math.min(target.getSlotStackLimit(), stack.getMaxStackSize())
                    - (existing == null ? 0 : existing.stackSize);
                if (free > 0) {
                    int count = Math.min(free, stack.stackSize);
                    if (existing == null) {
                        target.putStack(stack.splitStack(count));
                    } else {
                        existing.stackSize += count;
                        stack.stackSize -= count;
                        target.onSlotChanged();
                    }
                }
            }
        }
        if (original.stackSize == stack.stackSize) {
            return null;
        }
        if (slot instanceof SlotFurnace || slot instanceof SlotCrafting) {
            slot.onSlotChange(stack, original);
        }
        if (stack.stackSize == 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        if (slot instanceof MaidBackpackSlot backpackSlot) {
            // 1.7.10 mutates the source stack in place, so preserve the actual transferred count.
            ItemStack taken = original.copy();
            taken.stackSize -= stack.stackSize;
            backpackSlot.onShiftTakeoff(player, taken);
        } else {
            slot.onPickupFromSlot(player, stack);
        }
        if (slot instanceof SlotCrafting && stack.stackSize > 0 && !player.worldObj.isRemote) {
            player.dropPlayerItemWithRandomChoice(stack, false);
        }
        return original;
    }

    protected static class MaidSlot extends Slot {

        MaidSlot(IInventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return this.inventory.isItemValidForSlot(this.getSlotIndex(), stack);
        }
    }

    private static final class MaidArmorSlot extends MaidSlot {

        private MaidArmorSlot(IInventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public int getSlotStackLimit() {
            return 1;
        }
    }

    protected static class MaidBackpackSlot extends MaidSlot {

        private final EntityMaid maid;

        MaidBackpackSlot(EntityMaid maid, int index, int x, int y) {
            super(maid.getMaidInventory(), index, x, y);
            this.maid = maid;
        }

        @Override
        public void putStack(ItemStack stack) {
            super.putStack(stack);
            if (!this.maid.worldObj.isRemote && stack != null && stack.stackSize > 0) {
                MinecraftForge.EVENT_BUS.post(new MaidBackpackChangeEvent.PutOn(this.maid, stack));
            }
        }

        @Override
        public void onPickupFromSlot(EntityPlayer player, ItemStack stack) {
            super.onPickupFromSlot(player, stack);
            postTakeOff(stack);
        }

        void onShiftTakeoff(EntityPlayer player, ItemStack stack) {
            super.onPickupFromSlot(player, stack);
            postTakeOff(stack);
        }

        private void postTakeOff(ItemStack stack) {
            if (!this.maid.worldObj.isRemote && stack != null && stack.stackSize > 0) {
                MinecraftForge.EVENT_BUS.post(new MaidBackpackChangeEvent.TakeOff(this.maid, stack));
            }
        }
    }
}
