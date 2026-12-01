package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.Language;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.util.StringUtils;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.EntityInteractEvent;

import org.lwjgl.input.Keyboard;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.client.gui.UnicodeTextField;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.MaidGomokuAI;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiServantBellSet;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.ITooltipButton;
import com.github.tartaricacid.touhoulittlemaid.item.ItemServantBell;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.network.SendNameTagMessage;
import com.github.tartaricacid.touhoulittlemaid.network.ServantBellSetMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLEmbeddedChannel;
import cpw.mods.fml.common.network.simpleimpl.SimpleIndexedCodec;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;

/** MIT. UI-03/04 language, real held-item entry, resize drafts and native packet regression. */
@SideOnly(Side.CLIENT)
public final class MaidUiInputSmoke {

    private static final String NEW_NAME = "新的铃铛 🧧 UI";
    private final AtomicInteger sent = new AtomicInteger();
    private final AtomicInteger received = new AtomicInteger();
    private final AtomicInteger serverInteractions = new AtomicInteger();
    private volatile int entityId = -1;
    private volatile Snapshot snapshot;
    private volatile Throwable serverFailure;
    private volatile boolean done;
    private EntityMaid serverMaid;
    private int ticks;
    private int phase;
    private int phaseTick;
    private int cancelCase;
    private int expectedInteractions;
    private ItemStack expectedBell;
    private Language originalLanguage;
    private GuiScreen screenshotScreen;
    private String screenshotName;
    private int screenshotFrames;
    private String waitingModifiers = "";

    static void install() {
        MaidUiInputSmoke fixture = new MaidUiInputSmoke();
        try {
            fixture.countPackets();
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("UI input packet observer", failure);
        }
        FMLCommonHandler.instance()
            .bus()
            .register(fixture);
        MinecraftForge.EVENT_BUS.register(fixture);
    }

    @SubscribeEvent
    public void interacted(EntityInteractEvent event) {
        if (!event.entityPlayer.worldObj.isRemote && event.target == serverMaid) serverInteractions.incrementAndGet();
    }

    /** Observe typed messages before encoding and immediately after decoding without consuming them. */
    private void countPackets() throws ReflectiveOperationException {
        Field field = SimpleNetworkWrapper.class.getDeclaredField("channels");
        field.setAccessible(true);
        Map<?, ?> channels = (Map<?, ?>) field.get(CommonProxy.NETWORK);
        FMLEmbeddedChannel client = (FMLEmbeddedChannel) channels.get(Side.CLIENT);
        client.pipeline()
            .addLast("ui-input-out", new ChannelOutboundHandlerAdapter() {

                @Override
                public void write(ChannelHandlerContext context, Object message, ChannelPromise promise)
                    throws Exception {
                    if (message instanceof ServantBellSetMessage) sent.incrementAndGet();
                    super.write(context, message, promise);
                }
            });
        FMLEmbeddedChannel server = (FMLEmbeddedChannel) channels.get(Side.SERVER);
        String codec = server.findChannelHandlerNameForType(SimpleIndexedCodec.class);
        server.pipeline()
            .addAfter(codec, "ui-input-in", new ChannelInboundHandlerAdapter() {

                @Override
                public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
                    if (message instanceof ServantBellSetMessage) received.incrementAndGet();
                    super.channelRead(context, message);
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
                serverMaid.setCustomNameTag("UI input maid");
                require(world.spawnEntityInWorld(serverMaid), "spawn owned input fixture");
                owner.setSneaking(false);
                owner.inventory.currentItem = 0;
                ItemStack bell = new ItemStack(ModItems.SERVANT_BELL);
                ItemServantBell.recordMaidInfo(bell, serverMaid, "Original bell name");
                bell.getTagCompound()
                    .setInteger("UiSentinel", 73);
                owner.inventory.setInventorySlotContents(0, bell);
                owner.inventoryContainer.detectAndSendChanges();
                entityId = serverMaid.getEntityId();
            }
            ItemStack held = owner.getHeldItem();
            snapshot = new Snapshot(
                serverMaid.getUniqueID(),
                held == null ? null : held.copy(),
                owner.openContainer == owner.inventoryContainer,
                serverInteractions.get());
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
                "MaidUiInput-" + System.currentTimeMillis(),
                "Maid UI input",
                new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT));
            if (serverFailure != null) throw new AssertionError("input server fixture", serverFailure);
            require(ticks < 9000, "input global timeout");
            if (mc.theWorld == null || mc.thePlayer == null || entityId < 0 || snapshot == null) return;
            if (!(mc.theWorld.getEntityByID(entityId) instanceof EntityMaid maid)) return;
            require(
                maid.getUniqueID()
                    .equals(snapshot.maidUuid),
                "Forge spawn synchronizes the authoritative maid UUID");
            if (phase > 0) require(ticks - phaseTick < 600, "input phase timeout " + phase);
            switch (phase) {
                case 0 -> {
                    if (!isBell(mc.thePlayer.getHeldItem())) return;
                    originalLanguage = mc.getLanguageManager()
                        .getCurrentLanguage();
                    showInfo(mc, "en_US");
                    screenshot(mc, "01-gomoku-info-en.png");
                    next(1);
                }
                case 1 -> {
                    if (screenshotScreen != null) return;
                    showInfo(mc, "zh_CN");
                    screenshot(mc, "02-gomoku-info-zh.png");
                    next(2);
                }
                case 2 -> {
                    if (screenshotScreen != null) return;
                    setLanguage(mc, originalLanguage);
                    // GuiContainer.initGui installs the local preview container even without an FML open.
                    // Its onGuiClosed does not restore inventoryContainer; use the native player close path.
                    mc.thePlayer.closeScreen();
                    require(
                        mc.currentScreen == null && mc.thePlayer.openContainer == mc.thePlayer.inventoryContainer,
                        "preview fixture is closed before the real held-bell interaction");
                    expectedBell = snapshot.bell.copy();
                    openBell(mc, maid);
                    next(3);
                }
                case 3 -> {
                    if (!(mc.currentScreen instanceof GuiServantBellSet) || ticks - phaseTick < 12) return;
                    checkEditor(mc);
                    require(
                        field(mc).getText()
                            .isEmpty(),
                        "first bell field is empty despite maid and bell names");
                    require(sent.get() == 0 && received.get() == 0, "opening bell never sends a binding request");
                    screenshot(mc, "03-bell-empty-uuid.png");
                    next(4);
                }
                case 4 -> {
                    if (screenshotScreen != null) return;
                    if (waitForNeutralModifiers()) return;
                    exerciseDraft(mc);
                    screenshot(mc, "04-bell-draft-after-resize.png");
                    next(5);
                }
                case 5 -> {
                    if (screenshotScreen != null) return;
                    click(mc, 0);
                    require(
                        mc.currentScreen == null && !Keyboard.areRepeatEventsEnabled(),
                        "Done closes and resets repeat");
                    next(6);
                }
                case 6 -> {
                    Snapshot current = snapshot;
                    if (current.bell == null || !NEW_NAME.equals(tip(current.bell))
                        || !sameTags(current.bell, mc.thePlayer.getHeldItem())) return;
                    require(
                        current.interactions == expectedInteractions && current.playerInventory
                            && mc.currentScreen == null,
                        "server processed the real bell interaction without opening MAIN after unpausing");
                    require(
                        sent.get() == 1 && received.get() == 1,
                        "one binding message traversed the native codec and network");
                    require(
                        current.maidUuid.equals(ItemServantBell.getMaidUuid(current.bell)),
                        "server bell UUID matches target");
                    require(
                        current.bell.getTagCompound()
                            .getInteger("UiSentinel") == 73,
                        "binding preserves unrelated bell NBT");
                    expectedBell = current.bell.copy();
                    System.out.println("MAID_UI_INPUT_BINDING_PASS sent=1 received=1 clientServerNbt=true");
                    openBell(mc, maid);
                    next(7);
                }
                case 7 -> {
                    if (!(mc.currentScreen instanceof GuiServantBellSet) || ticks - phaseTick < 12) return;
                    if (waitForNeutralModifiers()) return;
                    checkEditor(mc);
                    require(
                        field(mc).getText()
                            .isEmpty(),
                        "reopened editor starts an empty upstream draft");
                    type(mc, switch (cancelCase) {
                        case 0 -> "";
                        case 1 -> "   ";
                        default -> "Discard this draft";
                    });
                    if (cancelCase == 3) key(mc, '\0', Keyboard.KEY_ESCAPE);
                    else click(mc, cancelCase == 2 ? 1 : 0);
                    require(
                        mc.currentScreen == null && !Keyboard.areRepeatEventsEnabled(),
                        "noncommitting close resets repeat");
                    next(8);
                }
                case 8 -> {
                    if (ticks - phaseTick < 12) return;
                    if (snapshot.interactions < expectedInteractions) return;
                    require(
                        snapshot.interactions == expectedInteractions && snapshot.playerInventory
                            && mc.currentScreen == null,
                        "server processed the cancelled bell interaction without opening MAIN after unpausing");
                    require(
                        sent.get() == 1 && received.get() == 1,
                        "empty, whitespace, Cancel and ESC never send a binding packet");
                    require(
                        sameTags(expectedBell, snapshot.bell) && sameTags(expectedBell, mc.thePlayer.getHeldItem()),
                        "noncommitting close preserves client/server NBT");
                    System.out.println("MAID_UI_INPUT_CANCEL_PASS case=" + cancelCase);
                    if (++cancelCase < 4) {
                        openBell(mc, maid);
                        next(7);
                    } else {
                        Files.writeString(
                            mc.mcDataDir.toPath()
                                .resolve("result.txt"),
                            "PASS",
                            StandardCharsets.UTF_8);
                        System.out.println("MAID_UI_INPUT_COMPLETE_PASS languages=2 cancelCases=4 screenshots=4");
                        done = true;
                        mc.shutdown();
                    }
                }
                default -> throw new AssertionError("unknown input phase");
            }
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    /** Format checks use isolated client entities; this does not claim nonzero game-record network synchronization. */
    private void showInfo(Minecraft mc, String language) throws Exception {
        setLanguage(mc, new Language(language, "", "", false));
        for (int wins : new int[] { 0, 9 }) {
            EntityMaid preview = new EntityMaid(mc.theWorld);
            preview.setMaidOwner(mc.thePlayer);
            for (int count = 0; count < wins; count++) preview.addGomokuWinCount();
            InfoGui gui = new InfoGui(mc.thePlayer, preview);
            mc.displayGuiScreen(gui);
            List<String> lines = gui.info();
            String actual = StringUtils.stripControlCodes(lines.get(lines.size() - 1));
            String label = ModBlocks.GOMOKU.getLocalizedName();
            require(label.equals("zh_CN".equals(language) ? "五子棋" : "Gomoku"), "loaded actual language resources");
            String expected = label + ": "
                + StatCollector.translateToLocalFormatted(
                    "tooltips.touhou_little_maid.info.game_skill.gomoku",
                    wins,
                    MaidGomokuAI.getRank(wins));
            require(
                actual.endsWith(expected) && !actual.contains("%d") && !actual.contains("tooltips."),
                "localized Gomoku label and formatted values: " + actual);
            System.out
                .println("MAID_UI_INPUT_GOMOKU_PASS language=" + language + " record=" + wins + " text=" + actual);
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

    private void openBell(Minecraft mc, EntityMaid maid) {
        require(mc.currentScreen == null, "real bell interaction starts in world");
        require(isBell(mc.thePlayer.getHeldItem()), "real owner holds bell");
        mc.thePlayer.setSneaking(false);
        mc.thePlayer.movementInput.sneak = false;
        expectedInteractions = snapshot.interactions + 1;
        mc.playerController.interactWithEntitySendPacket(mc.thePlayer, maid);
    }

    private void checkEditor(Minecraft mc) throws Exception {
        // GuiScreen pauses a private integrated server. Server-side entry is checked again after closing it.
        require(
            snapshot.playerInventory && mc.thePlayer.openContainer == mc.thePlayer.inventoryContainer,
            "bell opens over the player's normal inventory");
        require(
            field(mc).isFocused() && field(mc).getMaxStringLength() == 32,
            "focused native field with server-compatible length");
        require(Keyboard.areRepeatEventsEnabled(), "bell enables repeat events");
        Field uuidField = GuiServantBellSet.class.getDeclaredField("maidUuid");
        uuidField.setAccessible(true);
        require(
            snapshot.maidUuid.toString()
                .equals(
                    uuidField.get(mc.currentScreen)
                        .toString()),
            "editor UUID is the server UUID");
        checkResolution(mc);
    }

    private void exerciseDraft(Minecraft mc) throws Exception {
        GuiTextField name = field(mc);
        System.out.println("MAID_UI_INPUT_DRAFT_BEGIN " + inputState(name));
        require(name instanceof UnicodeTextField, "bell name uses the code point-safe field");
        exerciseUnicodeEditing((UnicodeTextField) name);
        // The default-focus assertion ran before the screenshot. Begin controlled typing with a native field click,
        // so an unrelated physical mouse event between frames cannot silently invalidate the typing precondition.
        Method click = GuiServantBellSet.class.getDeclaredMethod("mouseClicked", int.class, int.class, int.class);
        click.setAccessible(true);
        click.invoke(mc.currentScreen, mc.currentScreen.width / 2 - 94, mc.currentScreen.height / 2 - 20, 0);
        require(
            name.isFocused() && name.getText()
                .isEmpty(),
            "controlled typing starts focused and empty: " + inputState(name));
        Field counter = GuiTextField.class.getDeclaredField("cursorCounter");
        counter.setAccessible(true);
        int before = counter.getInt(name);
        mc.currentScreen.updateScreen();
        require(counter.getInt(name) == before + 1, "editor advances cursor animation");
        if (hasLwjglTextInput()) {
            // Reproduce and log the old fixture's failure: lwjgl3ify redirects vanilla character writes to its
            // SDL text buffer, so keyTyped alone intentionally supplies no text without a preceding TextEvent.
            for (char character : "编辑 Draft".toCharArray()) dispatchKey(mc, character, 0, false);
            dispatchKey(mc, '\b', Keyboard.KEY_BACK, false);
            System.out
                .println("MAID_UI_INPUT_RAW_KEY_REPRO expected=\"\" expectedCodepoints=[] actual=" + inputState(name));
            require(
                name.getText()
                    .isEmpty(),
                "raw key-only route should have an empty SDL buffer: " + inputState(name));
        }
        type(mc, "编辑 Draft");
        key(mc, '\b', Keyboard.KEY_BACK);
        require(
            field(mc).getText()
                .equals("编辑 Draf"),
            "focused GUI accepts native typing and deletion expected=\"编辑 Draf\" expectedCodepoints="
                + codepoints("编辑 Draf")
                + " actual="
                + inputState(field(mc)));
        resize(mc, "编辑 Draf");
        clear(mc);
        resize(mc, "");
        type(mc, "0123456789012345678901234567890123456789");
        require(
            field(mc).getText()
                .length() == 32,
            "native typing caps input at 32 characters");
        key(mc, '\b', Keyboard.KEY_BACK);
        type(mc, "Z");
        require(
            field(mc).getText()
                .length() == 32 && field(mc).getText()
                    .endsWith("Z"),
            "editing remains usable at the limit");
        GuiScreen screen = mc.currentScreen;
        key(mc, '\r', Keyboard.KEY_RETURN);
        require(mc.currentScreen == screen && sent.get() == 0, "Enter does not introduce a new submit behavior");
        clear(mc);
        typeFullTextEvent(mc, NEW_NAME);
        require(NEW_NAME.equals(field(mc).getText()), "valid localized draft ready for Done");
        checkEditor(mc);
        System.out.println("MAID_UI_INPUT_DRAFT_PASS resizeNonempty=true resizeEmpty=true length=32 cursor=true");
    }

    private static void resize(Minecraft mc, String expected) throws Exception {
        GuiScreen screen = mc.currentScreen;
        try {
            screen.setWorldAndResolution(mc, 640, 360);
            require(expected.equals(field(mc).getText()) && field(mc).isFocused(), "resize preserves draft and focus");
            screen.setWorldAndResolution(mc, 320, 240);
            require(expected.equals(field(mc).getText()), "small resize preserves even the empty draft");
        } finally {
            ScaledResolution actual = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
            screen.setWorldAndResolution(mc, actual.getScaledWidth(), actual.getScaledHeight());
        }
        require(expected.equals(field(mc).getText()), "actual resolution restore preserves draft");
        checkResolution(mc);
    }

    private static void type(Minecraft mc, String text) throws Exception {
        for (char character : text.toCharArray()) key(mc, character, 0);
    }

    private static void typeFullTextEvent(Minecraft mc, String text) throws Exception {
        if (!hasLwjglTextInput()) throw new AssertionError("full SDL text insertion requires lwjgl3ify");
        Class<?> event = Class.forName("me.eigenraven.lwjgl3ify.api.InputEvents$TextEvent");
        Object textEvent = event.getConstructor(String.class)
            .newInstance(text);
        Class<?> events = Class.forName("me.eigenraven.lwjgl3ify.api.InputEvents");
        events.getMethod("injectTextEvent", event)
            .invoke(null, textEvent);
        dispatchKey(mc, text.charAt(0), 0, false);
    }

    private static void exerciseUnicodeEditing(UnicodeTextField field) throws Exception {
        Method typed = GuiServantBellSet.class.getDeclaredMethod("keyTyped", char.class, int.class);
        typed.setAccessible(true);
        field.setText("A😀B");
        typed.invoke(Minecraft.getMinecraft().currentScreen, '\0', Keyboard.KEY_LEFT);
        require(field.getCursorPosition() == 3, "left moves before B without splitting a surrogate pair");
        typed.invoke(Minecraft.getMinecraft().currentScreen, '\0', Keyboard.KEY_LEFT);
        require(field.getCursorPosition() == 1, "left moves across the complete emoji");
        typed.invoke(Minecraft.getMinecraft().currentScreen, '\0', Keyboard.KEY_DELETE);
        require("AB".equals(field.getText()), "Delete removes one complete code point");

        field.setText("A😀B");
        field.setCursorPosition(3);
        typed.invoke(Minecraft.getMinecraft().currentScreen, '\0', Keyboard.KEY_BACK);
        require("AB".equals(field.getText()), "Backspace removes one complete code point");

        field.setText("X😀Y");
        field.setCursorPosition(3);
        field.setSelectionPos(2);
        require(field.getSelectionEnd() == 1, "selection endpoint inside a pair snaps to its boundary");
        field.writeText("Z");
        require("XZY".equals(field.getText()), "replacement preserves surrounding Unicode text");

        field.writeText("\uD800M\uDC00");
        require("XZMY".equals(field.getText()), "unpaired surrogate input is discarded safely");
        field.setMaxStringLength(3);
        field.setText("A😀B");
        require("A😀".equals(field.getText()) && wellFormed(field.getText()), "length truncation keeps a full pair");
        field.setMaxStringLength(2);
        field.setText("A😀B");
        require("A".equals(field.getText()), "length boundary never admits half a pair");
        field.setMaxStringLength(32);
        field.setText("");
        validateUtf16Persistence();
        System.out.println(
            "MAID_UI_UNICODE_EDIT_PASS arrows=2 delete=1 backspace=1 selection=1 malformed=discard limits=32/64 nbt=1");
    }

    private static void validateUtf16Persistence() throws Exception {
        Method validBell = ServantBellSetMessage.Handler.class.getDeclaredMethod("validTip", String.class);
        validBell.setAccessible(true);
        require((boolean) validBell.invoke(null, NEW_NAME), "bell accepts a well-formed non-BMP name");
        require(!(boolean) validBell.invoke(null, "bad\uD800"), "bell rejects an unpaired high surrogate");
        Method validNameTag = SendNameTagMessage.Handler.class.getDeclaredMethod("isValidName", String.class);
        validNameTag.setAccessible(true);
        require((boolean) validNameTag.invoke(null, NEW_NAME), "name tag accepts a well-formed non-BMP name");
        require(!(boolean) validNameTag.invoke(null, "bad\uDC00"), "name tag rejects an unpaired low surrogate");

        TileEntityModelSwitcher.Preset preset = new TileEntityModelSwitcher.Preset(
            "touhou_little_maid:hakurei_reimu",
            NEW_NAME,
            0);
        require(preset.valid(), "switcher accepts a well-formed non-BMP preset name");
        require(
            !new TileEntityModelSwitcher.Preset(preset.model(), "bad\uD800", 0).valid(),
            "switcher rejects malformed preset names");
        TileEntityModelSwitcher original = new TileEntityModelSwitcher();
        require(original.replacePresets(List.of(preset), 0), "switcher accepts Unicode preset");
        NBTTagCompound saved = new NBTTagCompound();
        original.writeToNBT(saved);
        TileEntityModelSwitcher restored = new TileEntityModelSwitcher();
        restored.readFromNBT(saved);
        require(
            restored.getPresets()
                .equals(List.of(preset)),
            "switcher NBT round-trips the Unicode preset name");
    }

    private static boolean wellFormed(String text) {
        for (int index = 0; index < text.length(); index++) {
            char current = text.charAt(index);
            if (Character.isHighSurrogate(current)) {
                if (index + 1 >= text.length() || !Character.isLowSurrogate(text.charAt(index + 1))) return false;
                index++;
            } else if (Character.isLowSurrogate(current)) {
                return false;
            }
        }
        return true;
    }

    private static void clear(Minecraft mc) throws Exception {
        int length = field(mc).getText()
            .length();
        for (int index = 0; index < length; index++) key(mc, '\b', Keyboard.KEY_BACK);
        require(
            field(mc).getText()
                .isEmpty(),
            "native backspace clears draft");
    }

    private static void key(Minecraft mc, char character, int key) throws Exception {
        dispatchKey(mc, character, key, true);
    }

    private static void dispatchKey(Minecraft mc, char character, int key, boolean useTextEvent) throws Exception {
        GuiTextField input = field(mc);
        require(!physicalModifiersDown(), "synthetic unmodified key has physical modifiers: " + inputState(input));
        System.out.println(
            "MAID_UI_INPUT_KEY_BEFORE key=" + key
                + " char="
                + codepoints(String.valueOf(character))
                + " textEvent="
                + useTextEvent
                + " "
                + inputState(input));
        if (useTextEvent && character >= 32 && character != 127 && character != 167 && hasLwjglTextInput()) {
            Class<?> event = Class.forName("me.eigenraven.lwjgl3ify.api.InputEvents$TextEvent");
            Object textEvent = event.getConstructor(String.class)
                .newInstance(String.valueOf(character));
            // Follow SDL's public dispatch, including the actual listener and text-field focus lifecycle.
            Class<?> events = Class.forName("me.eigenraven.lwjgl3ify.api.InputEvents");
            events.getMethod("injectTextEvent", event)
                .invoke(null, textEvent);
        }
        Method method = GuiServantBellSet.class.getDeclaredMethod("keyTyped", char.class, int.class);
        method.setAccessible(true);
        method.invoke(mc.currentScreen, character, key);
        System.out.println("MAID_UI_INPUT_KEY_AFTER key=" + key + " " + inputState(input));
    }

    private static boolean hasLwjglTextInput() {
        try {
            Class.forName("me.eigenraven.lwjgl3ify.client.TextFieldHandler");
            return true;
        } catch (ClassNotFoundException absent) {
            return false;
        }
    }

    private boolean waitForNeutralModifiers() {
        if (!physicalModifiersDown()) {
            waitingModifiers = "";
            return false;
        }
        String state = modifierState();
        if (!state.equals(waitingModifiers)) {
            System.out.println("MAID_UI_INPUT_WAIT_MODIFIERS " + state);
            waitingModifiers = state;
        }
        return true;
    }

    private static boolean physicalModifiersDown() {
        return Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL)
            || Keyboard.isKeyDown(Keyboard.KEY_LMENU)
            || Keyboard.isKeyDown(Keyboard.KEY_RMENU)
            || Keyboard.isKeyDown(Keyboard.KEY_LSHIFT)
            || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT)
            || Keyboard.isKeyDown(Keyboard.KEY_LMETA)
            || Keyboard.isKeyDown(Keyboard.KEY_RMETA);
    }

    private static String modifierState() {
        return "LCTRL=" + Keyboard.isKeyDown(Keyboard.KEY_LCONTROL)
            + " RCTRL="
            + Keyboard.isKeyDown(Keyboard.KEY_RCONTROL)
            + " LALT="
            + Keyboard.isKeyDown(Keyboard.KEY_LMENU)
            + " RALT="
            + Keyboard.isKeyDown(Keyboard.KEY_RMENU)
            + " LSHIFT="
            + Keyboard.isKeyDown(Keyboard.KEY_LSHIFT)
            + " RSHIFT="
            + Keyboard.isKeyDown(Keyboard.KEY_RSHIFT)
            + " LMETA="
            + Keyboard.isKeyDown(Keyboard.KEY_LMETA)
            + " RMETA="
            + Keyboard.isKeyDown(Keyboard.KEY_RMETA);
    }

    private static String inputState(GuiTextField input) {
        return "text=\"" + input.getText()
            + "\" codepoints="
            + codepoints(input.getText())
            + " focus="
            + input.isFocused()
            + " cursor="
            + input.getCursorPosition()
            + " selection="
            + input.getSelectionEnd()
            + " "
            + modifierState();
    }

    private static String codepoints(String text) {
        return text.codePoints()
            .mapToObj(value -> String.format("U+%04X", value))
            .collect(java.util.stream.Collectors.joining(",", "[", "]"));
    }

    @SuppressWarnings("unchecked")
    private static void click(Minecraft mc, int id) throws Exception {
        Field buttons = GuiScreen.class.getDeclaredField("buttonList");
        buttons.setAccessible(true);
        GuiButton button = ((List<GuiButton>) buttons.get(mc.currentScreen)).stream()
            .filter(entry -> entry.id == id)
            .findFirst()
            .orElseThrow();
        require(button.visible && button.enabled, "native Done/Cancel button is available");
        Method click = GuiServantBellSet.class.getDeclaredMethod("mouseClicked", int.class, int.class, int.class);
        click.setAccessible(true);
        click.invoke(mc.currentScreen, button.xPosition + 2, button.yPosition + 2, 0);
    }

    private static GuiTextField field(Minecraft mc) throws ReflectiveOperationException {
        Field field = GuiServantBellSet.class.getDeclaredField("nameField");
        field.setAccessible(true);
        return (GuiTextField) field.get(mc.currentScreen);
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
            checkResolution(mc);
            if (++screenshotFrames < 2) return;
            ScreenShotHelper
                .saveScreenshot(mc.mcDataDir, screenshotName, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            require(
                Files.isRegularFile(
                    mc.mcDataDir.toPath()
                        .resolve("screenshots")
                        .resolve(screenshotName)),
                "rendered input screenshot exists");
            screenshotScreen = null;
            System.out.println("MAID_UI_INPUT_SCREENSHOT_PASS " + screenshotName);
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    private static void checkResolution(Minecraft mc) {
        ScaledResolution actual = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        require(
            mc.currentScreen.width == actual.getScaledWidth() && mc.currentScreen.height == actual.getScaledHeight(),
            "screenshot uses actual logical resolution");
    }

    private static boolean isBell(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemServantBell;
    }

    private static String tip(ItemStack stack) {
        return stack != null && stack.hasTagCompound() ? stack.getTagCompound()
            .getString("ServantBellTip") : "";
    }

    private static boolean sameTags(ItemStack first, ItemStack second) {
        return first != null && second != null
            && first.getItem() == second.getItem()
            && ItemStack.areItemStackTagsEqual(first, second);
    }

    private void next(int next) {
        phase = next;
        phaseTick = ticks;
    }

    private void fail(Minecraft mc, Throwable failure) {
        failure.printStackTrace();
        System.out.println("MAID_UI_INPUT_FAIL phase=" + phase + " cancelCase=" + cancelCase);
        done = true;
        mc.shutdown();
    }

    private static void require(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }

    private record Snapshot(UUID maidUuid, ItemStack bell, boolean playerInventory, int interactions) {}

    /** Use the production draw path with a deterministic hover position for the information tooltip. */
    private static final class InfoGui extends GuiMaid {

        private InfoGui(EntityPlayer owner, EntityMaid maid) {
            super(owner.inventory, maid);
        }

        private List<String> info() {
            for (GuiButton button : buttonList) {
                if (button.xPosition == guiLeft + 8 && button.yPosition == guiTop + 14
                    && button instanceof ITooltipButton tooltip) return tooltip.getTooltip();
            }
            throw new AssertionError("missing production information tooltip button");
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            super.drawScreen(guiLeft + 10, guiTop + 16, partialTicks);
        }
    }
}
