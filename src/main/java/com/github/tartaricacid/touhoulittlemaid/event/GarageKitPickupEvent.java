package com.github.tartaricacid.touhoulittlemaid.event;

import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGarageKit;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;

// PORT: upstream pickup_garage_kit criterion — observe the completed 1.7.10 item pickup.
public final class GarageKitPickupEvent {

    @SubscribeEvent
    public void onPickup(PlayerEvent.ItemPickupEvent event) {
        if (event.pickedUp.getEntityItem()
            .getItem() instanceof ItemGarageKit) {
            MaidAchievements.PICKUP_GARAGE_KIT.award(event.player);
        }
    }
}
