package com.github.tartaricacid.touhoulittlemaid.client.gui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.gui.ChairContainer;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;
import com.github.tartaricacid.touhoulittlemaid.network.ChairModelMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

/**
 * PORT: upstream {@code ChairModelGui}. Shows the bundled chair models in
 * pages of eight buttons; clicking one sends {@link ChairModelMessage} and
 * closes the screen.
 */
public class GuiChair extends GuiContainer {

    private static final int PER_PAGE = 8;
    private static final ResourceLocation BACKGROUND = new ResourceLocation("textures/gui/container/generic_54.png");

    private final EntityChair chair;
    private final List<String> modelIds;
    private int page;

    public GuiChair(InventoryPlayer playerInventory, EntityChair chair) {
        super(new ChairContainer(playerInventory, chair));
        this.chair = chair;
        this.modelIds = new ArrayList<>(
            ChairModelLoader.getAllInfos()
                .keySet());
        Collections.sort(this.modelIds);
        this.xSize = 176;
        this.ySize = 168;
    }

    @Override
    public void initGui() {
        super.initGui();
        this.buttonList.clear();
        int guiLeft = (this.width - this.xSize) / 2;
        int guiTop = (this.height - this.ySize) / 2;
        int pages = Math.max(1, (this.modelIds.size() + PER_PAGE - 1) / PER_PAGE);
        if (this.page >= pages) {
            this.page = pages - 1;
        }
        for (int i = 0; i < PER_PAGE; i++) {
            int index = this.page * PER_PAGE + i;
            if (index >= this.modelIds.size()) {
                break;
            }
            this.buttonList.add(
                new GuiButton(
                    i,
                    guiLeft + 10 + (i % 2) * 84,
                    guiTop + 18 + (i / 2) * 22,
                    80,
                    20,
                    shortName(this.modelIds.get(index))));
        }
        this.buttonList.add(
            new GuiButton(
                100,
                guiLeft + 10,
                guiTop + 112,
                60,
                20,
                StatCollector.translateToLocal("gui.touhou_little_maid.chair.prev")));
        this.buttonList.add(
            new GuiButton(
                101,
                guiLeft + 106,
                guiTop + 112,
                60,
                20,
                StatCollector.translateToLocal("gui.touhou_little_maid.chair.next")));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 100) {
            if (this.page > 0) {
                this.page--;
                initGui();
            }
            return;
        }
        if (button.id == 101) {
            if ((this.page + 1) * PER_PAGE < this.modelIds.size()) {
                this.page++;
                initGui();
            }
            return;
        }
        int index = this.page * PER_PAGE + button.id;
        if (index >= 0 && index < this.modelIds.size()) {
            ChairModelLoader.Info info = ChairModelLoader.getInfo(this.modelIds.get(index));
            ItemChair.Data settings = new ItemChair.Data(
                info.getModelId(),
                info.getMountedHeight(),
                info.isCanRide(),
                info.isNoGravity());
            CommonProxy.NETWORK.sendToServer(new ChairModelMessage(this.chair.getEntityId(), settings));
            this.mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager()
            .bindTexture(BACKGROUND);
        int guiLeft = (this.width - this.xSize) / 2;
        int guiTop = (this.height - this.ySize) / 2;
        drawTexturedModalRect(guiLeft, guiTop, 0, 0, this.xSize, this.ySize);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        this.fontRendererObj
            .drawString(StatCollector.translateToLocal("gui.touhou_little_maid.chair.title"), 8, 6, 0x404040);
        int pages = Math.max(1, (this.modelIds.size() + PER_PAGE - 1) / PER_PAGE);
        String pageText = StatCollector
            .translateToLocalFormatted("gui.touhou_little_maid.chair.page", this.page + 1, pages);
        this.fontRendererObj.drawString(pageText, 100, 6, 0x404040);
    }

    private static String shortName(String modelId) {
        int index = modelId.indexOf(':');
        String name = index < 0 ? modelId : modelId.substring(index + 1);
        return name.length() > 12 ? name.substring(0, 12) : name;
    }
}
