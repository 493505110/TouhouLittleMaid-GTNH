package com.github.tartaricacid.touhoulittlemaid.client.event;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;

import org.lwjgl.input.Keyboard;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.network.BroomDismountMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;

// PORT: upstream client/input/DismountBroomKey — use the configurable 1.7.10 key binding and FML input event.
public final class BroomDismountKey {

    private static final KeyBinding DISMOUNT_KEY = new KeyBinding(
        "key.touhou_little_maid.dismount.desc",
        Keyboard.KEY_C,
        "key.categories.touhou_little_maid");

    public static void register() {
        ClientRegistry.registerKeyBinding(DISMOUNT_KEY);
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        if (Keyboard.getEventKey() != DISMOUNT_KEY.getKeyCode()) {
            return;
        }
        DISMOUNT_KEY.isPressed(); // Consume the press count; dismount is sent on release.
        if (Keyboard.getEventKeyState()) {
            return;
        }
        Minecraft client = Minecraft.getMinecraft();
        EntityPlayer player = client.thePlayer;
        if (client.currentScreen == null && player != null
            && player.isEntityAlive()
            && player.ridingEntity instanceof EntityBroom broom
            && !broom.isDead) {
            CommonProxy.NETWORK.sendToServer(new BroomDismountMessage());
        }
    }
}
