package com.github.tartaricacid.touhoulittlemaid.event;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.item.ItemSmartSlab;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;

// PORT: upstream EnterServerEvent uses advancement loot rewards; 1.7.10 records grants in Forge's persisted player NBT.
public final class GiveGuideBookEvent {

    private static final String RECEIVED_BOOK = "TouhouLittleMaidReceivedGuideBook";
    private static final String RECEIVED_SLAB = "TouhouLittleMaidReceivedSmartSlab";

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP player)) {
            return;
        }
        NBTTagCompound data = player.getEntityData();
        NBTTagCompound persisted = data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
        if (GeneralConfig.giveSmartSlab && !persisted.getBoolean(RECEIVED_SLAB) && giveSmartSlab(player)) {
            persisted.setBoolean(RECEIVED_SLAB, true);
            data.setTag(EntityPlayer.PERSISTED_NBT_TAG, persisted);
        }
        if (!GeneralConfig.givePatchouliBook || persisted.getBoolean(RECEIVED_BOOK)) {
            return;
        }
        if (!player.inventory.hasItem(ModItems.MEMORIZABLE_GENSOKYO)) {
            player.inventory.addItemStackToInventory(new ItemStack(ModItems.MEMORIZABLE_GENSOKYO));
        }
        // Creative-mode inventories can consume a stack and report success even when full.
        if (player.inventory.hasItem(ModItems.MEMORIZABLE_GENSOKYO)) {
            persisted.setBoolean(RECEIVED_BOOK, true);
            data.setTag(EntityPlayer.PERSISTED_NBT_TAG, persisted);
        }
    }

    private static boolean giveSmartSlab(EntityPlayerMP player) {
        ItemStack stack = new ItemStack(ModItems.SMART_SLAB_INIT);
        ItemSmartSlab.setInitMaidOwner(
            stack,
            player.getUniqueID()
                .toString());
        int slot = player.inventory.getFirstEmptyStack();
        if (slot >= 0) {
            player.inventory.setInventorySlotContents(slot, stack);
            return true;
        }
        EntityItem drop = new EntityItem(player.worldObj, player.posX, player.posY, player.posZ, stack);
        drop.func_145797_a(player.getCommandSenderName());
        return player.worldObj.spawnEntityInWorld(drop);
    }
}
