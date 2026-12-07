package com.github.tartaricacid.touhoulittlemaid.entity.backpack;

import java.util.function.Consumer;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream entity/backpack/data/FurnaceBackpackData — use 1.7.10 smelting and fuel rules.
public class BackpackFurnace extends TileEntityFurnace {

    private final EntityMaid maid;

    public BackpackFurnace(EntityMaid maid) {
        this.maid = maid;
    }

    // PORT: upstream FurnaceBackpackData#setItem resets progress only when the input identity changes.
    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        ItemStack previous = getStackInSlot(index);
        boolean sameItem = stack != null && stack.stackSize > 0
            && previous != null
            && stack.isItemEqual(previous)
            && ItemStack.areItemStackTagsEqual(previous, stack);
        super.setInventorySlotContents(index, stack);
        if (index == 0 && !sameItem) {
            furnaceCookTime = 0;
        }
    }

    @Override
    public void updateEntity() {
        if (furnaceBurnTime > 0) {
            furnaceBurnTime--;
        }
        ItemStack input = getStackInSlot(0);
        ItemStack fuel = getStackInSlot(1);
        boolean readyForLit = input != null && input.stackSize > 0 && fuel != null && fuel.stackSize > 0;
        // PORT: upstream FurnaceBackpackData#serverTick only cools gradually outside the lit/ready branch.
        if (!isBurning() && !readyForLit) {
            if (furnaceCookTime > 0) {
                furnaceCookTime = Math.clamp(furnaceCookTime - 2, 0, 200);
            }
            return;
        }
        ItemStack output = getStackInSlot(2);
        ItemStack result = input == null || input.stackSize <= 0 ? null
            : FurnaceRecipes.smelting()
                .getSmeltingResult(input);
        boolean canSmelt = result != null
            && (output == null || output.isItemEqual(result) && ItemStack.areItemStackTagsEqual(output, result)
                && output.stackSize + result.stackSize <= Math.min(output.getMaxStackSize(), getInventoryStackLimit()));
        if (canSmelt && !isBurning()) {
            currentItemBurnTime = furnaceBurnTime = getItemBurnTime(fuel);
            if (furnaceBurnTime > 0) {
                ItemStack remainder = fuel.getItem()
                    .getContainerItem(fuel);
                if (--fuel.stackSize == 0) {
                    setInventorySlotContents(1, remainder);
                }
            }
        }
        if (canSmelt && isBurning()) {
            if (++furnaceCookTime >= 200) {
                furnaceCookTime = 0;
                smeltItem();
                // PORT: upstream FurnaceBackpackData pays once per recipe, independently of result stack size.
                float experience = FurnaceRecipes.smelting()
                    .func_151398_b(result);
                int reward = MathHelper.floor_float(experience);
                float fraction = experience - reward;
                if (fraction != 0.0F && Math.random() < fraction) {
                    ++reward;
                }
                this.maid.setExperience(this.maid.getExperience() + reward);
            }
        } else {
            furnaceCookTime = 0;
        }
    }

    @Override
    public void markDirty() {
        // The maid owns the slots and saves them with its entity NBT.
    }

    public void drainItems(Consumer<ItemStack> consumer) {
        for (int i = 0; i < getSizeInventory(); i++) {
            ItemStack item = getStackInSlotOnClosing(i);
            if (item != null) {
                consumer.accept(item);
            }
        }
        resetProgress();
    }

    public void resetProgress() {
        furnaceBurnTime = currentItemBurnTime = furnaceCookTime = 0;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        NBTTagList items = tag.getTagList("Items", 10);
        for (int i = 0; i < getSizeInventory(); i++) {
            setInventorySlotContents(i, null);
        }
        for (int i = 0; i < items.tagCount(); i++) {
            NBTTagCompound entry = items.getCompoundTagAt(i);
            int slot = entry.getByte("Slot") & 255;
            if (slot < getSizeInventory()) {
                setInventorySlotContents(slot, ItemStack.loadItemStackFromNBT(entry));
            }
        }
        furnaceBurnTime = Math.max(0, tag.getInteger("BurnTime"));
        currentItemBurnTime = Math.max(furnaceBurnTime, tag.getInteger("FuelTime"));
        furnaceCookTime = Math.clamp(tag.getInteger("CookTime"), 0, 199);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        tag.setInteger("BurnTime", furnaceBurnTime);
        tag.setInteger("FuelTime", currentItemBurnTime);
        tag.setInteger("CookTime", furnaceCookTime);
        NBTTagList items = new NBTTagList();
        for (int i = 0; i < getSizeInventory(); i++) {
            ItemStack item = getStackInSlot(i);
            if (item != null) {
                NBTTagCompound entry = new NBTTagCompound();
                entry.setByte("Slot", (byte) i);
                item.writeToNBT(entry);
                items.appendTag(entry);
            }
        }
        tag.setTag("Items", items);
    }
}
