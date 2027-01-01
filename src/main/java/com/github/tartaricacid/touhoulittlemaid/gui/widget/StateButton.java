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
 * PORT: upstream {@code StateSwitchingButton}. The widget is 20x20 but the
 * texture cell is 21x21. Upstream {@code initTextureValues(u, v,
 * pressedUOffset, hoverVOffset, tex)} shifts U when triggered and V when
 * hovered — never the other way round.
 */
@SideOnly(Side.CLIENT)
public class StateButton extends GuiButton implements ITooltipButton {

    private final ResourceLocation texture;
    private final int u;
    private final int v;
    private boolean stateTriggered;
    private final Runnable onToggle;
    private List<String> tooltip = Collections.emptyList();

    public StateButton(int id, int x, int y, int u, int v, boolean stateTriggered, ResourceLocation texture,
        Runnable onToggle) {
        super(id, x, y, 20, 20, "");
        this.u = u;
        this.v = v;
        this.stateTriggered = stateTriggered;
        this.texture = texture;
        this.onToggle = onToggle;
    }

    public StateButton tooltip(List<String> lines) {
        this.tooltip = lines;
        return this;
    }

    public boolean isStateTriggered() {
        return this.stateTriggered;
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
        // Triggered -> pressedUOffset (+21), hovered -> hoverVOffset (+21).
        int textureU = this.u + (this.stateTriggered ? 21 : 0);
        int textureV = this.v + (isMouseOver(mouseX, mouseY) ? 21 : 0);
        drawTexturedModalRect(this.xPosition, this.yPosition, textureU, textureV, 21, 21);
    }

    private boolean isMouseOver(int mouseX, int mouseY) {
        return mouseX >= this.xPosition && mouseY >= this.yPosition
            && mouseX < this.xPosition + 21
            && mouseY < this.yPosition + 21;
    }

    @Override
    public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
        if (!this.visible || !this.enabled) {
            return false;
        }
        if (mouseX >= this.xPosition && mouseY >= this.yPosition
            && mouseX < this.xPosition + 21
            && mouseY < this.yPosition + 21) {
            this.stateTriggered = !this.stateTriggered;
            if (this.onToggle != null) {
                this.onToggle.run();
            }
            return true;
        }
        return false;
    }
}
