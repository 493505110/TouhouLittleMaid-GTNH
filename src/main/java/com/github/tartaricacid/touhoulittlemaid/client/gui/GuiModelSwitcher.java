package com.github.tartaricacid.touhoulittlemaid.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidSkin;
import com.github.tartaricacid.touhoulittlemaid.gui.ModelSwitcherContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.TextureButton;
import com.github.tartaricacid.touhoulittlemaid.network.ModelSwitcherMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher.Preset;

// PORT: upstream client/gui/block/ModelSwitcherGui — local drafts and atomic save on close using 1.7.10 widgets.
public class GuiModelSwitcher extends GuiContainer {

    private static final int BROWSE_MODELS = 7;
    private static final int ADD_PRESET = 8;
    private static final int CANCEL = 9;
    private static final int RELOAD = 10;
    private static final int PAGE_PREVIOUS = 11;
    private static final int PAGE_NEXT = 12;
    private static final int LIST_FIRST = 100;
    private static final int ROWS = 6;
    private static final ResourceLocation BACKGROUND = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/model_switcher.png");
    private static final String DEFAULT_MODEL = "touhou_little_maid:hakurei_reimu";
    private final TileEntityModelSwitcher tile;
    private final List<Preset> presets = new ArrayList<>();
    private GuiTextField model;
    private UnicodeTextField name;
    private int facing;
    private int selectedIndex = -1;
    private int page;
    private EntityMaid preview;
    private UUID editSessionId;
    private long editRevision;
    private List<Preset> pendingPresets;
    private int pendingIndex;
    private boolean browsingModels;
    private boolean submittedClose;

    public GuiModelSwitcher(TileEntityModelSwitcher tile) {
        super(new ModelSwitcherContainer(tile));
        this.tile = tile;
        xSize = 256;
        ySize = 166;
        receiveInitialSettings();
    }

    private boolean receiveInitialSettings() {
        if (editSessionId != null || tile.getEditSessionId() == null) {
            return false;
        }
        editSessionId = tile.getEditSessionId();
        editRevision = tile.getEditRevision();
        presets.addAll(tile.getPresets());
        selectedIndex = presets.isEmpty() ? -1 : Math.max(0, Math.min(tile.getIndex(), presets.size() - 1));
        page = Math.max(0, selectedIndex / ROWS);
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        saveFields();
        receiveInitialSettings();
        super.initGui();
        buttonList.clear();
        if (preview == null && mc.theWorld != null) {
            preview = new EntityMaid(mc.theWorld);
            preview.setMaidOwner(mc.thePlayer);
        }
        model = new GuiTextField(fontRendererObj, guiLeft + 12, guiTop + 111, 119, 14);
        model.setMaxStringLength(128);
        name = new UnicodeTextField(fontRendererObj, guiLeft + 12, guiTop + 65, 119, 20);
        name.setMaxStringLength(64);
        addButton(0, 12, 135, 121, 20, "save");
        addButton(1, 12, 88, 57, 16, "capture");
        addButton(2, 196, 139, 53, 20, "delete");
        addButton(3, 74, 88, 57, 16, "apply");
        addButton(4, 12, 170, 76, 20, "previous");
        addButton(5, 94, 170, 76, 20, "next");
        addButton(6, 55, 38, 76, 20, "facing");
        addButton(BROWSE_MODELS, 55, 15, 76, 20, "browse_models");
        addButton(ADD_PRESET, 141, 139, 53, 20, "add");
        addButton(RELOAD, 12, 135, 121, 20, "reload");
        buttonList.add(
            new GuiButton(CANCEL, guiLeft + 176, guiTop + 170, 73, 20, StatCollector.translateToLocal("gui.cancel")));
        buttonList
            .add(new TextureButton(PAGE_PREVIOUS, guiLeft + 141, guiTop + 7, 13, 16, 0, 204, 16, BACKGROUND, null));
        buttonList.add(new TextureButton(PAGE_NEXT, guiLeft + 236, guiTop + 7, 13, 16, 13, 204, 16, BACKGROUND, null));
        loadFields();
        Keyboard.enableRepeatEvents(true);
    }

    @SuppressWarnings("unchecked")
    private void addButton(int id, int x, int y, int width, int height, String key) {
        buttonList.add(
            new GuiButton(
                id,
                guiLeft + x,
                guiTop + y,
                width,
                height,
                StatCollector.translateToLocal("gui.touhou_little_maid.switcher." + key)));
    }

    @SuppressWarnings("unchecked")
    private void rebuildListButtons() {
        buttonList.removeIf(value -> ((GuiButton) value).id >= LIST_FIRST);
        page = Math.max(0, Math.min(page, Math.max(0, (presets.size() - 1) / ROWS)));
        for (int row = 0; row < ROWS && page * ROWS + row < presets.size(); row++) {
            buttonList.add(new PresetButton(page * ROWS + row, guiLeft + 141, guiTop + 24 + row * 19));
        }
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
        rebuildListButtons();
        updateButtons();
    }

    private boolean sessionReady() {
        acknowledgeSubmission();
        return editSessionId != null && editSessionId.equals(tile.getEditSessionId())
            && editRevision == tile.getEditRevision()
            && pendingPresets == null
            && !tile.isInvalid()
            && tile.getWorldObj() == mc.theWorld
            && mc.theWorld.getTileEntity(tile.xCoord, tile.yCoord, tile.zCoord) == tile;
    }

    private void acknowledgeSubmission() {
        if (pendingPresets != null && editRevision != tile.getEditRevision()) {
            if (editSessionId.equals(tile.getEditSessionId()) && pendingPresets.equals(tile.getPresets())
                && pendingIndex == tile.getIndex()) {
                editRevision = tile.getEditRevision();
            }
            pendingPresets = null;
        }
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
            if (button.id >= LIST_FIRST) {
                button.enabled = ready;
                continue;
            }
            if (button.id == 6) {
                button.displayString = StatCollector.translateToLocal("gui.touhou_little_maid.switcher.facing") + ": "
                    + new String[] { "S", "W", "N", "E" }[facing];
            }
            if (button.id == RELOAD) {
                button.visible = editSessionId != null && pendingPresets == null
                    && editRevision != tile.getEditRevision();
                button.enabled = button.visible && editSessionId.equals(tile.getEditSessionId());
                continue;
            }
            if (button.id == 0) {
                button.visible = !(editSessionId != null && pendingPresets == null
                    && editRevision != tile.getEditRevision());
            }
            button.enabled = button.id == CANCEL || ready && switch (button.id) {
                case 0 -> valid;
                case 1 -> presets.size() < TileEntityModelSwitcher.MAX_PRESETS && tile.findMaid() != null;
                case 2, 6, BROWSE_MODELS -> selected;
                case 3 -> selected && valid;
                case 4, 5 -> presets.size() > 1;
                case ADD_PRESET -> presets.size() < TileEntityModelSwitcher.MAX_PRESETS;
                case PAGE_PREVIOUS -> page > 0;
                case PAGE_NEXT -> (page + 1) * ROWS < presets.size();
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
        if (button.id == RELOAD && button.enabled) {
            presets.clear();
            presets.addAll(tile.getPresets());
            editRevision = tile.getEditRevision();
            selectedIndex = presets.isEmpty() ? -1 : Math.max(0, Math.min(tile.getIndex(), presets.size() - 1));
            loadFields();
            return;
        }
        if (button.id == CANCEL && button.enabled) {
            submittedClose = true;
            this.mc.thePlayer.closeScreen();
            return;
        }
        if (!button.enabled || !sessionReady()) {
            return;
        }
        saveFields();
        if (button.id >= LIST_FIRST) {
            int index = button.id - LIST_FIRST;
            selectedIndex = selectedIndex == index ? -1 : index;
            loadFields();
            return;
        }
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
                    page = selectedIndex / ROWS;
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
                page = selectedIndex / ROWS;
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
                page = selectedIndex / ROWS;
                loadFields();
            }
            case PAGE_PREVIOUS, PAGE_NEXT -> {
                page += button.id == PAGE_PREVIOUS ? -1 : 1;
                rebuildListButtons();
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
                editRevision,
                presets,
                Math.max(0, selectedIndex)));
        pendingPresets = List.copyOf(presets);
        pendingIndex = Math.max(0, selectedIndex);
        updateButtons();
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
        GL11.glColor4f(1, 1, 1, 1);
        mc.getTextureManager()
            .bindTexture(BACKGROUND);
        drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);
        if (selectedIndex >= 0 && selectedIndex < presets.size()) {
            if (preview != null && presets.get(selectedIndex)
                .valid()) {
                preview.setSkinId(model.getText());
                GuiInventory.func_147046_a(guiLeft + 30, guiTop + 60, 25, -25, -20, preview);
            }
            model.drawTextBox();
            name.drawTextBox();
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        String binding = tile.getUuid() == null
            ? StatCollector.translateToLocal("gui.touhou_little_maid.model_switcher.uuid.empty")
            : tile.getUuid()
                .toString();
        drawCenteredString(fontRendererObj, binding, 128, -10, 0xFFFFFF);
        drawCenteredString(
            fontRendererObj,
            (page + 1) + "/" + (Math.max(0, (presets.size() - 1) / ROWS) + 1),
            193,
            12,
            0xFFFFFF);
        if (selectedIndex >= 0) fontRendererObj
            .drawString(StatCollector.translateToLocal("gui.touhou_little_maid.switcher.model"), 12, 102, 0xCCCCCC);
        String status = editSessionId == null || pendingPresets != null ? "waiting"
            : !sessionReady() ? "stale"
                : presets.stream()
                    .allMatch(Preset::valid) ? "" : "invalid";
        if (!status.isEmpty()) {
            fontRendererObj.drawString(
                StatCollector.translateToLocal("gui.touhou_little_maid.switcher." + status),
                12,
                194,
                0xFFAAAA);
        }
    }

    private final class PresetButton extends GuiButton {

        private final int index;

        private PresetButton(int index, int x, int y) {
            super(LIST_FIRST + index, x, y, 108, 19, "");
            this.index = index;
        }

        @Override
        public void drawButton(Minecraft minecraft, int mouseX, int mouseY) {
            if (!visible || index >= presets.size()) return;
            boolean selected = selectedIndex == index;
            boolean hovered = mouseX >= xPosition && mouseY >= yPosition
                && mouseX < xPosition + width
                && mouseY < yPosition + height;
            minecraft.getTextureManager()
                .bindTexture(BACKGROUND);
            float light = enabled ? 1.0F : 0.55F;
            GL11.glColor4f(light, light, light, 1);
            drawTexturedModalRect(
                xPosition,
                yPosition,
                selected ? 108 : 0,
                166 + (!selected && hovered && enabled ? 19 : 0),
                width,
                height);
            Preset preset = presets.get(index);
            String label = preset.valid() ? MaidModelPacks.getDisplayName(preset.model()) : preset.model();
            drawCenteredString(
                minecraft.fontRenderer,
                minecraft.fontRenderer.trimStringToWidth(label, 100),
                xPosition + width / 2,
                yPosition + 5,
                0xFFFFFF);
            GL11.glColor4f(1, 1, 1, 1);
        }
    }
}
