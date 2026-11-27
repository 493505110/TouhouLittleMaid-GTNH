package com.github.tartaricacid.touhoulittlemaid.client.gui;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.gui.WirelessIOContainer;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;
import com.github.tartaricacid.touhoulittlemaid.network.WirelessIOModeMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

/**
 * PORT: upstream {@code WirelessIOContainerGui}. Use its button atlas with the
 * 1.7.10 container and slot configuration page.
 */
public class GuiWirelessIO extends GuiContainer {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/wireless_io.png");
    private static final int BUTTON_IO_MODE = 0;
    private static final int BUTTON_FILTER_MODE = 1;
    private static final int BUTTON_SLOT_CONFIG = 2;
    private static final int BUTTON_DONE = 3;
    private static final String LANG = "gui.touhou_little_maid.wireless_io.";

    private final WirelessIOContainer container;
    private boolean maidToChest;
    private boolean blacklist;
    private boolean configuringSlots;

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
        this.buttonList.add(new ModeButton(BUTTON_IO_MODE, guiLeft + 23, guiTop + 34, 18, 194, 32, -18));
        this.buttonList.add(new ModeButton(BUTTON_FILTER_MODE, guiLeft + 136, guiTop + 26, 16, 176, 0, 16));
        this.buttonList.add(new ModeButton(BUTTON_SLOT_CONFIG, guiLeft + 136, guiTop + 44, 16, 208, 0, 0));
        this.buttonList.add(
            new GuiButton(BUTTON_DONE, guiLeft + 8, guiTop + 127, 160, 18, StatCollector.translateToLocal("gui.done")));
        for (int i = 0; i < MaidInventory.BACKPACK_SLOTS; i++) {
            this.buttonList.add(
                new GuiButton(
                    WirelessIOContainer.SLOT_ACTION_START + i,
                    guiLeft + 7 + i % 9 * 18,
                    guiTop + 24 + i / 9 * 18,
                    18,
                    18,
                    ""));
        }
        updateSlotButtons();
    }

    private void updateSlotButtons() {
        for (Object value : buttonList) {
            GuiButton button = (GuiButton) value;
            boolean slotButton = button.id >= WirelessIOContainer.SLOT_ACTION_START;
            button.visible = (button.id == BUTTON_DONE || slotButton) == configuringSlots;
            if (slotButton) {
                int slot = button.id - WirelessIOContainer.SLOT_ACTION_START;
                boolean disabled = ItemWirelessIO.isSlotDisabled(container.getWirelessIO(), slot);
                button.displayString = (disabled ? "\u00a7c" : "\u00a7a") + (slot + 1);
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (!configuringSlots) {
            super.drawScreen(mouseX, mouseY, partialTicks);
            if (mc.thePlayer.inventory.getItemStack() == null) {
                for (Object value : buttonList) {
                    if (value instanceof ModeButton button && button.mousePressed(mc, mouseX, mouseY)) {
                        drawHoveringText(button.tooltip(), mouseX, mouseY, fontRendererObj);
                        break;
                    }
                }
            }
            return;
        }
        drawDefaultBackground();
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ySize, 0xFF303038);
        fontRendererObj.drawString(StatCollector.translateToLocal(LANG + "slots"), guiLeft + 8, guiTop + 8, 0xFFFFFF);
        fontRendererObj.drawSplitString(
            StatCollector.translateToLocal(LANG + "slot_help"),
            guiLeft + 8,
            guiTop + 103,
            160,
            0xFFFFFF);
        for (Object value : buttonList) {
            ((GuiButton) value).drawButton(mc, mouseX, mouseY);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (!configuringSlots) {
            super.mouseClicked(mouseX, mouseY, button);
            return;
        }
        if (button == 0) {
            for (Object value : buttonList) {
                GuiButton target = (GuiButton) value;
                if (target.mousePressed(mc, mouseX, mouseY)) {
                    actionPerformed(target);
                    return;
                }
            }
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == BUTTON_SLOT_CONFIG || button.id == BUTTON_DONE) {
            configuringSlots = button.id == BUTTON_SLOT_CONFIG;
            updateSlotButtons();
            return;
        }
        int slot = button.id - WirelessIOContainer.SLOT_ACTION_START;
        if (slot >= 0 && slot < MaidInventory.BACKPACK_SLOTS) {
            ItemWirelessIO.toggleSlot(container.getWirelessIO(), slot);
            mc.playerController.sendEnchantPacket(inventorySlots.windowId, button.id);
            updateSlotButtons();
            return;
        }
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

    private class ModeButton extends GuiButton {

        private final int u;
        private final int v;
        private final int activeOffset;

        private ModeButton(int id, int x, int y, int size, int u, int v, int activeOffset) {
            super(id, x, y, size, size, "");
            this.u = u;
            this.v = v;
            this.activeOffset = activeOffset;
        }

        @Override
        public void drawButton(Minecraft client, int mouseX, int mouseY) {
            if (!visible) {
                return;
            }
            boolean active = id == BUTTON_IO_MODE ? maidToChest : id == BUTTON_FILTER_MODE && blacklist;
            field_146123_n = mousePressed(client, mouseX, mouseY);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            client.getTextureManager()
                .bindTexture(TEXTURE);
            drawTexturedModalRect(
                xPosition,
                yPosition,
                u + (active ? activeOffset : 0),
                v + (field_146123_n ? height : 0),
                width,
                height);
        }

        private List<String> tooltip() {
            return switch (id) {
                case BUTTON_IO_MODE -> List.of(
                    StatCollector.translateToLocal(LANG + "io_mode"),
                    StatCollector.translateToLocal(
                        "tooltips.touhou_little_maid.wireless_io.io_mode." + (maidToChest ? "input" : "output")));
                case BUTTON_FILTER_MODE -> List.of(
                    StatCollector.translateToLocal(LANG + "filter_mode"),
                    StatCollector.translateToLocal(
                        "tooltips.touhou_little_maid.wireless_io.filter_mode."
                            + (blacklist ? "blacklist" : "whitelist")));
                default -> List.of(StatCollector.translateToLocal(LANG + "config_slot"));
            };
        }
    }
}
