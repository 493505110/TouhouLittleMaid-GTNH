package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.BufferUtils;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import com.github.tartaricacid.touhoulittlemaid.client.gui.GuiChair;
import com.github.tartaricacid.touhoulittlemaid.client.gui.UnicodeTextField;
import com.github.tartaricacid.touhoulittlemaid.client.gui.entity.cache.MaidThumbnailCache;
import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.resource.ChairModelPack;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPack;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidModelDetails;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidSkin;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Complete UI-06 native-container/browser/camera/cache fixture with real local model packs. */
@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_model_ui_smoke",
    name = "Model UI native acceptance",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidModelUiSmoke {

    private volatile int maidId = -1;
    private volatile int chairId = -1;
    private volatile Throwable serverFailure;
    private volatile Snapshot snapshot;
    private volatile boolean chairOpening;
    private EntityMaid serverMaid;
    private EntityChair serverChair;
    private volatile boolean done;
    private int ticks;
    private int phase;
    private int phaseTick;
    private int screenshots;
    private GuiMaidSkin browser;
    private GuiMaidModelDetails maidDetails;
    private GuiChair chairBrowser;
    private Container chairWindow;
    private String requestedModel;
    private boolean originalCache;
    private int originalScale;
    private GuiScreen photoScreen;
    private String photoName;
    private boolean photoAxes;
    private int photoFrames;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            EntityPlayer owner = (EntityPlayer) world.playerEntities.get(0);
            if (this.serverMaid == null) {
                world.getGameRules()
                    .setOrCreateGameRule("doMobSpawning", "false");
                world.getGameRules()
                    .setOrCreateGameRule("doDaylightCycle", "false");
                world.setWorldTime(1000);
                owner.inventory.currentItem = 0;
                owner.inventory.setInventorySlotContents(0, null);
                this.serverMaid = new EntityMaid(world);
                this.serverMaid.setMaidOwner(owner);
                this.serverMaid.setSitting(true);
                this.serverMaid.setPickupEnabled(false);
                this.serverMaid.setPosition(owner.posX + 1, owner.posY, owner.posZ + 1);
                require(world.spawnEntityInWorld(this.serverMaid), "spawn actual owned maid");
                this.serverChair = new EntityChair(world, owner.posX + 2, owner.posY, owner.posZ + 1, 0);
                this.serverChair.setOwner(
                    owner.getUniqueID()
                        .toString());
                require(world.spawnEntityInWorld(this.serverChair), "spawn actual owned chair");
                owner.inventoryContainer.detectAndSendChanges();
                this.maidId = this.serverMaid.getEntityId();
                this.chairId = this.serverChair.getEntityId();
            }
            owner.setSneaking(this.chairOpening);
            this.snapshot = new Snapshot(
                owner.openContainer.windowId,
                owner.openContainer == owner.inventoryContainer,
                owner.isSneaking(),
                this.serverMaid.getSkinId(),
                this.serverChair.getModelId());
        } catch (Throwable failure) {
            this.serverFailure = failure;
        }
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++this.ticks;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            mc.gameSettings.renderDistanceChunks = 3;
            if (this.ticks == 1) {
                this.originalScale = mc.gameSettings.guiScale;
                this.originalCache = GeneralConfig.enableModelIconCache;
                mc.gameSettings.guiScale = 1;
            }
            if (this.ticks == 40) mc.launchIntegratedServer(
                "ModelUi-" + System.currentTimeMillis(),
                "Native model UI acceptance",
                new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT));
            if (this.serverFailure != null)
                throw new AssertionError("UI06 integrated server fixture", this.serverFailure);
            require(this.ticks < 18000 && this.ticks - this.phaseTick < 1800, "UI06 timeout phase=" + this.phase);
            if (mc.theWorld == null || mc.thePlayer == null
                || this.snapshot == null
                || this.maidId < 0
                || this.chairId < 0
                || this.photoScreen != null) return;
            if (!(mc.theWorld.getEntityByID(this.maidId) instanceof EntityMaid maid)
                || !(mc.theWorld.getEntityByID(this.chairId) instanceof EntityChair chair)) return;
            switch (this.phase) {
                case 0 -> {
                    require(
                        MaidModelPacks.packs()
                            .stream()
                            .anyMatch(
                                pack -> pack.models()
                                    .size() > 55
                                    && !pack.source()
                                        .contains("ui06-layout")),
                        "real unmodified bundled maid pack exceeds55 models");
                    require(
                        MaidModelPacks.packs()
                            .size() > 7
                            && ChairModelLoader.packs()
                                .size() > 7,
                        "real disk catalogues exercise seven-tab pagination");
                    mc.thePlayer.setSneaking(false);
                    mc.playerController.interactWithEntitySendPacket(mc.thePlayer, maid);
                    next();
                }
                case 1 -> {
                    if (!(mc.currentScreen instanceof GuiMaid main) || !paired(mc)) return;
                    int left = (int) get(main, "guiLeft"), top = (int) get(main, "guiTop");
                    ModelUiNativeInput.clickAt(main, left + 66, top + 18, 0);
                    require(mc.currentScreen instanceof GuiMaidSkin, "real main skin widget opens browser");
                    this.browser = (GuiMaidSkin) mc.currentScreen;
                    exerciseBrowser(mc, this.browser, false);
                    shot(mc, "01-model-list.png", false);
                    next();
                }
                case 2 -> {
                    selectPack(mc, this.browser, longMaidPack());
                    require(
                        ((MaidModelPack) ((List<?>) get(this.browser, "packs"))
                            .get((int) get(this.browser, "packIndex"))).description()
                                .size()
                            >= 2,
                        "long metadata is real manifest data");
                    shot(mc, "02-model-list-long.png", false);
                    next();
                }
                case 3 -> {
                    resize(mc, 2);
                    require(mc.currentScreen == this.browser, "resize preserves live model browser");
                    shot(mc, "03-model-list-scale2-long.png", false);
                    next();
                }
                case 4 -> {
                    resize(mc, 1);
                    selectPack(mc, this.browser, largestMaidPack());
                    int model = firstMaidModel(this.browser);
                    ModelUiNativeInput.shift(() -> ModelUiNativeInput.click(mc, this.browser, 200 + model));
                    require(mc.currentScreen instanceof GuiMaidModelDetails, "actual Shift model widget opens detail");
                    this.maidDetails = (GuiMaidModelDetails) mc.currentScreen;
                    MaidModelUiChecks.maidDetails(mc, this.maidDetails);
                    exerciseMaidDetails(mc, this.maidDetails);
                    next();
                }
                case 5 -> {
                    if (this.ticks - this.phaseTick < 30) return;
                    require(
                        (int) get(get(this.maidDetails, "frame"), "fps") > 0,
                        "detail frame counter measures actual rendered FPS");
                    shot(mc, "04-model-details.png", true);
                    next();
                }
                case 6 -> {
                    EntityMaid preview = (EntityMaid) get(this.maidDetails, "preview");
                    EntityChair stool = (EntityChair) get(this.maidDetails, "stool");
                    ModelUiNativeInput.click(mc, this.maidDetails, 0);
                    require(mc.currentScreen == this.browser, "detail returns to existing browser state");
                    require(
                        preview.ridingEntity == null && stool.riddenByEntity == null,
                        "maid detail close cleans detached riding links");
                    int index = alternateMaidModel(this.browser, maid.getSkinId());
                    this.requestedModel = ((MaidModelEntry) ((List<?>) get(this.browser, "visibleModels")).get(index))
                        .id();
                    ModelUiNativeInput.click(mc, this.browser, 200 + index);
                    next();
                }
                case 7 -> {
                    if (!this.requestedModel.equals(this.snapshot.maidModel())
                        || !this.requestedModel.equals(maid.getSkinId())) return;
                    System.out.println("MAID_MODEL_UI_MAID_SELECTION_PACKET_PASS id=" + this.requestedModel);
                    ModelUiNativeInput.click(mc, this.browser, 100);
                    next();
                }
                case 8 -> {
                    if (!(mc.currentScreen instanceof GuiMaid) || !paired(mc)) return;
                    System.out.println("MAID_MODEL_UI_MAID_RETURN_CHAIN_PASS");
                    mc.thePlayer.closeScreen();
                    this.chairOpening = true;
                    next();
                }
                case 9 -> {
                    if (!this.snapshot.inventory() || !this.snapshot.sneaking() || mc.currentScreen != null) return;
                    mc.thePlayer.setSneaking(true);
                    mc.playerController.interactWithEntitySendPacket(mc.thePlayer, chair);
                    next();
                }
                case 10 -> {
                    if (!(mc.currentScreen instanceof GuiChair gui) || !paired(mc)) return;
                    this.chairBrowser = gui;
                    this.chairWindow = mc.thePlayer.openContainer;
                    exerciseBrowser(mc, gui, true);
                    require(mc.thePlayer.openContainer == this.chairWindow, "chair list controls retain native window");
                    shot(mc, "05-chair-list.png", false);
                    next();
                }
                case 11 -> {
                    selectPack(mc, this.chairBrowser, longChairPack());
                    resize(mc, 2);
                    require(mc.thePlayer.openContainer == this.chairWindow, "chair GUI scale preserves same container");
                    shot(mc, "06-chair-list-scale2-long.png", false);
                    next();
                }
                case 12 -> {
                    resize(mc, 1);
                    selectPack(mc, this.chairBrowser, largestChairPack());
                    rightClickFirst(this.chairBrowser);
                    require(
                        get(this.chairBrowser, "detail") != null && mc.thePlayer.openContainer == this.chairWindow,
                        "actual chair cell opens detail without a new window");
                    exerciseChairDetails(mc, this.chairBrowser);
                    next();
                }
                case 13 -> {
                    if (this.ticks - this.phaseTick < 30) return;
                    shot(mc, "07-chair-details.png", true);
                    next();
                }
                case 14 -> {
                    EntityMaid rider = (EntityMaid) get(this.chairBrowser, "rider");
                    EntityChair preview = (EntityChair) get(this.chairBrowser, "preview");
                    ModelUiNativeInput.click(mc, this.chairBrowser, 105);
                    require(
                        get(this.chairBrowser, "detail") == null && rider.ridingEntity == null
                            && preview.riddenByEntity == null,
                        "chair return clears detached passenger");
                    require(mc.thePlayer.openContainer == this.chairWindow, "chair detail return retains exact window");
                    this.requestedModel = ((ChairModelLoader.Info) ((List<?>) get(this.chairBrowser, "visibleModels"))
                        .get(1)).getModelId();
                    ModelUiNativeInput.click(mc, this.chairBrowser, 201);
                    next();
                }
                case 15 -> {
                    if (!this.requestedModel.equals(this.snapshot.chairModel())
                        || !this.requestedModel.equals(chair.getModelId())) return;
                    require(
                        mc.thePlayer.openContainer == this.chairWindow && paired(mc),
                        "chair selection native packet keeps same paired window");
                    rightClickFirst(this.chairBrowser);
                    this.requestedModel = ((ChairModelLoader.Info) get(this.chairBrowser, "detail")).getModelId();
                    ModelUiNativeInput.click(mc, this.chairBrowser, 107);
                    next();
                }
                case 16 -> {
                    if (!this.requestedModel.equals(this.snapshot.chairModel())
                        || !this.requestedModel.equals(chair.getModelId())) return;
                    require(
                        get(this.chairBrowser, "detail") == null && mc.thePlayer.openContainer == this.chairWindow,
                        "explicit Apply sends real packet and returns in same chair window");
                    exerciseCacheAndReload(mc);
                    GeneralConfig.enableModelIconCache = true;
                    shot(mc, "08-chair-list-cache-after-reload.png", false);
                    next();
                }
                case 17 -> {
                    GeneralConfig.enableModelIconCache = false;
                    shot(mc, "09-chair-list-cache-off.png", false);
                    next();
                }
                case 18 -> {
                    rightClickFirst(this.chairBrowser);
                    ModelUiNativeInput.click(mc, this.chairBrowser, 106);
                    EntityMaid rider = (EntityMaid) get(this.chairBrowser, "rider");
                    EntityChair preview = (EntityChair) get(this.chairBrowser, "preview");
                    ModelUiNativeInput.click(mc, this.chairBrowser, 100);
                    require(
                        rider.ridingEntity == null && preview.riddenByEntity == null,
                        "closing whole chair window cleans passenger links");
                    next();
                }
                case 19 -> {
                    if (!this.snapshot.inventory() || mc.thePlayer.openContainer != mc.thePlayer.inventoryContainer
                        || mc.currentScreen != null) return;
                    this.chairOpening = false;
                    next();
                }
                case 20 -> {
                    if (this.snapshot.sneaking()) return;
                    mc.thePlayer.setSneaking(false);
                    mc.playerController.interactWithEntitySendPacket(mc.thePlayer, maid);
                    next();
                }
                case 21 -> {
                    if (!(mc.currentScreen instanceof GuiMaid main) || !paired(mc)) return;
                    ModelUiNativeInput
                        .clickAt(main, (int) get(main, "guiLeft") + 66, (int) get(main, "guiTop") + 18, 0);
                    require(
                        mc.currentScreen instanceof GuiMaidSkin,
                        "reopen browser through real main widget for close-key checks");
                    this.browser = (GuiMaidSkin) mc.currentScreen;
                    selectPack(mc, this.browser, largestMaidPack());
                    next();
                }
                case 22 -> {
                    int first = firstMaidModel(this.browser);
                    ModelUiNativeInput.shift(() -> ModelUiNativeInput.click(mc, this.browser, 200 + first));
                    GuiMaidModelDetails escape = (GuiMaidModelDetails) mc.currentScreen;
                    ModelUiNativeInput.click(mc, escape, 5);
                    EntityMaid escapedMaid = (EntityMaid) get(escape, "preview");
                    EntityChair escapedStool = (EntityChair) get(escape, "stool");
                    ModelUiNativeInput.key(escape, '\0', Keyboard.KEY_ESCAPE);
                    require(
                        mc.currentScreen == this.browser && escapedMaid.ridingEntity == null
                            && escapedStool.riddenByEntity == null,
                        "maid detail ESC returns and clears riding links");
                    int again = firstMaidModel(this.browser);
                    ModelUiNativeInput.shift(() -> ModelUiNativeInput.click(mc, this.browser, 200 + again));
                    GuiMaidModelDetails close = (GuiMaidModelDetails) mc.currentScreen;
                    ModelUiNativeInput.click(mc, close, 5);
                    EntityMaid closedMaid = (EntityMaid) get(close, "preview");
                    EntityChair closedStool = (EntityChair) get(close, "stool");
                    ModelUiNativeInput.click(mc, close, 13);
                    require(
                        closedMaid.ridingEntity == null && closedStool.riddenByEntity == null,
                        "maid detail close icon clears detached riding links");
                    next();
                }
                case 23 -> {
                    if (!this.snapshot.inventory() || mc.thePlayer.openContainer != mc.thePlayer.inventoryContainer
                        || mc.currentScreen != null) return;
                    require(this.screenshots == 9, "all nine exact-target screenshots completed");
                    GeneralConfig.enableModelIconCache = this.originalCache;
                    mc.gameSettings.guiScale = this.originalScale;
                    Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
                    System.out.println(
                        "MAID_MODEL_UI_COMPLETE_PASS checks=" + MaidModelUiChecks.checks
                            + " screenshots="
                            + this.screenshots
                            + " java="
                            + System.getProperty("java.version"));
                    this.done = true;
                    mc.shutdown();
                }
                default -> throw new AssertionError("Unknown UI06 phase " + this.phase);
            }
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    private void next() {
        this.phase++;
        this.phaseTick = this.ticks;
    }

    private boolean paired(Minecraft mc) {
        return mc.currentScreen instanceof GuiContainer
            && mc.thePlayer.openContainer.windowId == this.snapshot.windowId();
    }

    private void shot(Minecraft mc, String name, boolean axes) {
        this.photoScreen = mc.currentScreen;
        this.photoName = name;
        this.photoAxes = axes;
        this.photoFrames = 0;
    }

    private static void resize(Minecraft mc, int scale) throws Exception {
        mc.gameSettings.guiScale = scale;
        ModelUiNativeInput
            .call(mc, "resize", new Class<?>[] { int.class, int.class }, mc.displayWidth, mc.displayHeight);
    }

    @SubscribeEvent
    public void rendered(TickEvent.RenderTickEvent event) {
        if (this.done || this.photoScreen == null || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen != this.photoScreen || ++this.photoFrames < 3) return;
        try {
            ScreenShotHelper
                .saveScreenshot(mc.mcDataDir, this.photoName, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            BufferedImage image = ImageIO.read(new File(new File(mc.mcDataDir, "screenshots"), this.photoName));
            require(
                image != null && image.getWidth() == mc.displayWidth && image.getHeight() == mc.displayHeight,
                "current native framebuffer dimensions captured");
            if (this.photoAxes) assertAxes(image);
            System.out.println(
                "MAID_MODEL_UI_SCREENSHOT_PASS name=" + this.photoName
                    + " logical="
                    + this.photoScreen.width
                    + "x"
                    + this.photoScreen.height
                    + " frames="
                    + this.photoFrames);
            this.photoScreen = null;
            this.screenshots++;
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    private static void assertAxes(BufferedImage image) {
        int red = 0, green = 0, blue = 0;
        for (int x = image.getWidth() - 32; x < image.getWidth() - 2; x++)
            for (int y = image.getHeight() - 48; y < image.getHeight() - 17; y++) {
                int rgb = image.getRGB(x, y), r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
                if (r > 180 && g < 80 && b < 80) red++;
                if (g > 180 && r < 80 && b < 80) green++;
                if (b > 180 && r < 80 && g < 80) blue++;
            }
        require(
            red > 1 && green > 1 && blue > 1,
            "three actual colored axes visible: " + red + "/" + green + "/" + blue);
    }

    private static void exerciseBrowser(Minecraft mc, GuiScreen screen, boolean chair) throws Exception {
        List<?> packs = (List<?>) get(screen, "packs");
        require(packs.size() > 7, "positive seven-pack pagination catalogue");
        selectPack(mc, screen, 0);
        ModelUiNativeInput.click(mc, screen, -2);
        require((int) get(screen, "packIndex") == 7, "next package page selects actual pack7");
        ModelUiNativeInput.click(mc, screen, -1);
        require((int) get(screen, "packIndex") == 0, "previous page restores first pack");
        selectPack(mc, screen, chair ? largestChairPack() : largestMaidPack());
        int max = (int) ModelUiNativeInput.call(screen, "maxRow", new Class<?>[0]);
        require(
            max > 0 && ((List<?>) get(screen, "shown")).size() > 55,
            "positive actual on-disk pack exceeds55 models; no skip path");
        int x = (int) get(screen, "startX"), y = (int) get(screen, "startY");
        ModelUiNativeInput.clickAt(screen, x + 131, y - 54, 0);
        ModelUiNativeInput.call(
            screen,
            "mouseClickMove",
            new Class<?>[] { int.class, int.class, int.class, long.class },
            x + 131,
            y + 300,
            0,
            50L);
        require((int) get(screen, "row") == max, "drag actual slider to final row");
        ModelUiNativeInput.call(
            screen,
            "mouseClickMove",
            new Class<?>[] { int.class, int.class, int.class, long.class },
            x + 131,
            y - 300,
            0,
            100L);
        ModelUiNativeInput
            .call(screen, "mouseMovedOrUp", new Class<?>[] { int.class, int.class, int.class }, x + 131, y - 300, 0);
        require(
            (int) get(screen, "row") == 0 && !(boolean) get(screen, "draggingScroll"),
            "drag/release restores top and ends capture");
        ModelUiNativeInput.wheel(mc, screen, x, y, -1);
        require((int) get(screen, "row") == 1, "native queue wheel advances row");
        ModelUiNativeInput.wheel(mc, screen, x, y, 1);
        require((int) get(screen, "row") == 0, "native queue wheel restores row");
        ModelUiNativeInput.wheel(mc, screen, 1, screen.height - 1, -1);
        require((int) get(screen, "row") == 0, "outside wheel does not scroll list");
        boolean cached = GeneralConfig.enableModelIconCache;
        ModelUiNativeInput.click(mc, screen, 104);
        require(GeneralConfig.enableModelIconCache != cached, "shared native cache checkbox changes setting");
        ModelUiNativeInput.click(mc, screen, 104);
        require(GeneralConfig.enableModelIconCache == cached, "cache checkbox roundtrip");
        ModelUiNativeInput.click(mc, screen, 101);
        String field = chair ? "search" : "searchBox";
        GuiTextField input = (GuiTextField) get(screen, field);
        ModelUiNativeInput.clickAt(screen, x - 80, y + 108, 0);
        if (chair) {
            require(input instanceof UnicodeTextField, "chair search uses code-point-safe text editing");
            require(input.getMaxStringLength() == 48, "chair search preserves upstream 48-unit limit");
            ModelUiNativeInput.typeTextEvent(screen, "😀");
            require("😀".equals(input.getText()), "complete SDL text event preserves a non-BMP query");
            List<?> unicodeMatches = (List<?>) get(screen, "shown");
            require(
                unicodeMatches.size() == 1 && ((ChairModelLoader.Info) unicodeMatches.get(0)).displayName()
                    .contains("😀"),
                "non-BMP chair search filters to its matching fixture model");
            ModelUiNativeInput.key(screen, '\b', Keyboard.KEY_BACK);
            require(
                input.getText()
                    .isEmpty() && ((List<?>) get(screen, "shown")).size() > 1,
                "code-point backspace restores all chair search results");
            System.out.println("MAID_MODEL_UI_CHAIR_UNICODE_SEARCH_PASS input=1 filter=1 backspace=1 maxUnits=48");
        }
        ModelUiNativeInput.type(screen, "ui06_pack_0");
        require(
            input.getText()
                .equals("ui06_pack_0"),
            "SDL text reaches native search field");
        require(!((List<?>) get(screen, "shown")).isEmpty(), "positive cross-pack search result");
        for (Object model : (List<?>) get(screen, "shown")) require(
            (chair ? ((ChairModelLoader.Info) model).getModelId() : ((MaidModelEntry) model).id())
                .contains("ui06_pack_0"),
            "search excludes unrelated IDs");
        for (int index = input.getText()
            .length(); index > 0; index--) ModelUiNativeInput.key(screen, '\b', Keyboard.KEY_BACK);
        ModelUiNativeInput.type(screen, "zz_ui06_no_result_9384");
        require(((List<?>) get(screen, "shown")).isEmpty(), "negative search empties grid");
        selectPack(mc, screen, chair ? largestChairPack() : largestMaidPack());
        System.out.println(
            "MAID_MODEL_UI_BROWSER_CONTROLS_PASS type=" + (chair ? "chair" : "maid")
                + " maxRow="
                + max
                + " packs="
                + packs.size());
    }

    private static void selectPack(Minecraft mc, GuiScreen screen, int index) throws Exception {
        while ((int) get(screen, "packIndex") / 7 < index / 7) ModelUiNativeInput.click(mc, screen, -2);
        while ((int) get(screen, "packIndex") / 7 > index / 7) ModelUiNativeInput.click(mc, screen, -1);
        ModelUiNativeInput.click(mc, screen, index);
        require(
            (int) get(screen, "packIndex") == index && !(boolean) get(screen, "searchMode"),
            "native tab selects exact pack and exits search");
    }

    private static int largestMaidPack() {
        List<MaidModelPack> packs = MaidModelPacks.packs();
        int found = -1;
        for (int index = 0; index < packs.size(); index++) if (!packs.get(index)
            .source()
            .contains("ui06-layout")
            && (found < 0 || packs.get(index)
                .models()
                .size()
                > packs.get(found)
                    .models()
                    .size()))
            found = index;
        require(
            found >= 0 && packs.get(found)
                .models()
                .size() > 55,
            "unmodified real maid pack required");
        return found;
    }

    private static int largestChairPack() {
        List<ChairModelPack> packs = ChairModelLoader.packs();
        int found = 0;
        for (int index = 1; index < packs.size(); index++) if (packs.get(index)
            .models()
            .size()
            > packs.get(found)
                .models()
                .size())
            found = index;
        require(
            packs.get(found)
                .models()
                .size() > 55,
            "real loaded chair test manifest requires80 actual entries");
        return found;
    }

    private static int longMaidPack() {
        List<MaidModelPack> packs = MaidModelPacks.packs();
        for (int index = 0; index < packs.size(); index++) if (packs.get(index)
            .displayName()
            .startsWith("UI06 LONG PACK 0")) return index;
        throw new AssertionError("long maid manifest missing");
    }

    private static int longChairPack() {
        List<ChairModelPack> packs = ChairModelLoader.packs();
        for (int index = 0; index < packs.size(); index++) if (packs.get(index)
            .displayName()
            .startsWith("UI06 LONG PACK 0")) return index;
        throw new AssertionError("long chair manifest missing");
    }

    private static int firstMaidModel(GuiMaidSkin screen) throws Exception {
        List<?> list = (List<?>) get(screen, "visibleModels");
        for (int index = 0; index < list.size(); index++)
            if (!((MaidModelEntry) list.get(index)).easterEgg()) return index;
        throw new AssertionError("no selectable model");
    }

    private static int alternateMaidModel(GuiMaidSkin screen, String current) throws Exception {
        List<?> list = (List<?>) get(screen, "visibleModels");
        for (int index = 0; index < list.size(); index++)
            if (list.get(index) instanceof MaidModelEntry model && !model.easterEgg()
                && !model.id()
                    .equals(current))
                return index;
        throw new AssertionError("no alternate model");
    }

    private static void rightClickFirst(GuiChair screen) throws Exception {
        ModelUiNativeInput.clickAt(screen, (int) get(screen, "startX") - 101, (int) get(screen, "startY") - 50, 1);
    }

    private static void exerciseMaidDetails(Minecraft mc, GuiMaidModelDetails screen) throws Exception {
        EntityMaid preview = (EntityMaid) get(screen, "preview");
        EntityChair stool = (EntityChair) get(screen, "stool");
        ModelUiNativeInput.click(mc, screen, 4);
        require(preview.isBegging(), "beg button");
        ModelUiNativeInput.click(mc, screen, 2);
        require((boolean) get(screen, "walking"), "walk button");
        ModelUiNativeInput.click(mc, screen, 3);
        require(
            preview.isSitting() && !(boolean) get(screen, "walking")
                && !preview.isBegging()
                && preview.ridingEntity == null,
            "sit cancels incompatible previews");
        ModelUiNativeInput.click(mc, screen, 5);
        require(
            preview.ridingEntity == stool && stool.riddenByEntity == preview && !preview.isSitting(),
            "ride button after sitting");
        int[] slots = { MaidInventory.HEAD, MaidInventory.CHEST, MaidInventory.LEGS, MaidInventory.FEET,
            MaidInventory.MAIN_HAND, MaidInventory.OFF_HAND };
        for (int index = 0; index < slots.length; index++) {
            ModelUiNativeInput.click(mc, screen, 7 + index);
            require(
                preview.getMaidInventory()
                    .getStackInSlot(slots[index]) != null,
                "equipment preview enabled slot=" + slots[index]);
            ModelUiNativeInput.click(mc, screen, 7 + index);
            require(
                preview.getMaidInventory()
                    .getStackInSlot(slots[index]) == null,
                "equipment preview disabled slot=" + slots[index]);
        }
        exerciseCamera(mc, screen);
        ModelUiNativeInput.key(screen, '\0', Keyboard.KEY_R);
        require(
            number(screen, "scale") == 80 && number(screen, "yaw") == 145 && number(screen, "pitch") == 0,
            "R resets upstream camera defaults");
        if (!(boolean) get(screen, "showFloor")) ModelUiNativeInput.click(mc, screen, 6);
        System.out.println("MAID_MODEL_UI_ALL_MAID_DETAILS_PASS");
    }

    private static void exerciseChairDetails(Minecraft mc, GuiChair screen) throws Exception {
        require(
            number(screen, "yaw") == 145 && number(screen, "pitch") == 0
                && number(screen, "scale") == 80
                && (boolean) get(screen, "showFloor"),
            "chair upstream camera/floor defaults");
        ModelUiNativeInput.click(mc, screen, 106);
        require(((EntityMaid) get(screen, "rider")).ridingEntity == get(screen, "preview"), "chair passenger enabled");
        ModelUiNativeInput.click(mc, screen, 108);
        require(!(boolean) get(screen, "showFloor"), "chair floor off");
        ModelUiNativeInput.click(mc, screen, 108);
        require((boolean) get(screen, "showFloor"), "chair floor on");
        exerciseCamera(mc, screen);
        ModelUiNativeInput.click(mc, screen, 105);
        rightClickFirst(screen);
        ModelUiNativeInput.click(mc, screen, 106);
        EntityMaid rider = (EntityMaid) get(screen, "rider");
        EntityChair preview = (EntityChair) get(screen, "preview");
        ModelUiNativeInput.key(screen, '\0', Keyboard.KEY_ESCAPE);
        require(
            get(screen, "detail") == null && rider.ridingEntity == null && preview.riddenByEntity == null,
            "chair detail ESC cleans passenger links");
        require(
            get(screen, "inventorySlots") == mc.thePlayer.openContainer,
            "chair detail ESC preserves same real container");
        rightClickFirst(screen);
        ModelUiNativeInput.click(mc, screen, 106);
        System.out.println("MAID_MODEL_UI_ALL_CHAIR_DETAILS_PASS");
    }

    private static void exerciseCamera(Minecraft mc, GuiScreen screen) throws Exception {
        int x = (screen.width + 132) / 2, y = screen.height / 2;
        for (int index = 0; index < 100; index++) ModelUiNativeInput.wheel(mc, screen, x, y, 1);
        require(number(screen, "scale") == 360, "native wheel clamps maximum scale360");
        for (int index = 0; index < 150; index++) ModelUiNativeInput.wheel(mc, screen, x, y, -1);
        require(number(screen, "scale") == 18, "native wheel clamps minimum scale18");
        ModelUiNativeInput.wheel(mc, screen, 10, 10, 1);
        require(number(screen, "scale") == 18, "sidebar wheel cannot zoom viewport");
        ModelUiNativeInput.clickAt(screen, x, y, 0);
        ModelUiNativeInput.call(
            screen,
            "mouseClickMove",
            new Class<?>[] { int.class, int.class, int.class, long.class },
            x + 20,
            y + 1000,
            0,
            50L);
        require(number(screen, "pitch") == -90, "camera pitch clamps negative90");
        ModelUiNativeInput.call(
            screen,
            "mouseClickMove",
            new Class<?>[] { int.class, int.class, int.class, long.class },
            x + 20,
            y - 1000,
            0,
            100L);
        require(number(screen, "pitch") == 90, "camera pitch clamps positive90");
        ModelUiNativeInput
            .call(screen, "mouseMovedOrUp", new Class<?>[] { int.class, int.class, int.class }, x + 20, y - 1000, 0);
        int oldX = (int) get(screen, "panX"), oldY = (int) get(screen, "panY");
        ModelUiNativeInput.clickAt(screen, x, y, 1);
        ModelUiNativeInput.call(
            screen,
            "mouseClickMove",
            new Class<?>[] { int.class, int.class, int.class, long.class },
            x + 11,
            y + 13,
            1,
            50L);
        ModelUiNativeInput
            .call(screen, "mouseMovedOrUp", new Class<?>[] { int.class, int.class, int.class }, x + 11, y + 13, 1);
        require(
            (int) get(screen, "panX") == oldX + 11 && (int) get(screen, "panY") == oldY + 13
                && !(boolean) get(screen, "dragging"),
            "right-drag pan and release");
    }

    @SuppressWarnings("unchecked")
    private static void exerciseCacheAndReload(Minecraft mc) throws Exception {
        require(OpenGlHelper.isFramebufferEnabled(), "native FBO needed for positive cache acceptance");
        List<MaidModelEntry> maids = MaidModelPacks.packs()
            .get(largestMaidPack())
            .models();
        List<ChairModelLoader.Info> chairs = ChairModelLoader.packs()
            .get(largestChairPack())
            .models();
        EntityMaid maid = new EntityMaid(mc.theWorld);
        maid.onGround = true;
        EntityChair chair = new EntityChair(mc.theWorld);
        GeneralConfig.enableModelIconCache = true;
        MaidThumbnailCache.clear();
        Map<String, Object> textures = (Map<String, Object>) ModelUiNativeInput
            .field(MaidThumbnailCache.class, "TEXTURES")
            .get(null);
        int framebuffer = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING),
            depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        IntBuffer before = BufferUtils.createIntBuffer(4);
        GL11.glGetInteger(GL11.GL_VIEWPORT, before);
        MaidThumbnailCache.prepare(maids, maid);
        require(textures.size() > 0 && textures.size() <= 5, "per-prepare cache budget is positive and at most5");
        for (int index = 1; index < (maids.size() + 4) / 5; index++) MaidThumbnailCache.prepare(maids, maid);
        for (int index = 0; index < (chairs.size() + 4) / 5; index++) MaidThumbnailCache.prepareChairs(chairs, chair);
        require(
            textures.size() == 192 && !textures.containsKey(
                "maid:" + maids.get(0)
                    .id()),
            "shared LRU192 evicts oldest maid icons after chair population");
        MaidThumbnailCache.prepare(List.of(maids.get(0)), maid);
        MaidThumbnailCache.prepareChairs(List.of(chairs.get(0)), chair);
        Object maidIcon = textures.get(
            "maid:" + maids.get(0)
                .id()),
            chairIcon = textures.get(
                "chair:" + chairs.get(0)
                    .getModelId());
        require(maidIcon != null && chairIcon != null, "typed maid/chair keys coexist");
        require(
            iconValue(maidIcon, "width") == 20 && iconValue(maidIcon, "height") == 30
                && iconValue(chairIcon, "width") == 24
                && iconValue(chairIcon, "height") == 24,
            "mixed20x30 and24x24 cached output dimensions");
        require(
            MaidThumbnailCache.draw(
                maids.get(0)
                    .id(),
                0,
                0)
                && MaidThumbnailCache.drawChair(
                    chairs.get(0)
                        .getModelId(),
                    0,
                    0),
            "both native cache paths draw");
        require(
            GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING) == framebuffer
                && GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == depth,
            "mixed FBO cache restores framebuffer and matrix stack");
        IntBuffer after = BufferUtils.createIntBuffer(4);
        GL11.glGetInteger(GL11.GL_VIEWPORT, after);
        for (int index = 0; index < 4; index++)
            require(before.get(index) == after.get(index), "FBO cache restores viewport component" + index);
        List<Integer> ids = new ArrayList<>();
        for (Object icon : textures.values()) ids.add(iconValue(icon, "texture"));
        MaidThumbnailCache.clear();
        require(textures.isEmpty(), "common clear empties both model types");
        for (int id : ids) require(!GL11.glIsTexture(id), "common clear deletes cached GL texture" + id);
        MaidThumbnailCache.prepare(List.of(maids.get(0)), maid);
        MaidThumbnailCache.prepareChairs(List.of(chairs.get(0)), chair);
        require(textures.size() == 2, "mixed cache refills before actual resource reload");
        mc.refreshResources();
        require(textures.isEmpty(), "registered actual resource-reload listener clears shared cache");
        System.out.println(
            "MAID_MODEL_UI_SHARED_FBO_LRU_RELOAD_PASS maidModels=" + maids.size() + " chairModels=" + chairs.size());
    }

    private static int iconValue(Object icon, String method) throws Exception {
        return ((Number) ModelUiNativeInput.method(icon.getClass(), method)
            .invoke(icon)).intValue();
    }

    private static Object get(Object target, String name) throws Exception {
        return ModelUiNativeInput.get(target, name);
    }

    private static float number(Object target, String name) throws Exception {
        return ((Number) get(target, name)).floatValue();
    }

    private static void require(boolean condition, String message) {
        MaidModelUiChecks.require(condition, message);
    }

    private void fail(Minecraft mc, Throwable failure) {
        this.done = true;
        GeneralConfig.enableModelIconCache = this.originalCache;
        mc.gameSettings.guiScale = this.originalScale;
        System.out.println("MAID_MODEL_UI_FAIL phase=" + this.phase);
        failure.printStackTrace();
        mc.shutdown();
    }

    private record Snapshot(int windowId, boolean inventory, boolean sneaking, String maidModel, String chairModel) {}
}
