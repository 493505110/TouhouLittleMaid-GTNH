package com.github.tartaricacid.touhoulittlemaid.gui.widget;

import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code TaskButton}. 83x19 cell at u=93/v=28 with a locked
 * overlay at u=93/v=68 when the task cannot be enabled.
 */
@SideOnly(Side.CLIENT)
public class TaskButton extends GuiButton implements ITooltipButton {

    private static final RenderItem ITEM_RENDER = new RenderItem();

    private final IMaidTask task;
    private final boolean taskEnabled;
    private final ResourceLocation texture;
    private final int u;
    private final int v;
    private final int vOffset;
    private final Runnable onPress;
    private List<String> tooltip = Collections.emptyList();

    public TaskButton(int id, int x, int y, IMaidTask task, boolean taskEnabled, ResourceLocation texture,
        Runnable onPress) {
        super(id, x, y, 83, 19, "");
        this.task = task;
        this.taskEnabled = taskEnabled;
        this.texture = texture;
        this.u = 93;
        this.v = 28;
        this.vOffset = 20;
        this.onPress = onPress;
    }

    public TaskButton tooltip(List<String> lines) {
        this.tooltip = lines;
        return this;
    }

    @Override
    public List<String> getTooltip() {
        return this.taskEnabled ? this.tooltip : Collections.<String>emptyList();
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        if (!this.visible) {
            return;
        }
        boolean hovered = mouseX >= this.xPosition && mouseY >= this.yPosition
            && mouseX < this.xPosition + this.width
            && mouseY < this.yPosition + this.height;
        int textureV = this.v + (hovered ? this.vOffset : 0);
        mc.getTextureManager()
            .bindTexture(this.texture);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        drawTexturedModalRect(this.xPosition, this.yPosition, this.u, textureV, this.width, this.height);
        if (!this.taskEnabled) {
            drawRect(
                this.xPosition,
                this.yPosition,
                this.xPosition + this.width,
                this.yPosition + this.height,
                0x80000000);
            drawTexturedModalRect(this.xPosition + 72, this.yPosition, 93, 68, 7, 19);
        }
        ItemStack icon = this.task.getIcon();
        if (icon != null) {
            RenderHelper.enableGUIStandardItemLighting();
            ITEM_RENDER.renderItemAndEffectIntoGUI(
                mc.fontRenderer,
                mc.getTextureManager(),
                icon,
                this.xPosition + 2,
                this.yPosition + 2);
            RenderHelper.disableStandardItemLighting();
        }
        mc.fontRenderer.drawString(
            mc.fontRenderer.trimStringToWidth(this.task.getName(), this.width - 25),
            this.xPosition + 23,
            this.yPosition + 6,
            0x333333);
    }

    @Override
    public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
        if (!this.taskEnabled || !this.visible) {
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
