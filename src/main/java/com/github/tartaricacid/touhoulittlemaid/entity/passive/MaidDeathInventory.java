package com.github.tartaricacid.touhoulittlemaid.entity.passive;

import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTombstoneEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;

/** MIT. PORT: upstream entity/passive/EntityMaid.java — 1.7.10 tombstone collection and drop fallback. */
final class MaidDeathInventory {

    private MaidDeathInventory() {}

    static void drop(EntityMaid maid) {
        String ownerId = maid.func_152113_b();
        if (maid.isTamed() && ownerId != null && !ownerId.isEmpty()) {
            // PORT: upstream collects the maid inventory, backpack and film
            // in an EntityTombstone, including when the owner is offline.
            // Forge 1.7.10 starts at Y=0; keep the tombstone above the bedrock layer and below the world ceiling.
            double tombstoneY = Math.max(5.0D, Math.min(maid.worldObj.getActualHeight(), maid.posY));
            EntityTombstone tombstone = new EntityTombstone(maid.worldObj, ownerId, maid.posX, tombstoneY, maid.posZ);
            tombstone.setMaidName(maid.getCommandSenderName());
            for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
                ItemStack stack = maid.getMaidInventory()
                    .getStackInSlot(slot);
                if (stack != null) {
                    tombstone.insertItem(stack);
                    maid.getMaidInventory()
                        .setInventorySlotContents(slot, null);
                }
            }
            maid.collectRememberedHandItems(tombstone::insertItem);
            collectBaubles(maid, tombstone::insertItem);
            maid.removeBackpackOnDeath(tombstone, tombstone::insertItem);
            tombstone.insertItem(ItemFilm.maidToFilm(maid));
            if (MinecraftForge.EVENT_BUS.post(new MaidTombstoneEvent(maid, tombstone))) {
                return;
            }
            if (!maid.worldObj.spawnEntityInWorld(tombstone)) {
                // An earlier EntityJoinWorldEvent listener may already have indexed the rejected entity.
                tombstone.setDead();
                for (ItemStack stack : tombstone.getItems()) {
                    if (stack != null) {
                        maid.entityDropItem(stack, 0.0F);
                    }
                }
            }
        } else {
            for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
                // Transfer ownership before spawning: a home-meal goal can still hold the same stack references.
                ItemStack stack = maid.getMaidInventory()
                    .getStackInSlotOnClosing(slot);
                if (stack != null) {
                    maid.entityDropItem(stack, 0.0F);
                }
            }
            maid.collectRememberedHandItems(stack -> maid.entityDropItem(stack, 0.0F));
            collectBaubles(maid, stack -> maid.entityDropItem(stack, 0.0F));
            // Extension inventories use the same collection hook when no physical grave is created.
            EntityTombstone collected = new EntityTombstone(maid.worldObj, "", maid.posX, maid.posY, maid.posZ);
            maid.removeBackpackOnDeath(collected, stack -> maid.entityDropItem(stack, 0.0F));
            for (ItemStack stack : collected.getItems()) {
                if (stack != null) maid.entityDropItem(stack, 0.0F);
            }
            maid.entityDropItem(ItemFilm.maidToFilm(maid), 0.0F);
        }
    }

    private static void collectBaubles(EntityMaid maid, java.util.function.Consumer<ItemStack> collect) {
        for (int slot = 0; slot < maid.getBaubleInventory()
            .getSizeInventory(); slot++) {
            ItemStack stack = maid.getBaubleInventory()
                .getStackInSlotOnClosing(slot);
            if (stack != null) {
                collect.accept(stack);
            }
        }
    }

}
