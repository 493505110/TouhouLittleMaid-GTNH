package com.github.tartaricacid.touhoulittlemaid.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.gui.entity.cache.MaidThumbnailCache;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPack;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.ModelBrowserWidgets;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.TextureButton;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSoundPacks;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSkinMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSoundPackMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidToggleTabMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.client.config.GuiCheckBox;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** PORT: upstream AbstractModelGui and MaidModelGui — paged 1.7.10 model browser. */
@SideOnly(Side.CLIENT)
public final class GuiMaidSkin extends GuiScreen {

    private static final ResourceLocation BG = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/skin_select.png");
    private static final ResourceLocation SIDE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/skin_select_side.png");
    private static final ResourceLocation EMPTY_ICON = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/empty_model_pack_icon.png");
    private static final int PACKS_PER_PAGE = 7;
    private static final int COLUMNS = 11;
    private static final int ROWS = 5;
    private static final int PREVIOUS_PAGE = -1;
    private static final int NEXT_PAGE = -2;
    private static final int CACHE = 104;

    private final EntityMaid preview;
    private final EntityMaid thumbnailPreview;
    private final Supplier<String> selectedModel;
    private final Consumer<MaidModelEntry> selectModel;
    private final Runnable returnToParent;
    private List<MaidModelPack> packs = MaidModelPacks.packs();
    private List<MaidModelEntry> allModels = List.of();
    private final List<TextureButton> modelButtons = new ArrayList<>();
    private List<MaidModelEntry> shown = List.of();
    private List<MaidModelEntry> visibleModels = List.of();
    private GuiTextField searchBox;
    private boolean searchMode;
    private String query = "";
    private int packIndex;
    private int row;
    private int startX;
    private int startY;
    private int ticks;
    private boolean draggingScroll;
    private int scrollGrabOffset;
    private long resourceRevision = -1L;

    public GuiMaidSkin(EntityMaid maid) {
        this(
            maid.worldObj,
            maid::getSkinId,
            model -> selectMaidModel(maid, model),
            () -> CommonProxy.NETWORK.sendToServer(new MaidToggleTabMessage(maid.getEntityId(), MaidGuiHandler.MAIN)));
    }

    public GuiMaidSkin(World world, Supplier<String> selectedModel, Consumer<MaidModelEntry> selectModel,
        Runnable returnToParent) {
        this.selectedModel = selectedModel;
        this.selectModel = selectModel;
        this.returnToParent = returnToParent;
        this.preview = new EntityMaid(world);
        this.preview.setHealth(this.preview.getMaxHealth());
        this.preview.onGround = true;
        this.thumbnailPreview = new EntityMaid(world);
        this.thumbnailPreview.setHealth(this.thumbnailPreview.getMaxHealth());
        this.thumbnailPreview.onGround = true;
        String selected = selectedModel.get();
        for (int index = 0; index < this.packs.size(); index++) {
            if (this.packs.get(index)
                .models()
                .stream()
                .anyMatch(
                    model -> model.id()
                        .equals(selected))) {
                this.packIndex = index;
                break;
            }
        }
    }

    @Override
    public void initGui() {
        this.resourceRevision = MaidModelPacks.revision();
        this.packs = MaidModelPacks.packs();
        this.allModels = this.packs.stream()
            .flatMap(
                pack -> pack.models()
                    .stream())
            .toList();
        this.packIndex = MathHelper.clamp_int(this.packIndex, 0, Math.max(0, this.packs.size() - 1));
        this.buttonList.clear();
        this.modelButtons.clear();
        this.startX = Math.min(this.width / 2 + 50, this.width - 145);
        this.startY = Math.min(this.height / 2, this.height - 122);
        Keyboard.enableRepeatEvents(true);
        this.searchBox = new GuiTextField(this.fontRendererObj, this.startX - 96, this.startY + 101, 216, 18);
        this.searchBox.setMaxStringLength(48);
        this.searchBox.setText(this.query);
        this.searchBox.setFocused(this.searchMode);

        GuiButton previous = new GuiButton(PREVIOUS_PAGE, this.startX - 119, this.startY - 101, 20, 20, "<");
        GuiButton next = new GuiButton(NEXT_PAGE, this.startX + 99, this.startY - 101, 20, 20, ">");
        previous.enabled = firstPack() > 0;
        next.enabled = firstPack() + PACKS_PER_PAGE < this.packs.size();
        this.buttonList.add(previous);
        this.buttonList.add(next);
        for (int index = firstPack(); index < packPageEnd(); index++) {
            final int selected = index;
            boolean active = !this.searchMode && index == this.packIndex;
            int x = packX(index);
            this.buttonList.add(
                new TextureButton(
                    index,
                    x,
                    this.startY + (active ? -108 : -105),
                    28,
                    active ? 31 : 25,
                    116,
                    active ? 224 : 194,
                    0,
                    BG,
                    () -> openPack(selected)));
        }
        this.buttonList
            .add(new TextureButton(100, this.startX + 122, this.startY - 97, 21, 17, 58, 201, 18, BG, this::close));
        this.buttonList.add(
            new TextureButton(
                101,
                this.startX - 121,
                this.startY + (this.searchMode ? 96 : 100),
                24,
                this.searchMode ? 26 : 21,
                145,
                this.searchMode ? 194 : 220,
                0,
                BG,
                this::openSearch));
        this.buttonList.add(ModelBrowserWidgets.cacheCheckBox(CACHE, (this.startX - 128) / 2, this.startY - 101));
        refreshModels();
    }

    private void openPack(int index) {
        this.packIndex = index;
        this.row = 0;
        this.searchMode = false;
        this.query = "";
        initGui();
    }

    private void openSearch() {
        this.searchMode = true;
        this.row = 0;
        initGui();
    }

    private int firstPack() {
        return this.packIndex / PACKS_PER_PAGE * PACKS_PER_PAGE;
    }

    private int packPageEnd() {
        return Math.min(firstPack() + PACKS_PER_PAGE, this.packs.size());
    }

    private int packX(int index) {
        return this.startX - 98 + (index - firstPack()) * 28;
    }

    private void refreshModels() {
        if (this.packs.isEmpty()) {
            this.shown = List.of();
        } else if (!this.searchMode) {
            this.shown = this.packs.get(this.packIndex)
                .models();
        } else {
            String lower = this.query.trim()
                .toLowerCase(Locale.ROOT);
            this.shown = lower.isEmpty() ? this.allModels
                : this.allModels.stream()
                    .filter(model -> matches(model, lower))
                    .toList();
        }
        rebuildModelButtons();
    }

    private static boolean matches(MaidModelEntry model, String query) {
        return model.id()
            .toLowerCase(Locale.ROOT)
            .contains(query)
            || MaidModelPacks.getDisplayName(model.id())
                .toLowerCase(Locale.ROOT)
                .contains(query)
            || model.description()
                .stream()
                .anyMatch(
                    text -> MaidModelPacks.translate(text, text)
                        .toLowerCase(Locale.ROOT)
                        .contains(query));
    }

    private int maxRow() {
        return Math.max(0, (this.shown.size() + COLUMNS - 1) / COLUMNS - ROWS);
    }

    private void rebuildModelButtons() {
        this.row = MathHelper.clamp_int(this.row, 0, maxRow());
        this.buttonList.removeAll(this.modelButtons);
        this.modelButtons.clear();
        int start = this.row * COLUMNS;
        this.visibleModels = this.shown.subList(start, Math.min(start + COLUMNS * ROWS, this.shown.size()));
        for (int index = 0; index < this.visibleModels.size(); index++) {
            MaidModelEntry model = this.visibleModels.get(index);
            this.modelButtons.add(
                new TextureButton(
                    index + 200,
                    modelX(index),
                    modelY(index),
                    15,
                    24,
                    41,
                    201,
                    24,
                    BG,
                    () -> clickModel(model)));
        }
        TextureButton up = new TextureButton(
            102,
            this.startX + 125,
            this.startY - 73,
            14,
            10,
            24,
            15,
            10,
            SIDE,
            () -> scroll(-1));
        TextureButton down = new TextureButton(
            103,
            this.startX + 125,
            this.startY + 83,
            14,
            10,
            38,
            15,
            10,
            SIDE,
            () -> scroll(1));
        up.enabled = this.row > 0;
        down.enabled = this.row < maxRow();
        this.modelButtons.add(up);
        this.modelButtons.add(down);
        this.buttonList.addAll(this.modelButtons);
    }

    private int modelX(int index) {
        return this.startX - 108 + 20 * (index % COLUMNS);
    }

    private int modelY(int index) {
        return this.startY - 61 + 30 * (index / COLUMNS);
    }

    private void scroll(int rows) {
        this.row = MathHelper.clamp_int(this.row + rows, 0, maxRow());
        rebuildModelButtons();
    }

    private void clickModel(MaidModelEntry model) {
        if (model.easterEgg()) {
            return;
        }
        if (isShiftKeyDown()) {
            this.mc.displayGuiScreen(new GuiMaidModelDetails(this, this.preview.worldObj, model));
        } else {
            this.selectModel.accept(model);
        }
    }

    private static void selectMaidModel(EntityMaid maid, MaidModelEntry model) {
        CommonProxy.NETWORK.sendToServer(new MaidSkinMessage(maid.getEntityId(), model.id()));
        if (!model.soundPack()
            .isEmpty() && MaidSoundPacks.isValidId(model.soundPack())) {
            CommonProxy.NETWORK.sendToServer(new MaidSoundPackMessage(maid.getEntityId(), model.soundPack()));
        }
    }

    private void close() {
        this.returnToParent.run();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == PREVIOUS_PAGE || button.id == NEXT_PAGE) {
            openPack(firstPack() + (button.id == PREVIOUS_PAGE ? -PACKS_PER_PAGE : PACKS_PER_PAGE));
        } else if (button.id == CACHE && button instanceof GuiCheckBox checkbox) {
            ModelBrowserWidgets.setCacheEnabled(checkbox.isChecked());
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        if (button == 0 && maxRow() > 0 && ModelBrowserWidgets.overScrollbar(x, y, this.startX, this.startY)) {
            int thumbY = ModelBrowserWidgets.thumbY(this.startY, this.row, maxRow());
            this.scrollGrabOffset = y >= thumbY && y < thumbY + 15 ? y - thumbY : 7;
            this.draggingScroll = true;
            dragScrollbar(y);
            return;
        }
        if (this.searchMode) {
            this.searchBox.mouseClicked(x, y, button);
        }
        super.mouseClicked(x, y, button);
    }

    private void dragScrollbar(int y) {
        this.row = ModelBrowserWidgets.rowAt(y - this.scrollGrabOffset, this.startY, maxRow());
        rebuildModelButtons();
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long held) {
        if (this.draggingScroll && button == 0) dragScrollbar(y);
        else super.mouseClickMove(x, y, button, held);
    }

    @Override
    protected void mouseMovedOrUp(int x, int y, int button) {
        if (button == 0) this.draggingScroll = false;
        super.mouseMovedOrUp(x, y, button);
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            close();
        } else if (this.searchMode && this.searchBox.textboxKeyTyped(character, key)) {
            this.query = this.searchBox.getText();
            this.row = 0;
            refreshModels();
        } else {
            super.keyTyped(character, key);
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int delta = Mouse.getEventDWheel();
        int x = Mouse.getEventX() * this.width / this.mc.displayWidth;
        int y = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        if (delta != 0 && x >= this.startX - 128
            && x < this.startX + 143
            && y >= this.startY - 80
            && y < this.startY + 100) {
            scroll(delta > 0 ? -1 : 1);
        }
    }

    private void refreshResources() {
        if (this.resourceRevision != MaidModelPacks.revision()) initGui();
    }

    @Override
    public void updateScreen() {
        refreshResources();
        this.ticks++;
        this.preview.ticksExisted++;
        this.searchBox.updateCursorCounter();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        refreshResources();
        drawDefaultBackground();
        this.mc.getTextureManager()
            .bindTexture(BG);
        GL11.glColor4f(1, 1, 1, 1);
        drawTexturedModalRect(this.startX - 128, this.startY - 80, 0, 0, 256, 180);
        this.mc.getTextureManager()
            .bindTexture(SIDE);
        drawTexturedModalRect(this.startX + 122, this.startY - 80, 0, 0, 24, 180);
        ModelBrowserWidgets.drawScrollbar(this.mc, this.startX, this.startY, this.row, maxRow());
        super.drawScreen(mouseX, mouseY, partialTicks);

        String selected = this.selectedModel.get();
        drawPreview(mouseX, mouseY, selected);
        if (!this.searchMode && !this.packs.isEmpty()) {
            MaidModelPack pack = this.packs.get(this.packIndex);
            ModelBrowserWidgets.drawPackInfo(
                this.mc,
                this.startX,
                this.startY,
                pack.displayName(),
                pack.authors(),
                pack.description(),
                pack.version(),
                pack.date());
        }
        drawCenteredString(
            this.fontRendererObj,
            (firstPack() / PACKS_PER_PAGE + 1) + "/"
                + Math.max(1, (this.packs.size() + PACKS_PER_PAGE - 1) / PACKS_PER_PAGE),
            this.startX,
            this.startY - 118,
            0xFFFFFF);
        MaidThumbnailCache.prepare(this.visibleModels, this.thumbnailPreview);
        for (int index = 0; index < this.visibleModels.size(); index++) {
            MaidModelEntry entry = this.visibleModels.get(index);
            int x = modelX(index);
            int y = modelY(index);
            if (entry.id()
                .equals(selected)) {
                drawHorizontalLine(x, x + 14, y, 0xFFDEBC62);
                drawHorizontalLine(x, x + 14, y + 23, 0xFFDEBC62);
                drawVerticalLine(x, y, y + 23, 0xFFDEBC62);
                drawVerticalLine(x + 14, y, y + 23, 0xFFDEBC62);
            }
            if (!MaidThumbnailCache.draw(entry.id(), x - 3, y - 4)) {
                this.preview.setSkinId(entry.id());
                GuiInventory.func_147046_a(
                    x + 7,
                    y + 24,
                    MathHelper.clamp_int(Math.round(12 * entry.itemScale()), 1, 24),
                    -25,
                    -20,
                    this.preview);
            }
        }
        drawPackIcons();
        if (this.searchMode) {
            this.searchBox.drawTextBox();
            if (this.shown.isEmpty()) {
                drawCenteredString(this.fontRendererObj, translate("no_results"), this.startX, this.startY, 0xFFFFFF);
            }
        }
        drawTooltips(mouseX, mouseY);
    }

    private void drawPreview(int mouseX, int mouseY, String selected) {
        int paneWidth = this.startX - 128;
        if (paneWidth <= 0) {
            return;
        }
        int scale = new ScaledResolution(this.mc, this.mc.displayWidth, this.mc.displayHeight).getScaleFactor();
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
        try {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(0, 0, paneWidth * scale, this.mc.displayHeight);
            MaidModelEntry entry = MaidModelPacks.get(selected);
            if (entry == null) {
                return;
            }
            this.preview.setSkinId(entry.id());
            GuiInventory.func_147046_a(
                paneWidth / 2,
                this.startY + 90,
                MathHelper.clamp_int(Math.round(Math.min(45, paneWidth / 2) * entry.itemScale()), 1, 135),
                paneWidth / 2.0F - mouseX,
                this.startY + 40 - mouseY,
                this.preview);
        } finally {
            GL11.glPopAttrib();
        }
    }

    private void drawPackIcons() {
        GL11.glColor4f(1, 1, 1, 1);
        for (int index = firstPack(); index < packPageEnd(); index++) {
            MaidModelPack.Icon icon = this.packs.get(index)
                .icon();
            int frame = 0;
            int frames = 1;
            if (icon == null) {
                this.mc.getTextureManager()
                    .bindTexture(EMPTY_ICON);
            } else {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, icon.textureId());
                frames = icon.frames();
                frame = Math.floorMod(this.ticks / icon.delay(), frames);
            }
            func_146110_a(packX(index) + 6, this.startY - 101, 0, frame * 16, 16, 16, 16, frames * 16);
        }
    }

    private void drawTooltips(int mouseX, int mouseY) {
        if (mouseY >= this.startY - 108 && mouseY < this.startY - 80) {
            for (int index = firstPack(); index < packPageEnd(); index++) {
                if (mouseX >= packX(index) && mouseX < packX(index) + 28) {
                    MaidModelPack pack = this.packs.get(index);
                    List<String> lines = new ArrayList<>();
                    lines.add(pack.displayName());
                    if (!pack.version()
                        .isEmpty()
                        || !pack.date()
                            .isEmpty()) {
                        lines.add((pack.version() + " " + pack.date()).trim());
                    }
                    if (!pack.authors()
                        .isEmpty()) {
                        lines.add(String.join(", ", pack.authors()));
                    }
                    pack.description()
                        .forEach(text -> lines.add(MaidModelPacks.translate(text, "")));
                    drawHoveringText(lines, mouseX, mouseY, this.fontRendererObj);
                    return;
                }
            }
        }
        for (int index = 0; index < this.visibleModels.size(); index++) {
            int x = modelX(index);
            int y = modelY(index);
            if (mouseX >= x && mouseX < x + 15 && mouseY >= y && mouseY < y + 24) {
                MaidModelEntry entry = this.visibleModels.get(index);
                var lines = new ArrayList<String>();
                lines.add(MaidModelPacks.getDisplayName(entry.id()));
                entry.description()
                    .forEach(hint -> lines.add(MaidModelPacks.translate(hint, hint)));
                if (!entry.soundPack()
                    .isEmpty()) {
                    lines.add(
                        "\u00a76" + StatCollector.translateToLocalFormatted(
                            "gui.touhou_little_maid.skin.tooltips.maid_use_sound_pack_id",
                            entry.soundPack()));
                }
                if (!entry.easterEgg()) lines.add("\u00a75" + translate("details"));
                if (this.mc.gameSettings.advancedItemTooltips) lines.add("\u00a78" + entry.id());
                for (MaidModelPack pack : this.packs) {
                    if (pack.models()
                        .contains(entry)) {
                        lines.add("\u00a79" + pack.displayName());
                        break;
                    }
                }
                drawHoveringText(lines, mouseX, mouseY, this.fontRendererObj);
                return;
            }
        }
    }

    static String translate(String key) {
        return StatCollector.translateToLocal("gui.touhou_little_maid.skin." + key);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
