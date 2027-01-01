package com.github.tartaricacid.touhoulittlemaid.gui.widget;

import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code ImageButton}. Blits a textured rectangle and adds
 * {@code vOffset} to the V coordinate while hovered, which is how upstream
 * draws its pressed variants.
 */
@SideOnly(Side.CLIENT)
public class TextureButton extends GuiButton implements ITooltipButton {

    private final ResourceLocation texture;
    private final int u;
    private final int v;
    private final int vOffset;
    private final Runnable onPress;
    private List<String> tooltip = Collections.emptyList();

    public TextureButton(int id, int x, int y, int width, int height, int u, int v, int vOffset,
        ResourceLocation texture, Runnable onPress) {
        super(id, x, y, width, height, "");
        this.texture = texture;
        this.u = u;
        this.v = v;
        this.vOffset = vOffset;
        this.onPress = onPress;
    }

    public TextureButton tooltip(List<String> lines) {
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
        float brightness = this.enabled ? 1.0F : 0.55F;
        GL11.glColor4f(brightness, brightness, brightness, 1.0F);
        int textureV = this.v;
        if (this.enabled && isMouseOver(mouseX, mouseY) && this.vOffset != 0) {
            textureV += this.vOffset;
        }
        drawTexturedModalRect(this.xPosition, this.yPosition, this.u, textureV, this.width, this.height);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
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

    protected final boolean isMouseOver(int mouseX, int mouseY) {
        return mouseX >= this.xPosition && mouseY >= this.yPosition
            && mouseX < this.xPosition + this.width
            && mouseY < this.yPosition + this.height;
    }
}
