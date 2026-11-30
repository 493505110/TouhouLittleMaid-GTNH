package com.github.tartaricacid.touhoulittlemaid.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidSkin;
import com.github.tartaricacid.touhoulittlemaid.gui.ModelSwitcherContainer;
import com.github.tartaricacid.touhoulittlemaid.network.ModelSwitcherMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher.Preset;

// PORT: upstream client/gui/block/ModelSwitcherGui — local drafts and atomic save on close using 1.7.10 widgets.
public class GuiModelSwitcher extends GuiContainer {

    private static final int BROWSE_MODELS = 7;
    private static final int ADD_PRESET = 8;
    private static final int CANCEL = 9;
    private static final String DEFAULT_MODEL = "touhou_little_maid:hakurei_reimu";
    private final TileEntityModelSwitcher tile;
    private final List<Preset> presets = new ArrayList<>();
    private GuiTextField model;
    private GuiTextField name;
    private int facing;
    private int selectedIndex = -1;
    private UUID editSessionId;
    private boolean browsingModels;
    private boolean submittedClose;

    public GuiModelSwitcher(TileEntityModelSwitcher tile) {
        super(new ModelSwitcherContainer(tile));
        this.tile = tile;
        xSize = 260;
        ySize = 198;
        receiveInitialSettings();
    }

    private boolean receiveInitialSettings() {
        if (editSessionId != null || tile.getEditSessionId() == null) {
            return false;
        }
        editSessionId = tile.getEditSessionId();
        presets.addAll(tile.getPresets());
        selectedIndex = presets.isEmpty() ? -1 : Math.max(0, Math.min(tile.getIndex(), presets.size() - 1));
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        saveFields();
        receiveInitialSettings();
        super.initGui();
        buttonList.clear();
        model = new GuiTextField(fontRendererObj, guiLeft + 10, guiTop + 42, 240, 20);
        model.setMaxStringLength(128);
        name = new GuiTextField(fontRendererObj, guiLeft + 10, guiTop + 86, 240, 20);
        name.setMaxStringLength(64);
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
        buttonList.add(
            new GuiButton(
                ADD_PRESET,
                guiLeft + 174,
                guiTop + 164,
                76,
                20,
                StatCollector.translateToLocal("gui.touhou_little_maid.switcher.add")));
        buttonList.add(
            new GuiButton(CANCEL, guiLeft + 92, guiTop + 164, 76, 20, StatCollector.translateToLocal("gui.cancel")));
        loadFields();
        Keyboard.enableRepeatEvents(true);
    }

    private void saveFields() {
        if (model != null && selectedIndex >= 0 && selectedIndex < presets.size()) {
            presets.set(selectedIndex, new Preset(model.getText(), name.getText(), facing));
        }
    }

    private void loadFields() {
        Preset preset = selectedIndex >= 0 && selectedIndex < presets.size() ? presets.get(selectedIndex) : null;
        model.setText(preset == null ? DEFAULT_MODEL : preset.model());
        name.setText(preset == null ? "" : preset.name());
        facing = preset == null ? 2 : preset.facing();
        updateButtons();
    }

    private boolean sessionReady() {
        return editSessionId != null && editSessionId.equals(tile.getEditSessionId())
            && !tile.isInvalid()
            && tile.getWorldObj() == mc.theWorld
            && mc.theWorld.getTileEntity(tile.xCoord, tile.yCoord, tile.zCoord) == tile;
    }

    private void updateButtons() {
        boolean ready = sessionReady();
        boolean selected = selectedIndex >= 0 && selectedIndex < presets.size();
        boolean valid = presets.stream()
            .allMatch(Preset::valid);
        model.setEnabled(ready && selected);
        name.setEnabled(ready && selected);
        for (Object value : buttonList) {
            GuiButton button = (GuiButton) value;
            if (button.id == 6) {
                button.displayString = StatCollector.translateToLocal("gui.touhou_little_maid.switcher.facing") + ": "
                    + new String[] { "S", "W", "N", "E" }[facing];
            }
            button.enabled = button.id == CANCEL || ready && switch (button.id) {
                case 0 -> valid;
                case 1 -> presets.size() < TileEntityModelSwitcher.MAX_PRESETS && tile.findMaid() != null;
                case 2, 6, BROWSE_MODELS -> selected;
                case 3 -> selected && valid;
                case 4, 5 -> presets.size() > 1;
                case ADD_PRESET -> presets.size() < TileEntityModelSwitcher.MAX_PRESETS;
                default -> false;
            };
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (receiveInitialSettings()) {
            loadFields();
        }
        saveFields();
        updateButtons();
        model.updateCursorCounter();
        name.updateCursorCounter();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == CANCEL && button.enabled) {
            submittedClose = true;
            this.mc.thePlayer.closeScreen();
            return;
        }
        if (!button.enabled || !sessionReady()) {
            return;
        }
        saveFields();
        switch (button.id) {
            case 0 -> sendDraft(false);
            case 1 -> {
                EntityMaid maid = tile.findMaid();
                if (maid != null && presets.size() < TileEntityModelSwitcher.MAX_PRESETS) {
                    presets.add(
                        new Preset(
                            maid.getSkinId(),
                            maid.hasCustomNameTag() ? maid.getCustomNameTag() : "",
                            MathHelper.floor_double(maid.rotationYaw / 90 + 0.5D) & 3));
                    selectedIndex = presets.size() - 1;
                    loadFields();
                }
            }
            case 2 -> {
                presets.remove(selectedIndex);
                selectedIndex = presets.isEmpty() ? -1 : Math.min(selectedIndex, presets.size() - 1);
                loadFields();
            }
            case 3 -> sendDraft(true);
            case 4, 5 -> {
                selectedIndex = Math.floorMod(selectedIndex + (button.id == 4 ? -1 : 1), presets.size());
                loadFields();
            }
            case 6 -> facing = (facing + 1) & 3;
            case BROWSE_MODELS -> {
                browsingModels = true;
                this.mc.displayGuiScreen(new GuiMaidSkin(this.tile.getWorldObj(), () -> this.model.getText(), entry -> {
                    this.model.setText(entry.id());
                    saveFields();
                    returnToEditor();
                }, this::returnToEditor));
            }
            case ADD_PRESET -> {
                presets.add(new Preset(DEFAULT_MODEL, "", 2));
                selectedIndex = presets.size() - 1;
                loadFields();
            }
            default -> {}
        }
        saveFields();
        updateButtons();
    }

    private void returnToEditor() {
        browsingModels = false;
        this.mc.displayGuiScreen(this);
    }

    private boolean sendDraft(boolean apply) {
        saveFields();
        if (!sessionReady() || !presets.stream()
            .allMatch(Preset::valid)) {
            return false;
        }
        CommonProxy.NETWORK.sendToServer(
            new ModelSwitcherMessage(
                apply ? ModelSwitcherMessage.APPLY_DRAFT : ModelSwitcherMessage.SAVE_DRAFT,
                tile,
                editSessionId,
                presets,
                Math.max(0, selectedIndex)));
        return true;
    }

    @Override
    protected void keyTyped(char typed, int code) {
        if (!model.textboxKeyTyped(typed, code) && !name.textboxKeyTyped(typed, code)) {
            if (code == Keyboard.KEY_ESCAPE || code == mc.gameSettings.keyBindInventory.getKeyCode()) {
                if (!sessionReady() || sendDraft(false)) {
                    submittedClose = true;
                    this.mc.thePlayer.closeScreen();
                }
            } else {
                super.keyTyped(typed, code);
            }
        }
    }

    @Override
    public void onGuiClosed() {
        if (!browsingModels && !submittedClose) {
            sendDraft(false);
        }
        Keyboard.enableRepeatEvents(false);
        super.onGuiClosed();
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
                + (selectedIndex + 1)
                + "/"
                + presets.size(),
            10,
            9,
            0xFFFFFF);
        fontRendererObj
            .drawString(StatCollector.translateToLocal("gui.touhou_little_maid.switcher.model"), 10, 28, 0xCCCCCC);
        fontRendererObj
            .drawString(StatCollector.translateToLocal("gui.touhou_little_maid.switcher.name"), 10, 72, 0xCCCCCC);
        String status = editSessionId == null ? "waiting"
            : !sessionReady() ? "stale"
                : presets.stream()
                    .allMatch(Preset::valid) ? "" : "invalid";
        if (!status.isEmpty()) {
            fontRendererObj.drawString(
                StatCollector.translateToLocal("gui.touhou_little_maid.switcher." + status),
                10,
                188,
                0xFFAAAA);
        }
    }
}
