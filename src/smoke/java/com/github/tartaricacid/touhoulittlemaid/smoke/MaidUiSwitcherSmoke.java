package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.input.Keyboard;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.client.gui.GuiModelSwitcher;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidSkin;
import com.github.tartaricacid.touhoulittlemaid.network.ModelSwitcherMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher.Preset;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLEmbeddedChannel;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;

/** MIT. UI-05 native block entry, complete drafts, close ordering and server validation regression. */
@SideOnly(Side.CLIENT)
public final class MaidUiSwitcherSmoke {

    private static final AtomicInteger CHECKS = new AtomicInteger();
    private static final String DEFAULT_MODEL = "touhou_little_maid:hakurei_reimu";
    private static final Preset INITIAL = new Preset("winefox", "Initial", 0);
    private final AtomicInteger sent = new AtomicInteger();
    private volatile Snapshot snapshot;
    private volatile Throwable serverFailure;
    private volatile int command;
    private volatile int completedCommand;
    private volatile boolean done;
    private TileEntityModelSwitcher serverTile;
    private EntityMaid serverMaid;
    private int ticks;
    private int phase;
    private int phaseTick;
    private int noSubmitBaseline;
    private long conflictRevision;
    private GuiModelSwitcher editor;
    private String selectedModel;
    private GuiScreen screenshotScreen;
    private String screenshotName;
    private int screenshotFrames;

    static void install() {
        MaidUiSwitcherSmoke fixture = new MaidUiSwitcherSmoke();
        try {
            fixture.countPackets();
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("switcher packet observer", failure);
        }
        FMLCommonHandler.instance()
            .bus()
            .register(fixture);
    }

    private void countPackets() throws ReflectiveOperationException {
        Field field = SimpleNetworkWrapper.class.getDeclaredField("channels");
        field.setAccessible(true);
        Map<?, ?> channels = (Map<?, ?>) field.get(CommonProxy.NETWORK);
        FMLEmbeddedChannel client = (FMLEmbeddedChannel) channels.get(Side.CLIENT);
        client.pipeline()
            .addLast("ui-switcher-out", new ChannelOutboundHandlerAdapter() {

                @Override
                public void write(ChannelHandlerContext context, Object message, ChannelPromise promise)
                    throws Exception {
                    if (message instanceof ModelSwitcherMessage) sent.incrementAndGet();
                    super.write(context, message, promise);
                }
            });
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            EntityPlayerMP owner = (EntityPlayerMP) world.playerEntities.get(0);
            if (serverTile == null) {
                world.getGameRules()
                    .setOrCreateGameRule("doMobSpawning", "false");
                world.getGameRules()
                    .setOrCreateGameRule("doDaylightCycle", "false");
                world.setWorldTime(1000);
                int x = (int) Math.floor(owner.posX) + 2;
                int y = (int) Math.floor(owner.posY);
                int z = (int) Math.floor(owner.posZ) + 2;
                world.setBlock(x, y - 1, z, Blocks.stone);
                world.setBlock(x, y, z, ModBlocks.MODEL_SWITCHER);
                serverTile = (TileEntityModelSwitcher) world.getTileEntity(x, y, z);
                serverTile.setOwner(
                    owner.getUniqueID()
                        .toString());
                serverTile.setUuid(UUID.randomUUID());
                serverTile.savePreset(0, INITIAL);
                owner.inventory.currentItem = 0;
                owner.inventory.setInventorySlotContents(0, null);
                owner.inventoryContainer.detectAndSendChanges();
                require(serverTile.findMaid() == null, "initial binding is genuinely unloaded");
            }
            if (command != completedCommand) {
                switch (command) {
                    case 1, 3 -> serverTile.refresh();
                    case 2 -> {
                        serverMaid = new EntityMaid(world);
                        serverMaid.setPosition(owner.posX + 1, owner.posY, owner.posZ);
                        serverMaid.setMaidOwner(owner);
                        serverMaid.setSitting(true);
                        serverMaid.setPickupEnabled(false);
                        serverMaid.setSkinId("winefox_blue");
                        serverMaid.setCustomNameTag("Captured");
                        serverMaid.rotationYaw = 90;
                        require(world.spawnEntityInWorld(serverMaid), "spawn capture fixture");
                        serverTile.setUuid(serverMaid.getUniqueID());
                    }
                    case 4 -> serverValidation(world, owner);
                    case 5 -> serverTile.savePreset(0, new Preset("winefox", "Concurrent edit", 0));
                    case 6 -> {
                        List<Preset> visual = new ArrayList<>();
                        for (int i = 0; i < 7; i++) visual
                            .add(new Preset(i % 2 == 0 ? "winefox" : "winefox_blue", "Preview " + (i + 1), i % 4));
                        require(serverTile.replacePresets(visual, 6), "prepare seven visual presets");
                    }
                    default -> throw new AssertionError("unknown server command " + command);
                }
                completedCommand = command;
            }
            snapshot = new Snapshot(
                serverTile.xCoord,
                serverTile.yCoord,
                serverTile.zCoord,
                List.copyOf(serverTile.getPresets()),
                serverTile.getIndex(),
                serverTile.getEditSessionId(),
                serverTile.getUuid(),
                serverMaid == null ? -1 : serverMaid.getEntityId(),
                serverMaid == null ? "" : serverMaid.getSkinId(),
                serverMaid == null ? "" : serverMaid.getCustomNameTag(),
                owner.openContainer == owner.inventoryContainer);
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
                "MaidUiSwitcher-" + System.currentTimeMillis(),
                "Maid UI switcher",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (serverFailure != null) throw new AssertionError("integrated switcher fixture", serverFailure);
            require(ticks < 14000, "switcher global timeout");
            Snapshot current = snapshot;
            if (mc.theWorld == null || mc.thePlayer == null || current == null) return;
            require(phase == 0 || ticks - phaseTick < 800, "switcher phase timeout " + phase);
            switch (phase) {
                case 0 -> {
                    if (!replicaReady(mc) || mc.currentScreen != null) return;
                    openBlock(mc);
                    next(1);
                }
                case 1 -> {
                    if (!(mc.currentScreen instanceof GuiModelSwitcher gui) || !button(gui, 8).enabled) return;
                    editor = gui;
                    require(drafts(editor).equals(List.of(INITIAL)), "initial list came from synchronized settings");
                    field(editor, "model").setText("winefox_blue");
                    field(editor, "name").setText("First draft");
                    click(mc, 6);
                    click(mc, 8);
                    require(
                        field(editor, "model").getText()
                            .equals(DEFAULT_MODEL)
                            && field(editor, "name").getText()
                                .isEmpty()
                            && (int) get(editor, "facing") == 2,
                        "unloaded-maid Add creates the upstream empty north-facing default");
                    field(editor, "name").setText("Second draft");
                    click(mc, 4);
                    require(
                        field(editor, "name").getText()
                            .equals("First draft")
                            && field(editor, "model").getText()
                                .equals("winefox_blue")
                            && (int) get(editor, "facing") == 1,
                        "previous preserves first complete draft");
                    click(mc, 5);
                    require(
                        field(editor, "name").getText()
                            .equals("Second draft"),
                        "next preserves second draft");
                    resize(mc, 2);
                    require(
                        field(editor, "name").getText()
                            .equals("Second draft"),
                        "resize preserves current draft");
                    resize(mc, 1);
                    noSubmitBaseline = sent.get();
                    click(mc, 7);
                    require(mc.currentScreen instanceof GuiMaidSkin, "native model browser opens from editor");
                    next(2);
                }
                case 2 -> {
                    if (ticks - phaseTick < 6) return;
                    require(
                        sent.get() == noSubmitBaseline && current.presets.equals(List.of(INITIAL)),
                        "opening browser does not send or submit partial drafts");
                    key(mc.currentScreen, '\0', Keyboard.KEY_ESCAPE);
                    require(
                        mc.currentScreen == editor && field(editor, "name").getText()
                            .equals("Second draft"),
                        "model browser ESC restores the same editor draft");
                    click(mc, 7);
                    GuiMaidSkin browser = (GuiMaidSkin) mc.currentScreen;
                    List<MaidModelEntry> visible = visibleModels(browser);
                    int index = 0;
                    while (index < visible.size() && visible.get(index)
                        .easterEgg()) ++index;
                    require(index < visible.size(), "browser has a selectable production model");
                    selectedModel = visible.get(index)
                        .id();
                    click(mc, 200 + index);
                    require(
                        mc.currentScreen == editor && field(editor, "model").getText()
                            .equals(selectedModel)
                            && field(editor, "name").getText()
                                .equals("Second draft")
                            && (int) get(editor, "facing") == 2,
                        "model selection preserves name and facing");
                    require(
                        sent.get() == noSubmitBaseline,
                        "cancel and choose callbacks do not send premature snapshots");
                    command = 1;
                    next(3);
                }
                case 3 -> {
                    if (completedCommand < 1 || ticks - phaseTick < 10) return;
                    require(current.presets.equals(List.of(INITIAL)), "drafts have not been saved prematurely");
                    require(
                        field(editor, "name").getText()
                            .equals("Second draft")
                            && field(editor, "model").getText()
                                .equals(selectedModel),
                        "repeated S35 settings do not overwrite local drafts");
                    screenshot(mc, "01-switcher-unsaved-drafts.png");
                    next(4);
                }
                case 4 -> {
                    if (screenshotScreen != null) return;
                    // Exercise the native close packet BEFORE onGuiClosed, not just our explicit key branch.
                    mc.thePlayer.closeScreen();
                    next(5);
                }
                case 5 -> {
                    if (!closed(mc) || current.presets.size() != 2
                        || !current.presets.get(1)
                            .name()
                            .equals("Second draft")
                        || !clientTile(mc).getPresets()
                            .equals(current.presets))
                        return;
                    require(
                        current.presets.get(0)
                            .equals(new Preset("winefox_blue", "First draft", 1))
                            && current.presets.get(1)
                                .equals(new Preset(selectedModel, "Second draft", 2)),
                        "native close saves the whole draft after container close ordering");
                    System.out.println("MAID_UI_SWITCHER_CLOSE_ORDER_PASS presets=2");
                    openBlock(mc);
                    next(6);
                }
                case 6 -> {
                    if (!(mc.currentScreen instanceof GuiModelSwitcher gui) || !button(gui, 8).enabled) return;
                    editor = gui;
                    require(
                        field(editor, "name").getText()
                            .equals("Second draft"),
                        "reopen loads selected saved draft");
                    field(editor, "name").setText("Saved explicitly");
                    click(mc, 0);
                    next(7);
                }
                case 7 -> {
                    if (!current.presets.get(1)
                        .name()
                        .equals("Saved explicitly")
                        || !clientTile(mc).getPresets()
                            .equals(current.presets))
                        return;
                    field(editor, "name").setText("Offline apply");
                    click(mc, 3);
                    next(8);
                }
                case 8 -> {
                    if (completedCommand < 2) {
                        if (current.presets.get(1)
                            .name()
                            .equals("Offline apply")) command = 2;
                        return;
                    }
                    if (completedCommand < 2 || current.maidId < 0
                        || !(mc.theWorld.getEntityByID(current.maidId) instanceof EntityMaid maid)
                        || !maid.getUniqueID()
                            .equals(current.boundUuid)
                        || !maid.getSkinId()
                            .equals("winefox_blue")
                        || !maid.getCustomNameTag()
                            .equals("Captured")
                        || clientTile(mc).findMaid() != maid) return;
                    require(
                        current.presets.get(1)
                            .name()
                            .equals("Offline apply"),
                        "apply persists drafts without loaded maid");
                    editor.updateScreen();
                    click(mc, 1);
                    require(
                        drafts(editor).size() == 3 && field(editor, "name").getText()
                            .equals("Captured")
                            && field(editor, "model").getText()
                                .equals("winefox_blue"),
                        "capture resolves the actually synchronized maid UUID");
                    field(editor, "name").setText("Applied draft");
                    field(editor, "model").setText("winefox_matured");
                    click(mc, 3);
                    next(9);
                }
                case 9 -> {
                    if (current.presets.size() != 3 || !current.maidSkin.equals("winefox_matured")
                        || !current.maidName.equals("Applied draft")) return;
                    require(
                        current.presets.get(2)
                            .name()
                            .equals("Applied draft"),
                        "apply uses the latest complete draft");
                    screenshot(mc, "02-switcher-applied.png");
                    next(10);
                }
                case 10 -> {
                    if (screenshotScreen != null) return;
                    field(editor, "name").setText("Will cancel");
                    noSubmitBaseline = sent.get();
                    click(mc, 9);
                    next(11);
                }
                case 11 -> {
                    if (!closed(mc) || ticks - phaseTick < 8) return;
                    require(
                        sent.get() == noSubmitBaseline && current.presets.size() == 3
                            && current.presets.get(2)
                                .name()
                                .equals("Applied draft"),
                        "explicit Cancel discards edits without submitting");
                    openBlock(mc);
                    next(12);
                }
                case 12 -> {
                    if (!(mc.currentScreen instanceof GuiModelSwitcher gui) || !button(gui, 8).enabled) return;
                    editor = gui;
                    while (drafts(editor).size() < TileEntityModelSwitcher.MAX_PRESETS) click(mc, 8);
                    require(
                        !button(editor, 8).enabled && !button(editor, 1).enabled,
                        "Add and Capture honor 16-item cap");
                    click(mc, 2);
                    require(button(editor, 8).enabled, "delete releases one draft slot");
                    click(mc, 8);
                    noSubmitBaseline = sent.get();
                    click(mc, 9);
                    next(13);
                }
                case 13 -> {
                    if (!closed(mc) || ticks - phaseTick < 8) return;
                    require(
                        sent.get() == noSubmitBaseline && current.presets.size() == 3,
                        "cancel discards unsaved additions and deletions without sending");
                    openBlock(mc);
                    next(14);
                }
                case 14 -> {
                    if (!(mc.currentScreen instanceof GuiModelSwitcher gui) || !button(gui, 8).enabled) return;
                    editor = gui;
                    while (!drafts(editor).isEmpty()) click(mc, 2);
                    require(
                        !button(editor, 2).enabled && !button(editor, 7).enabled && button(editor, 0).enabled,
                        "empty draft list remains saveable without invalid edit actions");
                    click(mc, 0);
                    next(15);
                }
                case 15 -> {
                    if (!current.presets.isEmpty() || !clientTile(mc).getPresets()
                        .isEmpty()) return;
                    click(mc, 8);
                    field(editor, "name").setText("Inventory close");
                    field(editor, "model").setFocused(false);
                    field(editor, "name").setFocused(false);
                    key(editor, '\0', mc.gameSettings.keyBindInventory.getKeyCode());
                    next(16);
                }
                case 16 -> {
                    if (!closed(mc) || current.presets.size() != 1
                        || !current.presets.get(0)
                            .name()
                            .equals("Inventory close"))
                        return;
                    System.out.println("MAID_UI_SWITCHER_DRAFT_APPLY_CANCEL_PASS");
                    openBlock(mc);
                    next(17);
                }
                case 17 -> {
                    if (!(mc.currentScreen instanceof GuiModelSwitcher gui) || !button(gui, 8).enabled) return;
                    editor = gui;
                    field(editor, "name").setText("Stale draft");
                    TileEntityModelSwitcher tile = clientTile(mc);
                    NBTTagCompound changed = new NBTTagCompound();
                    tile.writeToNBT(changed);
                    changed.setString(
                        "edit_session",
                        UUID.randomUUID()
                            .toString());
                    tile.onDataPacket(
                        null,
                        new S35PacketUpdateTileEntity(tile.xCoord, tile.yCoord, tile.zCoord, 1, changed));
                    editor.updateScreen();
                    require(
                        !button(editor, 8).enabled && button(editor, 9).enabled,
                        "stale session disables edits but allows Cancel");
                    noSubmitBaseline = sent.get();
                    key(editor, '\0', Keyboard.KEY_ESCAPE);
                    require(mc.currentScreen == null, "stale session can exit with ESC");
                    command = 3;
                    next(18);
                }
                case 18 -> {
                    if (!closed(mc) || completedCommand < 3 || !replicaReady(mc) || ticks - phaseTick < 8) return;
                    require(
                        sent.get() == noSubmitBaseline && current.presets.get(0)
                            .name()
                            .equals("Inventory close"),
                        "stale exit does not send or submit draft");
                    openBlock(mc);
                    next(19);
                }
                case 19 -> {
                    if (!(mc.currentScreen instanceof GuiModelSwitcher gui) || !button(gui, 8).enabled) return;
                    editor = gui;
                    field(editor, "model").setText("bad model");
                    editor.updateScreen();
                    require(
                        !button(editor, 0).enabled && !button(editor, 3).enabled,
                        "invalid draft disables Save and Apply");
                    key(editor, '\0', Keyboard.KEY_ESCAPE);
                    require(mc.currentScreen == editor, "invalid draft stays available for correction");
                    click(mc, 9);
                    command = 4;
                    next(20);
                }
                case 20 -> {
                    if (!closed(mc) || completedCommand < 4) return;
                    TileEntityModelSwitcher pending = new TileEntityModelSwitcher();
                    pending.setWorldObj(mc.theWorld);
                    pending.xCoord = current.x;
                    pending.yCoord = current.y;
                    pending.zCoord = current.z;
                    require(pending.getEditSessionId() == null, "new client tile has no invented server session");
                    mc.displayGuiScreen(new GuiModelSwitcher(pending));
                    require(
                        !button(mc.currentScreen, 8).enabled && button(mc.currentScreen, 9).enabled,
                        "pending synchronization disables draft creation and allows exit");
                    screenshot(mc, "03-switcher-waiting-for-server.png");
                    next(21);
                }
                case 21 -> {
                    if (screenshotScreen != null) return;
                    key(mc.currentScreen, '\0', Keyboard.KEY_ESCAPE);
                    require(
                        mc.currentScreen == null && !Keyboard.areRepeatEventsEnabled(),
                        "pending ESC closes and clears repeat events");
                    require(sent.get() == 6, "only six explicit or closing production snapshots were sent");
                    openBlock(mc);
                    next(22);
                }
                case 22 -> {
                    if (!(mc.currentScreen instanceof GuiModelSwitcher gui) || !button(gui, 8).enabled) return;
                    editor = gui;
                    field(editor, "name").setText("Keep local conflict draft");
                    conflictRevision = (long) get(editor, "editRevision");
                    command = 5;
                    next(23);
                }
                case 23 -> {
                    if (completedCommand < 5 || !current.presets.get(0)
                        .name()
                        .equals("Concurrent edit")
                        || !clientTile(mc).getPresets()
                            .equals(current.presets))
                        return;
                    editor.updateScreen();
                    require(
                        field(editor, "name").getText()
                            .equals("Keep local conflict draft"),
                        "remote commit preserves the unsaved local draft for review");
                    require(
                        !button(editor, 0).enabled && !button(editor, 3).enabled && button(editor, 10).enabled,
                        "outdated draft cannot save or apply and offers an explicit reload");
                    screenshot(mc, "04-switcher-concurrent-conflict.png");
                    TileEntityModelSwitcher tile = clientTile(mc);
                    CommonProxy.NETWORK.sendToServer(
                        new ModelSwitcherMessage(
                            ModelSwitcherMessage.APPLY_DRAFT,
                            tile,
                            tile.getEditSessionId(),
                            conflictRevision,
                            List.of(new Preset("winefox_blue", "Stale overwrite", 1)),
                            0));
                    next(24);
                }
                case 24 -> {
                    if (ticks - phaseTick < 20 || screenshotScreen != null) return;
                    require(
                        current.presets.get(0)
                            .name()
                            .equals("Concurrent edit"),
                        "native stale packet cannot overwrite the newer server list");
                    click(mc, 10);
                    require(
                        drafts(editor).equals(current.presets) && button(editor, 0).enabled,
                        "explicit reload adopts the current revision and restores editing");
                    click(mc, 9);
                    next(25);
                }
                case 25 -> {
                    if (!closed(mc) || ticks - phaseTick < 8) return;
                    require(sent.get() == 7, "six intended snapshots plus one deliberately stale wire request");
                    System.out
                        .println("MAID_UI_SWITCHER_CONCURRENCY_PASS staleRejected=true draftRetained=true reload=true");
                    command = 6;
                    next(26);
                }
                case 26 -> {
                    if (completedCommand < 6 || current.presets.size() != 7
                        || !clientTile(mc).getPresets()
                            .equals(current.presets))
                        return;
                    openBlock(mc);
                    next(27);
                }
                case 27 -> {
                    if (!(mc.currentScreen instanceof GuiModelSwitcher gui) || !button(gui, 8).enabled) return;
                    editor = gui;
                    require(
                        (int) get(editor, "page") == 1 && button(editor, 106).visible
                            && button(editor, 11).enabled
                            && !button(editor, 12).enabled,
                        "six-row list opens the selected seventh preset on page two");
                    screenshot(mc, "05-switcher-list-page2.png");
                    next(28);
                }
                case 28 -> {
                    if (screenshotScreen != null) return;
                    click(mc, 11);
                    require(
                        (int) get(editor, "page") == 0 && button(editor, 100).visible
                            && button(editor, 105).visible
                            && button(editor, 12).enabled,
                        "page navigation exposes six real preset rows");
                    click(mc, 100);
                    require(
                        (int) get(editor, "selectedIndex") == 0 && field(editor, "name").getText()
                            .equals("Preview 1"),
                        "list selection updates the preview editor without sending a snapshot");
                    screenshot(mc, "06-switcher-list-page1.png");
                    next(29);
                }
                case 29 -> {
                    if (screenshotScreen != null) return;
                    click(mc, 9);
                    next(30);
                }
                case 30 -> {
                    if (!closed(mc) || ticks - phaseTick < 8) return;
                    require(sent.get() == 7, "list paging, selection and cancel do not submit edits");
                    Files.writeString(
                        mc.mcDataDir.toPath()
                            .resolve("result.txt"),
                        "PASS",
                        StandardCharsets.UTF_8);
                    System.out.println(
                        "MAID_UI_SWITCHER_COMPLETE_PASS checks=" + CHECKS.get()
                            + " packets="
                            + sent.get()
                            + " screenshots=6");
                    done = true;
                    mc.shutdown();
                }
                default -> throw new AssertionError("unknown client phase " + phase);
            }
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    private void serverValidation(WorldServer world, EntityPlayerMP owner) throws Exception {
        List<Preset> before = List.copyOf(serverTile.getPresets());
        int beforeIndex = serverTile.getIndex();
        UUID session = serverTile.getEditSessionId();
        UUID bound = serverTile.getUuid();
        long baseRevision = serverTile.getEditRevision();
        ModelSwitcherMessage first = new ModelSwitcherMessage(
            ModelSwitcherMessage.SAVE_DRAFT,
            serverTile,
            session,
            baseRevision,
            List.of(new Preset("winefox", "First concurrent commit", 0)),
            0);
        ModelSwitcherMessage second = new ModelSwitcherMessage(
            ModelSwitcherMessage.APPLY_DRAFT,
            serverTile,
            session,
            baseRevision,
            List.of(new Preset("winefox_blue", "Stale second commit", 1)),
            0);
        applyEncoded(owner, first);
        applyEncoded(owner, second);
        require(
            serverTile.getPresets()
                .equals(List.of(new Preset("winefox", "First concurrent commit", 0))),
            "two snapshots based on the same version cannot silently overwrite each other");
        require(serverTile.replacePresets(before, beforeIndex), "restore state after isolated concurrency probe");
        long refreshedRevision = serverTile.getEditRevision();
        serverTile.refresh();
        require(
            serverTile.getEditRevision() == refreshedRevision,
            "repeated S35 publication is not a content mutation");
        List<List<Preset>> invalid = new ArrayList<>();
        invalid.add(List.of(new Preset("winefox", "Changed valid prefix", 0), new Preset("bad model", "Invalid", 0)));
        invalid.add(List.of(new Preset("winefox", "bad\nname", 0)));
        invalid.add(List.of(new Preset("winefox", "a".repeat(65), 0)));
        invalid.add(List.of(new Preset("a".repeat(129), "Too long", 0)));
        invalid.add(List.of(new Preset("winefox", "Wrong direction", 4)));
        invalid.add(java.util.Collections.nCopies(17, INITIAL));
        for (List<Preset> values : invalid) {
            applyEncoded(
                owner,
                new ModelSwitcherMessage(ModelSwitcherMessage.APPLY_DRAFT, serverTile, session, values, 0));
            require(
                serverTile.getPresets()
                    .equals(before) && serverTile.getIndex() == beforeIndex,
                "invalid full snapshot is rejected atomically");
        }
        applyEncoded(owner, new ModelSwitcherMessage(ModelSwitcherMessage.SAVE_DRAFT, serverTile, session, before, 16));
        applyEncoded(
            owner,
            new ModelSwitcherMessage(
                ModelSwitcherMessage.SAVE_DRAFT,
                serverTile,
                UUID.randomUUID(),
                List.of(INITIAL),
                0));
        require(
            serverTile.getPresets()
                .equals(before),
            "invalid selected index and session reject without mutation");
        serverTile.setOwner(
            UUID.randomUUID()
                .toString());
        applyEncoded(
            owner,
            new ModelSwitcherMessage(ModelSwitcherMessage.SAVE_DRAFT, serverTile, session, List.of(INITIAL), 0));
        require(
            serverTile.getPresets()
                .equals(before),
            "non-owner snapshot is rejected");
        serverTile.setOwner(
            owner.getUniqueID()
                .toString());
        double x = owner.posX;
        double y = owner.posY;
        double z = owner.posZ;
        owner.setPosition(x + 100, y, z);
        try {
            applyEncoded(
                owner,
                new ModelSwitcherMessage(ModelSwitcherMessage.SAVE_DRAFT, serverTile, session, List.of(INITIAL), 0));
            require(
                serverTile.getPresets()
                    .equals(before),
                "distant snapshot is rejected");
        } finally {
            owner.setPosition(x, y, z);
        }
        NBTTagCompound saved = new NBTTagCompound();
        serverTile.writeToNBT(saved);
        require(!saved.hasKey("edit_session"), "edit session is not persisted into block or item settings");
        require(!saved.hasKey("edit_revision"), "runtime edit version is not persisted into block or item settings");
        TileEntityModelSwitcher old = serverTile;
        ModelSwitcherMessage stale = new ModelSwitcherMessage(
            ModelSwitcherMessage.SAVE_DRAFT,
            old,
            session,
            List.of(INITIAL),
            0);
        world.removeTileEntity(old.xCoord, old.yCoord, old.zCoord);
        applyEncoded(owner, stale);
        serverTile = new TileEntityModelSwitcher();
        serverTile.readFromNBT(saved);
        world.setTileEntity(old.xCoord, old.yCoord, old.zCoord, serverTile);
        require(
            !serverTile.getEditSessionId()
                .equals(session),
            "replacement block has a fresh edit session");
        applyEncoded(owner, stale);
        require(
            serverTile.getPresets()
                .equals(before)
                && serverTile.getUuid()
                    .equals(bound)
                && serverTile.canEdit(owner),
            "same-coordinate replacement rejects old snapshot and preserves owner and binding");
        serverTile.refresh();
        System.out
            .println("MAID_UI_SWITCHER_SERVER_VALIDATION_PASS invalidLists=6 ownership=1 distance=1 replacement=1");
    }

    /** Exercise the wire decoder and the exact tick-thread apply method without forging a Netty MessageContext. */
    private static void applyEncoded(EntityPlayerMP owner, ModelSwitcherMessage message) throws Exception {
        ByteBuf buffer = Unpooled.buffer();
        try {
            message.toBytes(buffer);
            ModelSwitcherMessage decoded = new ModelSwitcherMessage();
            decoded.fromBytes(buffer);
            Method apply = ModelSwitcherMessage.Handler.class
                .getDeclaredMethod("applyDraft", ModelSwitcherMessage.class, EntityPlayerMP.class);
            apply.setAccessible(true);
            apply.invoke(null, decoded, owner);
        } finally {
            buffer.release();
        }
    }

    private void openBlock(Minecraft mc) {
        Snapshot current = snapshot;
        mc.thePlayer.inventory.currentItem = 0;
        require(mc.thePlayer.getHeldItem() == null, "block editor entry is empty handed");
        mc.thePlayer.movementInput.sneak = true;
        mc.thePlayer.sendQueue.addToSendQueue(new C0BPacketEntityAction(mc.thePlayer, 1));
        require(
            mc.playerController.onPlayerRightClick(
                mc.thePlayer,
                mc.theWorld,
                null,
                current.x,
                current.y,
                current.z,
                1,
                Vec3.createVectorHelper(current.x + 0.5, current.y + 1, current.z + 0.5)),
            "native sneak block interaction is accepted");
        mc.thePlayer.movementInput.sneak = false;
        mc.thePlayer.sendQueue.addToSendQueue(new C0BPacketEntityAction(mc.thePlayer, 2));
    }

    private TileEntityModelSwitcher clientTile(Minecraft mc) {
        Snapshot current = snapshot;
        return (TileEntityModelSwitcher) mc.theWorld.getTileEntity(current.x, current.y, current.z);
    }

    private boolean replicaReady(Minecraft mc) {
        Snapshot current = snapshot;
        return mc.theWorld.getTileEntity(current.x, current.y, current.z) instanceof TileEntityModelSwitcher tile
            && current.session.equals(tile.getEditSessionId());
    }

    private boolean closed(Minecraft mc) {
        return mc.currentScreen == null && snapshot.playerInventory
            && mc.thePlayer.openContainer == mc.thePlayer.inventoryContainer;
    }

    @SuppressWarnings("unchecked")
    private static List<Preset> drafts(GuiModelSwitcher gui) throws Exception {
        return (List<Preset>) get(gui, "presets");
    }

    @SuppressWarnings("unchecked")
    private static List<MaidModelEntry> visibleModels(GuiMaidSkin gui) throws Exception {
        return (List<MaidModelEntry>) get(gui, "visibleModels");
    }

    private static Object get(Object value, String name) throws Exception {
        Field field = value.getClass()
            .getDeclaredField(name);
        field.setAccessible(true);
        return field.get(value);
    }

    private static GuiTextField field(GuiModelSwitcher gui, String name) throws Exception {
        return (GuiTextField) get(gui, name);
    }

    @SuppressWarnings("unchecked")
    private static GuiButton button(GuiScreen screen, int id) throws Exception {
        Field field = GuiScreen.class.getDeclaredField("buttonList");
        field.setAccessible(true);
        for (GuiButton button : (List<GuiButton>) field.get(screen)) if (button.id == id) return button;
        throw new AssertionError("missing production button " + id);
    }

    private static void click(Minecraft mc, int id) throws Exception {
        GuiButton button = button(mc.currentScreen, id);
        require(button.enabled && button.visible, "production button available id=" + id);
        Method method = GuiScreen.class.getDeclaredMethod("mouseClicked", int.class, int.class, int.class);
        method.setAccessible(true);
        method.invoke(mc.currentScreen, button.xPosition + 2, button.yPosition + 2, 0);
    }

    private static void key(GuiScreen screen, char typed, int code) throws Exception {
        Method method = screen.getClass()
            .getDeclaredMethod("keyTyped", char.class, int.class);
        method.setAccessible(true);
        method.invoke(screen, typed, code);
    }

    private static void resize(Minecraft mc, int scale) {
        mc.gameSettings.guiScale = scale;
        ScaledResolution actual = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        mc.currentScreen.setWorldAndResolution(mc, actual.getScaledWidth(), actual.getScaledHeight());
    }

    private void screenshot(Minecraft mc, String name) {
        screenshotScreen = mc.currentScreen;
        screenshotName = name;
        screenshotFrames = 0;
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || screenshotScreen == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen != screenshotScreen) return;
        try {
            ScaledResolution actual = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
            require(
                mc.currentScreen.width == actual.getScaledWidth()
                    && mc.currentScreen.height == actual.getScaledHeight(),
                "switcher screenshot uses actual logical resolution");
            if (++screenshotFrames < 2) return;
            ScreenShotHelper
                .saveScreenshot(mc.mcDataDir, screenshotName, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            require(
                Files.isRegularFile(
                    mc.mcDataDir.toPath()
                        .resolve("screenshots")
                        .resolve(screenshotName)),
                "rendered switcher screenshot exists");
            System.out.println("MAID_UI_SWITCHER_SCREENSHOT_PASS " + screenshotName);
            screenshotScreen = null;
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    private void next(int nextPhase) {
        phase = nextPhase;
        phaseTick = ticks;
    }

    private void fail(Minecraft mc, Throwable failure) {
        failure.printStackTrace();
        System.out.println("MAID_UI_SWITCHER_FAIL phase=" + phase);
        done = true;
        mc.shutdown();
    }

    private static void require(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        CHECKS.incrementAndGet();
    }

    private record Snapshot(int x, int y, int z, List<Preset> presets, int index, UUID session, UUID boundUuid,
        int maidId, String maidSkin, String maidName, boolean playerInventory) {}
}
