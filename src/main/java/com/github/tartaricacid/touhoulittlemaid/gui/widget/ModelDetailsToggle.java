package com.github.tartaricacid.touhoulittlemaid.gui.widget;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. PORT: upstream ModelDetailsButton — stateful skin_detail atlas row. */
@SideOnly(Side.CLIENT)
public final class ModelDetailsToggle extends GuiButton {

    private final boolean active;

    public ModelDetailsToggle(int id, int x, int y, String key, boolean active) {
        super(
            id,
            x,
            y,
            128,
            12,
            StatCollector
                .translateToLocal(key.startsWith("gui.") ? key : "gui.touhou_little_maid.skin_details." + key));
        this.active = active;
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        if (!this.visible) return;
        boolean hovered = mouseX >= this.xPosition && mouseY >= this.yPosition
            && mouseX < this.xPosition + this.width
            && mouseY < this.yPosition + this.height;
        mc.getTextureManager()
            .bindTexture(ModelDetailsFrame.TEXTURE);
        GL11.glColor4f(1, 1, 1, 1);
        drawTexturedModalRect(this.xPosition, this.yPosition, this.active ? 128 : 0, hovered ? 12 : 0, 128, 12);
        mc.fontRenderer.drawString(this.displayString, this.xPosition + 14, this.yPosition + 2, 0xFFFFFF);
    }
}
