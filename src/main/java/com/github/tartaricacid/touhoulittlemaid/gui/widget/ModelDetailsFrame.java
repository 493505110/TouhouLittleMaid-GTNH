package com.github.tartaricacid.touhoulittlemaid.gui.widget;

import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. PORT: upstream AbstractModelDetailsGui — shared view chrome and frame-rate counter. */
@SideOnly(Side.CLIENT)
public final class ModelDetailsFrame extends Gui {

    public static final ResourceLocation TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/skin_detail.png");
    private long sampleStarted = System.nanoTime();
    private int frames;
    private int fps;

    public static boolean inView(int width, int height, int x, int y) {
        return x > 132 && x < width - 1 && y > 15 && y < height - 16;
    }

    public void drawBackground(Minecraft mc, int width, int height) {
        drawRect(0, 0, width, height, 0xFF17191D);
        String[] hints = { "left_mouse", "right_mouse", "mouse_wheel" };
        for (int index = 0; index < hints.length; index++) mc.fontRenderer.drawString(
            StatCollector.translateToLocal("gui.touhou_little_maid.skin_details." + hints[index]),
            136,
            19 + 10 * index,
            0xAAAAAA);
    }

    public void drawOverlay(Minecraft mc, int width, int height, String name, float scale, float yaw, float pitch) {
        this.frames++;
        long now = System.nanoTime();
        long duration = now - this.sampleStarted;
        if (duration >= 1000000000L) {
            this.fps = (int) Math.round(this.frames * 1000000000.0 / duration);
            this.frames = 0;
            this.sampleStarted = now;
        }
        drawRect(0, 0, 132, height, 0xFF21252B);
        drawRect(0, 0, width, 15, 0xFF282C34);
        drawRect(0, height - 16, width, height, 0xFF282C34);
        mc.fontRenderer.drawString(
            StatCollector.translateToLocal("gui.touhou_little_maid.custom_model_details_gui.title"),
            6,
            4,
            0xAAAAAA);
        String info = String.format(Locale.ROOT, "%d FPS %.2f%%", this.fps, scale * 100 / 80);
        int infoWidth = mc.fontRenderer.getStringWidth(info);
        int available = width - 136 - infoWidth - 12;
        if (available > 0) mc.fontRenderer
            .drawString(mc.fontRenderer.trimStringToWidth("\u2714 " + name, available), 136, height - 12, 0xCACAD4);
        mc.fontRenderer.drawString(info, width - infoWidth - 4, height - 12, 0xCACAD4);
        drawAxes(width - 16, height - 32, yaw, pitch);
    }

    private static void drawAxes(int x, int y, float yaw, float pitch) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LINE_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glTranslatef(x, y, 0);
            GL11.glRotatef(pitch, 1, 0, 0);
            GL11.glRotatef(yaw, 0, 1, 0);
            GL11.glLineWidth(2);
            GL11.glBegin(GL11.GL_LINES);
            GL11.glColor3f(1, 0, 0);
            GL11.glVertex3f(0, 0, 0);
            GL11.glVertex3f(10, 0, 0);
            GL11.glColor3f(0, 1, 0);
            GL11.glVertex3f(0, 0, 0);
            GL11.glVertex3f(0, -10, 0);
            GL11.glColor3f(0, 0, 1);
            GL11.glVertex3f(0, 0, 0);
            GL11.glVertex3f(0, 0, 10);
            GL11.glEnd();
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }
}
