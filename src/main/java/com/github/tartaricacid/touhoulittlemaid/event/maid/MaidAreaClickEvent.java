package com.github.tartaricacid.touhoulittlemaid.event.maid;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.network.SyncMaidAreaMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream event/maid/MaidAreaClickEvent — use the owner interaction and send only to the requesting player.
public final class MaidAreaClickEvent {

    @SubscribeEvent
    public void onInteractMaid(InteractMaidEvent event) {
        ItemStack stack = event.getStack();
        if (stack == null || stack.getItem() != Items.compass || stack.stackSize <= 0) {
            return;
        }
        event.setCanceled(true);
        EntityMaid maid = event.getMaid();
        if (event.getPlayer() instanceof EntityPlayerMP player && maid.isEntityAlive()
            && maid.isOwnedBy(player)
            && maid.getScheduleDimension() == player.dimension) {
            SyncMaidAreaMessage snapshot = new SyncMaidAreaMessage(maid);
            if (snapshot.work != null) {
                CommonProxy.NETWORK.sendTo(snapshot, player);
            }
        }
    }
}
