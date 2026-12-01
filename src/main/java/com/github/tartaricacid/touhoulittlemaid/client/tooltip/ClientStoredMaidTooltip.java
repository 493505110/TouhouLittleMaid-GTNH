package com.github.tartaricacid.touhoulittlemaid.client.tooltip;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.gtnewhorizon.gtnhlib.client.event.RenderTooltipEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream client/tooltip/ClientMaidTooltip — use the 1.7.10 model-pack preview renderer.
@SideOnly(Side.CLIENT)
public final class ClientStoredMaidTooltip extends Gui {

    private static final String MODEL_ID_TAG = "MaidSkin";
    private static final String CUSTOM_NAME_TAG = "CustomName";

    private World previewWorld;
    private EntityMaid previewMaid;
    private String previewModelId;
    private String previewCustomName;

    @SubscribeEvent
    public void onRenderTooltip(RenderTooltipEvent event) {
        ItemStack stack = event.itemStack;
        if (event.alternativeRenderer != null || !AbstractStoreMaidItem.hasMaidData(stack)) {
            return;
        }
        NBTTagCompound data = AbstractStoreMaidItem.getMaidData(stack);
        if (!data.hasKey(MODEL_ID_TAG, 8)) {
            return;
        }
        String modelId = data.getString(MODEL_ID_TAG);
        if (!MaidModelPacks.exists(modelId)) {
            return;
        }
        String customName = data.getString(CUSTOM_NAME_TAG);
        MaidModelEntry easterEgg = MaidModelPacks.findEasterEgg(customName);
        if (easterEgg != null) {
            modelId = easterEgg.id();
        }
        String displayName = customName.isBlank() ? MaidModelPacks.getDisplayName(modelId) : customName;
        String previewModelId = modelId;
        event.alternativeRenderer = lines -> render(event, lines, previewModelId, customName, displayName);
    }

    private void render(RenderTooltipEvent event, List<String> lines, String modelId, String customName,
        String displayName) {
        if (lines.isEmpty()) {
            return;
        }
        int maxWidth = Math.max(20, event.gui.width - 12);
        List<String> title = wrap(event.font, lines.subList(0, 1), maxWidth);
        List<String> details = wrap(event.font, lines.subList(1, lines.size()), maxWidth);
        List<String> name = wrap(event.font, List.of(displayName), maxWidth);
        int portraitWidth = Math.max(50, textWidth(event.font, name));
        int width = Math.max(portraitWidth, Math.max(textWidth(event.font, title), textWidth(event.font, details)));
        int portraitY = (title.size() + name.size()) * 10 + 2;
        int detailsY = portraitY + 70 + 2;
        int height = detailsY + details.size() * 10;
        int x = event.x + 12;
        if (x + width + 4 > event.gui.width) {
            x = event.x - width - 12;
        }
        x = Math.max(4, Math.min(x, event.gui.width - width - 4));
        int y = Math.max(4, Math.min(event.y - 12, event.gui.height - height - 4));

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x, y, 300);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            background(event, width, height);
            drawLines(event.font, title, 0, 0xFFFFFF);
            drawLines(event.font, name, portraitY, 0xAAAAAA);
            drawMaid(event, x, y, modelId, customName, portraitY, width);
            drawLines(event.font, details, detailsY, 0xFFFFFF);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private void drawMaid(RenderTooltipEvent event, int x, int y, String modelId, String customName, int portraitY,
        int width) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityMaid maid = previewMaid(mc.theWorld, modelId, customName);
        if (maid == null) {
            return;
        }
        int scale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        int bottom = mc.displayHeight - (y + portraitY + 64) * scale;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glScissor(x * scale, bottom, width * scale, 50 * scale);
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            MaidModelEntry entry = MaidModelPacks.get(modelId);
            drawEntityInTooltip(
                maid,
                width / 2,
                portraitY + 64,
                (int) (25 * entry.itemScale()),
                (System.currentTimeMillis() / 25L) % 360L);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private EntityMaid previewMaid(World world, String modelId, String customName) {
        if (world == null) {
            return null;
        }
        if (this.previewWorld != world || this.previewMaid == null) {
            this.previewWorld = world;
            this.previewMaid = new EntityMaid(world);
            this.previewModelId = null;
            this.previewCustomName = null;
        }
        if (!modelId.equals(this.previewModelId)) {
            this.previewMaid.setSkinId(modelId);
            this.previewModelId = modelId;
        }
        if (!customName.equals(this.previewCustomName)) {
            this.previewMaid.setCustomNameTag(customName);
            this.previewCustomName = customName;
        }
        return this.previewMaid;
    }

    private static void drawEntityInTooltip(EntityMaid maid, int x, int y, int size, long rotation) {
        GL11.glEnable(GL11.GL_COLOR_MATERIAL);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glTranslatef(x, y, 50);
        GL11.glScalef(-size, size, size);
        GL11.glRotatef(180, 0, 0, 1);
        GL11.glRotatef(135, 0, 1, 0);
        RenderHelper.enableStandardItemLighting();
        GL11.glRotatef(-135, 0, 1, 0);

        float oldRenderYaw = maid.renderYawOffset;
        float oldPrevYaw = maid.prevRotationYaw;
        float oldYaw = maid.rotationYaw;
        float oldPitch = maid.rotationPitch;
        float oldPrevPitch = maid.prevRotationPitch;
        float oldPrevHeadYaw = maid.prevRotationYawHead;
        float oldHeadYaw = maid.rotationYawHead;
        float oldPlayerViewY = RenderManager.instance.playerViewY;
        try {
            float yaw = rotation;
            maid.renderYawOffset = yaw;
            maid.prevRotationYaw = yaw;
            maid.rotationYaw = yaw;
            maid.rotationPitch = 0;
            maid.prevRotationYawHead = yaw;
            maid.rotationYawHead = yaw;
            maid.prevRotationPitch = 0;
            RenderManager.instance.playerViewY = 180;
            RenderManager.instance.renderEntityWithPosYaw(maid, 0, 0, 0, yaw, 1.0F);
        } finally {
            maid.renderYawOffset = oldRenderYaw;
            maid.prevRotationYaw = oldPrevYaw;
            maid.rotationYaw = oldYaw;
            maid.rotationPitch = oldPitch;
            maid.prevRotationYawHead = oldPrevHeadYaw;
            maid.rotationYawHead = oldHeadYaw;
            maid.prevRotationPitch = oldPrevPitch;
            RenderManager.instance.playerViewY = oldPlayerViewY;
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_COLOR_MATERIAL);
        }
    }

    private void background(RenderTooltipEvent event, int width, int height) {
        drawGradientRect(-3, -4, width + 3, -3, event.backgroundStart, event.backgroundStart);
        drawGradientRect(-3, height + 3, width + 3, height + 4, event.backgroundEnd, event.backgroundEnd);
        drawGradientRect(-3, -3, width + 3, height + 3, event.backgroundStart, event.backgroundEnd);
        drawGradientRect(-4, -3, -3, height + 3, event.backgroundStart, event.backgroundEnd);
        drawGradientRect(width + 3, -3, width + 4, height + 3, event.backgroundStart, event.backgroundEnd);
        drawGradientRect(-3, -2, -2, height + 2, event.borderStart, event.borderEnd);
        drawGradientRect(width + 2, -2, width + 3, height + 2, event.borderStart, event.borderEnd);
        drawGradientRect(-3, -3, width + 3, -2, event.borderStart, event.borderStart);
        drawGradientRect(-3, height + 2, width + 3, height + 3, event.borderEnd, event.borderEnd);
    }

    private static List<String> wrap(FontRenderer font, List<String> lines, int width) {
        List<String> result = new ArrayList<>();
        for (String line : lines) {
            result.addAll(font.listFormattedStringToWidth(line, width));
        }
        return result;
    }

    private static int textWidth(FontRenderer font, List<String> lines) {
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, font.getStringWidth(line));
        }
        return width;
    }

    private static void drawLines(FontRenderer font, List<String> lines, int y, int color) {
        for (String line : lines) {
            font.drawStringWithShadow(line, 0, y, color);
            y += 10;
        }
    }
}
