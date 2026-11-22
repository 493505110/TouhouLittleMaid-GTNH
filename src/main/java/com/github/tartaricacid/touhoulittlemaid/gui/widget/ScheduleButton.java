package com.github.tartaricacid.touhoulittlemaid.gui.widget;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code ScheduleButton}. 61x13, texture cell U=82 and
 * V=43+14*mode. The tooltip highlights the currently scheduled activity.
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
        MaidSchedule mode = this.maid.getSchedule();
        long dayTime = this.maid.worldObj.getWorldTime();
        int time = (int) Math.floorMod(dayTime, 24000L);
        int hour = (time / 1000 + 6) % 24;
        int minute = (time % 1000) * 60 / 1000;
        MaidActivity current = mode.getActivityAt(dayTime);
        List<String> out = new ArrayList<>();
        String modeName = StatCollector.translateToLocal(
            "gui.touhou_little_maid.schedule." + mode.name()
                .toLowerCase(Locale.ROOT));
        out.add(String.format(Locale.ROOT, "§n%s§7 %02d:%02d", modeName, hour, minute));
        switch (mode) {
            case ALL -> out.add(scheduleLine("00:00-24:00", MaidActivity.WORK, current));
            case NIGHT -> {
                out.add(scheduleLine("18:00-06:00", MaidActivity.WORK, current));
                out.add(scheduleLine("06:00-14:00", MaidActivity.REST, current));
                out.add(scheduleLine("14:00-18:00", MaidActivity.IDLE, current));
            }
            case DAY -> {
                out.add(scheduleLine("06:00-18:00", MaidActivity.WORK, current));
                out.add(scheduleLine("18:00-22:00", MaidActivity.IDLE, current));
                out.add(scheduleLine("22:00-06:00", MaidActivity.REST, current));
            }
        }
        out.add(StatCollector.translateToLocal("tooltips.touhou_little_maid.schedule.desc"));
        return out;
    }

    private static String scheduleLine(String period, MaidActivity activity, MaidActivity current) {
        String name = StatCollector.translateToLocal(
            "gui.touhou_little_maid.activity." + activity.name()
                .toLowerCase(Locale.ROOT));
        return (activity == current ? "§a" : "§8") + "█ " + period + " " + name;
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
