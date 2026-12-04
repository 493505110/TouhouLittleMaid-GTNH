package com.github.tartaricacid.touhoulittlemaid.entity.passive;

import java.util.function.IntSupplier;
import java.util.function.Predicate;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidEquipEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidRequestItemEvent;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;

import cpw.mods.fml.common.registry.GameRegistry;

/**
 * 1.7.10 maid inventory: six equipment slots plus up to 36 storage slots.
 *
 * <p>
 * PORT: upstream uses an {@code ItemStackHandler} per maid with separate
 * equipment/backpack handlers. {@code IInventory} is the 1.7.10 equivalent and
 * lets vanilla containers and ModularUI2 wrap it.
 * </p>
 */
public class MaidInventory implements IInventory {

    public static final int MAIN_HAND = 0;
    public static final int OFF_HAND = 1;
    public static final int HEAD = 2;
    public static final int CHEST = 3;
    public static final int LEGS = 4;
    public static final int FEET = 5;
    public static final int EQUIPMENT_SLOTS = 6;
    public static final int BACK_ITEM_SLOT = EQUIPMENT_SLOTS + 5;
    public static final int BACKPACK_SLOTS = 36;
    public static final int SIZE = EQUIPMENT_SLOTS + BACKPACK_SLOTS;

    private static final String[] NETHERITE_ARMOR = { "netherite_helmet", "netherite_chestplate", "netherite_leggings",
        "netherite_boots" };

    private final EntityMaid maid;
    private final ItemStack[] stacks = new ItemStack[SIZE];
    private boolean requestingItem;

    public MaidInventory(EntityMaid maid) {
        this.maid = maid;
    }

    /**
     * PORT: upstream {@code IMaidBackpack#getAvailableMaxContainerIndex}. The
     * slots past the current backpack's capacity reject inserts.
     */
    public int getAvailableMaxIndex() {
        return this.maid.getAvailableBackpackIndex();
    }

    @Override
    public int getSizeInventory() {
        return SIZE;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot >= 0 && slot < SIZE ? this.stacks[slot] : null;
    }

    /** Prefer the main hand, then the offhand; never search armor slots. */
    public int findHand(Predicate<ItemStack> predicate) {
        for (int hand = MAIN_HAND; hand <= OFF_HAND; hand++) {
            ItemStack stack = this.stacks[hand];
            if (stack != null && stack.stackSize > 0 && predicate.test(stack)) {
                return hand;
            }
        }
        return -1;
    }

    /** Search both hands before the currently accessible backpack slots. */
    public int findItem(Predicate<ItemStack> predicate) {
        int hand = findHand(predicate);
        if (hand >= 0) {
            return hand;
        }
        return findBackpackItem(predicate);
    }

    /** Search the currently accessible storage slots without checking equipment. */
    public int findBackpackItem(Predicate<ItemStack> predicate) {
        for (int slot = EQUIPMENT_SLOTS; slot < getAvailableMaxIndex(); slot++) {
            ItemStack stack = this.stacks[slot];
            if (stack != null && stack.stackSize > 0 && predicate.test(stack)) {
                return slot;
            }
        }
        return -1;
    }

    public int findItemOrRequest(Predicate<ItemStack> predicate) {
        return findItemOrRequest(predicate, -1);
    }

    // PORT: upstream ItemsUtil#findStackSlot for a maid's inventory.
    public int findItemOrRequest(Predicate<ItemStack> predicate, int maxCount) {
        return findOrRequest(predicate, maxCount, () -> findItem(predicate));
    }

    /** PORT: upstream EntityMaid#getAvailableInv preserves the caller's inventory order. */
    public int findItemOrRequest(Predicate<ItemStack> predicate, boolean handsFirst) {
        return findOrRequest(predicate, -1, () -> {
            if (handsFirst) {
                return findItem(predicate);
            }
            int slot = findBackpackItem(predicate);
            return slot >= 0 ? slot : findHand(predicate);
        });
    }

    public int findBackpackItemOrRequest(Predicate<ItemStack> predicate) {
        return findOrRequest(predicate, -1, () -> findBackpackItem(predicate));
    }

    private int findOrRequest(Predicate<ItemStack> predicate, int maxCount, IntSupplier search) {
        int slot = search.getAsInt();
        if (slot >= 0 || this.maid.worldObj.isRemote || this.requestingItem) {
            return slot;
        }
        MaidRequestItemEvent event = new MaidRequestItemEvent(this.maid, predicate, maxCount);
        this.requestingItem = true;
        try {
            MinecraftForge.EVENT_BUS.post(event);
        } finally {
            this.requestingItem = false;
        }
        return event.hasRequestedItem() ? search.getAsInt() : -1;
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        ItemStack stack = getStackInSlot(slot);
        if (stack == null) {
            return null;
        }
        ItemStack taken;
        if (stack.stackSize <= count) {
            taken = stack;
            this.stacks[slot] = null;
            updateEquipmentAttributes(slot, stack, null);
        } else {
            taken = stack.splitStack(count);
        }
        markDirty();
        postEquipEvent(slot);
        return taken;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        ItemStack stack = getStackInSlot(slot);
        this.stacks[slot] = null;
        updateEquipmentAttributes(slot, stack, null);
        postEquipEvent(slot);
        return stack;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        setSlotContents(slot, stack, true);
    }

    void loadSlotFromNBT(int slot, ItemStack stack) {
        setSlotContents(slot, stack, false);
    }

    private void setSlotContents(int slot, ItemStack stack, boolean notifyEquipment) {
        if (slot >= 0 && slot < SIZE) {
            ItemStack previous = this.stacks[slot];
            this.stacks[slot] = stack;
            if (stack != null && stack.stackSize > getInventoryStackLimit()) {
                stack.stackSize = getInventoryStackLimit();
            }
            updateEquipmentAttributes(slot, previous, stack);
            markDirty();
            if (notifyEquipment) {
                if (slot >= HEAD && slot <= FEET
                    && stack != null
                    && stack.stackSize > 0
                    && !ItemStack.areItemStacksEqual(previous, stack)) {
                    awardArmorAchievements(slot, stack);
                }
                postEquipEvent(slot);
            }
        }
    }

    private void updateEquipmentAttributes(int slot, ItemStack previous, ItemStack current) {
        if (this.maid.worldObj.isRemote || slot == OFF_HAND
            || slot >= EQUIPMENT_SLOTS
            || ItemStack.areItemStacksEqual(previous, current)) {
            return;
        }
        // Inventory changes take effect immediately. Vanilla's tick reapplies the same modifier UUIDs.
        var attributes = this.maid.getAttributeMap();
        if (previous != null) {
            attributes.removeAttributeModifiers(previous.getAttributeModifiers());
        }
        if (current != null) {
            attributes.applyAttributeModifiers(current.getAttributeModifiers());
        }
    }

    private void postEquipEvent(int slot) {
        if (slot >= MAIN_HAND && slot < EQUIPMENT_SLOTS && !this.maid.worldObj.isRemote) {
            MinecraftForge.EVENT_BUS.post(new MaidEquipEvent(this.maid, slot, this.stacks[slot]));
        }
    }

    // PORT: upstream EntityMaid#onEquipItem uses armor slots; Et Futurum supplies the 1.7.10 netherite set.
    private void awardArmorAchievements(int slot, ItemStack stack) {
        // The upstream callback skips spawn and save restoration before the first entity tick.
        if (this.maid.worldObj.isRemote || this.maid.ticksExisted == 0
            || !this.maid.isEntityAlive()
            || !isItemValidForSlot(slot, stack)
            || !(this.maid.getOwner() instanceof EntityPlayerMP owner)) {
            return;
        }
        MaidAchievements.ANY_EQUIPMENT.award(owner);
        if (stack.getItem() != GameRegistry.findItem("etfuturum", NETHERITE_ARMOR[slot - HEAD])) {
            return;
        }
        for (int armorSlot = HEAD; armorSlot <= FEET; armorSlot++) {
            ItemStack armor = this.stacks[armorSlot];
            if (armor == null || armor.stackSize <= 0
                || armor.getItem() != GameRegistry.findItem("etfuturum", NETHERITE_ARMOR[armorSlot - HEAD])) {
                return;
            }
        }
        MaidAchievements.ALL_NETHERITE_EQUIPMENT.award(owner);
    }

    @Override
    public String getInventoryName() {
        return "touhou_little_maid.maid_inventory";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public void markDirty() {
        // Entity NBT is written by the world save; there is no dirty flag to set.
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return this.maid.isEntityAlive() && player.getDistanceSqToEntity(this.maid) <= 64.0D;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    /**
     * Merges into the backpack area only (equipment slots stay manual) and
     * returns the remainder, or null when everything fit.
     */
    public ItemStack addItemStackToInventory(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            return null;
        }
        ItemStack remaining = stack.copy();
        if (GeneralConfig.containsItem(GeneralConfig.maidBackpackBlacklist, stack)) {
            return remaining;
        }
        for (int slot = EQUIPMENT_SLOTS; slot < getAvailableMaxIndex() && remaining.stackSize > 0; slot++) {
            ItemStack existing = this.stacks[slot];
            if (existing != null && canMerge(existing, remaining)) {
                int space = stackLimit(existing) - existing.stackSize;
                int moved = Math.min(space, remaining.stackSize);
                existing.stackSize += moved;
                remaining.stackSize -= moved;
                markDirty();
            }
        }
        for (int slot = EQUIPMENT_SLOTS; slot < getAvailableMaxIndex() && remaining.stackSize > 0; slot++) {
            if (this.stacks[slot] == null) {
                int moved = Math.min(remaining.stackSize, stackLimit(remaining));
                ItemStack copy = remaining.copy();
                copy.stackSize = moved;
                this.stacks[slot] = copy;
                remaining.stackSize -= moved;
                markDirty();
            }
        }
        return remaining.stackSize <= 0 ? null : remaining;
    }

    public boolean canInsert(ItemStack stack) {
        if (stack == null || GeneralConfig.containsItem(GeneralConfig.maidBackpackBlacklist, stack)) {
            return false;
        }
        for (int slot = EQUIPMENT_SLOTS; slot < getAvailableMaxIndex(); slot++) {
            ItemStack existing = this.stacks[slot];
            if (existing == null) {
                return true;
            }
            if (canMerge(existing, stack) && stackLimit(existing) - existing.stackSize > 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean canMerge(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getItemDamage() == b.getItemDamage()
            && ItemStack.areItemStackTagsEqual(a, b);
    }

    private int stackLimit(ItemStack stack) {
        return Math.min(getInventoryStackLimit(), stack.getMaxStackSize());
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        switch (slot) {
            case HEAD:
                return stack != null && stack.getItem() instanceof ItemArmor
                    && ((ItemArmor) stack.getItem()).armorType == 0;
            case CHEST:
                return stack != null && stack.getItem() instanceof ItemArmor
                    && ((ItemArmor) stack.getItem()).armorType == 1;
            case LEGS:
                return stack != null && stack.getItem() instanceof ItemArmor
                    && ((ItemArmor) stack.getItem()).armorType == 2;
            case FEET:
                return stack != null && stack.getItem() instanceof ItemArmor
                    && ((ItemArmor) stack.getItem()).armorType == 3;
            default:
                return slot >= 0 && slot < getAvailableMaxIndex()
                    && (slot < EQUIPMENT_SLOTS
                        || !GeneralConfig.containsItem(GeneralConfig.maidBackpackBlacklist, stack));
        }
    }
}
