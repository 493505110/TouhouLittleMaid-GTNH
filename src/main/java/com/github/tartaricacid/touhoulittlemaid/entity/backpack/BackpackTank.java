package com.github.tartaricacid.touhoulittlemaid.entity.backpack;

import java.util.function.Consumer;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidContainerItem;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.inventory.handler.WirelessMaidInventory;

// PORT: upstream entity/backpack/data/TankBackpackData — use 1.7.10 fluid containers and registry.
public class BackpackTank extends InventoryBasic {

    public static final int CAPACITY = 10 * FluidContainerRegistry.BUCKET_VOLUME;
    private static final String FLUID_TAG = "BackpackFluid";

    private final FluidTank tank = new FluidTank(CAPACITY);
    private final EntityMaid maid;

    public BackpackTank(EntityMaid maid) {
        super("gui.touhou_little_maid.backpack.title", false, 2);
        this.maid = maid;
    }

    public FluidStack getFluid() {
        return tank.getFluid();
    }

    @Override
    public int getInventoryStackLimit() {
        return 1;
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack item) {
        return item.getItem() instanceof IFluidContainerItem
            || (slot == 0 ? FluidContainerRegistry.isFilledContainer(item)
                : FluidContainerRegistry.isEmptyContainer(item));
    }

    public void tick() {
        transferFromContainer();
        transferToContainer();
    }

    private void transferFromContainer() {
        ItemStack item = getStackInSlot(0);
        if (item == null || item.stackSize != 1) {
            return;
        }
        if (item.getItem() instanceof IFluidContainerItem container) {
            ItemStack converted = item.copy();
            FluidStack available = container.getFluid(converted);
            int space = tank.fill(available, false);
            if (space <= 0) {
                return;
            }
            FluidStack drained = container.drain(converted, space, true);
            if (drained != null && drained.amount > 0
                && tank.fill(drained, false) == drained.amount
                && storeContainer(converted, true)) {
                tank.fill(drained, true);
                storeContainer(converted, false);
                setInventorySlotContents(0, null);
            }
            return;
        }
        FluidStack fluid = FluidContainerRegistry.getFluidForFilledItem(item);
        if (fluid != null && fluid.amount > 0 && tank.fill(fluid, false) == fluid.amount) {
            ItemStack converted = FluidContainerRegistry.drainFluidContainer(item);
            if (storeContainer(converted, true)) {
                tank.fill(fluid, true);
                storeContainer(converted, false);
                setInventorySlotContents(0, null);
            }
        }
    }

    private void transferToContainer() {
        ItemStack item = getStackInSlot(1);
        FluidStack available = tank.getFluid();
        if (item == null || item.stackSize != 1 || available == null) {
            return;
        }
        if (item.getItem() instanceof IFluidContainerItem container) {
            ItemStack converted = item.copy();
            int amount = container.fill(converted, available.copy(), true);
            if (amount > 0 && amount <= available.amount && storeContainer(converted, true)) {
                tank.drain(amount, true);
                storeContainer(converted, false);
                setInventorySlotContents(1, null);
            }
            return;
        }
        ItemStack filled = FluidContainerRegistry.fillFluidContainer(available, item);
        if (filled != null) {
            FluidStack fluid = FluidContainerRegistry.getFluidForFilledItem(filled);
            if (fluid != null && fluid.amount > 0 && fluid.amount <= available.amount && storeContainer(filled, true)) {
                tank.drain(fluid.amount, true);
                storeContainer(filled, false);
                setInventorySlotContents(1, null);
            }
        }
    }

    // PORT: upstream MaidFluidUtil simulates complete insertion into getAvailableInv(false) before transfer.
    private boolean storeContainer(ItemStack result, boolean simulate) {
        if (result == null || result.stackSize <= 0) {
            return true;
        }
        IInventory inventory = new WirelessMaidInventory(this.maid.getMaidInventory());
        int remaining = result.stackSize;
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            for (int slot = 0; slot < inventory.getSizeInventory() && remaining > 0; slot++) {
                ItemStack existing = inventory.getStackInSlot(slot);
                if (!inventory.isItemValidForSlot(slot, result) || (pass == 0) != (existing != null)
                    || existing != null
                        && (!existing.isItemEqual(result) || !ItemStack.areItemStackTagsEqual(existing, result))) {
                    continue;
                }
                int limit = Math.min(inventory.getInventoryStackLimit(), result.getMaxStackSize());
                int moved = Math.min(remaining, Math.max(0, limit - (existing == null ? 0 : existing.stackSize)));
                if (moved > 0) {
                    if (!simulate) {
                        ItemStack placed = existing == null ? result.copy() : existing.copy();
                        placed.stackSize = (existing == null ? 0 : existing.stackSize) + moved;
                        inventory.setInventorySlotContents(slot, placed);
                    }
                    remaining -= moved;
                }
            }
        }
        return remaining == 0;
    }

    public void drainItems(Consumer<ItemStack> consumer) {
        for (int i = 0; i < getSizeInventory(); i++) {
            ItemStack item = getStackInSlotOnClosing(i);
            if (item != null) {
                consumer.accept(item);
            }
        }
    }

    private void setFluid(FluidStack fluid) {
        if (fluid != null && fluid.amount > 0) {
            fluid.amount = Math.min(fluid.amount, CAPACITY);
            tank.setFluid(fluid);
        } else {
            tank.setFluid(null);
        }
    }

    public void clearFluid() {
        setFluid(null);
    }

    public void readFromItem(ItemStack item) {
        setFluid(getStoredFluid(item));
    }

    public void writeToItem(ItemStack item) {
        writeToItem(item, getFluid());
    }

    public static void writeToItem(ItemStack item, FluidStack fluid) {
        if (fluid != null) {
            NBTTagCompound tag = new NBTTagCompound();
            writeFluid(tag, fluid);
            item.setTagCompound(tag);
        }
    }

    public static boolean hasStoredFluidTag(ItemStack item) {
        return item.hasTagCompound() && item.getTagCompound()
            .hasKey(FLUID_TAG, 10);
    }

    public static FluidStack getStoredFluid(ItemStack item) {
        return item.hasTagCompound() ? readFluid(item.getTagCompound()) : null;
    }

    private static FluidStack readFluid(NBTTagCompound tag) {
        return tag.hasKey(FLUID_TAG, 10) ? FluidStack.loadFluidStackFromNBT(tag.getCompoundTag(FLUID_TAG)) : null;
    }

    private static void writeFluid(NBTTagCompound tag, FluidStack fluid) {
        if (fluid != null) {
            tag.setTag(FLUID_TAG, fluid.writeToNBT(new NBTTagCompound()));
        }
    }

    public void write(NBTTagCompound tag) {
        writeFluid(tag, getFluid());
        for (int i = 0; i < getSizeInventory(); i++) {
            ItemStack item = getStackInSlot(i);
            if (item != null) {
                tag.setTag("Slot" + i, item.writeToNBT(new NBTTagCompound()));
            }
        }
    }

    public void read(NBTTagCompound tag) {
        setFluid(readFluid(tag));
        for (int i = 0; i < getSizeInventory(); i++) {
            setInventorySlotContents(i, ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Slot" + i)));
        }
    }
}
