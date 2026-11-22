package com.github.tartaricacid.touhoulittlemaid.event;

import net.minecraftforge.event.entity.player.PlayerDropsEvent;

import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;

// PORT: upstream CapabilityEvent — Forge 1.7.10 persists player NBT through cloning.
public class PowerEvent {

    @SubscribeEvent(receiveCanceled = true)
    public void onDeathDrops(PlayerDropsEvent event) {
        if (!event.entityPlayer.worldObj.isRemote && !event.entityPlayer.worldObj.getGameRules()
            .getGameRuleBooleanValue("keepInventory")) {
            PowerCapability.min(event.entityPlayer, GeneralConfig.playerDeathLossPowerPoint);
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        PowerCapability.sync(event.player);
    }

    @SubscribeEvent
    public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        PowerCapability.sync(event.player);
    }

    @SubscribeEvent
    public void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        PowerCapability.sync(event.player);
    }
}
