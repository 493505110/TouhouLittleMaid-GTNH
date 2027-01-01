package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import com.github.tartaricacid.touhoulittlemaid.capability.MaidNumCapability;
import com.github.tartaricacid.touhoulittlemaid.client.gui.GuiFoxScroll;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFoxScroll;
import com.github.tartaricacid.touhoulittlemaid.item.ItemServantBell;
import com.github.tartaricacid.touhoulittlemaid.item.ItemSmartSlab;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.item.PlayerItemCooldowns;
import com.github.tartaricacid.touhoulittlemaid.network.FoxScrollListMessage;
import com.github.tartaricacid.touhoulittlemaid.network.FoxScrollMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Native item opening, FML requests, dimension/card paging and screenshot checks for UI-08. */
@SideOnly(Side.CLIENT)
public final class MaidUiFoxSmoke {

    private volatile boolean prepared;
    private volatile boolean summon;
    private volatile int recalledId = -1;
    private EntityMaid recalled;
    private int recallAge;
    private volatile boolean done;
    private volatile boolean clearIndex;
    private volatile boolean cleared;
    private volatile Throwable serverFailure;
    private volatile ItemFoxScroll.TrackInfo tracked;
    private int ticks;
    private int phase;
    private int phaseTick;
    private int checks;
    private GuiScreen trackedScreen;
    private ItemFoxScroll.TrackInfo expectedTrack;
    private GuiScreen screenshotScreen;
    private String screenshotName;
    private int screenshotFrames;

    public static void install() {
        FMLCommonHandler.instance()
            .bus()
            .register(new MaidUiFoxSmoke());
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            EntityPlayerMP owner = (EntityPlayerMP) world.playerEntities.get(0);
            if (!prepared) {
                world.getGameRules()
                    .setOrCreateGameRule("doMobSpawning", "false");
                world.getGameRules()
                    .setOrCreateGameRule("doDaylightCycle", "false");
                world.setWorldTime(1000);
                FoxScrollServerSmoke.verify(world, owner);
                FoxScrollServerSmoke.populate(world, owner);
                PlayerItemCooldowns.start(owner, ModItems.CAMERA, 200);
                MaidNumCapability.set(owner, GeneralConfig.ownerMaxMaidNum - 1);
                owner.inventory.currentItem = 0;
                owner.inventory.setInventorySlotContents(0, new ItemStack(ModItems.RED_FOX_SCROLL));
                owner.inventoryContainer.detectAndSendChanges();
                prepared = true;
            }
            if (clearIndex && !cleared) {
                PlayerItemCooldowns.start(owner, ModItems.CAMERA, 0);
                MaidNumCapability.recordAcquisition(owner);
                MaidWorldData.get(world)
                    .readFromNBT(new NBTTagCompound());
                CommonProxy.NETWORK.sendTo(new FoxScrollListMessage(owner, false, 0), owner);
                cleared = true;
            }
            if (summon && recalled == null) {
                recalled = new EntityMaid(world);
                recalled.setNoAi(true);
                recalled.setMaidOwner(owner);
                recalled.setPosition(owner.posX, owner.posY, owner.posZ + 5);
                if (!world.spawnEntityInWorld(recalled)) throw new AssertionError("spawn bell target");
                ItemStack bell = new ItemStack(ModItems.SERVANT_BELL);
                ItemServantBell.recordMaidInfo(bell, recalled, "test");
                ModItems.SERVANT_BELL.onPlayerStoppedUsing(bell, world, owner, 80);
                if (!recalled.isBellHighlighted()) throw new AssertionError("recall sets highlight");
                int x = (int) Math.floor(owner.posX);
                int y = (int) Math.floor(owner.posY);
                int z = (int) Math.floor(owner.posZ);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = 0; dy < 3; dy++) world.setBlock(x + dx, y + dy, z + 2, Blocks.stone);
                }
                recalled.setPositionAndUpdate(owner.posX, owner.posY, owner.posZ + 5);
                owner.inventory.setInventorySlotContents(0, new ItemStack(ModItems.TRUMPET));
                PlayerItemCooldowns.start(owner, ModItems.TRUMPET, 200);
                recalledId = recalled.getEntityId();
            } else if (recalled != null) {
                if (recalled.isBellHighlighted() != (++recallAge < 200))
                    throw new AssertionError("highlight age " + recallAge);
            }
            tracked = ItemFoxScroll.getTrackInfo(owner.getHeldItem());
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
                "MaidUiFox-" + System.currentTimeMillis(),
                "Maid UI fox",
                new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT));
            require(ticks < 12000, "UI fox global timeout");
            if (serverFailure != null) throw new AssertionError("UI fox integrated server", serverFailure);
            if (!prepared || mc.theWorld == null || mc.thePlayer == null) return;
            if (phase == 0) {
                if (mc.currentScreen != null || mc.thePlayer.getHeldItem() == null
                    || mc.thePlayer.getHeldItem()
                        .getItem() != ModItems.RED_FOX_SCROLL)
                    return;
                mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem());
                next(1);
                return;
            }
            require(ticks - phaseTick < 600, "UI fox phase timeout " + phase);
            if (screenshotName != null) return;
            switch (phase) {
                case 1 -> {
                    if (!page(mc, 0, 0)) return;
                    NBTTagCompound data = data(mc.currentScreen);
                    require(
                        data.getTagList("Entries", 10)
                            .tagCount() == 5,
                        "five native cards");
                    require(
                        data.getTagList("Dimensions", 10)
                            .tagCount() == 12,
                        "all dimension summaries received");
                    require(
                        buttons(mc.currentScreen).stream()
                            .filter(b -> b.id >= 100)
                            .count() == 8,
                        "dimension sidebar is independently paged");
                    checkBounds(mc.currentScreen);
                    checkNarrow(mc, data);
                    String distance = distance(
                        mc.currentScreen,
                        data.getTagList("Entries", 10)
                            .getCompoundTagAt(0));
                    require(
                        !distance.contains("%") && !distance.contains("gui.touhou"),
                        "formatted same-dimension distance");
                    screenshot(mc, "ui-fox-overworld-page1.png");
                    next(2);
                }
                case 2 -> {
                    click(mc, -2);
                    next(3);
                }
                case 3 -> {
                    if (!page(mc, 0, 1)) return;
                    require(
                        data(mc.currentScreen).getTagList("Entries", 10)
                            .tagCount() == 2,
                        "second page has remaining cards");
                    screenshot(mc, "ui-fox-overworld-page2.png");
                    next(4);
                }
                case 4 -> {
                    click(mc, -4);
                    require((Integer) field(mc.currentScreen, "dimensionPage") == 1, "next dimension page");
                    require(
                        buttons(mc.currentScreen).stream()
                            .filter(b -> b.id >= 100)
                            .count() == 4,
                        "last dimension page contains remaining dimensions");
                    screenshot(mc, "ui-fox-dimensions-page2.png");
                    next(5);
                }
                case 5 -> {
                    click(mc, 100);
                    next(6);
                }
                case 6 -> {
                    if (!page(mc, 7, 0)) return;
                    NBTTagCompound entry = data(mc.currentScreen).getTagList("Entries", 10)
                        .getCompoundTagAt(0);
                    require(
                        distance(mc.currentScreen, entry).equals(
                            StatCollector
                                .translateToLocal("gui.touhou_little_maid.fox_scroll.distance.different_dimension")),
                        "cross-dimension hint");
                    expectedTrack = new ItemFoxScroll.TrackInfo(
                        7,
                        (int) Math.floor(entry.getDouble("X")),
                        (int) Math.floor(entry.getDouble("Y")),
                        (int) Math.floor(entry.getDouble("Z")));
                    screenshot(mc, "ui-fox-cross-dimension.png");
                    next(7);
                }
                case 7 -> {
                    trackedScreen = mc.currentScreen;
                    click(mc, 0);
                    require(mc.currentScreen == trackedScreen, "track click retains native screen");
                    next(8);
                }
                case 8 -> {
                    if (!expectedTrack.equals(tracked)) return;
                    require(mc.currentScreen == trackedScreen, "server tracking write retains native screen");
                    CommonProxy.NETWORK.sendToServer(
                        new FoxScrollMessage(
                            0,
                            FoxScrollServerSmoke.id(90)
                                .toString(),
                            0));
                    next(9);
                }
                case 9 -> {
                    if (ticks - phaseTick < 15) return;
                    require(expectedTrack.equals(tracked), "actual FML request cannot track a foreign UUID");
                    require(mc.currentScreen == trackedScreen, "rejected tracking leaves native screen usable");
                    require(
                        MaidNumCapability.get(mc.thePlayer) == GeneralConfig.ownerMaxMaidNum - 1
                            && MaidNumCapability.canAdd(mc.thePlayer),
                        "survival client sees one remaining acquisition");
                    require(PlayerItemCooldowns.active(mc.thePlayer, ModItems.CAMERA), "server starts client cooldown");
                    clearIndex = true;
                    next(10);
                }
                case 10 -> {
                    if (!cleared || !(mc.currentScreen instanceof GuiFoxScroll)
                        || data(mc.currentScreen).getTagList("Entries", 10)
                            .tagCount() != 0)
                        return;
                    require(
                        data(mc.currentScreen).getTagList("Dimensions", 10)
                            .tagCount() == 0,
                        "empty sidebar");
                    require(
                        buttons(mc.currentScreen).stream()
                            .filter(b -> b.id >= 0)
                            .count() == 0,
                        "no phantom track buttons");
                    checkBounds(mc.currentScreen);
                    screenshot(mc, "ui-fox-empty.png");
                    next(11);
                }
                case 11 -> {
                    click(mc, -5);
                    click(mc, -6);
                    require(mc.currentScreen == null, "native close button");
                    next(12);
                }
                case 12 -> {
                    if (ticks - phaseTick < 20) return;
                    require(mc.currentScreen == null, "late refresh cannot reopen a closed scroll");
                    require(
                        !PlayerItemCooldowns.active(mc.thePlayer, ModItems.CAMERA),
                        "server clears client cooldown");
                    checkClientCooldowns(mc);
                    mc.thePlayer.rotationYaw = 0;
                    mc.thePlayer.rotationPitch = 8;
                    summon = true;
                    next(13);
                }
                case 13 -> {
                    if (ticks - phaseTick < 12 || !(mc.theWorld.getEntityByID(recalledId) instanceof EntityMaid maid)
                        || !maid.isBellHighlighted()) return;
                    require(!mc.thePlayer.canEntityBeSeen(maid), "stone occludes highlighted maid");
                    require(PlayerItemCooldowns.active(mc.thePlayer, ModItems.TRUMPET), "hotbar cooldown active");
                    screenshot(mc, "ui-bell-occluded.png");
                    next(14);
                }
                case 14 -> {
                    if (!(mc.theWorld.getEntityByID(recalledId) instanceof EntityMaid maid) || maid.isBellHighlighted()
                        || PlayerItemCooldowns.active(mc.thePlayer, ModItems.TRUMPET)) return;
                    require(!PlayerItemCooldowns.active(mc.thePlayer, ModItems.SERVANT_BELL), "bell cooldown expired");
                    done = true;
                    System.out.println(
                        "MAID_UI_FOX_NATIVE_PASS checks=" + checks + " screenshots=6 nativeOpen=true nativeTrack=true");
                    Files.write(
                        mc.mcDataDir.toPath()
                            .resolve("result.txt"),
                        "PASS".getBytes(StandardCharsets.UTF_8));
                    mc.shutdown();
                }
                default -> throw new AssertionError("unknown UI fox phase " + phase);
            }
        } catch (Throwable failure) {
            done = true;
            failure.printStackTrace();
            System.out.println("MAID_UI_FOX_NATIVE_FAIL phase=" + phase);
            mc.shutdown();
        }
    }

    private void next(int nextPhase) {
        phase = nextPhase;
        phaseTick = ticks;
    }

    private static boolean page(Minecraft mc, int dimension, int page) throws Exception {
        return mc.currentScreen instanceof GuiFoxScroll && data(mc.currentScreen).getInteger("Dimension") == dimension
            && data(mc.currentScreen).getInteger("Page") == page;
    }

    private void checkClientCooldowns(Minecraft mc) {
        var player = mc.thePlayer;
        var world = mc.theWorld;
        EntityMaid maid = new EntityMaid(world);
        maid.setMaidOwner(player);
        ItemStack bell = new ItemStack(ModItems.SERVANT_BELL);
        ItemServantBell.recordMaidInfo(bell, maid, "test");
        for (ItemStack stack : List.of(bell, new ItemStack(ModItems.TRUMPET))) {
            stack.getItem()
                .onItemRightClick(stack, world, player);
            require(player.getItemInUse() == stack, "client starts bound bell or trumpet");
            player.stopUsingItem();
            stack.getItem()
                .onItemRightClick(stack, world, player);
            require(player.getItemInUse() == null, "client rejects immediate reuse");
        }
        boolean creative = player.capabilities.isCreativeMode;
        try {
            player.capabilities.isCreativeMode = false;
            require(MaidNumCapability.get(player) == GeneralConfig.ownerMaxMaidNum, "server count reaches client");
            ItemStack init = new ItemStack(ModItems.SMART_SLAB_INIT);
            require(
                !ModItems.SMART_SLAB_INIT.onItemUse(init, player, world, 0, 200, 0, 1, 0, 0, 0),
                "survival client rejects initial slab at limit");
            require(!PlayerItemCooldowns.active(player, ModItems.SMART_SLAB_EMPTY), "denial skips predicted cooldown");
            player.capabilities.isCreativeMode = true;
            require(
                ModItems.SMART_SLAB_INIT.onItemUse(init, player, world, 0, 200, 0, 1, 0, 0, 0),
                "creative bypasses limit");
        } finally {
            player.capabilities.isCreativeMode = creative;
            PlayerItemCooldowns.start(player, ModItems.SMART_SLAB_EMPTY, 0);
        }
        int slot = player.inventory.currentItem;
        ItemStack original = player.getHeldItem();
        try {
            player.inventory.setInventorySlotContents(slot, new ItemStack(ModItems.SMART_SLAB_EMPTY));
            ItemSmartSlab.captureMaid(player, maid);
            ItemStack filled = new ItemStack(ModItems.SMART_SLAB_HAS_MAID);
            NBTTagCompound data = new NBTTagCompound();
            data.setString(
                "OwnerUUID",
                player.getUniqueID()
                    .toString());
            filled.setTagInfo("MaidInfo", data);
            require(
                !ModItems.SMART_SLAB_HAS_MAID.onItemUse(filled, player, world, 0, 200, 0, 1, 0, 0, 0),
                "client suppresses release immediately after capture");
            require(
                PlayerItemCooldowns.fraction(player, ModItems.SMART_SLAB_HAS_MAID) == 1.0F,
                "capture starts a full client cooldown");
        } finally {
            player.inventory.setInventorySlotContents(slot, original);
        }
    }

    private void checkNarrow(Minecraft mc, NBTTagCompound data) throws Exception {
        FoxScrollListMessage message = new FoxScrollListMessage();
        message.data = data;
        GuiFoxScroll narrow = new GuiFoxScroll(message);
        narrow.setWorldAndResolution(mc, 320, 240);
        checkBounds(narrow);
    }

    private void checkBounds(GuiScreen screen) throws Exception {
        for (GuiButton button : buttons(screen)) require(
            button.xPosition >= 0 && button.yPosition >= 0
                && button.xPosition + button.width <= screen.width
                && button.yPosition + button.height <= screen.height,
            "button fits actual viewport id=" + button.id);
    }

    @SuppressWarnings("unchecked")
    private static List<GuiButton> buttons(GuiScreen screen) throws Exception {
        Field field = GuiScreen.class.getDeclaredField("buttonList");
        field.setAccessible(true);
        return (List<GuiButton>) field.get(screen);
    }

    private static NBTTagCompound data(GuiScreen screen) throws Exception {
        return (NBTTagCompound) field(screen, "data");
    }

    private static Object field(GuiScreen screen, String name) throws Exception {
        Field field = GuiFoxScroll.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(screen);
    }

    private static String distance(GuiScreen screen, NBTTagCompound entry) throws Exception {
        Method distance = GuiFoxScroll.class.getDeclaredMethod("distance", NBTTagCompound.class);
        distance.setAccessible(true);
        return (String) distance.invoke(screen, entry);
    }

    private void click(Minecraft mc, int id) throws Exception {
        GuiButton button = buttons(mc.currentScreen).stream()
            .filter(b -> b.id == id)
            .findFirst()
            .orElseThrow();
        require(button.enabled, "native button enabled id=" + id);
        Method click = GuiScreen.class.getDeclaredMethod("mouseClicked", int.class, int.class, int.class);
        click.setAccessible(true);
        click.invoke(mc.currentScreen, button.xPosition + 2, button.yPosition + 2, 0);
    }

    private void screenshot(Minecraft mc, String name) {
        screenshotScreen = mc.currentScreen;
        screenshotName = name;
        screenshotFrames = 0;
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || screenshotName == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen != screenshotScreen || ++screenshotFrames < 2) return;
        ScreenShotHelper
            .saveScreenshot(mc.mcDataDir, screenshotName, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        System.out.println("MAID_UI_FOX_SCREENSHOT_PASS " + screenshotName);
        screenshotScreen = null;
        screenshotName = null;
    }

    private void require(boolean condition, String message) {
        ++checks;
        if (!condition) throw new AssertionError(message);
    }
}
