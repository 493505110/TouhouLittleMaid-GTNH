package com.github.tartaricacid.touhoulittlemaid.client.gui;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.WirelessIOContainer;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;
import com.github.tartaricacid.touhoulittlemaid.network.WirelessIOModeMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

/**
 * PORT: upstream {@code WirelessIOContainerGui}. Upstream draws texture
 * toggles; 1.7.10 uses two {@link GuiButton}s with the same behavior.
 */
public class GuiWirelessIO extends GuiContainer {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/wireless_io.png");
    private static final int BUTTON_IO_MODE = 0;
    private static final int BUTTON_FILTER_MODE = 1;

    private final WirelessIOContainer container;
    private boolean maidToChest;
    private boolean blacklist;

    public GuiWirelessIO(InventoryPlayer playerInventory, ItemStack wirelessIO, int handSlot) {
        super(new WirelessIOContainer(playerInventory, wirelessIO, handSlot));
        this.container = (WirelessIOContainer) this.inventorySlots;
        this.xSize = 176;
        this.ySize = 166;
        this.maidToChest = ItemWirelessIO.isMaidToChest(wirelessIO);
        this.blacklist = ItemWirelessIO.isBlacklist(wirelessIO);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        this.buttonList.clear();
        this.buttonList.add(new GuiButton(BUTTON_IO_MODE, this.guiLeft + 23, this.guiTop + 34, 18, 18, "IO"));
        this.buttonList.add(new GuiButton(BUTTON_FILTER_MODE, this.guiLeft + 136, this.guiTop + 26, 18, 18, "F"));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == BUTTON_IO_MODE) {
            this.maidToChest = !this.maidToChest;
        } else if (button.id == BUTTON_FILTER_MODE) {
            this.blacklist = !this.blacklist;
        } else {
            return;
        }
        CommonProxy.NETWORK.sendToServer(new WirelessIOModeMessage(this.maidToChest, this.blacklist));
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager()
            .bindTexture(TEXTURE);
        drawTexturedModalRect(this.guiLeft, this.guiTop, 0, 0, this.xSize, this.ySize);
        if (this.blacklist) {
            drawTexturedModalRect(this.guiLeft + 61, this.guiTop + 15, 0, 166, 54, 55);
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        String title = StatCollector.translateToLocal("container.touhou_little_maid.wireless_io");
        this.fontRendererObj.drawString(title, 8, 6, 0x404040);
        String ioMode = StatCollector.translateToLocal(
            this.maidToChest ? "tooltips.touhou_little_maid.wireless_io.io_mode.input"
                : "tooltips.touhou_little_maid.wireless_io.io_mode.output");
        String filterMode = StatCollector.translateToLocal(
            this.blacklist ? "tooltips.touhou_little_maid.wireless_io.filter_mode.blacklist"
                : "tooltips.touhou_little_maid.wireless_io.filter_mode.whitelist");
        this.fontRendererObj.drawString(ioMode + " / " + filterMode, 8, this.ySize - 96, 0x707070);
    }
}
