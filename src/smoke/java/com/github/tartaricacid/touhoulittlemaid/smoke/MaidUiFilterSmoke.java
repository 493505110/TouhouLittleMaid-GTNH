package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S2FPacketSetSlot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.gui.WirelessIOContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.WirelessIOInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.util.WirelessIOHelper;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Native C08/C0E UI-09 regression: blacklist placement, one-item limits and conservation. */
@SideOnly(Side.CLIENT)
public final class MaidUiFilterSmoke {

    private volatile boolean prepared;
    private volatile boolean done;
    private volatile Throwable serverFailure;
    private volatile Snapshot serverState;
    private volatile boolean requestHotbarSync;
    private volatile boolean sentHotbarSync;
    private ItemStack beforeHotbarSync;
    private Set<String> originalBlacklist;
    private int serverTicks;
    private int ticks;
    private int phase;
    private int phaseTick;
    private int earliestServerTick;
    private int lastNbtDiagnosticTick;

    static void install() {
        FMLCommonHandler.instance()
            .bus()
            .register(new MaidUiFilterSmoke());
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            EntityPlayer player = (EntityPlayer) world.playerEntities.get(0);
            if (!prepared) {
                world.getGameRules()
                    .setOrCreateGameRule("doMobSpawning", "false");
                world.getGameRules()
                    .setOrCreateGameRule("doDaylightCycle", "false");
                world.setWorldTime(1000);
                originalBlacklist = GeneralConfig.maidBackpackBlacklist;
                GeneralConfig.maidBackpackBlacklist = Set.of("minecraft:apple");
                for (int slot = 0; slot < player.inventory.getSizeInventory(); slot++) {
                    player.inventory.setInventorySlotContents(slot, null);
                }
                player.inventory.currentItem = 0;
                player.inventory.setInventorySlotContents(0, new ItemStack(ModItems.WIRELESS_IO));
                player.inventory.setInventorySlotContents(9, new ItemStack(Items.apple, 4));
                player.inventory.setInventorySlotContents(10, new ItemStack(Items.emerald, 12));
                player.inventoryContainer.detectAndSendChanges();
                prepared = true;
            }
            Container open = player.openContainer;
            if (requestHotbarSync && !sentHotbarSync && player instanceof EntityPlayerMP serverPlayer) {
                // Exercise vanilla's window-0 hotbar route, which bypasses the open custom container.
                serverPlayer.playerNetServerHandler.sendPacket(
                    new S2FPacketSetSlot(
                        0,
                        36 + player.inventory.currentItem,
                        player.getHeldItem()
                            .copy()));
                sentHotbarSync = true;
            }
            int filterApples = 0;
            int filterEmeralds = 0;
            boolean singles = true;
            if (open instanceof WirelessIOContainer) {
                for (int index = 0; index < ItemWirelessIO.FILTER_LIST_SIZE; index++) {
                    ItemStack stack = open.getSlot(index)
                        .getStack();
                    if (stack == null) continue;
                    singles &= stack.stackSize == 1;
                    if (stack.getItem() == Items.apple) filterApples += stack.stackSize;
                    if (stack.getItem() == Items.emerald) filterEmeralds += stack.stackSize;
                }
            }
            serverState = new Snapshot(
                ++serverTicks,
                open.windowId,
                open instanceof WirelessIOContainer,
                count(player.inventory, Items.apple),
                count(player.inventory, Items.emerald),
                amount(player.inventory.getItemStack(), Items.apple),
                amount(player.inventory.getItemStack(), Items.emerald),
                filterApples,
                filterEmeralds,
                singles,
                storedCount(player.getHeldItem(), Items.emerald));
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
            mc.gameSettings.renderDistanceChunks = 3;
            mc.gameSettings.limitFramerate = 120;
            if (ticks == 40) mc.launchIntegratedServer(
                "MaidUiFilter-" + System.currentTimeMillis(),
                "Maid UI filter",
                new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT));
            require(ticks < 6000, "UI filter global timeout");
            if (serverFailure != null) throw new AssertionError("UI filter integrated server", serverFailure);
            if (!prepared || mc.theWorld == null || mc.thePlayer == null) return;
            if (phase == 0) {
                if (mc.currentScreen != null || !ItemWirelessIO.isWirelessIO(mc.thePlayer.getHeldItem())
                    || count(mc.thePlayer.inventory, Items.apple) != 4
                    || count(mc.thePlayer.inventory, Items.emerald) != 12) return;
                mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem());
                next(1);
                return;
            }
            require(ticks - phaseTick < 600, "UI filter phase timeout " + phase);
            Snapshot state = serverState;
            if (!(mc.thePlayer.openContainer instanceof WirelessIOContainer container) || state == null
                || !state.wireless
                || state.windowId != container.windowId
                || state.tick < earliestServerTick) return;
            switch (phase) {
                case 1 -> {
                    require(
                        container.getWirelessIO() == mc.thePlayer.getHeldItem(),
                        "native full slot snapshot rebinds the client's held wireless IO");
                    require(
                        !container.getSlot(0)
                            .isItemValid(new ItemStack(Items.apple)),
                        "client blacklist slot rule");
                    require(
                        container.getSlot(0)
                            .isItemValid(new ItemStack(Items.emerald)),
                        "client allowed slot rule");
                    require(
                        container.getSlot(0)
                            .getSlotStackLimit() == 1,
                        "one-item filter limit");
                    click(mc, 9, 0);
                    next(2);
                }
                case 2 -> {
                    if (!matches(mc, state, 0, 4, 12, 0, 0)) return;
                    click(mc, 0, 0);
                    next(3);
                }
                case 3 -> {
                    require(
                        matches(mc, state, 0, 4, 12, 0, 0),
                        "normal placement rejects blacklisted item without loss");
                    click(mc, 9, 0);
                    next(4);
                }
                case 4 -> {
                    if (!matches(mc, state, 4, 0, 12, 0, 0)) return;
                    click(mc, 9, 1);
                    next(5);
                }
                case 5 -> {
                    require(
                        matches(mc, state, 4, 0, 12, 0, 0),
                        "shift placement rejects blacklisted item without loss");
                    click(mc, 10, 1);
                    next(6);
                }
                case 6 -> {
                    if (!matches(mc, state, 4, 0, 3, 0, 9)) return;
                    require(
                        state.singles && state.storedEmeralds == 9,
                        "server filter slots and item NBT store single items");
                    if (!awaitStoredFilter(mc, container, state, 9)) return;
                    require(
                        storedCount(mc.thePlayer.getHeldItem(), Items.emerald) == 9,
                        "client item NBT receives nine filter items");
                    click(mc, 10, 1);
                    next(7);
                }
                case 7 -> {
                    require(
                        matches(mc, state, 4, 0, 3, 0, 9),
                        "full filter rejects additional shift transfer without loss");
                    click(mc, 0, 1);
                    next(8);
                }
                case 8 -> {
                    if (!matches(mc, state, 4, 0, 4, 0, 8)) return;
                    click(mc, 10, 0);
                    next(9);
                }
                case 9 -> {
                    if (!matches(mc, state, 4, 0, 0, 4, 8)) return;
                    click(mc, 0, 0);
                    next(10);
                }
                case 10 -> {
                    if (!matches(mc, state, 4, 0, 0, 3, 9)) return;
                    require(state.singles, "normal insertion honors one-item limit");
                    click(mc, 10, 0);
                    next(11);
                }
                case 11 -> {
                    if (!matches(mc, state, 4, 0, 3, 0, 9)) return;
                    if (!awaitStoredFilter(mc, container, state, 9)) return;
                    checkFilterMatching(mc.thePlayer.getHeldItem());
                    beforeHotbarSync = mc.thePlayer.getHeldItem();
                    requestHotbarSync = true;
                    next(12);
                }
                case 12 -> {
                    if (!sentHotbarSync || mc.thePlayer.getHeldItem() == beforeHotbarSync) return;
                    require(
                        storedCount(mc.thePlayer.getHeldItem(), Items.emerald) == 9,
                        "window-zero hotbar update preserves the authoritative filter");
                    click(mc, 0, 1);
                    require(
                        container.getWirelessIO() == mc.thePlayer.getHeldItem(),
                        "next predicted click rebinds the replacement hotbar stack");
                    next(13);
                }
                case 13 -> {
                    if (!matches(mc, state, 4, 0, 4, 0, 8)) return;
                    if (!awaitStoredFilter(mc, container, state, 8)) return;
                    click(mc, 10, 1);
                    next(14);
                }
                case 14 -> {
                    if (!matches(mc, state, 4, 0, 3, 0, 9)) return;
                    if (!awaitStoredFilter(mc, container, state, 9)) return;
                    System.out.println("MAID_UI_FILTER_HOTBAR_RESYNC_PASS clientServerNbt=true");
                    for (int slot = 0; slot < ItemWirelessIO.FILTER_LIST_SIZE; slot++) click(mc, slot, 1);
                    next(15);
                }
                case 15 -> {
                    if (!matches(mc, state, 4, 0, 12, 0, 0)) return;
                    require(state.storedEmeralds == 0, "server filter removal persists to item NBT");
                    if (!awaitStoredFilter(mc, container, state, 0)) return;
                    require(ItemWirelessIO.isWirelessIO(mc.thePlayer.getHeldItem()), "held wireless IO remains locked");
                    mc.thePlayer.closeScreen();
                    GeneralConfig.maidBackpackBlacklist = originalBlacklist;
                    Files.writeString(
                        mc.mcDataDir.toPath()
                            .resolve("result.txt"),
                        "PASS",
                        StandardCharsets.UTF_8);
                    System.out.println(
                        "MAID_UI_FILTER_COMPLETE_PASS normalReject=true shiftReject=true singleSlots=9 conservation=16 filterModes=2");
                    done = true;
                    mc.shutdown();
                }
                default -> throw new AssertionError("unknown UI filter phase " + phase);
            }
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.out.println("MAID_UI_FILTER_FAIL phase=" + phase);
            if (originalBlacklist != null) GeneralConfig.maidBackpackBlacklist = originalBlacklist;
            done = true;
            mc.shutdown();
        }
    }

    private boolean awaitStoredFilter(Minecraft mc, WirelessIOContainer container, Snapshot state, int expected) {
        int heldCount = storedCount(mc.thePlayer.getHeldItem(), Items.emerald);
        int containerCount = storedCount(container.getWirelessIO(), Items.emerald);
        if (heldCount == expected && containerCount == expected) return true;
        if (lastNbtDiagnosticTick == 0 || ticks - lastNbtDiagnosticTick >= 20) {
            System.out.println(
                "MAID_UI_FILTER_NBT_WAIT phase=" + phase
                    + " elapsed="
                    + (ticks - phaseTick)
                    + " server="
                    + state.storedEmeralds
                    + " held="
                    + heldCount
                    + " container="
                    + containerCount
                    + " sameStack="
                    + (mc.thePlayer.getHeldItem() == container.getWirelessIO()));
            lastNbtDiagnosticTick = ticks;
        }
        require(
            ticks - phaseTick < 100,
            "filter NBT did not converge: expected=" + expected
                + " server="
                + state.storedEmeralds
                + " held="
                + heldCount
                + " container="
                + containerCount);
        return false;
    }

    private static boolean matches(Minecraft mc, Snapshot state, int playerApples, int cursorApples, int playerEmeralds,
        int cursorEmeralds, int filterEmeralds) {
        require(state.playerApples + state.cursorApples + state.filterApples == 4, "server apple conservation");
        require(
            state.playerEmeralds + state.cursorEmeralds + state.filterEmeralds == 12,
            "server emerald conservation");
        Container container = mc.thePlayer.openContainer;
        int clientFilterApples = 0;
        int clientFilterEmeralds = 0;
        for (int index = 0; index < ItemWirelessIO.FILTER_LIST_SIZE; index++) {
            ItemStack stack = container.getSlot(index)
                .getStack();
            clientFilterApples += amount(stack, Items.apple);
            clientFilterEmeralds += amount(stack, Items.emerald);
            require(stack == null || stack.stackSize == 1, "client one-item filter slots");
        }
        return state.playerApples == playerApples && state.cursorApples == cursorApples
            && state.playerEmeralds == playerEmeralds
            && state.cursorEmeralds == cursorEmeralds
            && state.filterApples == 0
            && state.filterEmeralds == filterEmeralds
            && count(mc.thePlayer.inventory, Items.apple) == playerApples
            && amount(mc.thePlayer.inventory.getItemStack(), Items.apple) == cursorApples
            && count(mc.thePlayer.inventory, Items.emerald) == playerEmeralds
            && amount(mc.thePlayer.inventory.getItemStack(), Items.emerald) == cursorEmeralds
            && clientFilterApples == 0
            && clientFilterEmeralds == filterEmeralds;
    }

    private static void checkFilterMatching(ItemStack wirelessIO) throws Exception {
        Method allow = WirelessIOHelper.class
            .getDeclaredMethod("allowMove", ItemStack.class, boolean.class, IInventory.class);
        allow.setAccessible(true);
        WirelessIOInventory filter = new WirelessIOInventory(wirelessIO.copy());
        require(
            (Boolean) allow.invoke(null, new ItemStack(Items.emerald), false, filter),
            "whitelist matches stored filter");
        require(
            !(Boolean) allow.invoke(null, new ItemStack(Items.apple), false, filter),
            "whitelist rejects unlisted item");
        require(
            !(Boolean) allow.invoke(null, new ItemStack(Items.emerald), true, filter),
            "blacklist rejects stored filter");
        require(
            (Boolean) allow.invoke(null, new ItemStack(Items.apple), true, filter),
            "blacklist accepts unlisted item");
    }

    private static void click(Minecraft mc, int slot, int mode) {
        mc.playerController.windowClick(mc.thePlayer.openContainer.windowId, slot, 0, mode, mc.thePlayer);
    }

    private void next(int nextPhase) {
        phase = nextPhase;
        phaseTick = ticks;
        Snapshot state = serverState;
        earliestServerTick = state == null ? 0 : state.tick + 3;
    }

    private static int count(IInventory inventory, Item item) {
        int total = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++)
            total += amount(inventory.getStackInSlot(slot), item);
        return total;
    }

    private static int storedCount(ItemStack wirelessIO, Item item) {
        int total = 0;
        for (ItemStack stack : ItemWirelessIO.getFilterList(wirelessIO)) total += amount(stack, item);
        return total;
    }

    private static int amount(ItemStack stack, Item item) {
        return stack != null && stack.getItem() == item ? stack.stackSize : 0;
    }

    private static void require(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
    }

    private record Snapshot(int tick, int windowId, boolean wireless, int playerApples, int playerEmeralds,
        int cursorApples, int cursorEmeralds, int filterApples, int filterEmeralds, boolean singles,
        int storedEmeralds) {}
}
