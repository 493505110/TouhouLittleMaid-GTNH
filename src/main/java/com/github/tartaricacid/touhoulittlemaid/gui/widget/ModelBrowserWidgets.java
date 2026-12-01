package com.github.tartaricacid.touhoulittlemaid.gui.widget;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.config.Configuration;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;

import cpw.mods.fml.client.config.GuiCheckBox;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. PORT: upstream AbstractModelGui — shared 1.7.10 model-browser furniture. */
@SideOnly(Side.CLIENT)
public final class ModelBrowserWidgets extends Gui {

    public static final ResourceLocation BACKGROUND = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/skin_select.png");
    public static final ResourceLocation SIDE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/skin_select_side.png");
    private static final ModelBrowserWidgets DRAW = new ModelBrowserWidgets();

    private ModelBrowserWidgets() {}

    public static int thumbY(int middleY, int row, int maxRow) {
        return middleY - 61 + (maxRow == 0 ? 0 : Math.round(127.0F * row / maxRow));
    }

    public static boolean overScrollbar(int x, int y, int middleX, int middleY) {
        return x >= middleX + 125 && x < middleX + 140 && y >= middleY - 63 && y < middleY + 83;
    }

    public static int rowAt(int thumbY, int middleY, int maxRow) {
        return MathHelper.clamp_int(Math.round((thumbY - middleY + 61) * maxRow / 127.0F), 0, maxRow);
    }

    public static void drawScrollbar(Minecraft mc, int middleX, int middleY, int row, int maxRow) {
        mc.getTextureManager()
            .bindTexture(SIDE);
        GL11.glColor4f(1, 1, 1, 1);
        DRAW.drawTexturedModalRect(middleX + 126, thumbY(middleY, row, maxRow), maxRow > 0 ? 24 : 36, 0, 12, 15);
    }

    public static GuiCheckBox cacheCheckBox(int id, int centerX, int y) {
        String label = StatCollector.translateToLocal("gui.touhou_little_maid.skin.enable_cache");
        int width = Minecraft.getMinecraft().fontRenderer.getStringWidth(label) + 13;
        return new GuiCheckBox(id, Math.max(2, centerX - width / 2), y, label, GeneralConfig.enableModelIconCache);
    }

    public static void setCacheEnabled(boolean value) {
        GeneralConfig.enableModelIconCache = value;
        Configuration config = GeneralConfig.getConfiguration();
        if (config != null) {
            config.get("general", "EnableModelIconCache", false)
                .set(value);
            config.save();
        }
    }

    public static void drawPackInfo(Minecraft mc, int middleX, int middleY, String name, List<String> authors,
        List<String> description, String version, String date) {
        int paneWidth = middleX - 128;
        if (paneWidth < 24) return;
        FontRenderer font = mc.fontRenderer;
        int y = middleY - 70;
        y = drawWrapped(font, name, paneWidth, y, 0xFFFFFF);
        for (String line : description)
            y = drawWrapped(font, MaidModelPacks.translate(line, line), paneWidth, y, 0x555555);
        for (int index = 0; index < authors.size(); index += 2) {
            y = drawWrapped(
                font,
                authors.subList(index, Math.min(index + 2, authors.size()))
                    .toString(),
                paneWidth,
                y,
                0xFFAA00);
        }
        if (!version.isEmpty()) y = drawWrapped(
            font,
            StatCollector.translateToLocalFormatted("gui.touhou_little_maid.skin.text.version", version),
            paneWidth,
            y,
            0x00AAAA);
        if (!date.isEmpty()) drawWrapped(
            font,
            StatCollector.translateToLocalFormatted("gui.touhou_little_maid.skin.text.date", date),
            paneWidth,
            y,
            0x55FF55);
    }

    private static int drawWrapped(FontRenderer font, String text, int width, int y, int color) {
        for (String line : font.listFormattedStringToWidth(text, Math.max(4, width - 20))) {
            if (y >= 0) font.drawString(line, (width - font.getStringWidth(line)) / 2, y, color);
            y += 10;
        }
        return y;
    }
}
