package com.github.tartaricacid.touhoulittlemaid.client.event;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.network.BroomInventoryMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;

// PORT: upstream EntityBroom#openCustomInventoryScreen — 1.7.10 only routes the inventory key to horses.
public final class BroomInventoryKey {

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        checkInventoryKey();
    }

    @SubscribeEvent
    public void onMouseInput(InputEvent.MouseInputEvent event) {
        checkInventoryKey();
    }

    private void checkInventoryKey() {
        Minecraft client = Minecraft.getMinecraft();
        EntityPlayer player = client.thePlayer;
        // FML fires these events after queuing the press and before vanilla consumes it.
        if (client.currentScreen == null && player != null
            && player.isEntityAlive()
            && player.ridingEntity instanceof EntityBroom broom
            && !broom.isDead
            && client.gameSettings.keyBindInventory.isPressed()) {
            CommonProxy.NETWORK.sendToServer(new BroomInventoryMessage(broom.getEntityId()));
        }
    }
}
