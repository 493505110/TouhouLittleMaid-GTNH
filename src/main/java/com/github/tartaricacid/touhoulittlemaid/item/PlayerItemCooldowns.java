package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraftforge.common.util.FakePlayer;

import com.github.tartaricacid.touhoulittlemaid.network.ItemCooldownMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

// MIT. PORT: 1.7.10 lacks ItemCooldowns. Keep predictions separate from the integrated server.
public final class PlayerItemCooldowns {

    private static final Map<EntityPlayer, Map<Item, Timer>> CLIENT = new WeakHashMap<>();
    private static final Map<EntityPlayer, Map<Item, Timer>> SERVER = new WeakHashMap<>();

    private record Timer(int start, int duration) {

        int remaining(EntityPlayer player) {
            int elapsed = now(player) - start;
            return elapsed < 0 ? 0 : Math.max(0, duration - elapsed);
        }
    }

    private PlayerItemCooldowns() {}

    private static int now(EntityPlayer player) {
        // Forge fake players may never receive an entity tick.
        return player instanceof FakePlayer ? (int) player.worldObj.getTotalWorldTime() : player.ticksExisted;
    }

    private static Map<EntityPlayer, Map<Item, Timer>> timers(EntityPlayer player) {
        return player.worldObj.isRemote ? CLIENT : SERVER;
    }

    public static float fraction(EntityPlayer player, Item item) {
        Map<Item, Timer> items = timers(player).get(player);
        Timer timer = items == null ? null : items.get(item);
        return timer == null ? 0 : (float) timer.remaining(player) / timer.duration;
    }

    public static boolean active(EntityPlayer player, Item item) {
        return fraction(player, item) > 0;
    }

    public static void start(EntityPlayer player, Item item, int ticks) {
        if (ticks <= 0) {
            Map<Item, Timer> items = timers(player).get(player);
            if (items != null) items.remove(item);
        } else {
            timers(player).computeIfAbsent(player, ignored -> new IdentityHashMap<>())
                .put(item, new Timer(now(player), ticks));
        }
        sync(player, item, ticks);
    }

    public static void expire(EntityPlayer player) {
        Map<Item, Timer> items = timers(player).get(player);
        if (items == null) return;
        items.entrySet()
            .removeIf(entry -> {
                if (entry.getValue()
                    .remaining(player) > 0) return false;
                sync(player, entry.getKey(), 0);
                return true;
            });
        if (items.isEmpty()) timers(player).remove(player);
    }

    private static void sync(EntityPlayer player, Item item, int ticks) {
        if (player instanceof EntityPlayerMP target && !(target instanceof FakePlayer)
            && target.playerNetServerHandler != null) {
            CommonProxy.NETWORK.sendTo(new ItemCooldownMessage(Item.getIdFromItem(item), ticks), target);
        }
    }
}
