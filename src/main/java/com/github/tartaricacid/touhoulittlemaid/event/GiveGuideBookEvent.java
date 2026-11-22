package com.github.tartaricacid.touhoulittlemaid.event;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;

// PORT: upstream EnterServerEvent / GivePatchouliBookConfigTrigger — use Forge's persisted player NBT.
public final class GiveGuideBookEvent {

    private static final String RECEIVED = "TouhouLittleMaidReceivedGuideBook";

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP player) || !GeneralConfig.givePatchouliBook) {
            return;
        }
        NBTTagCompound data = player.getEntityData();
        NBTTagCompound persisted = data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
        if (persisted.getBoolean(RECEIVED)) {
            return;
        }
        if (!player.inventory.hasItem(ModItems.MEMORIZABLE_GENSOKYO)) {
            player.inventory.addItemStackToInventory(new ItemStack(ModItems.MEMORIZABLE_GENSOKYO));
        }
        // Creative-mode inventories can consume a stack and report success even when full.
        if (player.inventory.hasItem(ModItems.MEMORIZABLE_GENSOKYO)) {
            persisted.setBoolean(RECEIVED, true);
            data.setTag(EntityPlayer.PERSISTED_NBT_TAG, persisted);
        }
    }
}
