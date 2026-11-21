package com.github.tartaricacid.touhoulittlemaid.gui.widget;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code ScheduleButton}. 61x13, texture cell U=82 and
 * V=43+14*mode. Shows the current mode name and the schedule description as a
 * tooltip.
 */
@SideOnly(Side.CLIENT)
public class ScheduleButton extends GuiButton implements ITooltipButton {

    private static final ResourceLocation BUTTON = new ResourceLocation(
        "touhou_little_maid:textures/gui/maid_gui_button.png");

    private final EntityMaid maid;
    private final Runnable onPress;

    public ScheduleButton(int id, int x, int y, EntityMaid maid, Runnable onPress) {
        super(id, x, y, 61, 13, "");
        this.maid = maid;
        this.onPress = onPress;
    }

    @Override
    public List<String> getTooltip() {
        List<String> out = new ArrayList<>();
        out.add(StatCollector.translateToLocal("tooltips.touhou_little_maid.schedule.desc"));
        return out;
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        if (!this.visible) {
            return;
        }
        mc.getTextureManager()
            .bindTexture(BUTTON);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        MaidSchedule mode = this.maid.getSchedule();
        drawTexturedModalRect(this.xPosition, this.yPosition, 82, 43 + 14 * mode.ordinal(), this.width, this.height);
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
