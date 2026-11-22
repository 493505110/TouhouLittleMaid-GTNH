package com.github.tartaricacid.touhoulittlemaid.client.event;

import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGohei;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream ShowPowerEvent uses the 1.7.10 hotbar render event.
public class ShowPowerEvent {

    private final ItemStack icon = new ItemStack(ModItems.POWER_POINT);
    private final RenderItem renderer = new RenderItem();

    @SubscribeEvent
    public void renderPower(RenderGameOverlayEvent.Post event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.type != RenderGameOverlayEvent.ElementType.HOTBAR || mc.thePlayer == null
            || !ItemGohei.isGohei(mc.thePlayer.getHeldItem())) {
            return;
        }
        RenderHelper.enableGUIStandardItemLighting();
        renderer.renderItemAndEffectIntoGUI(mc.fontRenderer, mc.getTextureManager(), icon, 5, 5);
        RenderHelper.disableStandardItemLighting();
        String power = String
            .format(Locale.ROOT, "%s×%.2f", EnumChatFormatting.BOLD, PowerCapability.get(mc.thePlayer));
        mc.fontRenderer.drawStringWithShadow(power, 20, 10, 0xFFFFFF);
    }
}
