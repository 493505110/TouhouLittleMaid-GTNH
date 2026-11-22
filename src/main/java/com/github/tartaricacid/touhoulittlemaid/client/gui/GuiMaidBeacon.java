package com.github.tartaricacid.touhoulittlemaid.client.gui;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.gui.MaidBeaconContainer;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBeacon;

public class GuiMaidBeacon extends GuiContainer {

    private static final String[] EFFECTS = { "gui.touhou_little_maid.beacon.off", "potion.moveSpeed",
        "potion.fireResistance", "potion.damageBoost", "potion.resistance", "potion.regeneration" };

    public GuiMaidBeacon(TileEntityMaidBeacon beacon) {
        super(new MaidBeaconContainer(beacon));
        xSize = 230;
        ySize = 198;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        for (int i = 0; i < EFFECTS.length; i++) {
            buttonList.add(
                new GuiButton(
                    i,
                    guiLeft + 10 + i % 2 * 108,
                    guiTop + 40 + i / 2 * 24,
                    102,
                    20,
                    StatCollector.translateToLocal(EFFECTS[i])));
        }
        String[] keys = { "store_one", "take_one", "store_all", "overflow", "take_all" };
        for (int i = 0; i < keys.length; i++) {
            buttonList.add(
                new GuiButton(
                    i + 6,
                    guiLeft + 10 + i % 2 * 108,
                    guiTop + 114 + i / 2 * 24,
                    102,
                    20,
                    StatCollector.translateToLocal("gui.touhou_little_maid.beacon." + keys[i])));
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        mc.playerController.sendEnchantPacket(inventorySlots.windowId, button.id);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ySize, 0xFF303038);
        MaidBeaconContainer data = (MaidBeaconContainer) inventorySlots;
        for (Object entry : buttonList) {
            GuiButton button = (GuiButton) entry;
            button.enabled = button.id != data.effect + 1;
            if (button.id == 9) {
                button.displayString = StatCollector.translateToLocal("gui.touhou_little_maid.beacon.overflow") + ": "
                    + StatCollector.translateToLocal(data.overflow ? "options.on" : "options.off");
            }
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fontRendererObj
            .drawString(StatCollector.translateToLocal("tile.touhou_little_maid.maid_beacon.name"), 10, 8, 0xFFFFFF);
        MaidBeaconContainer data = (MaidBeaconContainer) inventorySlots;
        fontRendererObj.drawString(
            String.format(java.util.Locale.ROOT, "%.2f / %.2f P", data.power, data.capacity),
            10,
            24,
            0xCCCCCC);
    }
}
