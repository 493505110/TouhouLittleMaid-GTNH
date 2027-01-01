package com.github.tartaricacid.touhoulittlemaid.client.event;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.compat.backhand.BackhandCompat;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemKappaCompass;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;
import com.github.tartaricacid.touhoulittlemaid.network.SyncMaidAreaMessage;
import com.github.tartaricacid.touhoulittlemaid.network.SyncMaidAreaMessage.Area;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream MaidAreaRenderEvent — camera-relative lines and billboards in the 1.7.10 world render pass.
public final class MaidAreaRenderEvent {

    private static final long DISPLAY_TIME = TimeUnit.SECONDS.toNanos(30);
    private static final String LANG = "message.touhou_little_maid.kappa_compass.";
    private static final double ANGLE_STEP = 2 * Math.PI / 16;
    private static final Map<EntityMaid, Preview> PREVIEWS = new HashMap<>();

    public static void show(SyncMaidAreaMessage snapshot) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != null && mc.theWorld != null
            && mc.theWorld.provider.dimensionId == snapshot.dimension
            && snapshot.work != null
            && mc.theWorld.getEntityByID(snapshot.maidId) instanceof EntityMaid maid
            && maid.isEntityAlive()
            && maid.isOwnedBy(mc.thePlayer)) {
            PREVIEWS.put(maid, new Preview(snapshot, System.nanoTime() + DISPLAY_TIME));
        }
    }

    @SubscribeEvent
    public void render(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.theWorld == null) {
            PREVIEWS.clear();
            return;
        }
        long now = System.nanoTime();
        PREVIEWS.entrySet()
            .removeIf(entry -> {
                EntityMaid maid = entry.getKey();
                return now - entry.getValue()
                    .expiresAt() >= 0 || maid.worldObj != mc.theWorld
                    || !maid.isEntityAlive()
                    || mc.theWorld.getEntityByID(maid.getEntityId()) != maid
                    || !maid.isOwnedBy(mc.thePlayer);
            });
        ItemStack main = mc.thePlayer.getHeldItem();
        ItemStack off = BackhandCompat.isLoaded()
            ? mc.thePlayer.inventory.getStackInSlot(BackhandCompat.getOffhandSlot(mc.thePlayer))
            : null;
        int dimension = mc.theWorld.provider.dimensionId;
        int[] binding = ItemWirelessIO.getBindingPos(main);
        if (binding != null && main.getTagCompound()
            .hasKey("BindingDimension")
            && main.getTagCompound()
                .getInteger("BindingDimension") != dimension)
            binding = null;
        boolean showMain = visibleCompass(main, dimension);
        boolean showOff = visibleCompass(off, dimension);
        if (PREVIEWS.isEmpty() && !showMain && !showOff && binding == null) {
            return;
        }

        Vec3 origin = Vec3
            .createVectorHelper(RenderManager.renderPosX, RenderManager.renderPosY, RenderManager.renderPosZ);
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LINE_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glLineWidth(2.0F);
            if (binding != null) drawBinding(binding, origin);
            if (showMain) drawCompass(mc, main, origin);
            if (showOff) drawCompass(mc, off, origin);
            for (Map.Entry<EntityMaid, Preview> entry : PREVIEWS.entrySet()) {
                draw(
                    mc,
                    entry.getKey(),
                    entry.getValue()
                        .snapshot(),
                    origin,
                    event.partialTicks);
            }
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static boolean visibleCompass(ItemStack stack, int dimension) {
        return stack != null && stack.stackSize > 0
            && stack.getItem() instanceof ItemKappaCompass
            && ItemKappaCompass.hasDimension(stack)
            && ItemKappaCompass.getDimension(stack) == dimension;
    }

    private static void drawCompass(Minecraft mc, ItemStack stack, Vec3 origin) {
        Vec3 work = compassCenter(stack, ItemKappaCompass.WORK, origin);
        Vec3 idle = compassCenter(stack, ItemKappaCompass.IDLE, origin);
        Vec3 rest = compassCenter(stack, ItemKappaCompass.REST, origin);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        if (work != null) ring(work, GeneralConfig.maidWorkRange + 0.1D, 0xFF1111);
        if (idle != null) ring(idle, GeneralConfig.maidIdleRange, 0x11FF11);
        if (rest != null) ring(rest, GeneralConfig.maidSleepRange - 0.1D, 0x1111FF);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        drawLabels(mc, work, idle, rest);
    }

    private static Vec3 compassCenter(ItemStack stack, String key, Vec3 origin) {
        int[] pos = ItemKappaCompass.getPoint(key, stack);
        return pos == null ? null : center(new Area(pos[0], pos[1], pos[2], 0), origin);
    }

    private static void drawBinding(int[] pos, Vec3 origin) {
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        Vec3 base = Vec3.createVectorHelper(
            pos[0] - origin.xCoord - 0.002D,
            pos[1] - origin.yCoord - 0.002D,
            pos[2] - origin.zCoord - 0.002D);
        double side = 1.004D;
        for (int corner = 0; corner < 4; corner++) {
            double a = (corner & 1) * side;
            double b = (corner >> 1) * side;
            line(base.addVector(0, a, b), base.addVector(side, a, b), 0xFF1111);
            line(base.addVector(a, 0, b), base.addVector(a, side, b), 0xFF1111);
            line(base.addVector(a, b, 0), base.addVector(a, b, side), 0xFF1111);
        }
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    private static void draw(Minecraft mc, EntityMaid maid, SyncMaidAreaMessage snapshot, Vec3 origin, float frame) {
        Vec3 work = center(snapshot.work, origin);
        Vec3 idle = snapshot.idle == null ? null : center(snapshot.idle, origin);
        Vec3 rest = snapshot.rest == null ? null : center(snapshot.rest, origin);
        Vec3 active = switch (maid.getSchedule()
            .getActivityAt(mc.theWorld.getWorldTime())) {
            case IDLE -> idle == null ? work : idle;
            case REST -> rest == null ? work : rest;
            default -> work;
        };
        Vec3 maidPosition = position(maid, origin, frame);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(0.8F, 0.8F, 0.2F, 0.75F);
        Render.renderAABB(
            maid.boundingBox.getOffsetBoundingBox(
                maidPosition.xCoord - maid.posX,
                maidPosition.yCoord - maid.posY,
                maidPosition.zCoord - maid.posZ));
        Vec3 anchor = maid.isHomeMode() ? active : position(mc.thePlayer, origin, frame);
        line(anchor.addVector(0, 1, 0), maidPosition.addVector(0, 1, 0), 0xFF3333);
        ring(work, snapshot.work.radius() + 0.1D, 0xFF1111);
        if (idle != null) {
            ring(idle, snapshot.idle.radius(), 0x11FF11);
            line(work, idle, 0xFFFFFF);
        }
        if (rest != null) {
            ring(rest, snapshot.rest.radius() - 0.1D, 0x1111FF);
            line(work, rest, 0xFFFFFF);
            if (idle != null) {
                line(idle, rest, 0xFFFFFF);
            }
        }
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        drawLabels(mc, work, idle, rest);
    }

    private static void drawLabels(Minecraft mc, Vec3 work, Vec3 idle, Vec3 rest) {
        if (work != null) label(mc.fontRenderer, work, 0, "work_area", 0xFF1111);
        if (idle != null) {
            label(mc.fontRenderer, idle, sameCenter(work, idle) ? 1 : 0, "idle_area", 0x11FF11);
        }
        if (rest != null) {
            int offset = sameCenter(rest, idle) ? (sameCenter(idle, work) ? 2 : 1) : sameCenter(rest, work) ? 1 : 0;
            label(mc.fontRenderer, rest, offset, "sleep_area", 0x5555FF);
        }
    }

    private static Vec3 center(Area area, Vec3 origin) {
        return Vec3.createVectorHelper(
            area.x() + 0.5D - origin.xCoord,
            area.y() + 1.5D - origin.yCoord,
            area.z() + 0.5D - origin.zCoord);
    }

    private static Vec3 position(Entity entity, Vec3 origin, float frame) {
        return Vec3.createVectorHelper(
            entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * frame - origin.xCoord,
            entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * frame - origin.yCoord,
            entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * frame - origin.zCoord);
    }

    private static boolean sameCenter(Vec3 a, Vec3 b) {
        return a != null && b != null && a.squareDistanceTo(b) == 0;
    }

    private static void ring(Vec3 center, double radius, int color) {
        color(color);
        GL11.glBegin(GL11.GL_LINE_LOOP);
        for (int segment = 0; segment < 16; segment++) {
            double angle = segment * ANGLE_STEP;
            GL11.glVertex3d(
                center.xCoord + radius * Math.cos(angle),
                center.yCoord,
                center.zCoord + radius * Math.sin(angle));
        }
        GL11.glEnd();
    }

    private static void line(Vec3 a, Vec3 b, int color) {
        if (!sameCenter(a, b)) {
            color(color);
            GL11.glBegin(GL11.GL_LINES);
            GL11.glVertex3d(a.xCoord, a.yCoord, a.zCoord);
            GL11.glVertex3d(b.xCoord, b.yCoord, b.zCoord);
            GL11.glEnd();
        }
    }

    private static void color(int rgb) {
        GL11.glColor4ub((byte) (rgb >> 16), (byte) (rgb >> 8), (byte) rgb, (byte) 255);
    }

    private static void label(FontRenderer font, Vec3 center, int offset, String key, int color) {
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(center.xCoord, center.yCoord + 1.57D + offset, center.zCoord);
            GL11.glRotatef(-RenderManager.instance.playerViewY, 0, 1, 0);
            GL11.glRotatef(RenderManager.instance.playerViewX, 1, 0, 0);
            GL11.glScalef(-0.15F, -0.15F, 0.15F);
            String caption = I18n.format(LANG + key);
            font.drawString(caption, -font.getStringWidth(caption) / 2, -5, color);
            font.drawString("▼", -font.getStringWidth("▼") / 2, 5, color);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private record Preview(SyncMaidAreaMessage snapshot, long expiresAt) {}
}
