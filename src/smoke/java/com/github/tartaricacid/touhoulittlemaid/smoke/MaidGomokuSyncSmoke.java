package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.Language;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.util.StringUtils;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.MaidGomokuAI;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.AbstractMaidContainerGui;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.network.MaidStatusMessage;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Real integrated-server container packets, live record updates and localized tooltips. */
@SideOnly(Side.CLIENT)
public final class MaidGomokuSyncSmoke {

    private volatile int entityId = -1;
    private volatile int requestedWins;
    private volatile int requestedOpen;
    private volatile Throwable serverFailure;
    private volatile boolean done;
    private EntityMaid serverMaid;
    private int opened;
    private int ticks;
    private int stage;
    private int stageTick;
    private Language originalLanguage;
    private String screenshot;
    private int renderedFrames;

    static void install() {
        FMLCommonHandler.instance()
            .bus()
            .register(new MaidGomokuSyncSmoke());
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            EntityPlayer owner = (EntityPlayer) world.playerEntities.get(0);
            if (serverMaid == null) {
                world.getGameRules()
                    .setOrCreateGameRule("doMobSpawning", "false");
                world.getGameRules()
                    .setOrCreateGameRule("doDaylightCycle", "false");
                world.setWorldTime(1000);
                int x = (int) Math.floor(owner.posX);
                int y = (int) Math.floor(owner.posY);
                int z = (int) Math.floor(owner.posZ);
                for (int dx = -2; dx <= 3; dx++) for (int dz = -2; dz <= 2; dz++) {
                    world.setBlock(x + dx, y - 1, z + dz, Blocks.stone);
                }
                serverMaid = new EntityMaid(world);
                serverMaid.setPosition(owner.posX + 1, owner.posY, owner.posZ);
                serverMaid.setMaidOwner(owner);
                serverMaid.setSitting(true);
                serverMaid.setPickupEnabled(false);
                serverMaid.setCustomNameTag("Gomoku sync");
                require(world.spawnEntityInWorld(serverMaid), "spawn authoritative maid");
                entityId = serverMaid.getEntityId();
            }
            while (serverMaid.getGomokuWinCount() < requestedWins) serverMaid.addGomokuWinCount();
            if (opened < requestedOpen) {
                owner.openGui(TouhouLittleMaid.INSTANCE, MaidGuiHandler.MAIN, world, entityId, 0, 0);
                opened = requestedOpen;
            }
        } catch (Throwable failure) {
            serverFailure = failure;
        }
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++ticks;
            mc.gameSettings.guiScale = 1;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            mc.gameSettings.renderDistanceChunks = 3;
            if (ticks == 40) mc.launchIntegratedServer(
                "MaidGomokuSync-" + System.currentTimeMillis(),
                "Maid Gomoku sync",
                new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT));
            if (serverFailure != null) throw new AssertionError("server fixture", serverFailure);
            require(ticks < 6000, "global timeout");
            if (mc.theWorld == null || mc.thePlayer == null
                || entityId < 0
                || !(mc.theWorld.getEntityByID(entityId) instanceof EntityMaid maid)) return;
            if (stage > 0) require(ticks - stageTick < 600, "stage timeout " + stage);
            switch (stage) {
                case 0 -> {
                    originalLanguage = mc.getLanguageManager()
                        .getCurrentLanguage();
                    setLanguage(mc, new Language("en_US", "", "", false));
                    requestedOpen = 1;
                    next(1);
                }
                case 1 -> {
                    if (!hasRecord(mc, 0)) return;
                    checkTooltip(mc, 0);
                    requestedWins = 9;
                    next(2);
                }
                case 2 -> {
                    if (!hasRecord(mc, 9)) return;
                    require(
                        maid.getGomokuWinCount() == 0,
                        "record came from the container, not a modified client entity");
                    checkTooltip(mc, 9);
                    screenshot = "01-gomoku-network-en.png";
                    next(3);
                }
                case 3 -> {
                    if (screenshot != null) return;
                    setLanguage(mc, new Language("zh_CN", "", "", false));
                    checkTooltip(mc, 9);
                    requestedWins = 10;
                    next(4);
                }
                case 4 -> {
                    if (!hasRecord(mc, 10)) return;
                    checkTooltip(mc, 10);
                    screenshot = "02-gomoku-network-zh.png";
                    next(5);
                }
                case 5 -> {
                    if (screenshot != null) return;
                    mc.thePlayer.closeScreen();
                    next(6);
                }
                case 6 -> {
                    if (ticks - stageTick < 12 || mc.currentScreen != null) return;
                    requestedOpen = 2;
                    next(7);
                }
                case 7 -> {
                    if (!hasRecord(mc, 10)) return;
                    checkTooltip(mc, 10);
                    setLanguage(mc, originalLanguage);
                    Files.writeString(
                        mc.mcDataDir.toPath()
                            .resolve("result.txt"),
                        "PASS",
                        StandardCharsets.UTF_8);
                    System.out.println("MAID_GOMOKU_SYNC_PASS records=0,9,10 languages=2 reopen=true screenshots=2");
                    done = true;
                    mc.shutdown();
                }
                default -> throw new AssertionError("unknown stage");
            }
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    private static boolean hasRecord(Minecraft mc, int expected) throws ReflectiveOperationException {
        if (!(mc.currentScreen instanceof GuiMaid gui) || gui.inventorySlots.windowId <= 0) return false;
        Field field = AbstractMaidContainerGui.class.getDeclaredField("status");
        field.setAccessible(true);
        MaidStatusMessage status = (MaidStatusMessage) field.get(gui);
        return status != null && status.getGomokuWinCount() == expected;
    }

    @SuppressWarnings("unchecked")
    private static void checkTooltip(Minecraft mc, int wins) throws ReflectiveOperationException {
        Method method = AbstractMaidContainerGui.class.getDeclaredMethod("maidInfoTooltip");
        method.setAccessible(true);
        List<String> lines = (List<String>) method.invoke(mc.currentScreen);
        String actual = StringUtils.stripControlCodes(lines.get(lines.size() - 1));
        String expected = ModBlocks.GOMOKU.getLocalizedName() + ": "
            + StatCollector.translateToLocalFormatted(
                "tooltips.touhou_little_maid.info.game_skill.gomoku",
                wins,
                MaidGomokuAI.getRank(wins));
        require(actual.endsWith(expected) && !actual.contains("%d"), "authoritative tooltip: " + actual);
        System.out.println("MAID_GOMOKU_SYNC_TOOLTIP_PASS wins=" + wins + " text=" + actual);
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || screenshot == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            if (!(mc.currentScreen instanceof GuiMaid gui) || ++renderedFrames < 2) return;
            Field left = GuiContainer.class.getDeclaredField("guiLeft");
            Field top = GuiContainer.class.getDeclaredField("guiTop");
            left.setAccessible(true);
            top.setAccessible(true);
            gui.drawScreen(left.getInt(gui) + 10, top.getInt(gui) + 16, 0);
            ScreenShotHelper
                .saveScreenshot(mc.mcDataDir, screenshot, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            require(
                Files.isRegularFile(
                    mc.mcDataDir.toPath()
                        .resolve("screenshots")
                        .resolve(screenshot)),
                "rendered tooltip screenshot");
            screenshot = null;
            renderedFrames = 0;
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    private static void setLanguage(Minecraft mc, Language language) {
        mc.getLanguageManager()
            .setCurrentLanguage(language);
        mc.getLanguageManager()
            .onResourceManagerReload(mc.getResourceManager());
        mc.fontRenderer.setUnicodeFlag(
            mc.getLanguageManager()
                .isCurrentLocaleUnicode() || mc.gameSettings.forceUnicodeFont);
    }

    private void next(int next) {
        stage = next;
        stageTick = ticks;
    }

    private void fail(Minecraft mc, Throwable failure) {
        failure.printStackTrace();
        System.out.println("MAID_GOMOKU_SYNC_FAIL stage=" + stage);
        done = true;
        mc.shutdown();
    }

    private static void require(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }
}
