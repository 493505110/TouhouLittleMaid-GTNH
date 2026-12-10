package com.github.tartaricacid.touhoulittlemaid.entity.passive;

import java.util.function.Consumer;
import java.util.function.Predicate;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemShears;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;

/** MIT. PORT: upstream event/maid/HandleBackpackEvent — per-maid equipment and item cooldowns. */
final class MaidBackpackInteraction {

    private static final int BACKPACK_COOLDOWN_TICKS = 20;
    private static final String BACKPACK_ITEM_READY = "TLMBackpackItemReady";
    private static final String BACKPACK_SHEARS_READY_PREFIX = "TLMBackpackShearsReady.";
    private final EntityMaid maid;
    private int delay;

    MaidBackpackInteraction(EntityMaid maid) {
        this.maid = maid;
    }

    void tick() {
        if (delay > 0) --delay;
    }

    // PORT: upstream event/maid/HandleBackpackEvent — 1.7.10 has no player item cooldown tracker.
    boolean interact(EntityPlayer player) {
        ItemStack held = player.getHeldItem();
        if (held == null || held.stackSize <= 0 || this.delay > 0) {
            return false;
        }
        IMaidBackpack empty = BackpackManager.getEmptyBackpack();
        IMaidBackpack current = maid.getMaidBackpackType();
        boolean shears = held.getItem() instanceof ItemShears;
        IMaidBackpack replacement = shears ? empty : BackpackManager.find(held);
        NBTTagCompound cooldowns = player.getEntityData();
        long now = maid.worldObj.getTotalWorldTime();
        String cooldown = shears ? BACKPACK_SHEARS_READY_PREFIX + Item.itemRegistry.getNameForObject(held.getItem())
            : BACKPACK_ITEM_READY;
        if (replacement == null || replacement == current
            || (!shears && replacement == empty)
            || now < cooldowns.getLong(cooldown)) {
            return false;
        }
        this.delay = BACKPACK_COOLDOWN_TICKS;
        int firstOverflow = Math.max(MaidInventory.EQUIPMENT_SLOTS, replacement.getAvailableMaxContainerIndex());
        if (!collectBackpackSlots(maid.getMaidInventory(), firstOverflow, stack -> dropBackpackItem(maid, stack, 0.0F))
            || !removeBackpack(
                held,
                player,
                null,
                stack -> giveToPlayer(player, stack),
                backpack -> backpack.onTakeOff(held, player, maid))) {
            this.delay = 0;
            return true;
        }
        cooldowns.setLong(cooldown, now + BACKPACK_COOLDOWN_TICKS);
        if (shears) {
            held.damageItem(1, player);
        } else {
            equipBackpack(player, held, replacement);
        }
        maid.playSound("mob.horse.leather", 0.5F, 1.0F);
        return true;
    }

    private void equipBackpack(EntityPlayer player, ItemStack held, IMaidBackpack backpack) {
        ItemStack equipped = held.copy();
        equipped.stackSize = 1;
        maid.setMaidBackpackId(backpack.getId());
        if ("tank_backpack".equals(backpack.getId())) {
            maid.getBackpackTank()
                .readFromItem(held);
            maid.syncBackpackFluid();
        }
        --held.stackSize;
        if (player.capabilities.isCreativeMode) {
            // Replacing the stack prevents EntityPlayer.interactWith from restoring its creative count.
            player.inventory
                .setInventorySlotContents(player.inventory.currentItem, held.stackSize == 0 ? null : held.copy());
        } else if (held.stackSize == 0) {
            player.destroyCurrentEquippedItem();
        }
        backpack.onPutOn(equipped, player, maid);
        MaidAchievements.MAID_BACKPACK.award(player);
    }

    void remove(EntityTombstone tombstone, Consumer<ItemStack> collect) {
        removeBackpack(null, null, tombstone, stack -> {
            collect.accept(stack);
            return true;
        }, backpack -> {});
    }

    private boolean removeBackpack(ItemStack replacement, EntityPlayer player, EntityTombstone tombstone,
        Predicate<ItemStack> collect, Consumer<IMaidBackpack> onTakeOff) {
        IMaidBackpack current = maid.getMaidBackpackType();
        if (current == null) {
            return true;
        }
        ItemStack bag = current.getTakeOffItemStack(replacement, player, maid);
        if (bag != null) {
            bag = bag.copy();
        }
        IInventory extraSlots = switch (current.getId()) {
            case "furnace_backpack" -> maid.getBackpackFurnace();
            case "tank_backpack" -> maid.getBackpackTank();
            default -> null;
        };
        if (extraSlots != null && player != null) {
            // PORT: upstream FurnaceBackpack/TankBackpack#onTakeOff — their built-in slots
            // drop at the maid after returning the body backpack; they are not player cargo.
            if (bag != null && extraSlots == maid.getBackpackTank()) {
                maid.getBackpackTank()
                    .writeToItem(bag);
            }
            if (bag != null && bag.stackSize > 0 && !collect.test(bag)) {
                return false;
            }
            if (tombstone != null) {
                current.onSpawnTombstone(maid, tombstone);
            }
            onTakeOff.accept(current);
            dropDedicatedSlots(extraSlots);
            resetDedicatedBackpack(extraSlots);
            maid.setMaidBackpackId("");
            return true;
        }
        if (extraSlots != null && !collectBackpackSlots(extraSlots, 0, collect)) {
            return false;
        }
        if (bag != null && extraSlots == maid.getBackpackTank()) {
            maid.getBackpackTank()
                .writeToItem(bag);
        }
        if (bag != null && bag.stackSize > 0 && !collect.test(bag)) {
            return false;
        }
        if (tombstone != null) {
            current.onSpawnTombstone(maid, tombstone);
        }
        onTakeOff.accept(current);
        resetDedicatedBackpack(extraSlots);
        maid.setMaidBackpackId("");
        return true;
    }

    private void dropDedicatedSlots(IInventory inventory) {
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlotOnClosing(slot);
            if (stack != null) {
                maid.entityDropItem(stack, 0.0F);
            }
        }
    }

    private void resetDedicatedBackpack(IInventory extraSlots) {
        if (extraSlots == maid.getBackpackFurnace()) {
            maid.getBackpackFurnace()
                .resetProgress();
        } else if (extraSlots == maid.getBackpackTank()) {
            maid.getBackpackTank()
                .clearFluid();
            maid.syncBackpackFluid();
        }
    }

    private static boolean collectBackpackSlots(IInventory inventory, int first, Predicate<ItemStack> collect) {
        for (int slot = first; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null) {
                if (stack.stackSize > 0 && !collect.test(stack)) {
                    return false;
                }
                inventory.setInventorySlotContents(slot, null);
            }
        }
        return true;
    }

    private static boolean giveToPlayer(EntityPlayer player, ItemStack stack) {
        // A removal stack is a snapshot of the still-equipped backpack. Partial insertion
        // followed by a cancelled drop would leave both those items and the original data.
        // Check the vanilla insertion capacity before changing the player's inventory.
        if (canFitReturn(player, stack)) {
            player.inventory.addItemStackToInventory(stack);
        }
        return stack.stackSize <= 0 || dropBackpackItem(player, stack, 0.5F);
    }

    private static boolean canFitReturn(EntityPlayer player, ItemStack stack) {
        if (stack.isItemDamaged() || stack.getMaxStackSize() == 1) {
            return player.inventory.getFirstEmptyStack() >= 0;
        }
        int remaining = stack.stackSize;
        for (ItemStack slot : player.inventory.mainInventory) {
            int limit = Math.min(stack.getMaxStackSize(), player.inventory.getInventoryStackLimit());
            if (slot == null) {
                remaining -= limit;
            } else if (slot.getItem() == stack.getItem() && slot.isStackable()
                && (!slot.getHasSubtypes() || slot.getItemDamage() == stack.getItemDamage())
                && ItemStack.areItemStackTagsEqual(slot, stack)) {
                    remaining -= Math.max(0, Math.min(slot.getMaxStackSize(), limit) - slot.stackSize);
                }
            if (remaining <= 0) return true;
        }
        return false;
    }

    private static boolean dropBackpackItem(Entity source, ItemStack stack, float offsetY) {
        EntityItem drop = new EntityItem(
            source.worldObj,
            source.posX,
            source.posY + offsetY,
            source.posZ,
            stack.copy());
        drop.delayBeforeCanPickup = 10;
        return source.worldObj.spawnEntityInWorld(drop);
    }

}
