package com.github.tartaricacid.touhoulittlemaid.entity.chatbubble;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.chatbubble.IMaidChatBubble;
import com.github.tartaricacid.touhoulittlemaid.client.resource.EmojiResources;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream EmojiChatBubbleData and EmojiChatBubbleRenderer — sync an image selection seed.
final class EmojiChatBubble implements IMaidChatBubble {

    static final String ID = TouhouLittleMaid.MOD_ID + ":emoji";

    @Override
    public String getId() {
        return ID;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getWidth(EntityMaid maid, String payload, FontRenderer font) {
        return EmojiResources.INSTANCE.get(payload)
            .width();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getHeight(EntityMaid maid, String payload, FontRenderer font) {
        return EmojiResources.INSTANCE.get(payload)
            .height();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void render(EntityMaid maid, String payload, FontRenderer font, int left, int top) {
        var emoji = EmojiResources.INSTANCE.get(payload);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            EmojiResources.INSTANCE.bind(emoji);
            Gui.func_146110_a(left, top, 0, 0, emoji.width(), emoji.height(), emoji.width(), emoji.height());
        } finally {
            GL11.glPopAttrib();
        }
    }
}
