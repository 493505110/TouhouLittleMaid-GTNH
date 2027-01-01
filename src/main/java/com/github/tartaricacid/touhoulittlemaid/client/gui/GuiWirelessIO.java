package com.github.tartaricacid.touhoulittlemaid.client.gui;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.gui.WirelessIOContainer;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;
import com.github.tartaricacid.touhoulittlemaid.network.WirelessIOModeMessage;
import com.github.tartaricacid.touhoulittlemaid.network.WirelessIOSlotConfigMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

/**
 * PORT: upstream {@code WirelessIOContainerGui}. Use its button atlas with the
 * 1.7.10 container and slot configuration page.
 */
public class GuiWirelessIO extends GuiContainer {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/wireless_io.png");
    private static final ResourceLocation SLOT_TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/wireless_io_slot_config.png");
    private static final int BUTTON_IO_MODE = 0;
    private static final int BUTTON_FILTER_MODE = 1;
    private static final int BUTTON_SLOT_CONFIG = 2;
    private static final int BUTTON_DONE = 3;
    private static final int BUTTON_CANCEL = 4;
    private static final int SLOT_BUTTON_START = 100;
    private static final int SLOT_PAGE_WIDTH = 155;
    private static final int SLOT_PAGE_HEIGHT = 160;
    private static final int[] SLOT_ROWS = { 8, 30, 53, 71, 94, 112 };
    private static final String LANG = "gui.touhou_little_maid.wireless_io.";

    private boolean maidToChest;
    private boolean blacklist;
    private boolean configuringSlots;
    private boolean leavingSlotPage;
    private long savedSlots;
    private long draftSlots;

    public GuiWirelessIO(InventoryPlayer playerInventory, ItemStack wirelessIO, int handSlot) {
        super(new WirelessIOContainer(playerInventory, wirelessIO, handSlot));
        this.xSize = 176;
        this.ySize = 166;
        this.maidToChest = ItemWirelessIO.isMaidToChest(wirelessIO);
        this.blacklist = ItemWirelessIO.isBlacklist(wirelessIO);
        this.savedSlots = ItemWirelessIO.getSlotConfig(wirelessIO);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        updateButtons();
    }

    @SuppressWarnings("unchecked")
    private void updateButtons() {
        this.buttonList.clear();
        if (!configuringSlots) {
            this.buttonList.add(new ModeButton(BUTTON_IO_MODE, guiLeft + 23, guiTop + 34, 18, 194, 32, -18));
            this.buttonList.add(new ModeButton(BUTTON_FILTER_MODE, guiLeft + 136, guiTop + 26, 16, 176, 0, 16));
            this.buttonList.add(new ModeButton(BUTTON_SLOT_CONFIG, guiLeft + 136, guiTop + 44, 16, 208, 0, 0));
            return;
        }
        int left = (width - SLOT_PAGE_WIDTH) / 2;
        int top = (height - SLOT_PAGE_HEIGHT) / 2;
        for (int slot = 0; slot < MaidInventory.BACKPACK_SLOTS; slot++) {
            this.buttonList.add(new SlotButton(slot, left + 8 + slot % 6 * 18, top + SLOT_ROWS[slot / 6]));
        }
        this.buttonList.add(new SlotButton(ItemWirelessIO.MAIN_HAND_CONFIG_SLOT, left + 131, top + 8));
        this.buttonList.add(new SlotButton(ItemWirelessIO.OFF_HAND_CONFIG_SLOT, left + 131, top + 26));
        this.buttonList
            .add(new GuiButton(BUTTON_DONE, left, top + 140, 60, 20, StatCollector.translateToLocal("gui.done")));
        this.buttonList.add(
            new GuiButton(BUTTON_CANCEL, left + 62, top + 140, 60, 20, StatCollector.translateToLocal("gui.cancel")));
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
        GL11.glColor4f(1, 1, 1, 1);
        mc.getTextureManager()
            .bindTexture(SLOT_TEXTURE);
        drawTexturedModalRect(
            (width - SLOT_PAGE_WIDTH) / 2,
            (height - SLOT_PAGE_HEIGHT) / 2,
            0,
            0,
            SLOT_PAGE_WIDTH,
            136);
        for (Object value : buttonList) {
            ((GuiButton) value).drawButton(mc, mouseX, mouseY);
        }
        for (Object value : buttonList) {
            if (value instanceof SlotButton slot && slot.mousePressed(mc, mouseX, mouseY)
                && slot.id >= SLOT_BUTTON_START + ItemWirelessIO.MAIN_HAND_CONFIG_SLOT) {
                String key = slot.id == SLOT_BUTTON_START + ItemWirelessIO.MAIN_HAND_CONFIG_SLOT ? "main_hand"
                    : "off_hand";
                drawHoveringText(List.of(StatCollector.translateToLocal(LANG + key)), mouseX, mouseY, fontRendererObj);
                break;
            }
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (!configuringSlots) {
            super.mouseClicked(mouseX, mouseY, button);
            if (configuringSlots) {
                updateButtons();
            }
            return;
        }
        if (button == 0) {
            for (Object value : buttonList) {
                GuiButton target = (GuiButton) value;
                if (target.mousePressed(mc, mouseX, mouseY)) {
                    target.func_146113_a(mc.getSoundHandler());
                    actionPerformed(target);
                    return;
                }
            }
        }
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int state) {
        if (state == 0 && leavingSlotPage) {
            leavingSlotPage = false;
            return;
        }
        super.mouseMovedOrUp(mouseX, mouseY, state);
    }

    @Override
    protected void handleMouseClick(Slot slot, int slotId, int clickedButton, int clickType) {
        if (!configuringSlots) {
            super.handleMouseClick(slot, slotId, clickedButton, clickType);
        }
    }

    @Override
    protected void keyTyped(char character, int keyCode) {
        if (configuringSlots) {
            if (keyCode == Keyboard.KEY_ESCAPE || keyCode == mc.gameSettings.keyBindInventory.getKeyCode()) {
                configuringSlots = false;
                updateButtons();
            }
            return;
        }
        super.keyTyped(character, keyCode);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == BUTTON_SLOT_CONFIG) {
            if (mc.thePlayer.inventory.getItemStack() != null) {
                return;
            }
            this.draftSlots = this.savedSlots;
            configuringSlots = true;
            return;
        }
        if (configuringSlots) {
            if (button instanceof SlotButton slot) {
                this.draftSlots ^= slot.slotMask;
            } else if (button.id == BUTTON_DONE || button.id == BUTTON_CANCEL) {
                if (button.id == BUTTON_DONE && this.draftSlots != this.savedSlots) {
                    CommonProxy.NETWORK
                        .sendToServer(new WirelessIOSlotConfigMessage(inventorySlots.windowId, this.draftSlots));
                    this.savedSlots = this.draftSlots;
                }
                configuringSlots = false;
                leavingSlotPage = true;
                updateButtons();
            }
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

    // PORT: upstream WirelessIOSlotButton.
    private class SlotButton extends GuiButton {

        private final long slotMask;

        private SlotButton(int slot, int x, int y) {
            super(SLOT_BUTTON_START + slot, x, y, 16, 16, "");
            this.slotMask = 1L << slot;
        }

        @Override
        public void drawButton(Minecraft client, int mouseX, int mouseY) {
            if (!visible) {
                return;
            }
            boolean disabled = (draftSlots & this.slotMask) != 0;
            GL11.glColor4f(1, 1, 1, 1);
            client.getTextureManager()
                .bindTexture(SLOT_TEXTURE);
            drawTexturedModalRect(
                xPosition,
                yPosition,
                disabled ? 174 : 158,
                mousePressed(client, mouseX, mouseY) ? 16 : 0,
                width,
                height);
        }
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
