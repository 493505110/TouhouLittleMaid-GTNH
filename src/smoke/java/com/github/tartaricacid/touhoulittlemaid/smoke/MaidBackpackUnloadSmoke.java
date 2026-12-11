package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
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
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTombstoneEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBackpackContainer;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native interactions distinguish the returned backpack from cargo dropped at the maid. */
@Mod(
    modid = "tlm_backpack_unload_smoke",
    name = "Maid backpack unload smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBackpackUnloadSmoke {

    private WorldServer world;
    private EntityPlayerMP player;
    private EntityMaid maid;
    private EntityMaid deathMaid;
    private EntityTombstone tombstone;
    private Item returnedBag;
    private String oldId;
    private IInventory dedicated;
    private final List<ItemStack> cargo = new ArrayList<>();
    private final List<EntityItem> candidates = new ArrayList<>();
    private boolean rejectCargo;
    private boolean rejectBag;
    private int bagRejects;
    private int ticks;
    private int checks;
    private int scenarios;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void join(EntityJoinWorldEvent event) {
        if (!(event.entity instanceof EntityItem drop) || this.maid == null) return;
        ItemStack stack = drop.getEntityItem();
        if (this.rejectBag && stack.getItem() == this.returnedBag) {
            ++this.bagRejects;
            event.setCanceled(true);
            return;
        }
        if (!isCargo(stack)) return;
        require(countPlayer(this.returnedBag) == 1, "body backpack is delivered before dedicated cargo drop");
        require(this.oldId.equals(this.maid.getMaidBackpackId()), "cargo joins before backpack type switches");
        int ordinal = this.candidates.size();
        require(this.dedicated.getStackInSlot(ordinal) == null, "source slot is extracted before native join callback");
        if (ordinal + 1 < this.cargo.size()) require(
            matches(this.dedicated.getStackInSlot(ordinal + 1), this.cargo.get(ordinal + 1)),
            "later dedicated slot is not extracted early");
        this.candidates.add(drop);
        if (this.rejectCargo) event.setCanceled(true);
    }

    @SubscribeEvent
    public void grave(MaidTombstoneEvent event) {
        if (event.getMaid() == this.deathMaid) this.tombstone = event.getTombstone();
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            prepareOwner();
            for (boolean tank : new boolean[] { false, true }) {
                for (boolean replacement : new boolean[] { false, true }) {
                    for (boolean creative : new boolean[] { false, true })
                        unload(tank, replacement, creative, false, false);
                }
                unload(tank, false, false, true, false);
                unload(tank, true, false, true, false);
                unload(tank, false, false, false, true);
                rejectedBody(tank);
                death(tank);
            }
            System.out.println(
                "MAID_BACKPACK_UNLOAD_PASS scenarios=" + this.scenarios
                    + " checks="
                    + this.checks
                    + " nativeInteraction=true furnace/tank=true survival/creative=true shears/replacement=true maidDrop=true pickupDelay=10 capture=true joinCancel=true tombstone=true");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_BACKPACK_UNLOAD_FAIL " + failure);
            finish("FAIL");
        }
    }

    private void prepareOwner() {
        MinecraftServer server = MinecraftServer.getServer();
        this.world = server.worldServerForDimension(0);
        this.world.theChunkProviderServer.loadChunk(2, 2);
        this.player = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "BackpackUnload"),
            new ItemInWorldManager(this.world));
        this.player.setPosition(34.5, 80, 36.5);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        this.player.playerNetServerHandler = new NetHandlerPlayServer(server, network, this.player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        require(this.world.spawnEntityInWorld(this.player), "real native player joins world");
    }

    private IInventory prepare(boolean tank) {
        this.rejectCargo = this.rejectBag = false;
        this.candidates.clear();
        this.cargo.clear();
        if (this.maid != null) {
            this.maid.captureDrops = false;
            this.maid.capturedDrops.clear();
            this.maid.setDead();
        }
        for (EntityItem drop : this.world
            .getEntitiesWithinAABB(EntityItem.class, AxisAlignedBB.getBoundingBox(28, 70, 28, 48, 90, 48))) {
            drop.setDead();
            this.world.removeEntity(drop);
        }
        this.player.inventory.setItemStack(null);
        for (int i = 0; i < this.player.inventory.getSizeInventory(); i++)
            this.player.inventory.setInventorySlotContents(i, null);
        this.player.getEntityData()
            .removeTag("TLMBackpackItemReady");
        this.player.getEntityData()
            .removeTag("TLMBackpackShearsReady.minecraft:shears");
        this.player.capabilities.isCreativeMode = false;
        this.maid = new EntityMaid(this.world);
        this.maid.setPosition(38.5, 80, 36.5);
        this.maid.setMaidOwner(this.player);
        this.maid.setNoAi(true);
        this.maid.setPickupEnabled(false);
        this.oldId = tank ? "tank_backpack" : "furnace_backpack";
        this.returnedBag = tank ? ModItems.TANK_BACKPACK : ModItems.FURNACE_BACKPACK;
        this.maid.setMaidBackpackId(this.oldId);
        require(this.world.spawnEntityInWorld(this.maid), "production maid joins world");
        IInventory dedicated = tank ? this.maid.getBackpackTank() : this.maid.getBackpackFurnace();
        this.dedicated = dedicated;
        if (tank) {
            ItemStack stored = new ItemStack(ModItems.TANK_BACKPACK);
            BackpackTank.writeToItem(stored, new FluidStack(FluidRegistry.WATER, 2500));
            this.maid.getBackpackTank()
                .readFromItem(stored);
            this.cargo.add(cargo(new ItemStack(Items.lava_bucket), "input"));
            this.cargo.add(cargo(new ItemStack(Items.bucket), "output"));
        } else {
            this.cargo.add(cargo(new ItemStack(Blocks.iron_ore, 2), "input"));
            this.cargo.add(cargo(new ItemStack(Items.coal, 3, 1), "fuel"));
            this.cargo.add(cargo(new ItemStack(Items.iron_ingot, 4), "output"));
        }
        // Real slots populate the ordinary input/fuel/tank slots; output is a pre-existing smelted stack.
        MaidBackpackContainer menu = new MaidBackpackContainer(
            this.player.inventory,
            this.maid,
            BackpackManager.find(this.oldId));
        this.player.openContainer = menu;
        for (int i = 0; i < this.cargo.size(); i++) {
            if (!tank && i == 2) {
                dedicated.setInventorySlotContents(
                    i,
                    this.cargo.get(i)
                        .copy());
                continue;
            }
            this.player.inventory.setItemStack(
                this.cargo.get(i)
                    .copy());
            menu.slotClick(findSlot(menu, dedicated, i), 0, 0, this.player);
            require(this.player.inventory.getItemStack() == null, "native dedicated slot receives original cargo");
        }
        requireContents(dedicated, true);
        this.player.openContainer = this.player.inventoryContainer;
        return dedicated;
    }

    private static ItemStack cargo(ItemStack stack, String id) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("UnloadProbe", id);
        stack.setTagCompound(tag);
        stack.setStackDisplayName("Unload " + id);
        return stack;
    }

    private static int findSlot(MaidBackpackContainer menu, IInventory inventory, int index) {
        for (int i = 0; i < menu.inventorySlots.size(); i++) {
            Slot slot = menu.inventorySlots.get(i);
            if (slot.inventory == inventory && slot.getSlotIndex() == index) return i;
        }
        throw new AssertionError("missing dedicated slot " + index);
    }

    private void unload(boolean tank, boolean replacement, boolean creative, boolean cancel, boolean capture) {
        IInventory dedicated = prepare(tank);
        this.rejectCargo = cancel;
        this.maid.captureDrops = capture;
        this.player.capabilities.isCreativeMode = creative;
        ItemStack held = new ItemStack(replacement ? ModItems.MAID_BACKPACK_BIG : Items.shears);
        this.player.inventory.setInventorySlotContents(0, held);
        require(this.player.interactWith(this.maid), "real owner interaction succeeds");
        require(
            (replacement ? "big_backpack" : "").equals(this.maid.getMaidBackpackId()),
            "takeoff reaches new backpack type");
        requireContents(dedicated, false);
        require(countPlayer(this.returnedBag) == 1, "body backpack returns once to player");
        require(countPlayerCargo() == 0, "dedicated cargo does not enter owner's available inventory");
        if (tank) {
            ItemStack bag = findPlayer(this.returnedBag);
            FluidStack fluid = BackpackTank.getStoredFluid(bag);
            require(
                fluid != null && fluid.getFluid() == FluidRegistry.WATER && fluid.amount == 2500,
                "returned tank keeps exact fluid");
            require(
                this.maid.getBackpackTank()
                    .getFluid() == null,
                "detached tank clears its runtime fluid");
        } else require(this.maid.getBackpackFurnace().furnaceBurnTime == 0, "furnace progress detached");
        if (replacement) require(
            creative ? this.player.getHeldItem() == held && held.stackSize == 1
                : this.player.getHeldItem() == null && held.stackSize == 0,
            "native completion restores creative replacement count and destroys exhausted survival stack");
        else require(held.getItemDamage() == (creative ? 0 : 1), "shears native durability follows creative mode");
        List<EntityItem> observed = capture ? this.maid.capturedDrops : this.candidates;
        require(observed.size() == this.cargo.size(), "one native drop candidate per occupied dedicated slot");
        if (capture) require(this.candidates.isEmpty(), "captureDrops prevents world join callbacks");
        for (int i = 0; i < observed.size(); i++) {
            EntityItem drop = observed.get(i);
            require(matches(drop.getEntityItem(), this.cargo.get(i)), "drop preserves slot order/count/item/NBT");
            require(
                drop.posX == this.maid.posX && drop.posY == this.maid.posY && drop.posZ == this.maid.posZ,
                "dedicated drop originates exactly at maid feet");
            require(drop.delayBeforeCanPickup == 10, "native dedicated drop uses default pickup delay");
            require(
                Math.abs(drop.motionX) <= 0.1 && Math.abs(drop.motionZ) <= 0.1 && Math.abs(drop.motionY - 0.2) < 1E-7,
                "target native randomized toss motion retained");
            require(
                this.world.getEntityByID(drop.getEntityId()) == (cancel || capture ? null : drop),
                "world index reflects native add/cancel/capture result");
        }
        scenario(
            "takeoff tank=" + tank
                + " replacement="
                + replacement
                + " creative="
                + creative
                + " cancel="
                + cancel
                + " capture="
                + capture);
    }

    private void rejectedBody(boolean tank) {
        IInventory dedicated = prepare(tank);
        for (int i = 0; i < 36; i++) this.player.inventory.setInventorySlotContents(i, new ItemStack(Items.stick, 64));
        ItemStack shears = new ItemStack(Items.shears);
        this.player.inventory.setInventorySlotContents(0, shears);
        this.rejectBag = true;
        int before = this.bagRejects;
        require(this.player.interactWith(this.maid), "failed body return remains handled");
        require(this.bagRejects == before + 1, "body world add was actually canceled");
        require(
            this.oldId.equals(this.maid.getMaidBackpackId()),
            "existing body-delivery protection keeps old backpack");
        requireContents(dedicated, true);
        require(
            this.candidates.isEmpty() && shears.getItemDamage() == 0,
            "failed body return does not drop cargo or charge shears");
        this.rejectBag = false;
        this.player.inventory.setInventorySlotContents(1, null);
        require(this.player.interactWith(this.maid), "existing failed return remains immediately retryable");
        requireContents(dedicated, false);
        require(this.candidates.size() == this.cargo.size(), "retry drops each dedicated slot once");
        scenario("existing canceled body return tank=" + tank);
    }

    private void death(boolean tank) {
        IInventory dedicated = prepare(tank);
        this.deathMaid = this.maid;
        this.tombstone = null;
        this.maid.setHealth(0);
        this.maid.onDeath(net.minecraft.util.DamageSource.outOfWorld);
        require(this.tombstone != null, "death retains production tombstone path");
        for (ItemStack expected : this.cargo) {
            int count = 0;
            for (ItemStack stack : this.tombstone.getItems()) if (matches(stack, expected)) count += stack.stackSize;
            require(count == expected.stackSize, "death keeps dedicated cargo in tombstone exactly once");
        }
        requireContents(dedicated, false);
        require(this.candidates.isEmpty(), "death does not redirect dedicated cargo through player takeoff drop path");
        this.tombstone.setDead();
        this.deathMaid = null;
        scenario("death tombstone tank=" + tank);
    }

    private void requireContents(IInventory inventory, boolean present) {
        for (int i = 0; i < this.cargo.size(); i++) require(
            present ? matches(inventory.getStackInSlot(i), this.cargo.get(i)) : inventory.getStackInSlot(i) == null,
            "dedicated slot " + i + " present=" + present);
    }

    private static boolean matches(ItemStack actual, ItemStack expected) {
        return actual != null && actual.stackSize == expected.stackSize
            && actual.isItemEqual(expected)
            && ItemStack.areItemStackTagsEqual(actual, expected);
    }

    private boolean isCargo(ItemStack stack) {
        return stack != null && stack.hasTagCompound()
            && stack.getTagCompound()
                .hasKey("UnloadProbe");
    }

    private int countPlayerCargo() {
        int count = 0;
        for (ItemStack stack : this.player.inventory.mainInventory) if (isCargo(stack)) count += stack.stackSize;
        return count;
    }

    private int countPlayer(Item item) {
        int count = 0;
        for (ItemStack stack : this.player.inventory.mainInventory)
            if (stack != null && stack.getItem() == item) count += stack.stackSize;
        return count;
    }

    private ItemStack findPlayer(Item item) {
        for (ItemStack stack : this.player.inventory.mainInventory)
            if (stack != null && stack.getItem() == item) return stack;
        throw new AssertionError("missing returned bag");
    }

    private void scenario(String label) {
        ++this.scenarios;
        System.out.println("MAID_BACKPACK_UNLOAD_CASE " + label + " PASS");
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
            throw new IllegalStateException("write backpack unload result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
