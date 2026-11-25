package com.github.tartaricacid.touhoulittlemaid.client.gui;

import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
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
import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityChair;
import com.github.tartaricacid.touhoulittlemaid.client.resource.ChairModelPack;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPack;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.ChairContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidModelDetails;
import com.github.tartaricacid.touhoulittlemaid.network.ChairModelMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

/** PORT: upstream ChairModelGui and ChairModelDetailsGui, sharing one Forge window. */
public final class GuiChair extends GuiContainer {

    private static final ResourceLocation BUILTIN_ICON = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/chair_icon.png");
    private static final ResourceLocation EMPTY_ICON = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/empty_model_pack_icon.png");
    private static final int SIDEBAR = 112;
    private static final int TAB_WIDTH = 22;
    private static final int CELL_WIDTH = 28;
    private static final int CELL_HEIGHT = 31;
    private static final int GRID_TOP = 83;
    private static final int PANEL_COLOR = 0xFF272B32;
    private static final int PREVIEW_COLOR = 0xFF191D23;
    private static final int LABEL_COLOR = 0xE4E6EC;
    private static final int MUTED_COLOR = 0xBABFC9;

    private static final int PACK_PREV = 1;
    private static final int PACK_NEXT = 2;
    private static final int PAGE_PREV = 3;
    private static final int PAGE_NEXT = 4;
    private static final int OPEN_DETAILS = 5;
    private static final int RETURN = 6;
    private static final int PASSENGER = 7;
    private static final int APPLY = 8;
    private static final int CLOSE = 9;
    private static final int FLOOR = 10;

    private final EntityChair chair;
    private final EntityChair preview;
    private final EntityChair thumbnail;
    private final EntityMaid rider;
    private final List<ChairModelPack> packs;
    private final List<ChairModelLoader.Info> allModels;
    private List<ChairModelLoader.Info> shown = List.of();
    private ChairModelLoader.Info detail;
    private GuiTextField search;
    private String query = "";
    private int packIndex;
    private int firstPack;
    private int page;
    private int columns;
    private int perPage;
    private int ticks;
    private float yaw = 32.0F;
    private float pitch = -12.0F;
    private float zoom = 1.0F;
    private int panX;
    private int panY;
    private boolean showFloor;
    private boolean dragging;
    private int lastMouseX;
    private int lastMouseY;

    public GuiChair(EntityChair chair) {
        super(new ChairContainer(chair));
        this.chair = chair;
        this.preview = new EntityChair(chair.worldObj);
        this.thumbnail = new EntityChair(chair.worldObj);
        this.rider = new EntityMaid(chair.worldObj);
        this.rider.onGround = true;
        String riderModel = "authors_and_credits:wine_fox_maid";
        if (MaidModelPacks.exists(riderModel)) {
            this.rider.setSkinId(riderModel);
        }
        this.packs = ChairModelLoader.packs();
        this.allModels = this.packs.stream()
            .flatMap(
                pack -> pack.models()
                    .stream())
            .toList();
        for (int i = 0; i < this.packs.size(); i++) {
            if (this.packs.get(i)
                .models()
                .stream()
                .anyMatch(
                    info -> info.getModelId()
                        .equals(chair.getModelId()))) {
                this.packIndex = i;
                break;
            }
        }
    }

    @Override
    public void initGui() {
        this.xSize = Math.min(this.width - 16, 416);
        this.ySize = Math.min(this.height - 14, 235);
        super.initGui();
        this.columns = Math.max(1, (this.xSize - SIDEBAR - 16) / CELL_WIDTH);
        this.perPage = this.columns * Math.max(1, (this.ySize - GRID_TOP - 28) / CELL_HEIGHT);
        this.firstPack = this.packIndex / tabsPerPage() * tabsPerPage();
        this.search = new GuiTextField(this.fontRendererObj, gridX(), this.guiTop + 60, this.xSize - SIDEBAR - 18, 16);
        this.search.setMaxStringLength(48);
        this.search.setText(this.query);
        Keyboard.enableRepeatEvents(true);
        refreshModels();
        rebuildButtons();
    }

    private void rebuildButtons() {
        this.buttonList.clear();
        if (this.detail != null) {
            button(RETURN, 7, 24, SIDEBAR - 14, text("back"), true);
            button(
                PASSENGER,
                7,
                49,
                SIDEBAR - 14,
                text(this.rider.ridingEntity == this.preview ? "hide_passenger" : "show_passenger"),
                true);
            button(APPLY, 7, 74, SIDEBAR - 14, text("apply"), true);
            button(FLOOR, 7, 99, SIDEBAR - 14, text(this.showFloor ? "hide_floor" : "show_floor"), true);
            return;
        }
        button(CLOSE, this.xSize - 27, 3, 20, "×", true);
        button(PACK_PREV, SIDEBAR + 8, 24, 18, "<", this.firstPack > 0);
        button(PACK_NEXT, this.xSize - 27, 24, 18, ">", lastPack() < this.packs.size());
        button(OPEN_DETAILS, 7, this.ySize - 26, SIDEBAR - 14, text("details"), true);
        button(PAGE_PREV, SIDEBAR + 8, this.ySize - 24, 18, "<", this.page > 0);
        button(PAGE_NEXT, this.xSize - 27, this.ySize - 24, 18, ">", this.page + 1 < pages());
    }

    private void button(int id, int x, int y, int width, String title, boolean enabled) {
        GuiButton button = new GuiButton(id, this.guiLeft + x, this.guiTop + y, width, 20, title);
        button.enabled = enabled;
        this.buttonList.add(button);
    }

    private int tabsPerPage() {
        return Math.max(1, (this.xSize - SIDEBAR - 56) / TAB_WIDTH);
    }

    private int lastPack() {
        return Math.min(this.firstPack + tabsPerPage(), this.packs.size());
    }

    private int tabX(int index) {
        return gridX() + 24 + (index - this.firstPack) * TAB_WIDTH;
    }

    private int gridX() {
        return this.guiLeft + SIDEBAR + 8;
    }

    private int modelX(int index) {
        return gridX() + index % this.columns * CELL_WIDTH;
    }

    private int modelY(int index) {
        return this.guiTop + GRID_TOP + index / this.columns * CELL_HEIGHT;
    }

    private int pages() {
        return Math.max(1, (this.shown.size() + this.perPage - 1) / this.perPage);
    }

    private List<ChairModelLoader.Info> visibleModels() {
        int start = this.page * this.perPage;
        return this.shown.subList(start, Math.min(start + this.perPage, this.shown.size()));
    }

    private void refreshModels() {
        String filter = this.query.trim()
            .toLowerCase(Locale.ROOT);
        this.shown = filter.isEmpty() ? this.packs.get(this.packIndex)
            .models()
            : this.allModels.stream()
                .filter(info -> matches(info, filter))
                .toList();
        this.page = Math.min(this.page, pages() - 1);
    }

    private static boolean matches(ChairModelLoader.Info info, String filter) {
        return info.getModelId()
            .toLowerCase(Locale.ROOT)
            .contains(filter)
            || info.displayName()
                .toLowerCase(Locale.ROOT)
                .contains(filter)
            || info.description()
                .stream()
                .map(line -> MaidModelPacks.translate(line, line))
                .anyMatch(
                    line -> line.toLowerCase(Locale.ROOT)
                        .contains(filter));
    }

    private void openPack(int index) {
        this.packIndex = index;
        this.firstPack = index / tabsPerPage() * tabsPerPage();
        this.query = "";
        this.search.setText("");
        this.search.setFocused(false);
        this.page = 0;
        refreshModels();
        rebuildButtons();
    }

    private void changePage(int amount) {
        this.page = MathHelper.clamp_int(this.page + amount, 0, pages() - 1);
        rebuildButtons();
    }

    private void openDetails(ChairModelLoader.Info info) {
        this.detail = info;
        this.preview.applyModelData(info.itemData());
        this.search.setFocused(false);
        this.yaw = 32.0F;
        this.pitch = -12.0F;
        this.zoom = 1.0F;
        this.panX = 0;
        this.panY = 0;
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
            case PACK_PREV -> openPack(this.firstPack - tabsPerPage());
            case PACK_NEXT -> openPack(lastPack());
            case PAGE_PREV -> changePage(-1);
            case PAGE_NEXT -> changePage(1);
            case OPEN_DETAILS -> openDetails(ChairModelLoader.getInfo(this.chair.getModelId()));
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
            case FLOOR -> {
                this.showFloor = !this.showFloor;
                rebuildButtons();
            }
            default -> {}
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        if (this.detail == null) {
            this.search.mouseClicked(x, y, button);
            if (button == 0) {
                for (int i = this.firstPack; i < lastPack(); i++) {
                    if (inside(x, y, tabX(i), this.guiTop + 24, TAB_WIDTH, 20)) {
                        openPack(i);
                        return;
                    }
                }
            }
            int model = hoveredModel(x, y);
            if (model >= 0 && (button == 0 || button == 1)) {
                ChairModelLoader.Info info = visibleModels().get(model);
                if (button == 1 || isShiftKeyDown()) {
                    openDetails(info);
                } else {
                    select(info);
                }
                return;
            }
        } else if ((button == 0 || button == 1)
            && inside(x, y, gridX(), this.guiTop + 24, this.xSize - SIDEBAR - 16, this.ySize - 38)) {
                this.dragging = true;
                this.lastMouseX = x;
                this.lastMouseY = y;
                return;
            }
        if (inside(x, y, this.guiLeft, this.guiTop, this.xSize, this.ySize)) {
            super.mouseClicked(x, y, button);
        }
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long held) {
        if (this.detail != null && this.dragging) {
            if (button == 0) {
                this.yaw = (this.yaw + (x - this.lastMouseX) * 2.0F) % 360.0F;
                this.pitch = MathHelper.clamp_float(this.pitch - y + this.lastMouseY, -90.0F, 90.0F);
            } else if (button == 1) {
                this.panX = MathHelper.clamp_int(this.panX + x - this.lastMouseX, -this.xSize, this.xSize);
                this.panY = MathHelper.clamp_int(this.panY + y - this.lastMouseY, -this.ySize, this.ySize);
            }
            this.lastMouseX = x;
            this.lastMouseY = y;
        }
    }

    @Override
    protected void mouseMovedOrUp(int x, int y, int button) {
        if (button == 0 || button == 1) {
            this.dragging = false;
        }
        super.mouseMovedOrUp(x, y, button);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int delta = Mouse.getEventDWheel();
        int x = Mouse.getEventX() * this.width / this.mc.displayWidth;
        int y = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        if (delta != 0 && inside(
            x,
            y,
            gridX(),
            this.guiTop + (this.detail == null ? GRID_TOP : 24),
            this.xSize - SIDEBAR - 16,
            this.ySize - (this.detail == null ? GRID_TOP + 24 : 38))) {
            if (this.detail == null) {
                changePage(delta > 0 ? -1 : 1);
            } else {
                this.zoom = MathHelper.clamp_float(this.zoom + (delta > 0 ? 0.12F : -0.12F), 0.28F, 2.5F);
            }
        }
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (key == Keyboard.KEY_ESCAPE && this.detail != null) {
            backToModels();
        } else if (key != Keyboard.KEY_ESCAPE && this.detail == null && this.search.textboxKeyTyped(character, key)) {
            this.query = this.search.getText();
            this.page = 0;
            refreshModels();
            rebuildButtons();
        } else {
            super.keyTyped(character, key);
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        this.ticks++;
        this.preview.ticksExisted++;
        this.thumbnail.ticksExisted++;
        this.rider.ticksExisted++;
        this.search.updateCursorCounter();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        if (this.search != null) {
            this.search.setFocused(false);
        }
        setPassenger(false);
        super.onGuiClosed();
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        int right = this.guiLeft + this.xSize;
        int bottom = this.guiTop + this.ySize;
        drawRect(this.guiLeft, this.guiTop, right, bottom, PANEL_COLOR);
        drawRect(this.guiLeft, this.guiTop, right, this.guiTop + 22, 0xFF353A43);
        drawRect(this.guiLeft + SIDEBAR, this.guiTop + 22, this.guiLeft + SIDEBAR + 1, bottom, 0xFF444951);
        this.fontRendererObj.drawString(
            text(this.detail == null ? "title" : "details"),
            this.guiLeft + 7,
            this.guiTop + 7,
            LABEL_COLOR);
        if (this.detail == null) {
            drawBrowser(partialTicks);
        } else {
            drawDetails(partialTicks);
        }
    }

    private void drawBrowser(float partialTicks) {
        ChairModelLoader.Info current = ChairModelLoader.getInfo(this.chair.getModelId());
        if (!this.preview.getModelId()
            .equals(current.getModelId())) {
            this.preview.applyModelData(current.itemData());
        }
        drawName(current.displayName(), this.guiTop + 32);
        drawPreview(
            this.preview,
            false,
            this.guiLeft + 6,
            this.guiTop + 49,
            SIDEBAR - 12,
            this.ySize - 81,
            44.0F * current.getRenderItemScale(),
            30.0F,
            -10.0F,
            partialTicks);
        for (int i = this.firstPack; i < lastPack(); i++) {
            drawPackTab(i);
        }
        String title = this.query.trim()
            .isEmpty()
                ? this.packs.get(this.packIndex)
                    .displayName()
                : text("search_results");
        this.fontRendererObj.drawString(
            this.fontRendererObj.trimStringToWidth(title, this.xSize - SIDEBAR - 16),
            gridX(),
            this.guiTop + 48,
            LABEL_COLOR);
        this.search.drawTextBox();
        if (this.search.getText()
            .isEmpty() && !this.search.isFocused()) {
            this.fontRendererObj.drawString(text("search"), gridX() + 4, this.guiTop + 64, MUTED_COLOR);
        }
        drawCenteredString(
            this.fontRendererObj,
            StatCollector.translateToLocalFormatted("gui.touhou_little_maid.chair.page", this.page + 1, pages()),
            (gridX() + this.guiLeft + this.xSize) / 2,
            this.guiTop + this.ySize - 18,
            MUTED_COLOR);
        List<ChairModelLoader.Info> models = visibleModels();
        for (int i = 0; i < models.size(); i++) {
            ChairModelLoader.Info info = models.get(i);
            int x = modelX(i);
            int y = modelY(i);
            boolean selected = info.getModelId()
                .equals(this.chair.getModelId());
            drawRect(x, y, x + CELL_WIDTH - 2, y + CELL_HEIGHT - 2, selected ? 0xFFD7B96F : 0xFF454A53);
            this.thumbnail.setModelId(info.getModelId());
            drawPreview(
                this.thumbnail,
                false,
                x + 1,
                y + 1,
                CELL_WIDTH - 4,
                CELL_HEIGHT - 4,
                14.0F * info.getRenderItemScale(),
                30.0F,
                -10.0F,
                partialTicks);
        }
        if (models.isEmpty()) {
            drawCenteredString(
                this.fontRendererObj,
                text("no_results"),
                (gridX() + this.guiLeft + this.xSize) / 2,
                this.guiTop + GRID_TOP + 9,
                MUTED_COLOR);
        }
    }

    private void drawPackTab(int index) {
        int x = tabX(index);
        int y = this.guiTop + 24;
        drawRect(
            x,
            y,
            x + TAB_WIDTH - 2,
            y + 20,
            index == this.packIndex && this.query.trim()
                .isEmpty() ? 0xFF746143 : 0xFF454A53);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1, 1, 1, 1);
        MaidModelPack.Icon icon = this.packs.get(index)
            .icon();
        int frame = 0;
        int frames = 1;
        if (icon == null) {
            this.mc.getTextureManager()
                .bindTexture(index == 0 ? BUILTIN_ICON : EMPTY_ICON);
        } else {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, icon.textureId());
            frames = icon.frames();
            frame = Math.floorMod(this.ticks / icon.delay(), frames);
        }
        func_146110_a(x + 2, y + 2, 0, frame * 16, 16, 16, 16, frames * 16);
    }

    private void drawDetails(float partialTicks) {
        drawName(this.detail.displayName(), this.guiTop + 126);
        int y = this.guiTop + 141;
        for (String description : this.detail.description()) {
            for (String line : this.fontRendererObj
                .listFormattedStringToWidth(MaidModelPacks.translate(description, ""), SIDEBAR - 14)) {
                if (y + this.fontRendererObj.FONT_HEIGHT > this.guiTop + this.ySize - 5) {
                    break;
                }
                this.fontRendererObj.drawString(line, this.guiLeft + 7, y, MUTED_COLOR);
                y += this.fontRendererObj.FONT_HEIGHT + 2;
            }
        }
        drawPreview(
            this.preview,
            this.rider.ridingEntity == this.preview,
            gridX(),
            this.guiTop + 24,
            this.xSize - SIDEBAR - 16,
            this.ySize - 40,
            68.0F * this.detail.getRenderItemScale() * this.zoom,
            this.yaw,
            this.pitch,
            partialTicks);
        String controls = StatCollector.translateToLocal("gui.touhou_little_maid.skin.camera_controls");
        this.fontRendererObj
            .drawSplitString(controls, gridX() + 5, this.guiTop + 30, this.xSize - SIDEBAR - 26, MUTED_COLOR);
        this.fontRendererObj.drawString(
            this.fontRendererObj.trimStringToWidth(this.detail.getModelId(), this.xSize - SIDEBAR - 16),
            gridX(),
            this.guiTop + this.ySize - 13,
            MUTED_COLOR);
    }

    private void drawName(String name, int y) {
        this.fontRendererObj
            .drawString(this.fontRendererObj.trimStringToWidth(name, SIDEBAR - 14), this.guiLeft + 7, y, LABEL_COLOR);
    }

    private void drawPreview(EntityChair entity, boolean showRider, int x, int y, int width, int height, float size,
        float rotation, float tilt, float partialTicks) {
        drawRect(x, y, x + width, y + height, PREVIEW_COLOR);
        int guiScale = new ScaledResolution(this.mc, this.mc.displayWidth, this.mc.displayHeight).getScaleFactor();
        float lightX = OpenGlHelper.lastBrightnessX;
        float lightY = OpenGlHelper.lastBrightnessY;
        RenderManager manager = RenderManager.instance;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(
                x * guiScale,
                this.mc.displayHeight - (y + height) * guiScale,
                width * guiScale,
                height * guiScale);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            GL11.glEnable(GL11.GL_COLOR_MATERIAL);
            boolean details = this.detail != null;
            GL11.glTranslatef(
                x + width / 2.0F + (details ? this.panX : 0),
                y + height * (details ? 0.74F : 0.83F) + (details ? this.panY : 0),
                50.0F);
            GL11.glRotatef(tilt, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(rotation, 0.0F, 1.0F, 0.0F);
            float scale = MathHelper.clamp_float(size, 1.0F, 240.0F);
            GL11.glScalef(scale, -scale, scale);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            if (details && this.showFloor) {
                GuiMaidModelDetails.drawPreviewFloor(this.mc);
            }
            RenderHelper.enableStandardItemLighting();
            Render renderer = manager.getEntityRenderObject(entity);
            if (renderer instanceof RenderEntityChair chairRenderer) {
                chairRenderer.renderPreview(entity, partialTicks);
            } else if (renderer != null) {
                renderer.doRender(entity, 0, 0, 0, 0, partialTicks);
            }
            if (showRider) {
                manager.getEntityRenderObject(this.rider)
                    .doRender(this.rider, 0, entity.getMountedHeight() - 0.375F, 0, 0, partialTicks);
            }
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (this.detail != null) {
            return;
        }
        for (int i = this.firstPack; i < lastPack(); i++) {
            if (inside(mouseX, mouseY, tabX(i), this.guiTop + 24, TAB_WIDTH, 20)) {
                drawHoveringText(
                    this.packs.get(i)
                        .tooltip(),
                    mouseX,
                    mouseY,
                    this.fontRendererObj);
                return;
            }
        }
        int model = hoveredModel(mouseX, mouseY);
        if (model >= 0) {
            ChairModelLoader.Info info = visibleModels().get(model);
            drawHoveringText(
                List.of(info.displayName(), info.getModelId(), text("open_details")),
                mouseX,
                mouseY,
                this.fontRendererObj);
        }
    }

    private int hoveredModel(int x, int y) {
        List<ChairModelLoader.Info> models = visibleModels();
        for (int i = 0; i < models.size(); i++) {
            if (inside(x, y, modelX(i), modelY(i), CELL_WIDTH - 2, CELL_HEIGHT - 2)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean inside(int x, int y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    private static String text(String key) {
        return StatCollector.translateToLocal("gui.touhou_little_maid.chair." + key);
    }
}
