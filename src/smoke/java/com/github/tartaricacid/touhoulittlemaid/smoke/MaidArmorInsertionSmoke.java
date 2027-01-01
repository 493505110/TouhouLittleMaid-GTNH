package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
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
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBackpackContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidContainer;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Real GUI slot clicks exercise Forge armor eligibility and the native single-item slot limit. */
@Mod(
    modid = "tlm_armor_insertion_smoke",
    name = "Maid armor insertion smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidArmorInsertionSmoke {

    private static final HookArmorItem HOOK_ARMOR = new HookArmorItem();

    private EntityPlayerMP player;
    private EntityMaid maid;
    private MaidInventory inventory;
    private MaidContainer menu;
    private int ticks;
    private int checks;
    private int scenarios;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        GameRegistry.registerItem(HOOK_ARMOR, "hook_armor");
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
        Set<String> originalBlacklist = GeneralConfig.maidBackpackBlacklist;
        try {
            prepare();
            GeneralConfig.maidBackpackBlacklist = new HashSet<>(
                Arrays.asList(
                    "minecraft:pumpkin",
                    "minecraft:skull",
                    "minecraft:iron_helmet",
                    "tlm_armor_insertion_smoke:hook_armor"));
            wearableHead(new ItemStack(Blocks.pumpkin, 3), "pumpkin");
            wearableHead(skull(), "skull");
            customHook();
            ordinaryArmor();
            shiftHead();
            hotkeyArmor();
            otherClickModes();
            backpackArmorHotkey();
            System.out.println(
                "MAID_ARMOR_INSERTION_PASS scenarios=" + this.scenarios
                    + " checks="
                    + this.checks
                    + " nativeSlotClick=true pumpkin/skull=true forgeHook=true ordinaryArmor=true wrongSlot=true singleItem=true shift=true hotkey=true drag=true collect=true blacklistIndependent=true");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_ARMOR_INSERTION_FAIL " + failure);
            finish("FAIL");
        } finally {
            GeneralConfig.maidBackpackBlacklist = originalBlacklist;
        }
    }

    private void prepare() {
        MinecraftServer server = MinecraftServer.getServer();
        WorldServer world = server.worldServerForDimension(0);
        world.theChunkProviderServer.loadChunk(2, 2);
        this.player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "ArmorHook"),
            new ItemInWorldManager(world));
        this.player.setPosition(36.5, 80, 36.5);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        this.player.playerNetServerHandler = new NetHandlerPlayServer(server, network, this.player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        require(world.spawnEntityInWorld(this.player), "native player is present");
        this.maid = new EntityMaid(world);
        this.maid.setPosition(36.5, 80, 36.5);
        this.maid.setMaidOwner(this.player);
        this.maid.setNoAi(true);
        this.maid.setPickupEnabled(false);
        this.inventory = this.maid.getMaidInventory();
        this.menu = new MaidContainer(this.player.inventory, this.maid);
        this.player.openContainer = this.menu;
        require(this.menu.canInteractWith(this.player), "production menu accepts owner");
    }

    private void clear() {
        for (int slot = 0; slot < this.inventory.getSizeInventory(); slot++) {
            this.inventory.setInventorySlotContents(slot, null);
        }
        for (int slot = 0; slot < this.player.inventory.getSizeInventory(); slot++) {
            this.player.inventory.setInventorySlotContents(slot, null);
        }
        this.player.inventory.setItemStack(null);
    }

    private void wearableHead(ItemStack wearable, String name) {
        clear();
        ItemStack original = wearable.copy();
        this.player.inventory.setItemStack(wearable);
        this.menu.slotClick(slot(MaidInventory.HEAD), 0, 0, this.player);
        ItemStack equipped = this.inventory.getStackInSlot(MaidInventory.HEAD);
        require(equipped != null && equipped.stackSize == 1, name + " equips exactly one");
        require(
            equipped.isItemEqual(original) && ItemStack.areItemStackTagsEqual(equipped, original),
            name + " preserves metadata/NBT");
        require(this.player.inventory.getItemStack().stackSize == 2, name + " cursor retains remainder");
        this.player.inventory.setItemStack(null);
        this.menu.slotClick(slot(MaidInventory.HEAD), 0, 0, this.player);
        require(this.inventory.getStackInSlot(MaidInventory.HEAD) == null, name + " is removable");
        require(this.player.inventory.getItemStack().stackSize == 1, name + " extraction count preserved");
        for (int wrong = MaidInventory.CHEST; wrong <= MaidInventory.FEET; wrong++) {
            this.player.inventory.setItemStack(original.copy());
            this.menu.slotClick(slot(wrong), 0, 0, this.player);
            require(this.inventory.getStackInSlot(wrong) == null, name + " rejected from wrong armor slot");
            require(this.player.inventory.getItemStack().stackSize == 3, name + " wrong slot retains full stack");
        }
        scenario("native head wearable " + name);
    }

    private static ItemStack skull() {
        ItemStack stack = new ItemStack(Items.skull, 3, 3);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("SkullOwner", "ArmorFixture");
        stack.setTagCompound(tag);
        return stack;
    }

    private void customHook() {
        clear();
        ItemStack wearable = new ItemStack(HOOK_ARMOR, 4);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("AllowWear", true);
        wearable.setTagCompound(tag);
        int callsBefore = HOOK_ARMOR.calls;
        this.player.inventory.setItemStack(wearable);
        this.menu.slotClick(slot(MaidInventory.CHEST), 0, 0, this.player);
        require(
            HOOK_ARMOR.calls > callsBefore && HOOK_ARMOR.lastEntity == this.maid,
            "Forge hook receives production maid");
        require(
            this.inventory.getStackInSlot(MaidInventory.CHEST).stackSize == 1,
            "non-ItemArmor hook equips one chest item");
        require(this.player.inventory.getItemStack().stackSize == 3, "custom stacked item preserves remainder");
        for (int wrong : new int[] { MaidInventory.HEAD, MaidInventory.LEGS, MaidInventory.FEET }) {
            this.player.inventory.setItemStack(wearable.copy());
            this.menu.slotClick(slot(wrong), 0, 0, this.player);
            require(this.inventory.getStackInSlot(wrong) == null, "custom hook rejects wrong armor position");
        }
        this.inventory.setInventorySlotContents(MaidInventory.CHEST, null);
        ItemStack denied = new ItemStack(HOOK_ARMOR, 2);
        this.player.inventory.setItemStack(denied);
        this.menu.slotClick(slot(MaidInventory.CHEST), 0, 0, this.player);
        require(
            this.inventory.getStackInSlot(MaidInventory.CHEST) == null && denied.stackSize == 2,
            "custom hook can reject same item without required NBT");
        scenario("Forge custom eligibility with entity and NBT");
    }

    private void ordinaryArmor() {
        clear();
        Item[] armor = { Items.iron_helmet, Items.iron_chestplate, Items.iron_leggings, Items.iron_boots };
        for (int armorType = 0; armorType < armor.length; armorType++) {
            int destination = MaidInventory.HEAD + armorType;
            this.player.inventory.setItemStack(new ItemStack(armor[armorType]));
            this.menu.slotClick(slot(destination), 0, 0, this.player);
            require(
                this.inventory.getStackInSlot(destination)
                    .getItem() == armor[armorType],
                "ordinary armor accepted in correct slot");
            require(this.player.inventory.getItemStack() == null, "ordinary armor cursor clears");
            for (int wrong = MaidInventory.HEAD; wrong <= MaidInventory.FEET; wrong++) {
                if (wrong == destination) continue;
                this.inventory.setInventorySlotContents(wrong, null);
                this.player.inventory.setItemStack(new ItemStack(armor[armorType]));
                this.menu.slotClick(slot(wrong), 0, 0, this.player);
                require(this.inventory.getStackInSlot(wrong) == null, "ordinary armor rejects wrong slot");
                require(this.player.inventory.getItemStack() != null, "rejected ordinary armor retained");
            }
        }
        scenario("four ordinary armor types and wrong slots");
    }

    private void shiftHead() {
        clear();
        this.inventory.setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.stick, 64));
        this.inventory.setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.stick, 64));
        this.player.inventory.setInventorySlotContents(9, new ItemStack(Blocks.pumpkin, 3));
        this.menu.slotClick(0, 0, 1, this.player);
        ItemStack equipped = this.inventory.getStackInSlot(MaidInventory.HEAD);
        require(
            equipped != null && equipped.getItem() == Item.getItemFromBlock(Blocks.pumpkin) && equipped.stackSize == 1,
            "shift equips exactly one pumpkin");
        require(
            this.player.inventory.getStackInSlot(9).stackSize == 2,
            "blacklisted storage fallback retains remaining pumpkins");
        this.menu.slotClick(slot(MaidInventory.HEAD), 0, 1, this.player);
        require(this.inventory.getStackInSlot(MaidInventory.HEAD) == null, "shift extraction clears head slot");
        int pumpkins = 0;
        for (int slot = 0; slot < this.player.inventory.getSizeInventory(); slot++) {
            ItemStack stack = this.player.inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == Item.getItemFromBlock(Blocks.pumpkin)) pumpkins += stack.stackSize;
        }
        require(pumpkins == 3, "shift round trip preserves total count");
        scenario("native shift one-item limit and extraction");
    }

    private int slot(int inventoryIndex) {
        for (int index = 0; index < this.menu.inventorySlots.size(); index++) {
            Slot slot = this.menu.inventorySlots.get(index);
            if (slot.inventory == this.inventory && slot.getSlotIndex() == inventoryIndex) return index;
        }
        throw new AssertionError("missing production armor slot " + inventoryIndex);
    }

    private void hotkeyArmor() {
        clear();
        ItemStack pumpkins = new ItemStack(Blocks.pumpkin, 3);
        pumpkins.setStackDisplayName("Hotkey pumpkins");
        ItemStack expectedPumpkin = pumpkins.copy();
        this.player.inventory.setInventorySlotContents(0, pumpkins);
        this.menu.slotClick(slot(MaidInventory.HEAD), 0, 2, this.player);
        require(
            stackMatches(this.inventory.getStackInSlot(MaidInventory.HEAD), expectedPumpkin, 1),
            "hotkey empty armor equips one with NBT");
        require(
            stackMatches(this.player.inventory.getStackInSlot(0), expectedPumpkin, 2),
            "hotkey leaves stacked remainder in original hotbar slot");
        this.player.inventory.setInventorySlotContents(1, null);
        this.menu.slotClick(slot(MaidInventory.HEAD), 1, 2, this.player);
        require(this.inventory.getStackInSlot(MaidInventory.HEAD) == null, "empty hotbar key extracts armor");
        require(
            stackMatches(this.player.inventory.getStackInSlot(1), expectedPumpkin, 1),
            "hotkey extraction preserves NBT and one item");

        clear();
        ItemStack oldSkull = skull();
        oldSkull.stackSize = 1;
        this.inventory.setInventorySlotContents(MaidInventory.HEAD, oldSkull.copy());
        this.player.inventory.setInventorySlotContents(0, expectedPumpkin.copy());
        this.menu.slotClick(slot(MaidInventory.HEAD), 0, 2, this.player);
        require(
            stackMatches(this.inventory.getStackInSlot(MaidInventory.HEAD), expectedPumpkin, 1),
            "stacked hotkey replaces occupied armor with one item");
        require(
            stackMatches(this.player.inventory.getStackInSlot(0), expectedPumpkin, 2),
            "occupied hotkey keeps remainder at source");
        require(countPlayer(oldSkull) == 1, "occupied hotkey returns old equipment to player with exact NBT");

        clear();
        this.inventory.setInventorySlotContents(MaidInventory.HEAD, oldSkull.copy());
        ItemStack helmet = new ItemStack(Items.iron_helmet);
        helmet.setStackDisplayName("Hotkey helmet");
        this.player.inventory.setInventorySlotContents(0, helmet);
        this.menu.slotClick(slot(MaidInventory.HEAD), 0, 2, this.player);
        require(
            stackMatches(this.inventory.getStackInSlot(MaidInventory.HEAD), helmet, 1),
            "single hotkey item replaces occupied armor");
        require(
            stackMatches(this.player.inventory.getStackInSlot(0), oldSkull, 1),
            "single-item swap puts previous armor in exact hotbar slot");

        clear();
        this.inventory.setInventorySlotContents(MaidInventory.HEAD, oldSkull.copy());
        this.player.inventory.setInventorySlotContents(0, new ItemStack(Items.stick, 3));
        this.menu.slotClick(slot(MaidInventory.HEAD), 0, 2, this.player);
        require(
            stackMatches(this.inventory.getStackInSlot(MaidInventory.HEAD), oldSkull, 1),
            "invalid hotkey leaves occupied armor untouched");
        require(
            this.player.inventory.getStackInSlot(0).stackSize == 3 && countPlayer(oldSkull) == 0,
            "invalid hotkey preserves source and does not extract armor");

        clear();
        for (int index = 0; index < 36; index++)
            this.player.inventory.setInventorySlotContents(index, new ItemStack(Items.stick, 64));
        this.inventory.setInventorySlotContents(MaidInventory.HEAD, oldSkull.copy());
        this.player.inventory.setInventorySlotContents(0, expectedPumpkin.copy());
        this.menu.slotClick(slot(MaidInventory.HEAD), 0, 2, this.player);
        require(
            stackMatches(this.inventory.getStackInSlot(MaidInventory.HEAD), expectedPumpkin, 1),
            "full player inventory still equips one hotkey item");
        require(
            stackMatches(this.player.inventory.getStackInSlot(0), expectedPumpkin, 2),
            "full player inventory keeps original hotbar remainder");
        int dropped = 0;
        for (EntityItem drop : this.maid.worldObj
            .getEntitiesWithinAABB(EntityItem.class, AxisAlignedBB.getBoundingBox(28, 72, 28, 45, 88, 45))) {
            if (stackMatches(drop.getEntityItem(), oldSkull, 1)) {
                dropped += drop.getEntityItem().stackSize;
                drop.setDead();
            }
        }
        require(
            dropped == 1 && countPlayer(oldSkull) == 0,
            "full-inventory replacement drops old equipment exactly once with NBT");

        clear();
        this.player.inventory.setInventorySlotContents(0, expectedPumpkin.copy());
        this.player.inventory.setItemStack(new ItemStack(Blocks.dirt, 4));
        this.menu.slotClick(-999, 0, 5, this.player);
        this.menu.slotClick(slot(MaidInventory.HEAD), 0, 2, this.player);
        require(
            this.inventory.getStackInSlot(MaidInventory.HEAD) == null
                && this.player.inventory.getStackInSlot(0).stackSize == 3,
            "hotkey during native drag only cancels drag");
        require(this.player.inventory.getItemStack().stackSize == 4, "interrupted drag retains cursor");
        this.menu.slotClick(slot(MaidInventory.HEAD), 0, 2, this.player);
        require(
            stackMatches(this.inventory.getStackInSlot(MaidInventory.HEAD), expectedPumpkin, 1),
            "hotkey works after native drag cancellation");
        scenario("native hotkeys with empty/occupied/full inventory and interrupted drag");
    }

    private void otherClickModes() {
        clear();
        ItemStack pumpkins = new ItemStack(Blocks.pumpkin, 5);
        this.player.inventory.setItemStack(pumpkins);
        this.menu.slotClick(-999, 0, 5, this.player);
        this.menu.slotClick(slot(MaidInventory.HEAD), 1, 5, this.player);
        this.menu.slotClick(-999, 2, 5, this.player);
        require(
            this.inventory.getStackInSlot(MaidInventory.HEAD).stackSize == 1,
            "native left drag respects one-item armor limit");
        require(this.player.inventory.getItemStack().stackSize == 4, "native left drag retains remainder");
        this.menu.slotClick(0, 0, 6, this.player);
        require(
            this.inventory.getStackInSlot(MaidInventory.HEAD) == null,
            "native double-click collection extracts armor");
        require(
            this.player.inventory.getItemStack().stackSize == 5,
            "native collection preserves total and adds nothing to armor");

        clear();
        this.player.inventory.setItemStack(new ItemStack(Blocks.pumpkin, 5));
        this.menu.slotClick(-999, 4, 5, this.player);
        this.menu.slotClick(slot(MaidInventory.HEAD), 5, 5, this.player);
        this.menu.slotClick(-999, 6, 5, this.player);
        require(
            this.inventory.getStackInSlot(MaidInventory.HEAD).stackSize == 1,
            "native right drag respects one-item armor limit");
        require(this.player.inventory.getItemStack().stackSize == 4, "native right drag retains remainder");

        clear();
        GeneralConfig.maidBackpackBlacklist = new HashSet<>();
        this.player.inventory.setInventorySlotContents(0, new ItemStack(Items.stick, 5));
        this.menu.slotClick(slot(MaidInventory.MAIN_HAND), 0, 2, this.player);
        require(
            this.inventory.getStackInSlot(MaidInventory.MAIN_HAND).stackSize == 5
                && this.player.inventory.getStackInSlot(0) == null,
            "ordinary hand hotkey keeps native full-stack behavior");
        this.player.inventory.setInventorySlotContents(1, new ItemStack(Items.apple, 4));
        this.menu.slotClick(0, 1, 2, this.player);
        require(
            this.player.inventory.getStackInSlot(9).stackSize == 4 && this.player.inventory.getStackInSlot(1) == null,
            "player inventory hotkey keeps native behavior");
        scenario("native drag/collection and unaffected hand/player shortcuts");
    }

    private int countPlayer(ItemStack expected) {
        int count = 0;
        for (int index = 0; index < this.player.inventory.getSizeInventory(); index++) {
            ItemStack stack = this.player.inventory.getStackInSlot(index);
            if (stack != null && stack.isItemEqual(expected) && ItemStack.areItemStackTagsEqual(stack, expected))
                count += stack.stackSize;
        }
        return count;
    }

    private void backpackArmorHotkey() {
        clear();
        this.maid.setMaidBackpackId("furnace_backpack");
        this.menu = new MaidBackpackContainer(
            this.player.inventory,
            this.maid,
            BackpackManager.find("furnace_backpack"));
        this.player.openContainer = this.menu;
        require(this.menu.canInteractWith(this.player), "production furnace menu accepts owner");
        ItemStack heads = skull();
        this.player.inventory.setInventorySlotContents(0, heads);
        this.menu.slotClick(slot(MaidInventory.HEAD), 0, 2, this.player);
        require(
            stackMatches(this.inventory.getStackInSlot(MaidInventory.HEAD), heads, 1),
            "backpack page shares hotkey armor limit and NBT");
        require(this.player.inventory.getStackInSlot(0).stackSize == 2, "backpack page preserves hotkey remainder");
        scenario("inherited production furnace armor hotkey");
    }

    private static boolean stackMatches(ItemStack actual, ItemStack expected, int count) {
        return actual != null && actual.stackSize == count
            && actual.isItemEqual(expected)
            && ItemStack.areItemStackTagsEqual(actual, expected);
    }

    private void scenario(String name) {
        ++this.scenarios;
        System.out.println("MAID_ARMOR_INSERTION_CASE " + name + " PASS");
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
            throw new IllegalStateException("write armor insertion smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static final class HookArmorItem extends Item {

        private int calls;
        private Entity lastEntity;

        @Override
        public boolean isValidArmor(ItemStack stack, int armorType, Entity entity) {
            ++this.calls;
            this.lastEntity = entity;
            return armorType == 1 && entity instanceof EntityMaid
                && stack.hasTagCompound()
                && stack.getTagCompound()
                    .getBoolean("AllowWear");
        }
    }
}
