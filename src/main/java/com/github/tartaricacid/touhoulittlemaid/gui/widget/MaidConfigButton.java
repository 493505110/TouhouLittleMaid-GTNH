package com.github.tartaricacid.touhoulittlemaid.gui.widget;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code MaidConfigButton}. 164x13 row with a title on the
 * left, a green value around x=142 and two click zones: x+120..130 (left
 * value) and x+154..164 (right value).
 */
@SideOnly(Side.CLIENT)
public class MaidConfigButton extends GuiButton {

    private static final ResourceLocation ICON = new ResourceLocation(
        "touhou_little_maid:textures/gui/maid_gui_button.png");

    private final Runnable leftPress;
    private final Runnable rightPress;
    private String value;
    private boolean leftClicked = true;

    public MaidConfigButton(int id, int x, int y, String title, String value, Runnable leftPress, Runnable rightPress) {
        super(id, x, y, 164, 13, title);
        this.value = value == null ? "" : value;
        this.leftPress = leftPress;
        this.rightPress = rightPress;
    }

    public void setValue(String value) {
        this.value = value == null ? "" : value;
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        if (!this.visible) {
            return;
        }
        boolean hovered = mouseX >= this.xPosition && mouseY >= this.yPosition
            && mouseX < this.xPosition + this.width
            && mouseY < this.yPosition + this.height;
        mc.getTextureManager()
            .bindTexture(ICON);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        drawTexturedModalRect(this.xPosition, this.yPosition, 63, hovered ? 141 : 128, this.width, this.height);
        mc.fontRenderer.drawString(this.displayString, this.xPosition + 5, this.yPosition + 3, 0x444444, false);
        int valueX = this.xPosition + 142 - mc.fontRenderer.getStringWidth(this.value) / 2;
        mc.fontRenderer.drawString(this.value, valueX, this.yPosition + 3, 0x55FF55, false);
    }

    @Override
    public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
        if (!this.visible || !this.enabled) {
            return false;
        }
        boolean clickY = mouseY >= this.yPosition && mouseY <= this.yPosition + this.height;
        if (!clickY) {
            return false;
        }
        boolean leftClickX = mouseX >= this.xPosition + 120 && mouseX <= this.xPosition + 130;
        boolean rightClickX = mouseX >= this.xPosition + 154 && mouseX <= this.xPosition + 164;
        if (leftClickX) {
            this.leftClicked = true;
            if (this.leftPress != null) {
                this.leftPress.run();
            }
            return true;
        }
        if (rightClickX) {
            this.leftClicked = false;
            if (this.rightPress != null) {
                this.rightPress.run();
            }
            return true;
        }
        return false;
    }
}
