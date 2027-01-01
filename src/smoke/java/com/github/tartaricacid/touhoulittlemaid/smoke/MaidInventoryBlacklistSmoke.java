package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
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

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackFurnace;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBackpackContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidContainer;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native menu clicks verify insertion policy and safe extraction after a configuration change. */
@Mod(
    modid = "tlm_inventory_blacklist_smoke",
    name = "Maid inventory blacklist smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidInventoryBlacklistSmoke {

    private final Set<String> blocked = new HashSet<>(
        Arrays.asList("minecraft:diamond", "minecraft:iron_ore", "minecraft:iron_helmet"));
    private EntityPlayerMP player;
    private EntityMaid maid;
    private MaidInventory inventory;
    private BackpackFurnace furnace;
    private Set<String> originalBlacklist;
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
        this.originalBlacklist = GeneralConfig.maidBackpackBlacklist;
        try {
            prepare();
            directHandClicks();
            shiftHandClicks();
            furnaceClicks();
            furnaceShiftClicks();
            configurationChange();
            armorPolicy();
            System.out.println(
                "MAID_INVENTORY_BLACKLIST_PASS scenarios=" + this.scenarios
                    + " checks="
                    + this.checks
                    + " nativeSlotClick=true shift=true hand/off/furnace=true whitelist=true oldExtraction=true armor=true nbt=true");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_INVENTORY_BLACKLIST_FAIL " + failure);
            finish("FAIL");
        } finally {
            GeneralConfig.maidBackpackBlacklist = this.originalBlacklist;
        }
    }

    private void prepare() {
        MinecraftServer server = MinecraftServer.getServer();
        WorldServer world = server.worldServerForDimension(0);
        world.theChunkProviderServer.loadChunk(2, 2);
        this.player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "Blacklist"),
            new ItemInWorldManager(world));
        this.player.setPosition(36.5, 80, 36.5);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        this.player.playerNetServerHandler = new NetHandlerPlayServer(server, network, this.player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        require(world.spawnEntityInWorld(this.player), "native world accepts owner");
        this.maid = new EntityMaid(world);
        this.maid.setPosition(36.5, 80, 36.5);
        this.maid.setMaidOwner(this.player);
        this.maid.setNoAi(true);
        this.maid.setPickupEnabled(false);
        this.inventory = this.maid.getMaidInventory();
        this.furnace = this.maid.getBackpackFurnace();
        GeneralConfig.maidBackpackBlacklist = this.blocked;
    }

    private MaidContainer mainMenu() {
        this.maid.setMaidBackpackId("empty");
        MaidContainer menu = new MaidContainer(this.player.inventory, this.maid);
        this.player.openContainer = menu;
        require(menu.canInteractWith(this.player), "native main menu accepts owner");
        return menu;
    }

    private MaidBackpackContainer furnaceMenu() {
        this.maid.setMaidBackpackId("furnace_backpack");
        MaidBackpackContainer menu = new MaidBackpackContainer(
            this.player.inventory,
            this.maid,
            BackpackManager.find("furnace_backpack"));
        this.player.openContainer = menu;
        require(menu.canInteractWith(this.player), "native furnace menu accepts owner");
        return menu;
    }

    private void clear() {
        for (int slot = 0; slot < this.inventory.getSizeInventory(); slot++) {
            this.inventory.setInventorySlotContents(slot, null);
        }
        for (int slot = 0; slot < this.player.inventory.getSizeInventory(); slot++) {
            this.player.inventory.setInventorySlotContents(slot, null);
        }
        this.player.inventory.setItemStack(null);
        for (int slot = 0; slot < this.furnace.getSizeInventory(); slot++) {
            this.furnace.setInventorySlotContents(slot, null);
        }
        this.furnace.resetProgress();
    }

    private void directHandClicks() {
        clear();
        MaidContainer menu = mainMenu();
        for (int slot : new int[] { MaidInventory.MAIN_HAND, MaidInventory.OFF_HAND, MaidInventory.EQUIPMENT_SLOTS }) {
            this.player.inventory.setItemStack(tagged(new ItemStack(Items.diamond, 3)));
            menu.slotClick(slot(menu, this.inventory, slot), 0, 0, this.player);
            require(this.inventory.getStackInSlot(slot) == null, "blacklisted manual target remains empty: " + slot);
            require(
                matches(this.player.inventory.getItemStack(), Items.diamond, 3),
                "rejected cursor preserves stack/NBT");
            this.player.inventory.setItemStack(tagged(new ItemStack(Items.emerald, 2)));
            menu.slotClick(slot(menu, this.inventory, slot), 0, 0, this.player);
            require(
                matches(this.inventory.getStackInSlot(slot), Items.emerald, 2),
                "white manual target accepts stack/NBT");
            require(this.player.inventory.getItemStack() == null, "accepted cursor empties");
        }
        scenario("manual hand/off/storage blacklist and whitelist");
    }

    private void shiftHandClicks() {
        clear();
        MaidContainer menu = mainMenu();
        this.player.inventory.setInventorySlotContents(9, tagged(new ItemStack(Items.diamond, 4)));
        menu.slotClick(0, 0, 1, this.player);
        require(
            matches(this.player.inventory.getStackInSlot(9), Items.diamond, 4),
            "blacklisted shift source preserved");
        require(emptyMaid(), "shift cannot bypass into either hand or storage");
        this.player.inventory.setInventorySlotContents(9, tagged(new ItemStack(Items.emerald, 4)));
        menu.slotClick(0, 0, 1, this.player);
        require(this.player.inventory.getStackInSlot(9) == null, "whitelisted shift removes source");
        require(
            matches(this.inventory.getStackInSlot(MaidInventory.MAIN_HAND), Items.emerald, 4),
            "whitelisted shift still fills main hand");
        scenario("native main shift insertion");
    }

    private void furnaceClicks() {
        clear();
        MaidBackpackContainer menu = furnaceMenu();
        int input = slot(menu, this.furnace, 0);
        Item ironOre = Item.getItemFromBlock(Blocks.iron_ore);
        this.player.inventory.setItemStack(tagged(new ItemStack(Blocks.iron_ore, 5)));
        menu.slotClick(input, 0, 0, this.player);
        require(this.furnace.getStackInSlot(0) == null, "blacklisted furnace input stays empty");
        require(matches(this.player.inventory.getItemStack(), ironOre, 5), "furnace rejection retains cursor/NBT");
        this.player.inventory.setItemStack(tagged(new ItemStack(Blocks.sand, 2)));
        menu.slotClick(input, 0, 0, this.player);
        require(
            matches(this.furnace.getStackInSlot(0), Item.getItemFromBlock(Blocks.sand), 2),
            "white furnace input accepts");
        require(this.player.inventory.getItemStack() == null, "white furnace cursor empties");
        this.furnace.setInventorySlotContents(1, new ItemStack(Items.coal));
        this.furnace.updateEntity();
        require(this.furnace.isBurning() && this.furnace.furnaceCookTime == 1, "white recipe still begins smelting");
        scenario("manual furnace input and white recipe");
    }

    private void furnaceShiftClicks() {
        clear();
        MaidBackpackContainer menu = furnaceMenu();
        this.player.inventory.setInventorySlotContents(9, tagged(new ItemStack(Blocks.iron_ore, 6)));
        menu.slotClick(0, 0, 1, this.player);
        require(
            matches(this.player.inventory.getStackInSlot(9), Item.getItemFromBlock(Blocks.iron_ore), 6),
            "blocked furnace shift source retained");
        require(
            this.furnace.getStackInSlot(0) == null && emptyMaid(),
            "blocked furnace shift cannot use fallback hands/storage");
        this.player.inventory.setInventorySlotContents(9, tagged(new ItemStack(Blocks.sand, 6)));
        menu.slotClick(0, 0, 1, this.player);
        require(this.player.inventory.getStackInSlot(9) == null, "white furnace shift removes source");
        require(
            matches(this.furnace.getStackInSlot(0), Item.getItemFromBlock(Blocks.sand), 6),
            "white furnace shift targets input");
        scenario("native furnace shift and fallback policy");
    }

    private void configurationChange() {
        clear();
        MaidBackpackContainer menu = furnaceMenu();
        GeneralConfig.maidBackpackBlacklist = Collections.emptySet();
        for (int inventorySlot : new int[] { MaidInventory.MAIN_HAND, MaidInventory.OFF_HAND,
            MaidInventory.EQUIPMENT_SLOTS }) {
            this.player.inventory.setItemStack(tagged(new ItemStack(Items.diamond, 3)));
            menu.slotClick(slot(menu, this.inventory, inventorySlot), 0, 0, this.player);
        }
        this.player.inventory.setItemStack(tagged(new ItemStack(Blocks.iron_ore, 7)));
        menu.slotClick(slot(menu, this.furnace, 0), 0, 0, this.player);
        GeneralConfig.maidBackpackBlacklist = this.blocked;
        for (int inventorySlot : new int[] { MaidInventory.MAIN_HAND, MaidInventory.OFF_HAND,
            MaidInventory.EQUIPMENT_SLOTS }) {
            require(
                matches(this.inventory.getStackInSlot(inventorySlot), Items.diamond, 3),
                "config refresh keeps old item/NBT");
            menu.slotClick(slot(menu, this.inventory, inventorySlot), 0, 0, this.player);
            require(
                matches(this.player.inventory.getItemStack(), Items.diamond, 3),
                "old blacklisted hand/storage remains removable");
            require(this.inventory.getStackInSlot(inventorySlot) == null, "old source cleared only by extraction");
            this.player.inventory.setItemStack(null);
        }
        NBTTagCompound saved = new NBTTagCompound();
        this.furnace.writeToNBT(saved);
        this.furnace.readFromNBT(saved);
        require(
            matches(this.furnace.getStackInSlot(0), Item.getItemFromBlock(Blocks.iron_ore), 7),
            "read saved input retains old blacklisted item/NBT");
        menu.slotClick(slot(menu, this.furnace, 0), 0, 1, this.player);
        require(this.furnace.getStackInSlot(0) == null, "shift extraction ignores insertion blacklist");
        ItemStack extracted = this.player.inventory.getStackInSlot(8);
        require(
            matches(extracted, Item.getItemFromBlock(Blocks.iron_ore), 7),
            "old furnace input reaches owner with all NBT/count");
        scenario("config change and old hand/off/storage/furnace extraction");
    }

    private void armorPolicy() {
        clear();
        MaidContainer menu = mainMenu();
        this.player.inventory.setItemStack(new ItemStack(Items.iron_helmet));
        menu.slotClick(slot(menu, this.inventory, MaidInventory.HEAD), 0, 0, this.player);
        require(
            this.inventory.getStackInSlot(MaidInventory.HEAD) != null,
            "armor keeps upstream equip policy independently of backpack blacklist");
        require(this.player.inventory.getItemStack() == null, "armor accepted without item loss");
        scenario("armor slot policy remains independent");
    }

    private boolean emptyMaid() {
        for (int slot = 0; slot < this.inventory.getSizeInventory(); slot++) {
            if (this.inventory.getStackInSlot(slot) != null) return false;
        }
        return true;
    }

    private static ItemStack tagged(ItemStack stack) {
        stack.setStackDisplayName("Preserve inventory metadata");
        return stack;
    }

    private static boolean matches(ItemStack stack, Item item, int count) {
        return stack != null && stack.getItem() == item
            && stack.stackSize == count
            && "Preserve inventory metadata".equals(stack.getDisplayName());
    }

    private static int slot(Container menu, IInventory inventory, int inventoryIndex) {
        for (int index = 0; index < menu.inventorySlots.size(); index++) {
            Slot slot = menu.inventorySlots.get(index);
            if (slot.inventory == inventory && slot.getSlotIndex() == inventoryIndex) return index;
        }
        throw new AssertionError("missing production slot " + inventoryIndex);
    }

    private void scenario(String name) {
        ++this.scenarios;
        System.out.println("MAID_INVENTORY_BLACKLIST_CASE " + name + " PASS");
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
            throw new IllegalStateException("write inventory blacklist smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
