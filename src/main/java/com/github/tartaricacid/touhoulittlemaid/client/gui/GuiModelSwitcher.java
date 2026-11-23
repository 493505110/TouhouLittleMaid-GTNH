package com.github.tartaricacid.touhoulittlemaid.client.gui;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidSkin;
import com.github.tartaricacid.touhoulittlemaid.gui.ModelSwitcherContainer;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;
import com.github.tartaricacid.touhoulittlemaid.network.ModelSwitcherMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher;

// PORT: upstream client/gui/block/ModelSwitcherModelGui.java — edit a preset draft through the shared model browser.
public class GuiModelSwitcher extends GuiContainer {

    private static final int BROWSE_MODELS = 7;
    private final TileEntityModelSwitcher tile;
    private GuiTextField model;
    private GuiTextField name;
    private int facing;
    private String signature = "";

    public GuiModelSwitcher(TileEntityModelSwitcher tile) {
        super(new ModelSwitcherContainer(tile));
        this.tile = tile;
        xSize = 260;
        ySize = 198;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        String draftModel = this.model == null ? "" : this.model.getText();
        String draftName = this.name == null ? "" : this.name.getText();
        model = new GuiTextField(fontRendererObj, guiLeft + 10, guiTop + 42, 240, 20);
        model.setMaxStringLength(128);
        model.setText(draftModel);
        name = new GuiTextField(fontRendererObj, guiLeft + 10, guiTop + 86, 240, 20);
        name.setMaxStringLength(64);
        name.setText(draftName);
        String[] keys = { "save", "capture", "delete", "apply", "previous", "next", "facing" };
        for (int i = 0; i < keys.length; i++) {
            buttonList.add(
                new GuiButton(
                    i,
                    guiLeft + 10 + i % 3 * 82,
                    guiTop + 116 + i / 3 * 24,
                    76,
                    20,
                    StatCollector.translateToLocal("gui.touhou_little_maid.switcher." + keys[i])));
        }
        buttonList.add(
            new GuiButton(
                BROWSE_MODELS,
                guiLeft + 166,
                guiTop + 18,
                84,
                20,
                StatCollector.translateToLocal("gui.touhou_little_maid.switcher.browse_models")));
        loadFields();
    }

    private void loadFields() {
        String current = tile.getIndex() + ":" + tile.getPresets();
        if (!current.equals(signature)) {
            signature = current;
            TileEntityModelSwitcher.Preset preset = tile.getIndex() < tile.getPresets()
                .size() ? tile.getPresets()
                    .get(tile.getIndex()) : null;
            model.setText(preset == null ? MaidSkins.DEFAULT : preset.model());
            name.setText(preset == null ? "" : preset.name());
            facing = preset == null ? 0 : preset.facing();
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        loadFields();
        model.updateCursorCounter();
        name.updateCursorCounter();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 6) {
            facing = (facing + 1) & 3;
        } else if (button.id == BROWSE_MODELS) {
            this.mc.displayGuiScreen(new GuiMaidSkin(this.tile.getWorldObj(), () -> this.model.getText(), entry -> {
                this.model.setText(entry.id());
                this.mc.displayGuiScreen(this);
            }, () -> this.mc.displayGuiScreen(this)));
        } else {
            CommonProxy.NETWORK
                .sendToServer(new ModelSwitcherMessage(button.id, model.getText(), name.getText(), facing));
        }
    }

    @Override
    protected void keyTyped(char typed, int code) {
        if (!model.textboxKeyTyped(typed, code) && !name.textboxKeyTyped(typed, code)) {
            super.keyTyped(typed, code);
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        super.mouseClicked(x, y, button);
        model.mouseClicked(x, y, button);
        name.mouseClicked(x, y, button);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ySize, 0xFF303038);
        model.drawTextBox();
        name.drawTextBox();
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fontRendererObj.drawString(
            StatCollector.translateToLocal("tile.touhou_little_maid.model_switcher.name") + " "
                + (tile.getIndex() + 1)
                + "/"
                + tile.getPresets()
                    .size(),
            10,
            9,
            0xFFFFFF);
        fontRendererObj
            .drawString(StatCollector.translateToLocal("gui.touhou_little_maid.switcher.model"), 10, 28, 0xCCCCCC);
        fontRendererObj
            .drawString(StatCollector.translateToLocal("gui.touhou_little_maid.switcher.name"), 10, 72, 0xCCCCCC);
        fontRendererObj.drawString(new String[] { "S", "W", "N", "E" }[facing], 96, 170, 0xFFFFFF);
    }
}
