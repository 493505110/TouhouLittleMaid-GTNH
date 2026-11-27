package com.github.tartaricacid.touhoulittlemaid.client.gui;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.network.FoxScrollListMessage;
import com.github.tartaricacid.touhoulittlemaid.network.FoxScrollMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

// PORT: upstream FoxScrollScreen -- paged server-authorized world index, using 1.7.10 buttons.
public class GuiFoxScroll extends GuiScreen {

    private final NBTTagCompound data;
    private final NBTTagList entries;

    public GuiFoxScroll(FoxScrollListMessage message) {
        data = message.data;
        entries = data.getTagList("Entries", 10);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        buttonList.clear();
        for (int i = 0; i < entries.tagCount(); i++) {
            NBTTagCompound entry = entries.getCompoundTagAt(i);
            String label = entry.getString("Name") + "  ["
                + MathHelper.floor_double(entry.getDouble("X"))
                + ", "
                + MathHelper.floor_double(entry.getDouble("Y"))
                + ", "
                + MathHelper.floor_double(entry.getDouble("Z"))
                + "]  D:"
                + entry.getInteger("Dimension");
            buttonList.add(new GuiButton(i, width / 2 - 155, height / 2 - 85 + i * 22, 310, 20, label));
        }
        GuiButton previous = new GuiButton(20, width / 2 - 155, height / 2 + 80, 60, 20, "<");
        previous.enabled = data.getInteger("Page") > 0;
        buttonList.add(previous);
        GuiButton next = new GuiButton(21, width / 2 + 95, height / 2 + 80, 60, 20, ">");
        next.enabled = data.getInteger("Page") + 1 < data.getInteger("Pages");
        buttonList.add(next);
        buttonList.add(
            new GuiButton(
                22,
                width / 2 - 85,
                height / 2 + 80,
                80,
                20,
                StatCollector.translateToLocal("gui.touhou_little_maid.refresh")));
        buttonList
            .add(new GuiButton(23, width / 2 + 5, height / 2 + 80, 80, 20, StatCollector.translateToLocal("gui.done")));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 23) {
            mc.displayGuiScreen(null);
            return;
        }
        int page = data.getInteger("Page");
        String selected = "";
        if (button.id < entries.tagCount()) {
            selected = entries.getCompoundTagAt(button.id)
                .getString("Id");
            mc.displayGuiScreen(null);
        } else if (button.id == 20 || button.id == 21) {
            page += button.id == 20 ? -1 : 1;
        }
        CommonProxy.NETWORK.sendToServer(new FoxScrollMessage(page, selected));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        String title = StatCollector.translateToLocal(
            data.getBoolean("Tombstones") ? "item.touhou_little_maid.white_fox_scroll.name"
                : "item.touhou_little_maid.red_fox_scroll.name");
        drawCenteredString(
            fontRendererObj,
            title + "  " + (data.getInteger("Page") + 1) + "/" + data.getInteger("Pages"),
            width / 2,
            height / 2 - 105,
            0xFFFFFF);
        if (entries.tagCount() == 0) {
            drawCenteredString(
                fontRendererObj,
                StatCollector.translateToLocal("message.touhou_little_maid.fox_scroll.no_result"),
                width / 2,
                height / 2 - 50,
                0xAAAAAA);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
