package com.github.tartaricacid.touhoulittlemaid.gui.widget;

import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** PORT: upstream {@code MaidSideTabButton}; draw a 16px icon inside the 26x24 side tab. */
@SideOnly(Side.CLIENT)
public final class MaidSideTabButton extends GuiButton implements ITooltipButton {

    private static final int SPACING = 25;
    private static final int TOP = 107;
    private final ResourceLocation texture;
    private final int tabIndex;
    private final Runnable onPress;
    private List<String> tooltip = Collections.emptyList();

    public MaidSideTabButton(int id, int x, int y, int tabIndex, ResourceLocation texture, Runnable onPress) {
        super(id, x, y, 26, 24, "");
        this.tabIndex = tabIndex;
        this.texture = texture;
        this.onPress = onPress;
    }

    public MaidSideTabButton tooltip(List<String> lines) {
        this.tooltip = lines;
        return this;
    }

    @Override
    public List<String> getTooltip() {
        return this.tooltip;
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        if (!this.visible) {
            return;
        }
        mc.getTextureManager()
            .bindTexture(this.texture);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        int textureTop = TOP + this.tabIndex * SPACING;
        if (!this.enabled) {
            drawTexturedModalRect(this.xPosition + 2, this.yPosition, 209, textureTop, this.width, this.height);
        }
        drawTexturedModalRect(this.xPosition + 6, this.yPosition + 4, 193, textureTop + 4, 16, 16);
    }

    @Override
    public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
        if (super.mousePressed(mc, mouseX, mouseY)) {
            if (this.onPress != null) {
                this.onPress.run();
            }
            return true;
        }
        return false;
    }
}
