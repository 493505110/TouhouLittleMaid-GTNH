package com.github.tartaricacid.touhoulittlemaid.geckolib3.handler;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.resource.AnimationLibrary;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.resource.ItemDisplayLibrary;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.resource.ModelLibrary;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;

public class PlayerLoginHandler {

    @SubscribeEvent
    public void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        ModelLibrary.instance.syncPlayer(event.player);
        AnimationLibrary.instance.syncPlayer(event.player);
        ItemDisplayLibrary.instance.syncPlayer(event.player);
    }
}
