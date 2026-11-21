package com.github.tartaricacid.touhoulittlemaid.gui.widget;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** PORT: upstream {@code client/gui/widget/button/MaidTabButton}. */
@SideOnly(Side.CLIENT)
public class MaidTabButton extends GuiButton implements ITooltipButton {

    private final ResourceLocation texture;
    private final int u;
    private final Runnable onPress;
    private final List<String> tooltip;

    public MaidTabButton(int id, int x, int y, int u, String key, ResourceLocation texture, Runnable onPress) {
        super(id, x, y, 24, 26, "");
        this.u = u;
        this.texture = texture;
        this.onPress = onPress;
        this.tooltip = Arrays.asList(
            StatCollector.translateToLocal("gui.touhou_little_maid.button." + key),
            StatCollector.translateToLocal("gui.touhou_little_maid.button." + key + ".desc"));
    }

    @Override
    public List<String> getTooltip() {
        // Upstream only shows the tooltip while the tab is clickable.
        return this.enabled ? this.tooltip : Collections.<String>emptyList();
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        if (!this.visible) {
            return;
        }
        mc.getTextureManager()
            .bindTexture(this.texture);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        // Non-current tabs draw the raised background cell.
        if (!this.enabled) {
            drawTexturedModalRect(this.xPosition, this.yPosition, this.u, 21, this.width, this.height);
        }
        drawTexturedModalRect(this.xPosition + 4, this.yPosition + 6, this.u, 47, 16, 16);
    }

    @Override
    public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
        if (!this.visible || !this.enabled) {
            return false;
        }
        if (mouseX >= this.xPosition && mouseY >= this.yPosition
            && mouseX < this.xPosition + this.width
            && mouseY < this.yPosition + this.height) {
            if (this.onPress != null) {
                this.onPress.run();
            }
            return true;
        }
        return false;
    }
}
