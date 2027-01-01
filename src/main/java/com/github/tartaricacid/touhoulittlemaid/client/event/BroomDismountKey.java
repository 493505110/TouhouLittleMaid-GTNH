package com.github.tartaricacid.touhoulittlemaid.client.event;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.network.BroomDismountMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

// PORT: upstream client/input/DismountBroomKey — use the configurable 1.7.10 key binding and FML input event.
public final class BroomDismountKey {

    private static final KeyBinding DISMOUNT_KEY = new KeyBinding(
        "key.touhou_little_maid.dismount.desc",
        Keyboard.KEY_C,
        "key.categories.touhou_little_maid");

    private EntityBroom previousMount;

    // PORT: upstream ClientPacketListenerMixin — replace vanilla's sneak hint after the attach packet.
    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft client = Minecraft.getMinecraft();
        EntityBroom mount = client.thePlayer != null && client.thePlayer.ridingEntity instanceof EntityBroom broom
            ? broom
            : null;
        if (mount != null && mount != previousMount && DISMOUNT_KEY.getKeyCode() != Keyboard.KEY_NONE) {
            client.ingameGUI.func_110326_a(
                I18n.format("mount.onboard", GameSettings.getKeyDisplayString(DISMOUNT_KEY.getKeyCode())),
                false);
        }
        previousMount = mount;
    }

    public static void register() {
        ClientRegistry.registerKeyBinding(DISMOUNT_KEY);
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        handleInput(Keyboard.getEventKey(), Keyboard.getEventKeyState());
    }

    @SubscribeEvent
    public void onMouseInput(InputEvent.MouseInputEvent event) {
        if (Mouse.getEventButton() >= 0) {
            handleInput(Mouse.getEventButton() - 100, Mouse.getEventButtonState());
        }
    }

    private void handleInput(int key, boolean pressed) {
        if (key == Keyboard.KEY_NONE || key != DISMOUNT_KEY.getKeyCode()
            || Keyboard.isKeyDown(Keyboard.KEY_LSHIFT)
            || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT)
            || Keyboard.isKeyDown(Keyboard.KEY_LCONTROL)
            || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL)
            || Keyboard.isKeyDown(Keyboard.KEY_LMENU)
            || Keyboard.isKeyDown(Keyboard.KEY_RMENU)) {
            return;
        }
        DISMOUNT_KEY.isPressed(); // Consume the press count; dismount is sent on release.
        if (pressed) {
            return;
        }
        Minecraft client = Minecraft.getMinecraft();
        EntityPlayer player = client.thePlayer;
        if (client.currentScreen == null && client.inGameHasFocus
            && Display.isActive()
            && Mouse.isGrabbed()
            && player != null
            && player.isEntityAlive()
            && player.ridingEntity instanceof EntityBroom broom
            && !broom.isDead) {
            CommonProxy.NETWORK.sendToServer(new BroomDismountMessage());
        }
    }
}
