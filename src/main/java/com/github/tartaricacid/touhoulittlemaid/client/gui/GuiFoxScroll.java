package com.github.tartaricacid.touhoulittlemaid.client.gui;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Mouse;

import com.github.tartaricacid.touhoulittlemaid.network.FoxScrollListMessage;
import com.github.tartaricacid.touhoulittlemaid.network.FoxScrollMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

// PORT: upstream client/gui/item/FoxScrollScreen — 1.7.10 dimensions are numeric and server pages stay bounded.
public class GuiFoxScroll extends GuiScreen {

    private static final int HEIGHT = 208;
    private static final int DIMENSIONS_PER_PAGE = 8;
    private static final int PREVIOUS = -1;
    private static final int NEXT = -2;
    private static final int DIMENSION_PREVIOUS = -3;
    private static final int DIMENSION_NEXT = -4;
    private static final int REFRESH = -5;
    private static final int CLOSE = -6;
    private static final int DIMENSION_BUTTON = 100;
    private final NBTTagCompound data;
    private final NBTTagList entries;
    private final NBTTagList dimensions;
    // Zero is reserved for opening the scroll. A new screen must never accept an older screen's reply.
    private static int nextRequestId;
    private int pendingRequestId;
    private int dimensionPage;
    private int left;
    private int top;
    private int panelWidth;
    private int dimensionWidth;

    public GuiFoxScroll(FoxScrollListMessage message) {
        data = message.data;
        entries = data.getTagList("Entries", 10);
        dimensions = data.getTagList("Dimensions", 10);
        for (int i = 0; i < dimensions.tagCount(); i++) {
            if (dimensions.getCompoundTagAt(i)
                .getInteger("Id") == data.getInteger("Dimension")) {
                dimensionPage = i / DIMENSIONS_PER_PAGE;
                break;
            }
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        buttonList.clear();
        panelWidth = Math.max(280, Math.min(400, width - 12));
        dimensionWidth = panelWidth == 400 ? 150 : 110;
        left = (width - panelWidth) / 2;
        top = (height - HEIGHT) / 2;
        int first = dimensionPage * DIMENSIONS_PER_PAGE;
        for (int i = first; i < dimensions.tagCount() && i < first + DIMENSIONS_PER_PAGE; i++) {
            NBTTagCompound dimension = dimensions.getCompoundTagAt(i);
            String label = tr("dimension", dimension.getInteger("Id")) + " (" + dimension.getInteger("Count") + ")";
            buttonList.add(
                new FlatButton(
                    DIMENSION_BUTTON + i - first,
                    left,
                    top + (i - first) * 21,
                    dimensionWidth,
                    19,
                    label,
                    dimension.getInteger("Id") == data.getInteger("Dimension")));
        }
        addButton(DIMENSION_PREVIOUS, left, top + 188, 20, "<", dimensionPage > 0);
        addButton(DIMENSION_NEXT, left + 23, top + 188, 20, ">", first + DIMENSIONS_PER_PAGE < dimensions.tagCount());
        addButton(REFRESH, left + 46, top + 188, 20, "R", true);
        addButton(CLOSE, left + 69, top + 188, 20, "X", true);
        for (int i = 0; i < entries.tagCount() && i < FoxScrollListMessage.PAGE_SIZE; i++) {
            addButton(i, left + panelWidth - 90, top + i * 42 + 11, 60, tr("track"), true);
        }
        if (data.getInteger("Pages") > 1) {
            addButton(PREVIOUS, left + panelWidth - 20, top, 20, "^", data.getInteger("Page") > 0);
            addButton(
                NEXT,
                left + panelWidth - 20,
                top + 188,
                20,
                "v",
                data.getInteger("Page") + 1 < data.getInteger("Pages"));
        }
    }

    @SuppressWarnings("unchecked")
    private void addButton(int id, int x, int y, int buttonWidth, String label, boolean enabled) {
        GuiButton button = new FlatButton(id, x, y, buttonWidth, 20, label, false);
        button.enabled = enabled;
        buttonList.add(button);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        if (button.id == CLOSE) {
            mc.displayGuiScreen(null);
        } else if (button.id == DIMENSION_PREVIOUS || button.id == DIMENSION_NEXT) {
            dimensionPage += button.id == DIMENSION_PREVIOUS ? -1 : 1;
            initGui();
        } else if (button.id >= DIMENSION_BUTTON) {
            int index = dimensionPage * DIMENSIONS_PER_PAGE + button.id - DIMENSION_BUTTON;
            if (index < dimensions.tagCount()) request(
                0,
                dimensions.getCompoundTagAt(index)
                    .getInteger("Id"));
        } else if (button.id >= 0 && button.id < entries.tagCount()) {
            CommonProxy.NETWORK.sendToServer(
                new FoxScrollMessage(
                    data.getInteger("Page"),
                    entries.getCompoundTagAt(button.id)
                        .getString("Id"),
                    data.getInteger("Dimension")));
        } else if (button.id == PREVIOUS || button.id == NEXT || button.id == REFRESH) {
            int page = data.getInteger("Page") + (button.id == PREVIOUS ? -1 : button.id == NEXT ? 1 : 0);
            request(page, data.getBoolean("HasDimension") ? Integer.valueOf(data.getInteger("Dimension")) : null);
        }
    }

    private void request(int page, Integer dimension) {
        if (++nextRequestId == 0) nextRequestId++;
        pendingRequestId = nextRequestId;
        CommonProxy.NETWORK.sendToServer(new FoxScrollMessage(page, "", dimension, pendingRequestId));
    }

    public boolean acceptsPage(int requestId, boolean tombstones) {
        return requestId != 0 && pendingRequestId == requestId && data.getBoolean("Tombstones") == tombstones;
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int delta = Mouse.getEventDWheel();
        if (delta == 0) return;
        int mouseX = Mouse.getEventX() * width / mc.displayWidth;
        int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        if (mouseY < top || mouseY >= top + HEIGHT) return;
        if (mouseX >= left && mouseX < left + dimensionWidth) {
            int pages = Math.max(1, (dimensions.tagCount() + DIMENSIONS_PER_PAGE - 1) / DIMENSIONS_PER_PAGE);
            dimensionPage = MathHelper.clamp_int(dimensionPage + (delta > 0 ? -1 : 1), 0, pages - 1);
            initGui();
        } else if (mouseX >= left + dimensionWidth && mouseX < left + panelWidth) {
            int page = MathHelper
                .clamp_int(data.getInteger("Page") + (delta > 0 ? -1 : 1), 0, data.getInteger("Pages") - 1);
            if (page != data.getInteger("Page")) request(page, data.getInteger("Dimension"));
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        String title = StatCollector.translateToLocal(
            data.getBoolean("Tombstones") ? "item.touhou_little_maid.white_fox_scroll.name"
                : "item.touhou_little_maid.red_fox_scroll.name");
        drawCenteredString(fontRendererObj, title, width / 2, top - 14, 0xFFFFFF);
        if (entries.tagCount() == 0) {
            drawCenteredString(
                fontRendererObj,
                tr("empty"),
                left + dimensionWidth + (panelWidth - dimensionWidth) / 2,
                top + 98,
                0xFF5555);
        }
        for (int i = 0; i < entries.tagCount() && i < FoxScrollListMessage.PAGE_SIZE; i++) {
            NBTTagCompound entry = entries.getCompoundTagAt(i);
            int cardX = left + dimensionWidth + 2;
            int y = top + i * 42;
            int textWidth = panelWidth - dimensionWidth - 102;
            drawRect(cardX, y, left + panelWidth - 22, y + 40, 0xEF58626B);
            fontRendererObj.drawString(
                fontRendererObj.trimStringToWidth(entry.getString("Name"), textWidth),
                cardX + 8,
                y + 4,
                0xFFAA00);
            String position = tr(
                "position",
                MathHelper.floor_double(entry.getDouble("X")) + ", "
                    + MathHelper.floor_double(entry.getDouble("Y"))
                    + ", "
                    + MathHelper.floor_double(entry.getDouble("Z")));
            fontRendererObj
                .drawString(fontRendererObj.trimStringToWidth(position, textWidth), cardX + 8, y + 16, 0xAAAAAA);
            fontRendererObj
                .drawString(fontRendererObj.trimStringToWidth(distance(entry), textWidth), cardX + 8, y + 28, 0xAAAAAA);
        }
        int dimensionPages = Math.max(1, (dimensions.tagCount() + DIMENSIONS_PER_PAGE - 1) / DIMENSIONS_PER_PAGE);
        if (dimensionWidth >= 140) drawCenteredString(
            fontRendererObj,
            (dimensionPage + 1) + "/" + dimensionPages,
            left + 120,
            top + 194,
            0xAAAAAA);
        if (data.getInteger("Pages") > 1) drawCenteredString(
            fontRendererObj,
            (data.getInteger("Page") + 1) + "/" + data.getInteger("Pages"),
            left + panelWidth - 10,
            top + 99,
            0xAAAAAA);
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (mouseY >= top + 188 && mouseY < top + 208) {
            if (mouseX >= left + 46 && mouseX < left + 66) drawHoveringText(
                List.of(StatCollector.translateToLocal("gui.touhou_little_maid.refresh")),
                mouseX,
                mouseY,
                fontRendererObj);
            if (mouseX >= left + 69 && mouseX < left + 89)
                drawHoveringText(List.of(StatCollector.translateToLocal("gui.done")), mouseX, mouseY, fontRendererObj);
        }
    }

    private String distance(NBTTagCompound entry) {
        if (mc.thePlayer == null || mc.thePlayer.dimension != entry.getInteger("Dimension"))
            return tr("distance.different_dimension");
        double dx = MathHelper.floor_double(mc.thePlayer.posX) - MathHelper.floor_double(entry.getDouble("X"));
        double dy = MathHelper.floor_double(mc.thePlayer.posY) - MathHelper.floor_double(entry.getDouble("Y"));
        double dz = MathHelper.floor_double(mc.thePlayer.posZ) - MathHelper.floor_double(entry.getDouble("Z"));
        return tr("distance.same_dimension", (int) Math.sqrt(dx * dx + dy * dy + dz * dz));
    }

    private static String tr(String key, Object... values) {
        return StatCollector.translateToLocalFormatted("gui.touhou_little_maid.fox_scroll." + key, values);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private static final class FlatButton extends GuiButton {

        private final boolean selected;

        private FlatButton(int id, int x, int y, int width, int height, String label, boolean selected) {
            super(id, x, y, width, height, label);
            this.selected = selected;
        }

        @Override
        public void drawButton(Minecraft minecraft, int mouseX, int mouseY) {
            if (!visible) return;
            boolean hovered = mouseX >= xPosition && mouseX < xPosition + width
                && mouseY >= yPosition
                && mouseY < yPosition + height;
            int color = !enabled ? 0xAA30363C : selected ? 0xEF788894 : hovered ? 0xEF687681 : 0xEF414B54;
            drawRect(xPosition, yPosition, xPosition + width, yPosition + height, color);
            String text = minecraft.fontRenderer.trimStringToWidth(displayString, width - 8);
            drawCenteredString(
                minecraft.fontRenderer,
                text,
                xPosition + width / 2,
                yPosition + (height - 8) / 2,
                enabled ? 0xFFFFFF : 0x777777);
        }
    }
}
