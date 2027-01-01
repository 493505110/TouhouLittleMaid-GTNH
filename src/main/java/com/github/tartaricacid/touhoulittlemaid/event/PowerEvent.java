package com.github.tartaricacid.touhoulittlemaid.event;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.event.entity.player.PlayerDropsEvent;

import com.github.tartaricacid.touhoulittlemaid.capability.MaidNumCapability;
import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.item.PlayerItemCooldowns;
import com.github.tartaricacid.touhoulittlemaid.network.SyncMaidCountMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

// PORT: upstream CapabilityEvent — Forge 1.7.10 persists player NBT through cloning.
public class PowerEvent {

    // PORT: upstream CapabilityEvent. Include live server limit changes even when the count is unchanged.
    private final Map<EntityPlayerMP, Snapshot> sent = new WeakHashMap<>();

    private record Snapshot(int count, int limit, int dimension) {}

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        PlayerItemCooldowns.expire(event.player);
        if (!(event.player instanceof EntityPlayerMP player) || player.playerNetServerHandler == null) return;
        int count = MaidNumCapability.get(player);
        int limit = GeneralConfig.ownerMaxMaidNum;
        Snapshot last = sent.get(player);
        if (last != null && last.count == count && last.limit == limit && last.dimension == player.dimension) return;
        CommonProxy.NETWORK.sendTo(new SyncMaidCountMessage(count, limit), player);
        sent.put(player, new Snapshot(count, limit, player.dimension));
    }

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
