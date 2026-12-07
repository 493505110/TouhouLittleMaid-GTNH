package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.ItemFluidContainer;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBackpackContainer;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native slots and production maid ticks verify tank result routing and full-inventory conservation. */
@Mod(
    modid = "tlm_tank_container_smoke",
    name = "Maid tank container smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidTankContainerSmoke {

    private final ItemFluidContainer canister = new ItemFluidContainer(0, 2000);
    private WorldServer world;
    private EntityPlayerMP player;
    private EntityMaid maid;
    private BackpackTank tank;
    private MaidInventory inventory;
    private MaidBackpackContainer menu;
    private int ticks, checks, scenarios;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        this.canister.setMaxStackSize(1);
        GameRegistry.registerItem(this.canister, "native_fluid_canister");
    }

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
            bucketInput();
            bucketOutput();
            blocked(false, false);
            blocked(true, false);
            handFallback(MaidInventory.MAIN_HAND);
            handFallback(MaidInventory.OFF_HAND);
            mergeResult();
            partialCanister();
            fillCanister();
            blocked(false, true);
            blocked(true, true);
            blacklistedResult();
            pendingReload();
            System.out.println(
                "MAID_TANK_CONTAINER_PASS scenarios=" + this.scenarios
                    + " checks="
                    + this.checks
                    + " entry=native-container/maid-living-tick fluids=registry/interface results=backpack/hands/merge full=preserved nbt=true");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_TANK_CONTAINER_FAIL " + failure);
            finish("FAIL");
        }
    }

    private void prepare() {
        MinecraftServer server = MinecraftServer.getServer();
        this.world = server.worldServerForDimension(0);
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        this.world.theChunkProviderServer.loadChunk(2, 2);
        this.player = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "TankContainer"),
            new ItemInWorldManager(this.world));
        this.player.setPosition(36.5, 80, 36.5);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        this.player.playerNetServerHandler = new NetHandlerPlayServer(server, network, this.player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        require(this.world.spawnEntityInWorld(this.player), "native world resolves the menu owner");
    }

    private void reset(int water, boolean full) {
        this.player.inventory.setItemStack(null);
        this.maid = new EntityMaid(this.world);
        this.maid.setPosition(36.5, 80, 36.5);
        this.maid.setMaidOwner(this.player);
        this.maid.setNoAi(true);
        this.maid.setPickupEnabled(false);
        this.maid.setMaidBackpackId("tank_backpack");
        this.tank = this.maid.getBackpackTank();
        this.inventory = this.maid.getMaidInventory();
        if (full) {
            for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < this.inventory.getAvailableMaxIndex(); slot++) {
                this.inventory.setInventorySlotContents(slot, new ItemStack(Items.stick, 64));
            }
            this.inventory.setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.stick, 64));
            this.inventory.setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.stick, 64));
        }
        ItemStack bag = new ItemStack(ModItems.TANK_BACKPACK);
        if (water > 0) BackpackTank.writeToItem(bag, new FluidStack(FluidRegistry.WATER, water));
        this.tank.readFromItem(bag);
        this.menu = new MaidBackpackContainer(this.player.inventory, this.maid, BackpackManager.find("tank_backpack"));
        require(this.menu.canInteractWith(this.player), "production tank menu accepts nearby owner");
    }

    private void bucketInput() {
        reset(0, false);
        insert(0, new ItemStack(Items.water_bucket));
        this.maid.onLivingUpdate();
        require(water() == 1000 && this.tank.getStackInSlot(0) == null, "water enters the tank and input slot clears");
        require(
            count(Items.bucket) == 1 && count(Items.water_bucket) == 0,
            "empty bucket returns to ordinary available inventory");
        require(
            this.inventory.getStackInSlot(MaidInventory.EQUIPMENT_SLOTS)
                .getItem() == Items.bucket,
            "empty storage has priority over empty hands");
        scenario("registry input result returns to backpack");
    }

    private void bucketOutput() {
        reset(1000, false);
        insert(1, new ItemStack(Items.bucket));
        this.maid.onLivingUpdate();
        require(water() == 0 && this.tank.getStackInSlot(1) == null, "water fills a bucket and output slot clears");
        require(
            count(Items.water_bucket) == 1 && count(Items.bucket) == 0,
            "filled bucket returns to ordinary available inventory");
        scenario("registry output result returns to backpack");
    }

    private void blocked(boolean output, boolean interfaceContainer) {
        reset(output ? 1000 : 0, true);
        ItemStack container = interfaceContainer ? canister(output ? 0 : 2000)
            : new ItemStack(output ? Items.bucket : Items.water_bucket);
        insert(output ? 1 : 0, container);
        ItemStack source = this.tank.getStackInSlot(output ? 1 : 0)
            .copy();
        ItemStack[] original = snapshot();
        this.maid.onLivingUpdate();
        require(water() == (output ? 1000 : 0), "full result inventory prevents any fluid transfer");
        require(
            ItemStack.areItemStacksEqual(source, this.tank.getStackInSlot(output ? 1 : 0)),
            "blocked conversion preserves source quantity and NBT");
        unchanged(original);
        scenario("full inventory output=" + output + " interface=" + interfaceContainer);
    }

    private void handFallback(int hand) {
        reset(0, true);
        this.inventory.setInventorySlotContents(hand, null);
        insert(0, new ItemStack(Items.water_bucket));
        this.maid.onLivingUpdate();
        require(
            water() == 1000 && this.tank.getStackInSlot(0) == null,
            "one free hand can accept the conversion result");
        require(
            this.inventory.getStackInSlot(hand)
                .getItem() == Items.bucket,
            "result falls back to the available hand");
        require(
            this.inventory
                .getStackInSlot(hand == MaidInventory.MAIN_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND)
                .getItem() == Items.stick,
            "occupied second hand is preserved");
        scenario("full backpack falls back to hand " + hand);
    }

    private void blacklistedResult() {
        reset(0, false);
        insert(0, new ItemStack(Items.water_bucket));
        Set<String> previous = GeneralConfig.maidBackpackBlacklist;
        ItemStack[] original = snapshot();
        try {
            GeneralConfig.maidBackpackBlacklist = Collections.singleton("minecraft:bucket");
            this.maid.onLivingUpdate();
            require(
                water() == 0 && this.tank.getStackInSlot(0)
                    .getItem() == Items.water_bucket,
                "blacklisted result preserves source and tank even with empty storage and hands");
            unchanged(original);
        } finally {
            GeneralConfig.maidBackpackBlacklist = previous;
        }
        this.maid.onLivingUpdate();
        require(
            water() == 1000 && this.tank.getStackInSlot(0) == null && count(Items.bucket) == 1,
            "removing the result blacklist permits the existing tick retry");
        scenario("result blacklist and retry");
    }

    private void mergeResult() {
        reset(0, true);
        this.inventory.setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, new ItemStack(Items.bucket, 15));
        insert(0, new ItemStack(Items.water_bucket));
        this.maid.onLivingUpdate();
        require(
            water() == 1000 && this.tank.getStackInSlot(0) == null,
            "matching partial stack provides result capacity");
        require(
            this.inventory.getStackInSlot(MaidInventory.EQUIPMENT_SLOTS).stackSize == 16,
            "empty bucket merges up to its native stack limit");
        scenario("result merges into existing stack");
    }

    private void partialCanister() {
        reset(9500, false);
        insert(0, canister(2000));
        this.maid.onLivingUpdate();
        ItemStack result = findCanister();
        require(
            water() == BackpackTank.CAPACITY && this.tank.getStackInSlot(0) == null,
            "interface transfer respects remaining tank capacity");
        require(
            result != null && this.canister.getFluid(result).amount == 1500,
            "partly drained canister returns to ordinary inventory");
        require("Named canister".equals(result.getDisplayName()), "interface conversion preserves unrelated item NBT");
        scenario("native fluid interface partial drain");
    }

    private void fillCanister() {
        reset(750, false);
        insert(1, canister(0));
        this.maid.onLivingUpdate();
        ItemStack result = findCanister();
        require(
            water() == 0 && this.tank.getStackInSlot(1) == null,
            "interface output drains only the available fluid");
        require(
            result != null && this.canister.getFluid(result).amount == 750,
            "partly filled canister returns to ordinary inventory");
        require("Named canister".equals(result.getDisplayName()), "interface filling preserves unrelated item NBT");
        scenario("native fluid interface partial fill");
    }

    private void pendingReload() {
        reset(0, true);
        insert(0, new ItemStack(Items.water_bucket));
        NBTTagCompound saved = new NBTTagCompound();
        this.tank.write(saved);
        this.tank.read(saved);
        require(
            water() == 0 && this.tank.getStackInSlot(0)
                .getItem() == Items.water_bucket,
            "existing NBT format restores pending source without converting it");
        this.maid.onLivingUpdate();
        require(
            water() == 0 && this.tank.getStackInSlot(0)
                .getItem() == Items.water_bucket,
            "restored full inventory still blocks transfer");
        this.inventory.setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, null);
        this.maid.onLivingUpdate();
        require(
            water() == 1000 && this.tank.getStackInSlot(0) == null && count(Items.bucket) == 1,
            "existing tick retry completes after result capacity becomes available");
        scenario("pending container NBT and existing tick retry");
    }

    private ItemStack canister(int amount) {
        ItemStack result = new ItemStack(this.canister).setStackDisplayName("Named canister");
        if (amount > 0) this.canister.fill(result, new FluidStack(FluidRegistry.WATER, amount), true);
        return result;
    }

    private void insert(int inventoryIndex, ItemStack stack) {
        this.player.inventory.setItemStack(stack.copy());
        for (int index = 0; index < this.menu.inventorySlots.size(); index++) {
            Slot slot = this.menu.inventorySlots.get(index);
            if (slot.inventory == this.tank && slot.getSlotIndex() == inventoryIndex) {
                require(slot.isItemValid(stack), "native tank slot accepts the fluid container");
                this.menu.slotClick(index, 0, 0, this.player);
                require(
                    this.player.inventory.getItemStack() == null && this.tank.getStackInSlot(inventoryIndex) != null,
                    "native click inserts exactly one source container");
                return;
            }
        }
        throw new AssertionError("missing production tank slot " + inventoryIndex);
    }

    private int water() {
        return this.tank.getFluid() == null ? 0 : this.tank.getFluid().amount;
    }

    private ItemStack findCanister() {
        for (int slot = 0; slot < this.inventory.getAvailableMaxIndex(); slot++) {
            ItemStack stack = this.inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == this.canister) return stack;
        }
        return null;
    }

    private int count(Item item) {
        int total = 0;
        for (int slot = 0; slot < this.inventory.getAvailableMaxIndex(); slot++) {
            ItemStack stack = this.inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) total += stack.stackSize;
        }
        return total;
    }

    private ItemStack[] snapshot() {
        ItemStack[] result = new ItemStack[this.inventory.getSizeInventory()];
        for (int slot = 0; slot < result.length; slot++) {
            ItemStack stack = this.inventory.getStackInSlot(slot);
            result[slot] = stack == null ? null : stack.copy();
        }
        return result;
    }

    private void unchanged(ItemStack[] expected) {
        for (int slot = 0; slot < expected.length; slot++) {
            require(
                ItemStack.areItemStacksEqual(expected[slot], this.inventory.getStackInSlot(slot)),
                "blocked simulation preserves ordinary inventory slot " + slot);
        }
    }

    private void scenario(String message) {
        ++this.scenarios;
        System.out.println("MAID_TANK_CONTAINER_CASE " + message + " PASS");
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
            throw new IllegalStateException("write tank container smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
