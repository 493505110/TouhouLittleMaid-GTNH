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
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackFurnace;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBackpackContainer;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native container edits and production maid ticks verify furnace input progress ownership. */
@Mod(
    modid = "tlm_furnace_input_smoke",
    name = "Maid furnace input smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidFurnaceInputSmoke {

    private WorldServer world;
    private EntityPlayerMP player;
    private EntityMaid maid;
    private BackpackFurnace furnace;
    private MaidBackpackContainer menu;
    private int ticks, checks, scenarios;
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
            swapInput();
            changedTags();
            sameInputCount();
            otherSlots();
            emptyInput();
            reload();
            fuelOutage();
            coolWithoutReadyInput();
            resetWithinLitOrReadyBranch();
            System.out.println(
                "MAID_FURNACE_INPUT_PASS scenarios=" + this.scenarios
                    + " checks="
                    + this.checks
                    + " entry=native-container/maid-living-tick input=item/tag/count empty=true nbt=true fuelOutageDecay=true fuelResume=true litReadyBranches=true");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_FURNACE_INPUT_FAIL " + failure);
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
            new GameProfile(UUID.randomUUID(), "FurnaceInput"),
            new ItemInWorldManager(this.world));
        this.player.setPosition(36.5, 80, 36.5);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        this.player.playerNetServerHandler = new NetHandlerPlayServer(server, network, this.player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        require(this.world.spawnEntityInWorld(this.player), "native world resolves the menu owner");
        this.maid = new EntityMaid(this.world);
        this.maid.setPosition(36.5, 80, 36.5);
        this.maid.setMaidOwner(this.player);
        this.maid.setNoAi(true);
        this.maid.setPickupEnabled(false);
        this.maid.setMaidBackpackId("furnace_backpack");
        this.furnace = this.maid.getBackpackFurnace();
        this.menu = new MaidBackpackContainer(
            this.player.inventory,
            this.maid,
            BackpackManager.find("furnace_backpack"));
        require(this.menu.canInteractWith(this.player), "production furnace menu accepts its nearby owner");
    }

    private void swapInput() {
        reset(new ItemStack(Blocks.sand), 199);
        this.player.inventory.setItemStack(new ItemStack(Blocks.iron_ore));
        this.menu.slotClick(slot(0), 0, 0, this.player);
        require(
            this.furnace.getStackInSlot(0)
                .getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.iron_ore),
            "native swap places the new input");
        require(
            this.player.inventory.getItemStack()
                .getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.sand),
            "native swap returns the old input to the cursor");
        require(this.furnace.furnaceCookTime == 0, "different input cannot inherit 199 ticks of progress");
        this.maid.onLivingUpdate();
        require(
            this.furnace.furnaceCookTime == 1 && this.furnace.getStackInSlot(2) == null,
            "first production maid tick only starts the new recipe");
        for (int tick = 1; tick < 199; tick++) this.furnace.updateEntity();
        require(
            this.furnace.furnaceCookTime == 199 && this.furnace.getStackInSlot(2) == null,
            "new input requires its own first 199 ticks");
        this.maid.onLivingUpdate();
        require(
            this.furnace.getStackInSlot(0) == null && this.furnace.getStackInSlot(2)
                .getItem() == Items.iron_ingot,
            "the new input smelts once at tick 200");
        require(this.furnace.getStackInSlot(2).stackSize == 1, "exactly one new recipe result is produced");
        scenario("different-input native swap and full new recipe");
    }

    private void changedTags() {
        reset(new ItemStack(Blocks.iron_ore).setStackDisplayName("First ore"), 140);
        this.player.inventory.setItemStack(new ItemStack(Blocks.iron_ore).setStackDisplayName("Second ore"));
        this.menu.slotClick(slot(0), 0, 0, this.player);
        require(this.furnace.furnaceCookTime == 0, "same item with changed NBT starts a new cycle");
        require(
            "Second ore".equals(
                this.furnace.getStackInSlot(0)
                    .getDisplayName()),
            "native swap retains new input tags");
        require(
            "First ore".equals(
                this.player.inventory.getItemStack()
                    .getDisplayName()),
            "native swap preserves old input tags");
        scenario("input NBT change");
    }

    private void sameInputCount() {
        reset(new ItemStack(Blocks.iron_ore, 2), 123);
        this.menu.getSlot(slot(0))
            .putStack(new ItemStack(Blocks.iron_ore, 5));
        require(
            this.furnace.furnaceCookTime == 123 && this.furnace.getStackInSlot(0).stackSize == 5,
            "native slot setter preserves progress for count-only input changes");
        this.player.inventory.setItemStack(new ItemStack(Blocks.iron_ore, 2));
        this.menu.slotClick(slot(0), 0, 0, this.player);
        require(
            this.furnace.furnaceCookTime == 123 && this.furnace.getStackInSlot(0).stackSize == 7,
            "native click merging the same input preserves progress");
        scenario("same input count changes");
    }

    private void otherSlots() {
        reset(new ItemStack(Blocks.iron_ore), 117);
        this.menu.getSlot(slot(1))
            .putStack(new ItemStack(Items.coal, 2));
        require(this.furnace.furnaceCookTime == 117, "fuel replacement does not reset input progress");
        this.menu.getSlot(slot(2))
            .putStack(new ItemStack(Items.iron_ingot));
        require(this.furnace.furnaceCookTime == 117, "output update does not reset input progress");
        this.menu.slotClick(slot(2), 0, 0, this.player);
        require(
            this.furnace.furnaceCookTime == 117 && this.furnace.getStackInSlot(2) == null,
            "normal output extraction preserves the active input cycle");
        scenario("fuel and output changes");
    }

    private void emptyInput() {
        reset(new ItemStack(Blocks.iron_ore), 92);
        this.menu.slotClick(slot(0), 0, 0, this.player);
        require(
            this.furnace.getStackInSlot(0) == null && this.furnace.furnaceCookTime == 0,
            "native removal of the last input clears progress immediately");
        require(
            this.player.inventory.getItemStack()
                .getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.iron_ore),
            "input extraction returns its item");
        scenario("remove input");
    }

    private void reload() {
        reset(new ItemStack(Blocks.iron_ore, 3), 173);
        NBTTagCompound saved = new NBTTagCompound();
        this.furnace.writeToNBT(saved);
        BackpackFurnace restored = new EntityMaid(this.world).getBackpackFurnace();
        restored.readFromNBT(saved);
        require(restored.furnaceCookTime == 173, "NBT loading restores progress after using the input setter");
        require(
            restored.furnaceBurnTime == 1000 && restored.getStackInSlot(0).stackSize == 3,
            "NBT loading preserves burning and input quantity");
        restored.updateEntity();
        require(
            restored.furnaceCookTime == 174 && restored.getStackInSlot(2) == null,
            "restored recipe continues without resetting");
        scenario("NBT active cycle");
    }

    private void reset(ItemStack input, int progress) {
        this.player.inventory.setItemStack(null);
        for (int index = 0; index < 3; index++) this.furnace.setInventorySlotContents(index, null);
        this.furnace.setInventorySlotContents(0, input);
        this.furnace.furnaceBurnTime = this.furnace.currentItemBurnTime = 1000;
        this.furnace.furnaceCookTime = progress;
    }

    private void fuelOutage() {
        reset(new ItemStack(Blocks.iron_ore), 199);
        this.furnace.furnaceBurnTime = 1;
        this.maid.onLivingUpdate();
        require(
            this.furnace.furnaceBurnTime == 0 && this.furnace.furnaceCookTime == 197,
            "fuel exhaustion decrements progress by two instead of clearing the cycle");
        require(this.furnace.getStackInSlot(2) == null, "exhausted final fuel tick cannot smelt an output");
        this.furnace.updateEntity();
        require(this.furnace.furnaceCookTime == 195, "continued fuel outage decays another two ticks");
        this.menu.getSlot(slot(1))
            .putStack(new ItemStack(Items.coal));
        require(this.furnace.furnaceCookTime == 195, "native refuelling retains the partially cooled cycle");
        this.maid.onLivingUpdate();
        require(
            this.furnace.isBurning() && this.furnace.furnaceCookTime == 196 && this.furnace.getStackInSlot(1) == null,
            "production maid tick consumes one coal and resumes the retained cycle");
        for (int i = 0; i < 3; i++) this.furnace.updateEntity();
        require(
            this.furnace.furnaceCookTime == 199 && this.furnace.getStackInSlot(2) == null,
            "resumed recipe still waits until its own progress reaches 200");
        this.maid.onLivingUpdate();
        require(
            this.furnace.furnaceCookTime == 0 && this.furnace.getStackInSlot(0) == null
                && this.furnace.getStackInSlot(2)
                    .getItem() == Items.iron_ingot
                && this.furnace.getStackInSlot(2).stackSize == 1,
            "retained cycle completes exactly one recipe after refuelling");
        scenario("fuel outage decay and native refuelling");
    }

    private void coolWithoutReadyInput() {
        reset(new ItemStack(Blocks.dirt), 93);
        this.furnace.furnaceBurnTime = 0;
        this.furnace.updateEntity();
        require(
            this.furnace.furnaceCookTime == 91 && this.furnace.getStackInSlot(2) == null,
            "unlit invalid input with no fuel uses gradual cooldown");
        reset(null, 93);
        this.furnace.furnaceBurnTime = 0;
        this.furnace.updateEntity();
        require(this.furnace.furnaceCookTime == 91, "unlit empty input with no fuel also uses gradual cooldown");
        this.furnace.furnaceCookTime = 1;
        this.furnace.updateEntity();
        require(this.furnace.furnaceCookTime == 0, "gradual cooldown stops at zero");
        scenario("unlit input cannot enter the ready branch");
    }

    private void resetWithinLitOrReadyBranch() {
        reset(new ItemStack(Blocks.dirt), 73);
        this.furnace.furnaceBurnTime = 10;
        this.furnace.updateEntity();
        require(
            this.furnace.furnaceCookTime == 0 && this.furnace.furnaceBurnTime == 9,
            "lit invalid input clears progress while the fuel keeps burning");
        reset(null, 73);
        this.furnace.furnaceBurnTime = 10;
        this.furnace.updateEntity();
        require(
            this.furnace.furnaceCookTime == 0 && this.furnace.furnaceBurnTime == 9,
            "lit empty input clears progress immediately");

        reset(new ItemStack(Blocks.dirt), 73);
        this.furnace.furnaceBurnTime = 0;
        this.menu.getSlot(slot(1))
            .putStack(new ItemStack(Items.coal));
        this.furnace.updateEntity();
        require(
            this.furnace.furnaceCookTime == 0 && !this.furnace.isBurning()
                && this.furnace.getStackInSlot(1).stackSize == 1,
            "nonempty invalid input and fuel enter the ready branch but cannot consume fuel");

        reset(new ItemStack(Blocks.iron_ore), 73);
        this.furnace.furnaceBurnTime = 0;
        this.menu.getSlot(slot(1))
            .putStack(new ItemStack(Blocks.dirt));
        this.furnace.updateEntity();
        require(
            this.furnace.furnaceCookTime == 0 && !this.furnace.isBurning()
                && this.furnace.getStackInSlot(1).stackSize == 1,
            "nonempty unusable fuel enters the ready branch and resets progress");

        reset(new ItemStack(Blocks.iron_ore), 73);
        this.furnace.furnaceBurnTime = 0;
        this.menu.getSlot(slot(2))
            .putStack(new ItemStack(Items.iron_ingot, 64));
        this.furnace.updateEntity();
        require(this.furnace.furnaceCookTime == 71, "blocked output without fuel remains in gradual cooldown");
        this.menu.getSlot(slot(1))
            .putStack(new ItemStack(Items.coal));
        this.furnace.updateEntity();
        require(
            this.furnace.furnaceCookTime == 0 && !this.furnace.isBurning()
                && this.furnace.getStackInSlot(1).stackSize == 1,
            "blocked output with input and fuel resets progress without consuming fuel");
        scenario("lit and nonempty input/fuel branch resets");
    }

    private int slot(int inventoryIndex) {
        for (int index = 0; index < this.menu.inventorySlots.size(); index++) {
            Slot slot = this.menu.inventorySlots.get(index);
            if (slot.inventory == this.furnace && slot.getSlotIndex() == inventoryIndex) return index;
        }
        throw new AssertionError("missing production furnace slot " + inventoryIndex);
    }

    private void scenario(String message) {
        ++this.scenarios;
        System.out.println("MAID_FURNACE_INPUT_CASE " + message + " PASS");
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
            throw new IllegalStateException("write furnace input smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
