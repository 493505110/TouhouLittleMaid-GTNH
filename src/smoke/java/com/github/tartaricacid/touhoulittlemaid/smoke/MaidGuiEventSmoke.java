package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.input.Keyboard;

import com.github.tartaricacid.touhoulittlemaid.api.event.client.MaidContainerGuiEvent;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.ClothConfigScreen;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.gui.AbstractMaidContainerGui;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidAttackConfig;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.MaidSideTabButton;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.ScheduleButton;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.GuiBook;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Native acceptance smoke for maid GUI extension events and side tabs. */
@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_maid_gui_event_smoke",
    name = "Maid GUI event acceptance smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidGuiEventSmoke {

    private static final String MODE = "maid-gui-events";
    private static final String BUTTON_NAME = "smoke.button";
    private static final int CLICK_EXTENSION_BUTTON = 0;
    private static final int CLICK_TASK_BOOK = 1;
    private static final int WAIT_TASK_BOOK = 2;
    private static final int CLICK_GLOBAL_CONFIG = 3;
    private static final int WAIT_GLOBAL_CONFIG = 4;
    private static final int CHECK_ATTACK_CONFIG_FOCUS = 5;
    private static final int CHECK_TASK_BOOK_FOCUS = 6;

    private int ticks;
    private int initEvents;
    private int renderEvents;
    private int tooltipEvents;
    private int eventOrder;
    private int firstInitLeft;
    private int firstInitTop;
    private int buttonClicks;
    private int stage;
    private int focusOutlineCheckAfter;
    private int focusOutlineRenderBaseline;
    private int secondGuiRenderBaseline;
    private boolean mapButtonSeen;
    private boolean buttonListSeen;
    private boolean done;
    private boolean additionTooltipRendered;
    private EntityMaid serverMaid;
    private volatile int entityId = -1;
    private volatile int scheduleAck;
    private int scheduleClicks;
    private GuiMaid gui;
    private GuiMaidAttackConfig attackConfigGui;
    private GuiButton injectedButton;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (!MODE.equals(System.getProperty("tlm.client.mode"))) return;
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            if (serverMaid != null) {
                if (scheduleAck < 2
                    && serverMaid.getSchedule() == (scheduleAck == 0 ? MaidSchedule.ALL : MaidSchedule.DAY)) {
                    require(
                        serverMaid.getBrain()
                            .getMemory(MaidBrain.HOME_SCHEDULE_WALK)
                            .orElse(null) == MaidActivity.WORK,
                        "same activity GUI switch requests walk " + scheduleAck);
                    serverMaid.getBrain()
                        .eraseMemory(MaidBrain.HOME_SCHEDULE_WALK);
                    world.setWorldTime(1000);
                    scheduleAck++;
                }
                return;
            }
            EntityPlayer player = (EntityPlayer) world.playerEntities.get(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            world.getGameRules()
                .setOrCreateGameRule("doDaylightCycle", "false");
            world.setWorldTime(13000);
            int x = (int) Math.floor(player.posX);
            int y = (int) Math.floor(player.posY);
            int z = (int) Math.floor(player.posZ);
            for (int dx = -2; dx <= 3; dx++) for (int dz = -2; dz <= 2; dz++) {
                world.setBlock(x + dx, y - 1, z + dz, Blocks.stone);
            }
            this.serverMaid = new EntityMaid(world);
            this.serverMaid.setPosition(player.posX + 1, player.posY, player.posZ);
            this.serverMaid.setMaidOwner(player);
            this.serverMaid.setSitting(true);
            this.serverMaid.setPickupEnabled(false);
            serverMaid.setSchedule(MaidSchedule.NIGHT);
            serverMaid.setHomeMode(true);
            serverMaid.getBrain()
                .eraseMemory(MaidBrain.HOME_SCHEDULE_WALK);
            require(world.spawnEntityInWorld(this.serverMaid), "spawn GUI event maid");
            this.entityId = this.serverMaid.getEntityId();
        } catch (Throwable failure) {
            fail(failure);
        }
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++this.ticks;
            mc.gameSettings.guiScale = 1;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            if (this.ticks == 40) {
                mc.launchIntegratedServer(
                    "MaidGuiEvents-" + System.currentTimeMillis(),
                    "Maid GUI event acceptance",
                    new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            }
            require(this.ticks < 9000, "GUI event smoke timeout");
            if (mc.theWorld == null || mc.thePlayer == null || this.entityId < 0) return;
            if (!(mc.theWorld.getEntityByID(this.entityId) instanceof EntityMaid maid)) return;
            if (this.stage == WAIT_TASK_BOOK) {
                require(mc.currentScreen instanceof GuiBook, "task book side tab opens the built-in guide");
                this.secondGuiRenderBaseline = this.renderEvents;
                this.attackConfigGui = new GuiMaidAttackConfig(mc.thePlayer.inventory, maid);
                mc.displayGuiScreen(this.attackConfigGui);
                require(mc.currentScreen == this.attackConfigGui, "open attack task configuration GUI");
                this.stage = CHECK_ATTACK_CONFIG_FOCUS;
                return;
            }
            if (this.stage == CHECK_ATTACK_CONFIG_FOCUS) {
                require(mc.currentScreen == this.attackConfigGui, "attack config GUI remains open");
                GuiTextField input = attackConfigInput(this.attackConfigGui);
                require(input != null, "attack config input field is initialized");
                input.setFocused(true);
                pressKey(this.attackConfigGui, Keyboard.KEY_RETURN, '\n');
                require(input.isFocused(), "Enter remains handled by the focused attack config input");
                require(
                    this.attackConfigGui.getKeyboardFocusedButton() == null,
                    "Enter in the text field does not activate an unrelated GUI button");
                pressKey(this.attackConfigGui, Keyboard.KEY_TAB, '\t');
                require(!input.isFocused(), "Tab moves focus out of the attack config input");
                require(
                    this.attackConfigGui.getKeyboardFocusedButton() != null,
                    "Tab moves focus from the input field to a GUI button");
                this.gui = createGui(mc, maid);
                mc.displayGuiScreen(this.gui);
                require(mc.currentScreen == this.gui, "reopen maid GUI after task guide and input focus check");
                this.stage = CLICK_GLOBAL_CONFIG;
                return;
            }
            if (this.stage == WAIT_GLOBAL_CONFIG) {
                require(mc.currentScreen instanceof ClothConfigScreen, "global config side tab opens config screen");
                finish(mc);
                return;
            }
            if (this.stage == CHECK_TASK_BOOK_FOCUS) {
                // Catch-up ticks can run without drawing the newly focused button.
                if (this.ticks < this.focusOutlineCheckAfter || this.renderEvents <= this.focusOutlineRenderBaseline)
                    return;
                require(mc.currentScreen == this.gui, "maid GUI remains open with task book focused");
                MaidSideTabButton taskBook = findSideTab(this.gui, this.firstInitLeft + 251, this.firstInitTop + 37);
                require(
                    this.gui.getKeyboardFocusedButton() == taskBook,
                    "task book remains keyboard-focused for the visible focus check");
                checkFocusOutline(mc, taskBook);
                pressKey(this.gui, Keyboard.KEY_RETURN, '\n');
                this.stage = WAIT_TASK_BOOK;
                return;
            }
            if (this.gui == null) {
                if (maid.getSchedule() != MaidSchedule.NIGHT || !maid.isHomeMode()) return;
                this.gui = createGui(mc, maid);
                mc.displayGuiScreen(this.gui);
                require(mc.currentScreen == this.gui, "open native maid GUI");
                return;
            }
            require(mc.currentScreen == this.gui, "GUI event screen remains open");
            if (this.stage == CLICK_EXTENSION_BUTTON) {
                if (this.renderEvents < 4 || this.tooltipEvents < 4) return;
                if (scheduleAck < 2) {
                    if (scheduleClicks == scheduleAck) {
                        for (GuiButton button : buttonList(gui)) {
                            if (button instanceof ScheduleButton) {
                                clickButton(gui, button, mc.displayWidth);
                                scheduleClicks++;
                                return;
                            }
                        }
                        throw new AssertionError("missing schedule button");
                    }
                    return;
                }
                require(maid.getSchedule() == MaidSchedule.DAY && scheduleClicks == 2, "GUI schedule cycle");
                require(this.initEvents == 1, "one Init event per first GUI open");
                require(this.eventOrder == 3, "Init, Render and Tooltip order");
                require(this.firstInitLeft >= 0, "Init left coordinate");
                require(this.firstInitTop > 0, "Init top coordinate");
                require(this.mapButtonSeen, "injected button remains in event map");
                require(this.buttonListSeen, "injected button enters GuiScreen button list");
                saveScreenshot(mc);
                checkSideTabs(mc, this.gui);
                require(buttonIdsUnique(this.gui), "first GUI button IDs are unique");
                clickButton(this.gui, this.injectedButton, mc.displayWidth);
                this.stage = CLICK_TASK_BOOK;
                return;
            }
            if (this.stage == CLICK_TASK_BOOK) {
                require(this.buttonClicks == 1, "injected button click callback runs exactly once");
                MaidSideTabButton taskBook = findSideTab(this.gui, this.firstInitLeft + 251, this.firstInitTop + 37);
                focusButton(this.gui, taskBook);
                require(this.gui.getKeyboardFocusedButton() == taskBook, "Tab traversal focuses task book side tab");
                this.focusOutlineCheckAfter = this.ticks + 5;
                this.focusOutlineRenderBaseline = this.renderEvents;
                this.stage = CHECK_TASK_BOOK_FOCUS;
                return;
            }
            if (this.stage == CLICK_GLOBAL_CONFIG) {
                if (this.initEvents < 2 || this.renderEvents < this.secondGuiRenderBaseline + 4
                    || this.tooltipEvents < this.secondGuiRenderBaseline + 4) return;
                require(this.eventOrder == 3, "second GUI event order");
                checkSideTabs(mc, this.gui);
                require(buttonIdsUnique(this.gui), "second GUI button IDs are unique");
                MaidSideTabButton globalConfig = findSideTab(
                    this.gui,
                    this.firstInitLeft + 251,
                    this.firstInitTop + 62);
                focusButton(this.gui, globalConfig);
                require(
                    this.gui.getKeyboardFocusedButton() == globalConfig,
                    "Tab traversal focuses global config side tab");
                pressKey(this.gui, Keyboard.KEY_SPACE, ' ');
                this.stage = WAIT_GLOBAL_CONFIG;
                return;
            }
            throw new AssertionError("unexpected GUI event smoke stage " + this.stage);
        } catch (Throwable failure) {
            fail(failure);
        }
    }

    private GuiMaid createGui(Minecraft mc, EntityMaid maid) {
        return new GuiMaid(mc.thePlayer.inventory, maid) {

            @Override
            protected void renderAdditionTooltip(int mouseX, int mouseY) {
                super.renderAdditionTooltip(mouseX, mouseY);
                MaidGuiEventSmoke.this.additionTooltipRendered = true;
            }
        };
    }

    private void checkSideTabs(Minecraft mc, GuiMaid gui) throws Exception {
        MaidSideTabButton taskBook = findSideTab(gui, this.firstInitLeft + 251, this.firstInitTop + 37);
        MaidSideTabButton globalConfig = findSideTab(gui, this.firstInitLeft + 251, this.firstInitTop + 62);
        require(taskBook.width == 26 && taskBook.height == 24, "task book side tab dimensions");
        require(globalConfig.width == 26 && globalConfig.height == 24, "global config side tab dimensions");
        require(taskBook.visible && globalConfig.visible, "side tabs remain present at narrow widths");
        require(
            taskBook.getTooltip()
                .equals(
                    List.of(
                        StatCollector.translateToLocal("gui.touhou_little_maid.button.task_book"),
                        StatCollector.translateToLocal("gui.touhou_little_maid.button.task_book.desc"))),
            "task book title and description tooltip");
        require(
            globalConfig.getTooltip()
                .equals(
                    List.of(
                        StatCollector.translateToLocal("gui.touhou_little_maid.button.global_config"),
                        StatCollector.translateToLocal("gui.touhou_little_maid.button.global_config.desc"))),
            "global config title and description tooltip");
        checkTexturePixels(mc, gui.width, this.firstInitLeft, this.firstInitTop);
    }

    private static MaidSideTabButton findSideTab(GuiMaid gui, int expectedX, int expectedY) {
        for (GuiButton button : buttonList(gui)) {
            if (button instanceof MaidSideTabButton sideTab && button.xPosition == expectedX
                && button.yPosition == expectedY) {
                return sideTab;
            }
        }
        throw new AssertionError("missing visible side tab at " + expectedX + "," + expectedY);
    }

    private static void focusButton(GuiMaid gui, GuiButton target) throws Exception {
        int attempts = buttonList(gui).size() + 1;
        for (int attempt = 0; attempt < attempts; attempt++) {
            pressKey(gui, Keyboard.KEY_TAB, '\t');
            if (gui.getKeyboardFocusedButton() == target) {
                return;
            }
        }
        throw new AssertionError("Tab traversal did not reach button " + target.id);
    }

    private static void pressKey(GuiMaid gui, int keyCode, char character) throws Exception {
        pressKey((AbstractMaidContainerGui) gui, keyCode, character);
    }

    private static void pressKey(AbstractMaidContainerGui gui, int keyCode, char character) throws Exception {
        java.lang.reflect.Method keyTyped = null;
        for (Class<?> type = gui.getClass(); type != null; type = type.getSuperclass()) {
            try {
                keyTyped = type.getDeclaredMethod("keyTyped", char.class, int.class);
                break;
            } catch (NoSuchMethodException ignored) {}
        }
        require(keyTyped != null, "find GUI keyTyped handler");
        keyTyped.setAccessible(true);
        keyTyped.invoke(gui, character, keyCode);
    }

    private static GuiTextField attackConfigInput(GuiMaidAttackConfig gui) throws Exception {
        Field field = GuiMaidAttackConfig.class.getDeclaredField("input");
        field.setAccessible(true);
        return (GuiTextField) field.get(gui);
    }

    private static void clickButton(GuiScreen screen, GuiButton button, int screenWidth) throws Exception {
        require(button != null && button.visible && button.enabled, "clickable GUI button is present");
        int mouseX = Math.min(button.xPosition + button.width / 2, screenWidth - 1);
        int mouseY = button.yPosition + button.height / 2;
        require(
            mouseX >= button.xPosition && mouseX < button.xPosition + button.width,
            "button has visible click area");
        var click = GuiScreen.class.getDeclaredMethod("mouseClicked", int.class, int.class, int.class);
        click.setAccessible(true);
        click.invoke(screen, mouseX, mouseY, 0);
    }

    private static void saveScreenshot(Minecraft mc) throws Exception {
        saveScreenshot(mc, "maid-gui-events.png");
    }

    private static void checkFocusOutline(Minecraft mc, GuiButton button) throws Exception {
        String filename = "maid-gui-keyboard-focus.png";
        saveScreenshot(mc, filename);
        Path screenshotPath = mc.mcDataDir.toPath()
            .resolve("screenshots")
            .resolve(filename);
        require(Files.isRegularFile(screenshotPath), "keyboard focus screenshot exists");
        BufferedImage screenshot = ImageIO.read(screenshotPath.toFile());
        int x = button.xPosition + button.width / 2;
        int y = Math.max(0, button.yPosition - 2);
        int focus = screenshot.getRGB(x, y);
        int below = screenshot.getRGB(x, Math.min(screenshot.getHeight() - 1, y + 1));
        int red = focus >> 16 & 255;
        int green = focus >> 8 & 255;
        int blue = focus & 255;
        require(
            red > 70 && green > 60 && blue * 2 < green && red - (below >> 16 & 255) > 40,
            "keyboard focus outline is visible in the framebuffer (focus pixel 0x" + Integer.toHexString(focus)
                + ", below pixel 0x"
                + Integer.toHexString(below)
                + ")");
    }

    private static void saveScreenshot(Minecraft mc, String filename) throws Exception {
        Path screenshot = mc.mcDataDir.toPath()
            .resolve("screenshots")
            .resolve(filename);
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, filename, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        require(Files.isRegularFile(screenshot), "GUI event screenshot exists");
    }

    private static void checkTexturePixels(Minecraft mc, int screenWidth, int left, int top) throws Exception {
        if (screenWidth <= left + 256) {
            return;
        }
        Path screenshotPath = mc.mcDataDir.toPath()
            .resolve("screenshots")
            .resolve("maid-gui-events.png");
        BufferedImage screenshot = ImageIO.read(screenshotPath.toFile());
        BufferedImage sideTexture = readTexture("/assets/touhou_little_maid/textures/gui/maid_gui_side.png");
        BufferedImage mainTexture = readTexture("/assets/touhou_little_maid/textures/gui/maid_gui_main.png");
        require(
            hasOpaqueTexturePixel(screenshot, sideTexture, 235, 107, left + 256, top + 37, 21, 50, screenWidth),
            "side panel texture is visible in the framebuffer");
        require(
            hasOpaqueTexturePixel(screenshot, sideTexture, 193, 111, left + 257, top + 41, 16, 16, screenWidth),
            "task book tab icon texture is visible in the framebuffer");
        require(
            hasOpaqueTexturePixel(screenshot, sideTexture, 193, 136, left + 257, top + 66, 16, 16, screenWidth),
            "global config tab icon texture is visible in the framebuffer");
        require(mainTexture.getWidth() == 256 && sideTexture.getWidth() == 256, "GUI atlases are 256 pixels wide");
    }

    private static BufferedImage readTexture(String resourcePath) throws Exception {
        try (InputStream stream = MaidGuiEventSmoke.class.getResourceAsStream(resourcePath)) {
            require(stream != null, "GUI texture resource " + resourcePath);
            BufferedImage image = ImageIO.read(stream);
            require(image != null, "decode GUI texture resource " + resourcePath);
            return image;
        }
    }

    private static boolean hasOpaqueTexturePixel(BufferedImage screenshot, BufferedImage texture, int u, int v, int x,
        int y, int width, int height, int screenWidth) {
        int visibleWidth = Math.min(width, screenWidth - x);
        for (int dy = 0; dy < height; dy++) {
            for (int dx = 0; dx < visibleWidth; dx++) {
                int source = texture.getRGB(u + dx, v + dy);
                if ((source >>> 24) < 250) continue;
                int actual = screenshot.getRGB(x + dx, y + dy);
                if (closeColor(source, actual)) return true;
            }
        }
        return false;
    }

    private static boolean closeColor(int first, int second) {
        return Math.abs(((first >> 16) & 255) - ((second >> 16) & 255)) <= 2
            && Math.abs(((first >> 8) & 255) - ((second >> 8) & 255)) <= 2
            && Math.abs((first & 255) - (second & 255)) <= 2;
    }

    private void finish(Minecraft mc) throws Exception {
        Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
        System.out.println(
            "MAID_GUI_EVENTS_PASS init=" + this.initEvents
                + " render="
                + this.renderEvents
                + " tooltip="
                + this.tooltipEvents
                + " button="
                + this.injectedButton.id
                + " sideTabs=2");
        this.done = true;
        mc.shutdown();
    }

    @SubscribeEvent
    public void init(MaidContainerGuiEvent.Init event) {
        if (!(event.getGui() instanceof GuiMaid)) return;
        this.initEvents++;
        this.eventOrder = Math.max(this.eventOrder, 1);
        this.firstInitLeft = event.getLeftPos();
        this.firstInitTop = event.getTopPos();
        this.injectedButton = new GuiButton(29001, event.getLeftPos() + 218, event.getTopPos() + 225, 28, 16, "EXT");
        event.addButton(BUTTON_NAME, this.injectedButton, () -> this.buttonClicks++);
        require(this.injectedButton.id != 29001, "extension button ID is allocated by the GUI");
        this.mapButtonSeen = event.hasButton(BUTTON_NAME);
        require(
            event.getGui()
                .getEventAddButtons() == this.gui.getEventAddButtons(),
            "Init shares live button map");
    }

    @SubscribeEvent
    public void render(MaidContainerGuiEvent.Render event) {
        if (!(event.getGui() instanceof GuiMaid)) return;
        this.renderEvents++;
        require(this.eventOrder >= 1, "Render follows Init");
        this.eventOrder = Math.max(this.eventOrder, 2);
        this.mapButtonSeen |= event.hasButton(BUTTON_NAME) && event.getButton(BUTTON_NAME) == this.injectedButton;
        require(
            event.getGui()
                .getEventAddButtons() == this.gui.getEventAddButtons(),
            "Render shares live button map");
    }

    @SubscribeEvent
    public void tooltip(MaidContainerGuiEvent.Tooltip event) {
        if (!(event.getGui() instanceof GuiMaid)) return;
        require(this.additionTooltipRendered, "Tooltip follows subtype tooltip hook");
        this.tooltipEvents++;
        require(this.eventOrder >= 2, "Tooltip follows Render");
        this.eventOrder = Math.max(this.eventOrder, 3);
        this.mapButtonSeen |= event.hasButton(BUTTON_NAME);
        this.buttonListSeen |= buttonListContains(event.getGui(), this.injectedButton);
        require(
            event.getGui()
                .getEventAddButtons() == this.gui.getEventAddButtons(),
            "Tooltip shares live button map");
    }

    @SuppressWarnings("unchecked")
    private static List<GuiButton> buttonList(AbstractMaidContainerGui gui) {
        try {
            Field field = GuiScreen.class.getDeclaredField("buttonList");
            field.setAccessible(true);
            return (List<GuiButton>) field.get(gui);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("read 1.7.10 GuiScreen button list", failure);
        }
    }

    private static boolean buttonListContains(AbstractMaidContainerGui gui, GuiButton target) {
        return target != null && buttonList(gui).contains(target);
    }

    private static boolean buttonIdsUnique(AbstractMaidContainerGui gui) {
        List<GuiButton> buttons = buttonList(gui);
        return buttons.stream()
            .map(button -> button.id)
            .distinct()
            .count() == buttons.size();
    }

    private void fail(Throwable failure) {
        failure.printStackTrace();
        this.done = true;
        Minecraft.getMinecraft()
            .shutdown();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
