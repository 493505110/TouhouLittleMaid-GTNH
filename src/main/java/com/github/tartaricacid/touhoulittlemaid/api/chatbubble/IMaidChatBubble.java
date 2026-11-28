package com.github.tartaricacid.touhoulittlemaid.api.chatbubble;

import net.minecraft.client.gui.FontRenderer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Client presentation for a registered maid chat-bubble payload type. */
public interface IMaidChatBubble {

    /** Stable namespaced id, for example {@code examplemod:status}. */
    String getId();

    @SideOnly(Side.CLIENT)
    int getWidth(EntityMaid maid, String payload, FontRenderer font);

    @SideOnly(Side.CLIENT)
    int getHeight(EntityMaid maid, String payload, FontRenderer font);

    /** Draw the payload inside the standard chat-bubble frame. */
    @SideOnly(Side.CLIENT)
    void render(EntityMaid maid, String payload, FontRenderer font, int left, int top);
}
