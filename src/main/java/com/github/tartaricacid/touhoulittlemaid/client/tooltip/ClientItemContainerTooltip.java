package com.github.tartaricacid.touhoulittlemaid.client.tooltip;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.github.tartaricacid.touhoulittlemaid.item.ItemPicnicBasket;
import com.gtnewhorizon.gtnhlib.client.event.RenderTooltipEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream client/tooltip/ClientItemContainerTooltip — GTNHLib replaces the modern tooltip component API.
@SideOnly(Side.CLIENT)
public final class ClientItemContainerTooltip extends Gui {

    private final RenderItem itemRenderer = new RenderItem();

    @SubscribeEvent
    public void onRenderTooltip(RenderTooltipEvent event) {
        if (event.alternativeRenderer != null || !ItemPicnicBasket.isBasket(event.itemStack)) {
            return;
        }
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack stack : ItemPicnicBasket.readContainer(event.itemStack)) {
            if (stack != null && stack.stackSize > 0) {
                items.add(stack);
            }
        }
        event.alternativeRenderer = lines -> render(event, lines, items);
    }

    private void render(RenderTooltipEvent event, List<String> lines, List<ItemStack> items) {
        if (lines.isEmpty()) {
            return;
        }
        int maxWidth = Math.max(20, event.gui.width - 12);
        List<String> title = wrap(event.font, lines.subList(0, 1), maxWidth);
        List<String> details = wrap(event.font, lines.subList(1, lines.size()), maxWidth);
        String empty = StatCollector.translateToLocal("tooltips.touhou_little_maid.item_container.empty");
        List<String> emptyLines = items.isEmpty() ? wrap(event.font, List.of(empty), maxWidth) : List.of();
        int columns = Math.min(9, maxWidth / 20);
        int imageHeight = items.isEmpty() ? emptyLines.size() * 10 : ((items.size() + columns - 1) / columns) * 20;
        int width = items.isEmpty() ? textWidth(event.font, emptyLines) : Math.min(items.size(), columns) * 20;
        width = Math.max(width, Math.max(textWidth(event.font, title), textWidth(event.font, details)));
        int imageY = title.size() * 10 + 2;
        int detailsY = imageY + imageHeight + 2;
        int height = detailsY + details.size() * 10;
        int x = event.x + 12;
        if (x + width + 4 > event.gui.width) {
            x = event.x - width - 12;
        }
        x = Math.max(4, Math.min(x, event.gui.width - width - 4));
        int y = Math.max(4, Math.min(event.y - 12, event.gui.height - height - 4));

        float previousZ = itemRenderer.zLevel;
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x, y, 300);
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            background(event, width, height);
            drawLines(event.font, title, 0, 0xFFFFFF);
            drawLines(event.font, details, detailsY, 0xFFFFFF);
            if (items.isEmpty()) {
                drawLines(event.font, emptyLines, imageY, 0x808080);
            } else {
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glEnable(GL12.GL_RESCALE_NORMAL);
                RenderHelper.enableGUIStandardItemLighting();
                itemRenderer.zLevel = 0;
                for (int i = 0; i < items.size(); i++) {
                    int itemX = (i % columns) * 20;
                    int itemY = imageY + (i / columns) * 20;
                    ItemStack stack = items.get(i);
                    itemRenderer.renderItemAndEffectIntoGUI(
                        event.font,
                        Minecraft.getMinecraft()
                            .getTextureManager(),
                        stack,
                        itemX,
                        itemY);
                    itemRenderer.renderItemOverlayIntoGUI(
                        event.font,
                        Minecraft.getMinecraft()
                            .getTextureManager(),
                        stack,
                        itemX,
                        itemY);
                }
                RenderHelper.disableStandardItemLighting();
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glDisable(GL12.GL_RESCALE_NORMAL);
                GL11.glColor4f(1, 1, 1, 1);
            }
        } finally {
            itemRenderer.zLevel = previousZ;
            GL11.glPopMatrix();
            GL11.glPopAttrib();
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
