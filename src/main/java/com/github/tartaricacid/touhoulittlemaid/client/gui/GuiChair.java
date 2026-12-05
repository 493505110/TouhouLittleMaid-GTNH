package com.github.tartaricacid.touhoulittlemaid.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.gui.entity.cache.MaidThumbnailCache;
import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityChair;
import com.github.tartaricacid.touhoulittlemaid.client.resource.ChairModelPack;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPack;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.ChairContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidModelDetails;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.ModelBrowserWidgets;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.ModelDetailsFrame;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.ModelDetailsToggle;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.TextureButton;
import com.github.tartaricacid.touhoulittlemaid.network.ChairModelMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.client.config.GuiCheckBox;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. PORT: upstream ChairModelGui / ChairModelDetailsGui — preserve one 1.7.10 container session. */
@SideOnly(Side.CLIENT)
public final class GuiChair extends GuiContainer {

    private static final ResourceLocation BUILTIN_ICON = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/chair_icon.png");
    private static final ResourceLocation EMPTY_ICON = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/empty_model_pack_icon.png");
    private static final int PACKS_PER_PAGE = 7;
    private static final int COLUMNS = 11;
    private static final int ROWS = 5;
    private static final int PACK_PREV = -1;
    private static final int PACK_NEXT = -2;
    private static final int CLOSE = 100;
    private static final int CACHE = 104;
    private static final int RETURN = 105;
    private static final int PASSENGER = 106;
    private static final int APPLY = 107;
    private static final int FLOOR = 108;

    private final EntityChair chair;
    private final EntityChair preview;
    private final EntityChair thumbnail;
    private final EntityMaid rider;
    private final ModelDetailsFrame frame = new ModelDetailsFrame();
    private final List<TextureButton> modelButtons = new ArrayList<>();
    private List<ChairModelPack> packs;
    private List<ChairModelLoader.Info> allModels;
    private List<ChairModelLoader.Info> shown = List.of();
    private List<ChairModelLoader.Info> visibleModels = List.of();
    private ChairModelLoader.Info detail;
    private UnicodeTextField search;
    private String query = "";
    private boolean searchMode;
    private int packIndex;
    private int row;
    private int startX;
    private int startY;
    private int ticks;
    private float yaw = 145;
    private float pitch;
    private float scale = 80;
    private int panX;
    private int panY = 25;
    private boolean showFloor = true;
    private boolean dragging;
    private boolean draggingScroll;
    private int scrollGrabOffset;
    private int lastMouseX;
    private int lastMouseY;
    private long resourceRevision = -1L;

    public GuiChair(EntityChair chair) {
        super(new ChairContainer(chair));
        this.chair = chair;
        this.preview = new EntityChair(chair.worldObj);
        this.thumbnail = new EntityChair(chair.worldObj);
        this.rider = new EntityMaid(chair.worldObj);
        this.rider.onGround = true;
        if (MaidModelPacks.exists("authors_and_credits:wine_fox_maid"))
            this.rider.setSkinId("authors_and_credits:wine_fox_maid");
        this.packs = ChairModelLoader.packs();
        this.allModels = this.packs.stream()
            .flatMap(
                pack -> pack.models()
                    .stream())
            .toList();
        for (int index = 0; index < this.packs.size(); index++) {
            if (this.packs.get(index)
                .models()
                .stream()
                .anyMatch(
                    info -> info.getModelId()
                        .equals(chair.getModelId()))) {
                this.packIndex = index;
                break;
            }
        }
    }

    @Override
    public void initGui() {
        this.resourceRevision = MaidModelPacks.revision();
        this.xSize = this.width;
        this.ySize = this.height;
        super.initGui();
        this.startX = Math.min(this.width / 2 + 50, this.width - 145);
        this.startY = Math.min(this.height / 2, this.height - 122);
        this.packs = ChairModelLoader.packs();
        this.allModels = this.packs.stream()
            .flatMap(
                pack -> pack.models()
                    .stream())
            .toList();
        this.packIndex = MathHelper.clamp_int(this.packIndex, 0, this.packs.size() - 1);
        this.search = new UnicodeTextField(this.fontRendererObj, this.startX - 96, this.startY + 101, 216, 18);
        this.search.setMaxStringLength(48);
        this.search.setText(this.query);
        this.search.setFocused(this.searchMode && this.detail == null);
        Keyboard.enableRepeatEvents(true);
        refreshModels();
        rebuildButtons();
    }

    private void rebuildButtons() {
        this.buttonList.clear();
        this.modelButtons.clear();
        if (this.detail != null) {
            this.buttonList
                .add(new TextureButton(CLOSE, this.width - 15, 0, 15, 15, 0, 24, 15, ModelDetailsFrame.TEXTURE, null));
            this.buttonList
                .add(new TextureButton(FLOOR, this.width - 30, 0, 15, 15, 30, 24, 15, ModelDetailsFrame.TEXTURE, null));
            this.buttonList.add(
                new TextureButton(RETURN, this.width - 45, 0, 15, 15, 15, 24, 15, ModelDetailsFrame.TEXTURE, null));
            this.buttonList.add(
                new ModelDetailsToggle(PASSENGER, 2, 17, "show_passenger", this.rider.ridingEntity == this.preview));
            this.buttonList.add(new ModelDetailsToggle(APPLY, 2, 43, "gui.touhou_little_maid.chair.apply", false));
            return;
        }
        GuiButton previous = new GuiButton(PACK_PREV, this.startX - 119, this.startY - 101, 20, 20, "<");
        GuiButton next = new GuiButton(PACK_NEXT, this.startX + 99, this.startY - 101, 20, 20, ">");
        previous.enabled = firstPack() > 0;
        next.enabled = lastPack() < this.packs.size();
        this.buttonList.add(previous);
        this.buttonList.add(next);
        for (int index = firstPack(); index < lastPack(); index++) {
            final int selected = index;
            boolean active = !this.searchMode && index == this.packIndex;
            this.buttonList.add(
                new TextureButton(
                    index,
                    packX(index),
                    this.startY + (active ? -108 : -105),
                    28,
                    active ? 31 : 25,
                    116,
                    active ? 224 : 194,
                    0,
                    ModelBrowserWidgets.BACKGROUND,
                    () -> openPack(selected)));
        }
        this.buttonList.add(
            new TextureButton(
                CLOSE,
                this.startX + 122,
                this.startY - 97,
                21,
                17,
                58,
                201,
                18,
                ModelBrowserWidgets.BACKGROUND,
                null));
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
                ModelBrowserWidgets.BACKGROUND,
                () -> {
                    this.searchMode = true;
                    this.row = 0;
                    initGui();
                }));
        this.buttonList.add(ModelBrowserWidgets.cacheCheckBox(CACHE, (this.startX - 128) / 2, this.startY - 101));
        rebuildModelButtons();
    }

    private int firstPack() {
        return this.packIndex / PACKS_PER_PAGE * PACKS_PER_PAGE;
    }

    private int lastPack() {
        return Math.min(firstPack() + PACKS_PER_PAGE, this.packs.size());
    }

    private int packX(int index) {
        return this.startX - 98 + (index - firstPack()) * 28;
    }

    private int modelX(int index) {
        return this.startX - 108 + index % COLUMNS * 20;
    }

    private int modelY(int index) {
        return this.startY - 61 + index / COLUMNS * 30;
    }

    private int maxRow() {
        return Math.max(0, (this.shown.size() + COLUMNS - 1) / COLUMNS - ROWS);
    }

    private void refreshModels() {
        String lower = this.query.trim()
            .toLowerCase(Locale.ROOT);
        this.shown = !this.searchMode ? this.packs.get(this.packIndex)
            .models()
            : lower.isEmpty() ? this.allModels
                : this.allModels.stream()
                    .filter(info -> matches(info, lower))
                    .toList();
        this.row = MathHelper.clamp_int(this.row, 0, maxRow());
        int start = this.row * COLUMNS;
        this.visibleModels = this.shown.subList(start, Math.min(start + COLUMNS * ROWS, this.shown.size()));
    }

    private static boolean matches(ChairModelLoader.Info info, String lower) {
        return info.getModelId()
            .toLowerCase(Locale.ROOT)
            .contains(lower)
            || info.displayName()
                .toLowerCase(Locale.ROOT)
                .contains(lower)
            || info.description()
                .stream()
                .anyMatch(
                    line -> MaidModelPacks.translate(line, line)
                        .toLowerCase(Locale.ROOT)
                        .contains(lower));
    }

    private void rebuildModelButtons() {
        this.buttonList.removeAll(this.modelButtons);
        this.modelButtons.clear();
        refreshModels();
        for (int index = 0; index < this.visibleModels.size(); index++) {
            ChairModelLoader.Info info = this.visibleModels.get(index);
            this.modelButtons.add(
                new TextureButton(
                    200 + index,
                    modelX(index),
                    modelY(index),
                    15,
                    24,
                    41,
                    201,
                    24,
                    ModelBrowserWidgets.BACKGROUND,
                    () -> {
                        if (isShiftKeyDown()) openDetails(info);
                        else select(info);
                    }));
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
            ModelBrowserWidgets.SIDE,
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
            ModelBrowserWidgets.SIDE,
            () -> scroll(1));
        up.enabled = this.row > 0;
        down.enabled = this.row < maxRow();
        this.modelButtons.add(up);
        this.modelButtons.add(down);
        this.buttonList.addAll(this.modelButtons);
    }

    private void scroll(int amount) {
        this.row = MathHelper.clamp_int(this.row + amount, 0, maxRow());
        rebuildModelButtons();
    }

    private void openPack(int index) {
        this.packIndex = MathHelper.clamp_int(index, 0, this.packs.size() - 1);
        this.query = "";
        this.searchMode = false;
        this.row = 0;
        initGui();
    }

    private void openDetails(ChairModelLoader.Info info) {
        this.detail = info;
        this.preview.applyModelData(info.itemData());
        this.search.setFocused(false);
        this.yaw = 145;
        this.pitch = 0;
        this.scale = 80;
        this.panX = 0;
        this.panY = 25;
        this.showFloor = true;
        rebuildButtons();
    }

    private void setPassenger(boolean visible) {
        this.rider.ridingEntity = visible ? this.preview : null;
        this.preview.riddenByEntity = visible ? this.rider : null;
    }

    private void backToModels() {
        setPassenger(false);
        this.detail = null;
        this.dragging = false;
        rebuildButtons();
    }

    private void select(ChairModelLoader.Info info) {
        CommonProxy.NETWORK.sendToServer(new ChairModelMessage(this.chair.getEntityId(), info.itemData()));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case PACK_PREV -> openPack(firstPack() - PACKS_PER_PAGE);
            case PACK_NEXT -> openPack(lastPack());
            case RETURN -> backToModels();
            case PASSENGER -> {
                setPassenger(this.rider.ridingEntity == null);
                rebuildButtons();
            }
            case APPLY -> {
                select(this.detail);
                backToModels();
            }
            case CLOSE -> this.mc.thePlayer.closeScreen();
            case FLOOR -> this.showFloor = !this.showFloor;
            case CACHE -> {
                if (button instanceof GuiCheckBox checkbox) ModelBrowserWidgets.setCacheEnabled(checkbox.isChecked());
            }
            default -> {}
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        if (this.detail == null) {
            if (button == 0 && maxRow() > 0 && ModelBrowserWidgets.overScrollbar(x, y, this.startX, this.startY)) {
                int thumbY = ModelBrowserWidgets.thumbY(this.startY, this.row, maxRow());
                this.scrollGrabOffset = y >= thumbY && y < thumbY + 15 ? y - thumbY : 7;
                this.draggingScroll = true;
                dragScrollbar(y);
                return;
            }
            if (this.searchMode) this.search.mouseClicked(x, y, button);
            if (button == 1) {
                int index = hoveredModel(x, y);
                if (index >= 0) {
                    openDetails(this.visibleModels.get(index));
                    return;
                }
            }
        } else if ((button == 0 || button == 1) && ModelDetailsFrame.inView(this.width, this.height, x, y)) {
            this.dragging = true;
            this.lastMouseX = x;
            this.lastMouseY = y;
            return;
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
        if (this.detail != null && this.dragging) {
            if (button == 0) {
                this.yaw = (this.yaw + x - this.lastMouseX) % 360;
                this.pitch = MathHelper.clamp_float(this.pitch - y + this.lastMouseY, -90, 90);
            } else if (button == 1) {
                this.panX = MathHelper.clamp_int(this.panX + x - this.lastMouseX, -this.width, this.width);
                this.panY = MathHelper.clamp_int(this.panY + y - this.lastMouseY, -this.height, this.height);
            }
            this.lastMouseX = x;
            this.lastMouseY = y;
        }
    }

    @Override
    protected void mouseMovedOrUp(int x, int y, int button) {
        if (button == 0 || button == 1) {
            this.dragging = false;
            this.draggingScroll = false;
        }
        super.mouseMovedOrUp(x, y, button);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int delta = Mouse.getEventDWheel();
        int x = Mouse.getEventX() * this.width / this.mc.displayWidth;
        int y = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        if (delta == 0) return;
        if (this.detail == null && x >= this.startX - 128
            && x < this.startX + 143
            && y >= this.startY - 80
            && y < this.startY + 100) scroll(delta > 0 ? -1 : 1);
        else if (this.detail != null && ModelDetailsFrame.inView(this.width, this.height, x, y))
            this.scale = MathHelper.clamp_float(this.scale * (delta > 0 ? 1.07F : 0.93F), 18, 360);
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (key == Keyboard.KEY_ESCAPE && this.detail != null) backToModels();
        else if (key != Keyboard.KEY_ESCAPE && this.detail == null
            && this.searchMode
            && this.search.textboxKeyTyped(character, key)) {
                this.query = this.search.getText();
                this.row = 0;
                rebuildModelButtons();
            } else super.keyTyped(character, key);
    }

    private void refreshResources() {
        if (this.resourceRevision == MaidModelPacks.revision()) return;
        if (this.detail != null) {
            this.detail = ChairModelLoader.getAllInfos()
                .get(this.detail.getModelId());
            if (this.detail == null) setPassenger(false);
            else this.preview.applyModelData(this.detail.itemData());
        }
        initGui();
    }

    @Override
    public void updateScreen() {
        refreshResources();
        super.updateScreen();
        this.ticks++;
        this.preview.ticksExisted++;
        this.thumbnail.ticksExisted++;
        this.rider.ticksExisted++;
        if (this.search != null) this.search.updateCursorCounter();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        if (this.search != null) this.search.setFocused(false);
        setPassenger(false);
        super.onGuiClosed();
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        // No inventory slots: drawScreen owns both full-screen modes while retaining this server window.
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        refreshResources();
        if (this.detail == null) drawBrowser(mouseX, mouseY, partialTicks);
        else {
            this.frame.drawBackground(this.mc, this.width, this.height);
            drawClippedPreview(
                132,
                15,
                this.width - 132,
                this.height - 31,
                (this.width + 132) / 2 + this.panX,
                this.height / 2 + 50 + this.panY,
                this.scale,
                this.yaw,
                this.pitch,
                this.rider.ridingEntity == this.preview,
                this.showFloor,
                partialTicks);
            this.frame.drawOverlay(
                this.mc,
                this.width,
                this.height,
                this.detail.displayName(),
                this.scale,
                this.yaw,
                this.pitch);
        }
        if (this.detail != null) drawButtons(mouseX, mouseY);
        if (this.detail == null) {
            drawPackIcons();
            drawTooltips(mouseX, mouseY);
        }
    }

    private void drawButtons(int mouseX, int mouseY) {
        for (Object object : this.buttonList)
            if (object instanceof GuiButton button) button.drawButton(this.mc, mouseX, mouseY);
    }

    private void drawBrowser(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        this.mc.getTextureManager()
            .bindTexture(ModelBrowserWidgets.BACKGROUND);
        GL11.glColor4f(1, 1, 1, 1);
        drawTexturedModalRect(this.startX - 128, this.startY - 80, 0, 0, 256, 180);
        this.mc.getTextureManager()
            .bindTexture(ModelBrowserWidgets.SIDE);
        drawTexturedModalRect(this.startX + 122, this.startY - 80, 0, 0, 24, 180);
        ModelBrowserWidgets.drawScrollbar(this.mc, this.startX, this.startY, this.row, maxRow());
        drawButtons(mouseX, mouseY);
        ChairModelLoader.Info current = ChairModelLoader.getInfo(this.chair.getModelId());
        this.preview.applyModelData(current.itemData());
        int paneWidth = this.startX - 128;
        if (paneWidth > 0) drawClippedPreview(
            0,
            0,
            paneWidth,
            this.height,
            paneWidth / 2,
            this.startY + 80,
            Math.max(1, Math.min(45, paneWidth / 2) * current.getRenderItemScale()),
            30,
            -10,
            false,
            false,
            partialTicks);
        if (!this.searchMode) {
            ChairModelPack pack = this.packs.get(this.packIndex);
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
        MaidThumbnailCache.prepareChairs(this.visibleModels, this.thumbnail);
        for (int index = 0; index < this.visibleModels.size(); index++) {
            ChairModelLoader.Info info = this.visibleModels.get(index);
            int x = modelX(index), y = modelY(index);
            if (info.getModelId()
                .equals(current.getModelId())) {
                drawHorizontalLine(x, x + 14, y, 0xFFDEBC62);
                drawHorizontalLine(x, x + 14, y + 23, 0xFFDEBC62);
                drawVerticalLine(x, y, y + 23, 0xFFDEBC62);
                drawVerticalLine(x + 14, y, y + 23, 0xFFDEBC62);
            }
            if (!MaidThumbnailCache.drawChair(info.getModelId(), x - 5, y)) {
                this.thumbnail.applyModelData(info.itemData());
                drawPreview(
                    this.thumbnail,
                    x + 7,
                    y + 24,
                    MathHelper.clamp_float(12 * info.getRenderItemScale(), 1, 24),
                    30,
                    -10,
                    false,
                    false,
                    partialTicks);
            }
        }
        if (this.searchMode) {
            this.search.drawTextBox();
            if (this.shown.isEmpty())
                drawCenteredString(this.fontRendererObj, text("no_results"), this.startX, this.startY, 0xFFFFFF);
        }
    }

    private void drawPackIcons() {
        GL11.glColor4f(1, 1, 1, 1);
        for (int index = firstPack(); index < lastPack(); index++) {
            MaidModelPack.Icon icon = this.packs.get(index)
                .icon();
            int frame = 0, frames = 1;
            if (icon == null) this.mc.getTextureManager()
                .bindTexture(index == 0 ? BUILTIN_ICON : EMPTY_ICON);
            else {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, icon.textureId());
                frames = icon.frames();
                frame = Math.floorMod(this.ticks / icon.delay(), frames);
            }
            func_146110_a(packX(index) + 6, this.startY - 98, 0, frame * 16, 16, 16, 16, frames * 16);
        }
    }

    private void drawClippedPreview(int x, int y, int width, int height, int centerX, int bottomY, float size,
        float yaw, float pitch, boolean passenger, boolean floor, float partialTicks) {
        int guiScale = new ScaledResolution(this.mc, this.mc.displayWidth, this.mc.displayHeight).getScaleFactor();
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
        try {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(
                x * guiScale,
                this.mc.displayHeight - (y + height) * guiScale,
                width * guiScale,
                height * guiScale);
            drawPreview(this.preview, centerX, bottomY, size, yaw, pitch, passenger, floor, partialTicks);
        } finally {
            GL11.glPopAttrib();
        }
    }

    private void drawPreview(EntityChair entity, int x, int y, float size, float rotation, float tilt,
        boolean passenger, boolean floor, float partialTicks) {
        float lightX = OpenGlHelper.lastBrightnessX, lightY = OpenGlHelper.lastBrightnessY;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x, y, 50);
            GL11.glRotatef(tilt, 1, 0, 0);
            GL11.glRotatef(rotation, 0, 1, 0);
            GL11.glScalef(size, -size, size);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            GL11.glEnable(GL11.GL_COLOR_MATERIAL);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            if (floor) GuiMaidModelDetails.drawPreviewFloor(this.mc);
            RenderHelper.enableStandardItemLighting();
            Render renderer = RenderManager.instance.getEntityRenderObject(entity);
            if (renderer instanceof RenderEntityChair chairRenderer) chairRenderer.renderPreview(entity, partialTicks);
            else if (renderer != null) renderer.doRender(entity, 0, 0, 0, 0, partialTicks);
            if (passenger) RenderManager.instance.getEntityRenderObject(this.rider)
                .doRender(this.rider, 0, entity.getMountedHeight() - 0.375F, 0, 0, partialTicks);
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private void drawTooltips(int x, int y) {
        if (y >= this.startY - 108 && y < this.startY - 80) {
            for (int index = firstPack(); index < lastPack(); index++) if (x >= packX(index) && x < packX(index) + 28) {
                drawHoveringText(
                    this.packs.get(index)
                        .tooltip(),
                    x,
                    y,
                    this.fontRendererObj);
                return;
            }
        }
        int index = hoveredModel(x, y);
        if (index >= 0) {
            ChairModelLoader.Info info = this.visibleModels.get(index);
            List<String> lines = new ArrayList<>();
            lines.add(info.displayName());
            info.description()
                .forEach(line -> lines.add(MaidModelPacks.translate(line, line)));
            lines.add("\u00a75" + text("open_details"));
            if (this.mc.gameSettings.advancedItemTooltips) lines.add("\u00a78" + info.getModelId());
            for (ChairModelPack pack : this.packs) if (pack.models()
                .contains(info)) {
                    lines.add("\u00a79" + pack.displayName());
                    break;
                }
            drawHoveringText(lines, x, y, this.fontRendererObj);
        }
    }

    private int hoveredModel(int x, int y) {
        for (int index = 0; index < this.visibleModels.size(); index++)
            if (x >= modelX(index) && x < modelX(index) + 15 && y >= modelY(index) && y < modelY(index) + 24)
                return index;
        return -1;
    }

    private static String text(String key) {
        return StatCollector.translateToLocal("gui.touhou_little_maid.chair." + key);
    }
}
