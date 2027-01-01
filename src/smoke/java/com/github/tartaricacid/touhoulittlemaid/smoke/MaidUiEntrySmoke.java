package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.lwjgl.input.Keyboard;

import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidConfig;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidSkin;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidTaskConfig;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBackpackContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBaubleContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.MaidTabButton;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.TextureButton;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Real owner interaction, native widgets and FML container round trips for UI-01. */
@SideOnly(Side.CLIENT)
public final class MaidUiEntrySmoke {

    private static final String[] BACKPACKS = { "empty", "small_backpack", "middle_backpack", "big_backpack",
        "crafting_table_backpack", "furnace_backpack", "tank_backpack", "ender_chest_backpack",
        BackpackExtensionFixture.ID };
    private volatile int requestedCase = -1;
    private volatile int preparedCase = -1;
    private volatile int entityId = -1;
    private volatile Snapshot snapshot;
    private volatile Throwable serverFailure;
    private volatile boolean invalidate;
    private volatile boolean invalidated;
    private volatile boolean done;
    private EntityMaid serverMaid;
    private int ticks;
    private int phase;
    private int phaseTick;
    private int caseIndex;
    private boolean itemRoundTrip;
    private GuiScreen screenshotScreen;
    private String screenshotName;
    private int screenshotFrames;

    static void install() {
        FMLCommonHandler.instance()
            .bus()
            .register(new MaidUiEntrySmoke());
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
                require(world.spawnEntityInWorld(serverMaid), "spawn real UI owner fixture");
                entityId = serverMaid.getEntityId();
            }
            if (requestedCase >= 0 && requestedCase != preparedCase) {
                owner.closeScreen();
                owner.setSneaking(false);
                owner.inventory.currentItem = 0;
                for (int slot = 0; slot < owner.inventory.getSizeInventory(); slot++) {
                    owner.inventory.setInventorySlotContents(slot, null);
                }
                for (int slot = 0; slot < serverMaid.getMaidInventory()
                    .getSizeInventory(); slot++) {
                    serverMaid.getMaidInventory()
                        .setInventorySlotContents(slot, null);
                }
                serverMaid.setMaidBackpackId(BACKPACKS[requestedCase]);
                serverMaid.getMaidInventory()
                    .setInventorySlotContents(6, new ItemStack(Items.emerald, 3));
                if ("furnace_backpack".equals(BACKPACKS[requestedCase])) {
                    serverMaid.getBackpackFurnace()
                        .setInventorySlotContents(0, new ItemStack(Blocks.iron_ore, 8));
                    serverMaid.getBackpackFurnace()
                        .setInventorySlotContents(1, new ItemStack(Items.coal));
                    serverMaid.getBackpackFurnace().furnaceCookTime = 80;
                }
                if ("tank_backpack".equals(BACKPACKS[requestedCase])) {
                    ItemStack tank = new ItemStack(ModItems.TANK_BACKPACK);
                    BackpackTank.writeToItem(tank, new FluidStack(FluidRegistry.WATER, 5000));
                    serverMaid.getBackpackTank()
                        .readFromItem(tank);
                }
                owner.inventoryContainer.detectAndSendChanges();
                if (requestedCase == BACKPACKS.length - 1) checkRejectedOpenings(owner, world);
                preparedCase = requestedCase;
            }
            if (invalidate && !invalidated) {
                require(
                    owner.openContainer instanceof BackpackExtensionFixture.ProbeContainer,
                    "extension is open before changing equipment");
                serverMaid.setMaidBackpackId("empty");
                require(!owner.openContainer.canInteractWith(owner), "changed backpack invalidates open container");
                invalidated = true;
            }
            Container open = owner.openContainer;
            snapshot = new Snapshot(
                open.getClass()
                    .getName(),
                open.inventorySlots.size(),
                open.windowId,
                serverMaid.getMaidBackpackId(),
                count(owner.inventory),
                count(serverMaid.getMaidInventory()),
                open == owner.inventoryContainer);
        } catch (Throwable failure) {
            serverFailure = failure;
        }
    }

    private void checkRejectedOpenings(EntityPlayer owner, WorldServer world) {
        MaidGuiHandler handler = new MaidGuiHandler();
        int item = Item.getIdFromItem(BackpackExtensionFixture.ITEM);
        EntityPlayer stranger = new FakePlayer(world, new GameProfile(UUID.randomUUID(), "UiOtherOwner"));
        stranger.setPosition(owner.posX, owner.posY, owner.posZ);
        require(
            handler.getServerGuiElement(MaidGuiHandler.BACKPACK, stranger, world, entityId, item, 0) == null,
            "backpack opening rejects wrong owner");
        double x = owner.posX;
        double y = owner.posY;
        double z = owner.posZ;
        owner.setPosition(x + 100, y, z);
        try {
            require(
                handler.getServerGuiElement(MaidGuiHandler.BACKPACK, owner, world, entityId, item, 0) == null,
                "backpack opening rejects distant owner");
        } finally {
            owner.setPosition(x, y, z);
        }
        require(
            handler.getServerGuiElement(
                MaidGuiHandler.BACKPACK,
                owner,
                world,
                entityId,
                Item.getIdFromItem(ModItems.FURNACE_BACKPACK),
                0) == null,
            "backpack opening rejects stale equipment ID");
        System.out.println("MAID_UI_ENTRY_REJECTED_OPENINGS_PASS cases=3");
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
                "MaidUiEntry-" + System.currentTimeMillis(),
                "Maid UI entry",
                new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT));
            if (serverFailure != null) throw new AssertionError("integrated server fixture", serverFailure);
            require(ticks < 12000, "UI fixture global timeout");
            if (mc.theWorld == null || mc.thePlayer == null || entityId < 0) return;
            if (!(mc.theWorld.getEntityByID(entityId) instanceof EntityMaid maid)) return;
            if (requestedCase < 0) {
                requestedCase = 0;
                phaseTick = ticks;
            }
            require(ticks - phaseTick < 600, "UI phase timeout case=" + caseIndex + " phase=" + phase);
            if (preparedCase != caseIndex) return;
            switch (phase) {
                case 0 -> {
                    if (ticks - phaseTick < 15 || !BACKPACKS[caseIndex].equals(maid.getMaidBackpackId())
                        || mc.currentScreen != null
                        || mc.thePlayer.getHeldItem() != null) return;
                    mc.thePlayer.setSneaking(false);
                    mc.thePlayer.inventory.currentItem = 0;
                    mc.playerController.interactWithEntitySendPacket(mc.thePlayer, maid);
                    next(1);
                }
                case 1 -> {
                    if (!mainReady(mc)) return;
                    if (caseIndex == 5 && mc.thePlayer.openContainer instanceof MaidBackpackContainer furnace
                        && (furnace.getFlame() <= 0 || furnace.getCooking() <= 0)) return;
                    if (caseIndex == 6 && maid.getBackpackFluidAmount() != 5000) return;
                    checkMain(mc);
                    screenshotScreen = mc.currentScreen;
                    screenshotName = String
                        .format("%02d-ui-%s.png", caseIndex + 1, caseIndex == 8 ? "extension" : BACKPACKS[caseIndex]);
                    screenshotFrames = 0;
                    next(2);
                }
                case 2 -> {
                    if (screenshotScreen != null) return;
                    click(mc, MaidTabButton.class, 144, 5);
                    next(3);
                }
                case 3 -> {
                    if (!(mc.currentScreen instanceof GuiMaidConfig) || !paired(mc)) return;
                    click(mc, MaidTabButton.class, 94, 5);
                    next(4);
                }
                case 4 -> {
                    if (!mainReady(mc)) return;
                    checkMain(mc);
                    click(mc, MaidTabButton.class, 119, 5);
                    next(5);
                }
                case 5 -> {
                    if (!(mc.currentScreen instanceof GuiMaidTaskConfig) || !paired(mc)) return;
                    click(mc, MaidTabButton.class, 94, 5);
                    next(6);
                }
                case 6 -> {
                    if (!mainReady(mc)) return;
                    checkMain(mc);
                    click(mc, TextureButton.class, 85, 97);
                    next(7);
                }
                case 7 -> {
                    if (!(mc.currentScreen instanceof GuiMaid)
                        || !(mc.thePlayer.openContainer instanceof MaidBaubleContainer)
                        || !paired(mc)) return;
                    click(mc, TextureButton.class, 85, 97);
                    next(8);
                }
                case 8 -> {
                    if (!mainReady(mc)) return;
                    checkMain(mc);
                    click(mc, TextureButton.class, 62, 14);
                    next(9);
                }
                case 9 -> {
                    if (!(mc.currentScreen instanceof GuiMaidSkin) || ticks - phaseTick < 3) return;
                    Method key = GuiMaidSkin.class.getDeclaredMethod("keyTyped", char.class, int.class);
                    key.setAccessible(true);
                    key.invoke(mc.currentScreen, '\0', Keyboard.KEY_ESCAPE);
                    next(10);
                }
                case 10 -> {
                    if (!mainReady(mc)) return;
                    checkMain(mc);
                    if (caseIndex == 1) {
                        int slot = emeraldSlot(mc.thePlayer.openContainer, false, mc.thePlayer);
                        mc.playerController.windowClick(mc.thePlayer.openContainer.windowId, slot, 0, 1, mc.thePlayer);
                        next(11);
                    } else finishCase(mc);
                }
                case 11 -> {
                    Snapshot current = snapshot;
                    if (current == null || current.playerEmeralds != 3
                        || current.maidEmeralds != 0
                        || count(mc.thePlayer.inventory) != 3) return;
                    int slot = emeraldSlot(mc.thePlayer.openContainer, true, mc.thePlayer);
                    mc.playerController.windowClick(mc.thePlayer.openContainer.windowId, slot, 0, 1, mc.thePlayer);
                    next(12);
                }
                case 12 -> {
                    Snapshot current = snapshot;
                    if (current == null || current.playerEmeralds != 0
                        || current.maidEmeralds != 3
                        || count(mc.thePlayer.inventory) != 0
                        || visibleEmeralds(mc.thePlayer.openContainer) != 3) return;
                    itemRoundTrip = true;
                    System.out.println("MAID_UI_ENTRY_ITEM_ROUND_TRIP_PASS amount=3");
                    finishCase(mc);
                }
                case 13 -> {
                    Snapshot current = snapshot;
                    if (!invalidated || current == null
                        || !current.playerInventory
                        || mc.currentScreen != null
                        || mc.thePlayer.openContainer != mc.thePlayer.inventoryContainer) return;
                    require(itemRoundTrip, "actual slot transfer round trip completed");
                    Files.writeString(
                        mc.mcDataDir.toPath()
                            .resolve("result.txt"),
                        "PASS",
                        StandardCharsets.UTF_8);
                    System.out.println("MAID_UI_ENTRY_COMPLETE_PASS backpacks=" + BACKPACKS.length + " screenshots=9");
                    done = true;
                    mc.shutdown();
                }
                default -> throw new AssertionError("unknown phase " + phase);
            }
        } catch (Throwable failure) {
            fail(mc, failure);
        }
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
                "saved rendered screenshot");
            System.out.println("MAID_UI_ENTRY_SCREENSHOT_PASS " + screenshotName);
            screenshotScreen = null;
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    private void finishCase(Minecraft mc) {
        System.out.println(
            "MAID_UI_ENTRY_BACKPACK_PASS id=" + BACKPACKS[caseIndex]
                + " slots="
                + mc.thePlayer.openContainer.inventorySlots.size());
        if (caseIndex == BACKPACKS.length - 1) {
            invalidate = true;
            next(13);
        } else {
            mc.thePlayer.closeScreen();
            requestedCase = ++caseIndex;
            next(0);
        }
    }

    private boolean mainReady(Minecraft mc) {
        return mc.currentScreen instanceof GuiMaid && !(mc.thePlayer.openContainer instanceof MaidBaubleContainer)
            && paired(mc);
    }

    private boolean paired(Minecraft mc) {
        Snapshot current = snapshot;
        if (!(mc.currentScreen instanceof GuiContainer) || current == null
            || current.windowId <= 0
            || current.windowId != mc.thePlayer.openContainer.windowId
            || !current.backpack.equals(BACKPACKS[caseIndex])) return false;
        require(current.slots == mc.thePlayer.openContainer.inventorySlots.size(), "paired native slot counts");
        return true;
    }

    private void checkMain(Minecraft mc) throws Exception {
        checkResolution(mc);
        Container open = mc.thePlayer.openContainer;
        Class<?> clientType = caseIndex == 0 ? MaidContainer.class : MaidBackpackContainer.class;
        require(open.getClass() == clientType, "expected client main container for " + BACKPACKS[caseIndex]);
        if (caseIndex == BACKPACKS.length - 1) require(
            mc.currentScreen instanceof BackpackExtensionClientSmoke.ProbeGui,
            "custom client GUI factory is reachable from the real owner interaction and returns");
        String serverType = caseIndex == BACKPACKS.length - 1 ? BackpackExtensionFixture.ProbeContainer.class.getName()
            : clientType.getName();
        require(snapshot.type.equals(serverType), "expected server main container for " + BACKPACKS[caseIndex]);
        int expectedSlots = switch (caseIndex) {
            case 0 -> 48;
            case 1, 8 -> 54;
            case 2 -> 66;
            case 3 -> 78;
            case 4 -> 70;
            case 5 -> 63;
            case 6 -> 62;
            case 7 -> 75;
            default -> throw new AssertionError("unknown backpack case");
        };
        require(open.inventorySlots.size() == expectedSlots, "native slot count for " + BACKPACKS[caseIndex]);
        if (caseIndex == 7) {
            int baseSlots = 0;
            int enderSlots = 0;
            EntityMaid maid = (EntityMaid) mc.theWorld.getEntityByID(entityId);
            for (Slot slot : open.inventorySlots) {
                if (slot.inventory == maid.getMaidInventory() && slot.getSlotIndex() >= 6 && slot.getSlotIndex() < 12)
                    ++baseSlots;
                if (slot.inventory == mc.thePlayer.getInventoryEnderChest()) ++enderSlots;
            }
            require(
                baseSlots == 6 && enderSlots == 27,
                "ender page retains six maid base slots and 27 private ender slots");
        }
        if (open instanceof MaidBackpackContainer backpack)
            require(BACKPACKS[caseIndex].equals(backpack.getBackpackId()), "current backpack is displayed");
        GuiButton main = buttonAt(mc, MaidTabButton.class, 94, 5);
        require(
            !main.enabled && !main.mousePressed(mc, main.xPosition + 2, main.yPosition + 2),
            "MAIN is selected and cannot reopen itself");
    }

    private static void checkResolution(Minecraft mc) {
        ScaledResolution scaled = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        require(
            mc.currentScreen.width == scaled.getScaledWidth() && mc.currentScreen.height == scaled.getScaledHeight(),
            "screen uses actual logical resolution");
        require(scaled.getScaledHeight() >= 256, "complete maid sheet fits at GUI scale 1");
    }

    private static void click(Minecraft mc, Class<? extends GuiButton> type, int x, int y) throws Exception {
        GuiButton button = buttonAt(mc, type, x, y);
        require(button.visible && button.enabled, "production widget is clickable at " + x + "," + y);
        require(
            button.mousePressed(mc, button.xPosition + 2, button.yPosition + 2),
            "production widget processes click");
    }

    @SuppressWarnings("unchecked")
    private static GuiButton buttonAt(Minecraft mc, Class<? extends GuiButton> type, int x, int y) throws Exception {
        GuiScreen screen = mc.currentScreen;
        Field field = GuiScreen.class.getDeclaredField("buttonList");
        field.setAccessible(true);
        int left = (screen.width - 256) / 2;
        int top = (screen.height - 256) / 2;
        for (GuiButton button : (List<GuiButton>) field.get(screen)) {
            if (type.isInstance(button) && button.xPosition == left + x && button.yPosition == top + y) return button;
        }
        throw new AssertionError("missing native widget " + type.getSimpleName() + " at " + x + "," + y);
    }

    private static int emeraldSlot(Container container, boolean playerSlot, EntityPlayer player) {
        for (Slot slot : container.inventorySlots) {
            ItemStack stack = slot.getStack();
            if ((slot.inventory == player.inventory) == playerSlot && stack != null && stack.getItem() == Items.emerald)
                return slot.slotNumber;
        }
        throw new AssertionError("missing synchronized emerald stack player=" + playerSlot);
    }

    private static int count(net.minecraft.inventory.IInventory inventory) {
        int total = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == Items.emerald) total += stack.stackSize;
        }
        return total;
    }

    private static int visibleEmeralds(Container container) {
        int total = 0;
        for (Slot slot : container.inventorySlots) {
            ItemStack stack = slot.getStack();
            if (stack != null && stack.getItem() == Items.emerald) total += stack.stackSize;
        }
        return total;
    }

    private void next(int nextPhase) {
        phase = nextPhase;
        phaseTick = ticks;
    }

    private void fail(Minecraft mc, Throwable failure) {
        failure.printStackTrace();
        System.out.println("MAID_UI_ENTRY_FAIL case=" + caseIndex + " phase=" + phase);
        done = true;
        mc.shutdown();
    }

    private static void require(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }

    private record Snapshot(String type, int slots, int windowId, String backpack, int playerEmeralds, int maidEmeralds,
        boolean playerInventory) {}
}
