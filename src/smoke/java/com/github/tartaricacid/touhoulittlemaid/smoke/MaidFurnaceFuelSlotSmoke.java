package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackFurnace;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBackpackContainer;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native container clicks check per-item bucket limits without restricting ordinary furnace fuels. */
@Mod(
    modid = "tlm_furnace_fuel_slot_smoke",
    name = "Maid furnace fuel slot smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidFurnaceFuelSlotSmoke {

    private EntityPlayerMP player;
    private EntityMaid maid;
    private BackpackFurnace furnace;
    private MaidBackpackContainer menu;
    private int fuelSlot;
    private int storageSlot;
    private int ticks;
    private int checks;
    private int scenarios;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            prepare();
            ordinaryFuel();
            bucketClick(0);
            bucketClick(1);
            bucketMerge();
            cursorSwap();
            hotbarSwap();
            shiftBuckets();
            dragBuckets(false);
            dragBuckets(true);
            dragThenHotbar();
            collectAndThrow();
            armorHotbar();
            System.out.println(
                "MAID_FURNACE_FUEL_SLOT_PASS scenarios=" + this.scenarios
                    + " checks="
                    + this.checks
                    + " nativeSlotClick=true bucketLimit=1 coalLimit=64 left=true right=true hotbar=true shift=true drag=true collect=true");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_FURNACE_FUEL_SLOT_FAIL " + failure);
            finish("FAIL");
        }
    }

    private void prepare() {
        MinecraftServer server = MinecraftServer.getServer();
        WorldServer world = server.worldServerForDimension(0);
        world.theChunkProviderServer.loadChunk(2, 2);
        this.player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "FuelSlot"),
            new ItemInWorldManager(world));
        this.player.setPosition(36.5, 80, 36.5);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        this.player.playerNetServerHandler = new NetHandlerPlayServer(server, network, this.player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        require(world.spawnEntityInWorld(this.player), "native owner joins world");
        this.maid = new EntityMaid(world);
        this.maid.setPosition(38.5, 80, 36.5);
        this.maid.setMaidOwner(this.player);
        this.maid.setNoAi(true);
        this.maid.setPickupEnabled(false);
        this.maid.setMaidBackpackId("furnace_backpack");
        this.furnace = this.maid.getBackpackFurnace();
        this.menu = new MaidBackpackContainer(
            this.player.inventory,
            this.maid,
            BackpackManager.find("furnace_backpack"));
        this.player.openContainer = this.menu;
        require(this.menu.canInteractWith(this.player), "production furnace menu accepts owner");
        this.fuelSlot = findSlot(this.furnace, 1);
        this.storageSlot = findSlot(this.maid.getMaidInventory(), MaidInventory.EQUIPMENT_SLOTS);
    }

    private int findSlot(net.minecraft.inventory.IInventory inventory, int index) {
        for (int i = 0; i < this.menu.inventorySlots.size(); i++) {
            Slot slot = this.menu.inventorySlots.get(i);
            if (slot.inventory == inventory && slot.getSlotIndex() == index) return i;
        }
        throw new AssertionError("missing production slot " + index);
    }

    private void clear() {
        this.menu.slotClick(-999, 2, 5, this.player);
        this.player.inventory.setItemStack(null);
        for (int i = 0; i < this.player.inventory.getSizeInventory(); i++)
            this.player.inventory.setInventorySlotContents(i, null);
        for (int i = 0; i < this.maid.getMaidInventory()
            .getSizeInventory(); i++)
            this.maid.getMaidInventory()
                .setInventorySlotContents(i, null);
        for (int i = 0; i < 3; i++) this.furnace.setInventorySlotContents(i, null);
        this.furnace.resetProgress();
    }

    private ItemStack buckets(int count) {
        ItemStack stack = new ItemStack(Items.bucket, count);
        stack.setStackDisplayName("Fuel slot buckets");
        return stack;
    }

    private void ordinaryFuel() {
        clear();
        ItemStack coal = new ItemStack(Items.coal, 64, 1);
        coal.setStackDisplayName("Charcoal fuel");
        this.player.inventory.setItemStack(coal.copy());
        this.menu.slotClick(this.fuelSlot, 0, 0, this.player);
        require(matches(this.furnace.getStackInSlot(1), coal, 64), "ordinary charcoal can fill all 64 fuel slots");
        require(this.player.inventory.getItemStack() == null, "all ordinary fuel leaves cursor");
        clear();
        this.player.inventory.setItemStack(new ItemStack(Items.lava_bucket));
        this.menu.slotClick(this.fuelSlot, 0, 0, this.player);
        require(
            this.furnace.getStackInSlot(1)
                .getItem() == Items.lava_bucket,
            "lava bucket remains valid fuel");
        clear();
        this.player.inventory.setItemStack(new ItemStack(Items.stick, 64));
        this.menu.slotClick(this.fuelSlot, 0, 0, this.player);
        require(this.furnace.getStackInSlot(1).stackSize == 64, "ordinary sticks retain full fuel capacity");
        clear();
        this.player.inventory.setItemStack(new ItemStack(Items.iron_ingot, 12));
        this.menu.slotClick(this.fuelSlot, 0, 0, this.player);
        require(this.furnace.getStackInSlot(1) == null, "nonfuel nonbucket remains rejected");
        require(this.player.inventory.getItemStack().stackSize == 12, "rejected item stays on cursor");
        scenario("ordinary fuels and invalid item");
    }

    private void bucketClick(int button) {
        clear();
        ItemStack expected = buckets(16);
        this.player.inventory.setItemStack(expected.copy());
        this.menu.slotClick(this.fuelSlot, button, 0, this.player);
        require(
            matches(this.furnace.getStackInSlot(1), expected, 1),
            "native bucket click puts exactly one button=" + button);
        require(
            matches(this.player.inventory.getItemStack(), expected, 15),
            "native bucket click retains fifteen with NBT");
        this.player.inventory.setItemStack(null);
        this.menu.slotClick(this.fuelSlot, 0, 0, this.player);
        require(this.furnace.getStackInSlot(1) == null, "native pickup removes bucket");
        require(matches(this.player.inventory.getItemStack(), expected, 1), "native pickup retains bucket NBT");
        scenario("bucket ordinary click button=" + button);
    }

    private void bucketMerge() {
        clear();
        ItemStack expected = buckets(16);
        this.furnace.setInventorySlotContents(1, buckets(1));
        this.player.inventory.setItemStack(expected.copy());
        this.menu.slotClick(this.fuelSlot, 0, 0, this.player);
        require(matches(this.furnace.getStackInSlot(1), expected, 1), "existing bucket cannot grow");
        require(
            matches(this.player.inventory.getItemStack(), expected, 16),
            "full bucket slot does not consume cursor");
        scenario("bucket merge cap");
    }

    private void cursorSwap() {
        clear();
        this.furnace.setInventorySlotContents(1, buckets(1));
        ItemStack coal = new ItemStack(Items.coal, 64);
        this.player.inventory.setItemStack(coal.copy());
        this.menu.slotClick(this.fuelSlot, 0, 0, this.player);
        require(matches(this.furnace.getStackInSlot(1), coal, 64), "coal swap uses incoming fuel's full limit");
        require(matches(this.player.inventory.getItemStack(), buckets(1), 1), "coal swap returns old bucket");
        this.player.inventory.setItemStack(buckets(16));
        this.menu.slotClick(this.fuelSlot, 0, 0, this.player);
        require(matches(this.furnace.getStackInSlot(1), coal, 64), "oversized different cursor cannot swap into slot");
        require(this.player.inventory.getItemStack().stackSize == 16, "rejected large swap preserves bucket count");
        this.player.inventory.setItemStack(buckets(1));
        this.menu.slotClick(this.fuelSlot, 0, 0, this.player);
        require(matches(this.furnace.getStackInSlot(1), buckets(1), 1), "one bucket can swap with coal");
        require(matches(this.player.inventory.getItemStack(), coal, 64), "one-bucket swap returns all coal");
        scenario("cursor swaps respect incoming item limit");
    }

    private void hotbarSwap() {
        clear();
        this.player.inventory.setInventorySlotContents(0, buckets(16));
        this.menu.slotClick(this.fuelSlot, 0, 2, this.player);
        require(matches(this.furnace.getStackInSlot(1), buckets(1), 1), "number key inserts only one bucket");
        require(
            matches(this.player.inventory.getStackInSlot(0), buckets(15), 15),
            "number key retains source remainder");
        this.menu.slotClick(this.fuelSlot, 1, 2, this.player);
        require(this.furnace.getStackInSlot(1) == null, "empty hotbar number key extracts bucket");
        require(matches(this.player.inventory.getStackInSlot(1), buckets(1), 1), "hotbar extraction preserves NBT");
        ItemStack coal = new ItemStack(Items.coal, 64);
        this.player.inventory.setInventorySlotContents(2, coal.copy());
        this.player.inventory.setItemStack(buckets(1));
        this.menu.slotClick(this.fuelSlot, 2, 2, this.player);
        require(
            matches(this.furnace.getStackInSlot(1), coal, 64),
            "hotbar coal uses its own limit despite carried bucket");
        require(
            matches(this.player.inventory.getItemStack(), buckets(1), 1),
            "hotbar action preserves unrelated cursor");
        this.player.inventory.setItemStack(null);
        this.menu.slotClick(this.fuelSlot, 0, 2, this.player);
        require(
            matches(this.furnace.getStackInSlot(1), buckets(1), 1),
            "stacked hotbar can replace occupied fuel with one bucket");
        require(countPlayer(Items.coal) == 64, "old hotbar-swap fuel returns once to player");
        require(countPlayer(Items.bucket) == 15, "hotbar swaps conserve all bucket remainders");
        scenario("native hotbar swaps and extraction");
    }

    private void shiftBuckets() {
        clear();
        for (int i = 0; i < this.maid.getMaidInventory()
            .getAvailableMaxIndex(); i++) {
            this.maid.getMaidInventory()
                .setInventorySlotContents(i, new ItemStack(Items.stick, 64));
        }
        this.player.inventory.setInventorySlotContents(9, buckets(16));
        this.menu.slotClick(0, 0, 1, this.player);
        require(
            matches(this.furnace.getStackInSlot(1), buckets(1), 1),
            "shift insertion respects bucket-specific limit");
        require(countPlayer(Items.bucket) == 15, "shift leaves rejected remainder in player inventory");
        this.menu.slotClick(this.fuelSlot, 0, 1, this.player);
        require(
            this.furnace.getStackInSlot(1) == null && countPlayer(Items.bucket) == 16,
            "shift extraction conserves buckets");
        clear();
        ItemStack coal = new ItemStack(Items.coal, 64);
        this.player.inventory.setInventorySlotContents(9, coal.copy());
        this.player.inventory.setItemStack(buckets(1));
        this.menu.slotClick(0, 0, 1, this.player);
        require(
            matches(this.furnace.getStackInSlot(1), coal, 64),
            "shift coal uses incoming fuel limit despite cursor bucket");
        require(
            matches(this.player.inventory.getItemStack(), buckets(1), 1),
            "shift does not change unrelated carried bucket");
        scenario("native shift insertion and extraction");
    }

    private void dragBuckets(boolean right) {
        clear();
        this.player.inventory.setItemStack(buckets(16));
        int kind = right ? 4 : 0;
        this.menu.slotClick(-999, kind, 5, this.player);
        this.menu.slotClick(this.fuelSlot, kind + 1, 5, this.player);
        this.menu.slotClick(this.storageSlot, kind + 1, 5, this.player);
        this.menu.slotClick(-999, kind + 2, 5, this.player);
        require(matches(this.furnace.getStackInSlot(1), buckets(1), 1), "drag clamps only fuel bucket slot");
        int ordinary = right ? 1 : 8;
        require(
            matches(
                this.maid.getMaidInventory()
                    .getStackInSlot(MaidInventory.EQUIPMENT_SLOTS),
                buckets(ordinary),
                ordinary),
            "drag retains normal storage bucket capacity");
        require(
            matches(this.player.inventory.getItemStack(), buckets(15 - ordinary), 15 - ordinary),
            "drag conserves carried count");
        scenario("native bucket drag right=" + right);
    }

    private void dragThenHotbar() {
        clear();
        this.player.inventory.setInventorySlotContents(0, buckets(16));
        this.player.inventory.setItemStack(new ItemStack(Items.coal, 64));
        this.menu.slotClick(-999, 0, 5, this.player);
        this.menu.slotClick(this.fuelSlot, 1, 5, this.player);
        this.menu.slotClick(this.fuelSlot, 0, 2, this.player);
        require(
            this.furnace.getStackInSlot(1) == null && this.player.inventory.getStackInSlot(0).stackSize == 16,
            "first hotbar action aborts active drag without transfer");
        this.menu.slotClick(this.fuelSlot, 0, 2, this.player);
        require(
            matches(this.furnace.getStackInSlot(1), buckets(1), 1),
            "next hotbar action works after native drag reset");
        require(this.player.inventory.getItemStack().stackSize == 64, "drag reset keeps ordinary fuel cursor");
        scenario("native drag cancellation before hotbar");
    }

    private void collectAndThrow() {
        clear();
        this.furnace.setInventorySlotContents(1, buckets(1));
        this.player.inventory.setItemStack(buckets(2));
        this.menu.slotClick(0, 0, 6, this.player);
        require(
            this.furnace.getStackInSlot(1) == null && this.player.inventory.getItemStack().stackSize == 3,
            "double-click collection extracts bucket normally");
        this.player.inventory.setItemStack(null);
        this.furnace.setInventorySlotContents(1, buckets(1));
        this.menu.slotClick(this.fuelSlot, 0, 4, this.player);
        require(this.furnace.getStackInSlot(1) == null, "native throw removes one accepted bucket");
        scenario("native collect and throw");
    }

    private int countPlayer(net.minecraft.item.Item item) {
        int count = 0;
        for (ItemStack stack : this.player.inventory.mainInventory)
            if (stack != null && stack.getItem() == item) count += stack.stackSize;
        return count;
    }

    private void armorHotbar() {
        clear();
        int head = findSlot(this.maid.getMaidInventory(), MaidInventory.HEAD);
        ItemStack pumpkins = new ItemStack(Blocks.pumpkin, 3);
        pumpkins.setStackDisplayName("Armor hotbar control");
        this.player.inventory.setInventorySlotContents(0, pumpkins.copy());
        this.menu.slotClick(head, 0, 2, this.player);
        require(
            matches(
                this.maid.getMaidInventory()
                    .getStackInSlot(MaidInventory.HEAD),
                pumpkins,
                1),
            "inherited armor hotbar still equips exactly one");
        require(matches(this.player.inventory.getStackInSlot(0), pumpkins, 2), "armor hotbar retains source remainder");
        this.menu.slotClick(head, 1, 2, this.player);
        require(
            this.maid.getMaidInventory()
                .getStackInSlot(MaidInventory.HEAD) == null,
            "inherited armor hotbar extracts normally");
        require(matches(this.player.inventory.getStackInSlot(1), pumpkins, 1), "armor extraction retains NBT");
        scenario("inherited armor hotbar control");
    }

    private static boolean matches(ItemStack actual, ItemStack expected, int count) {
        return actual != null && actual.stackSize == count
            && actual.isItemEqual(expected)
            && ItemStack.areItemStackTagsEqual(actual, expected);
    }

    private void scenario(String label) {
        ++this.scenarios;
        System.out.println("MAID_FURNACE_FUEL_SLOT_CASE " + label + " PASS");
    }

    private void require(boolean condition, String message) {
        ++this.checks;
        if (!condition) throw new AssertionError(message);
    }

    private void finish(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write furnace fuel slot result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
