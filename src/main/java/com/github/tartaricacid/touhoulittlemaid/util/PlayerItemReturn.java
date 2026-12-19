package com.github.tartaricacid.touhoulittlemaid.util;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

// PORT: Forge ItemHandlerHelper.giveItemToPlayer — creative InventoryPlayer discards overflow in 1.7.10.
public final class PlayerItemReturn {

    private PlayerItemReturn() {}

    /** Merge before filling empty slots. Leave only the undelivered quantity in stack. */
    public static void insert(ItemStack[] inventory, int limit, ItemStack stack) {
        for (ItemStack existing : inventory) {
            if (stack.stackSize <= 0) return;
            if (existing == null || existing.getItem() != stack.getItem()
                || !existing.isStackable()
                || (existing.getHasSubtypes() && existing.getItemDamage() != stack.getItemDamage())
                || !ItemStack.areItemStackTagsEqual(existing, stack)) {
                continue;
            }
            int space = Math.min(existing.getMaxStackSize(), limit) - existing.stackSize;
            if (space > 0) {
                int move = Math.min(space, stack.stackSize);
                existing.stackSize += move;
                existing.animationsToGo = 5;
                stack.stackSize -= move;
            }
        }
        for (int i = 0; i < inventory.length && stack.stackSize > 0; i++) {
            if (inventory[i] == null) {
                int move = Math.min(stack.stackSize, Math.min(stack.getMaxStackSize(), limit));
                if (move <= 0) return;
                inventory[i] = stack.splitStack(move);
                inventory[i].animationsToGo = 5;
            }
        }
    }

    public static void insert(EntityPlayer player, ItemStack stack) {
        insert(player.inventory.mainInventory, player.inventory.getInventoryStackLimit(), stack);
    }

    /** On rejection the caller still owns the remainder, even if a toss listener modified the drop. */
    public static boolean giveOrDrop(EntityPlayer player, ItemStack stack) {
        insert(player, stack);
        if (stack.stackSize <= 0) return true;
        EntityItem drop = player.dropPlayerItemWithRandomChoice(stack.copy(), false);
        return drop != null && !drop.isDead && player.worldObj.loadedEntityList.contains(drop);
    }
}
