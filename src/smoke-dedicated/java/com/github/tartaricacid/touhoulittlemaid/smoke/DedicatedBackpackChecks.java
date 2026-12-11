package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTombstoneEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBackpackContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Isolated third-party extension, native server lifecycle and client callbacks. */
public final class DedicatedBackpackChecks {

    private WorldServer world;
    private FakePlayer owner;
    private EntityMaid maid;
    private EntityMaid deathProbe;
    private EntityTombstone grave;
    private EntityMaid builtInProbe;
    private EntityMaid builtInDeathProbe;
    private EntityTombstone builtInGrave;
    private Item builtInBag;
    private String builtInId;
    private com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackFurnace builtInFurnace;
    private com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank builtInTank;
    private final List<ItemStack> builtInCargo = new ArrayList<>();
    private final List<EntityItem> builtInDrops = new ArrayList<>();
    private boolean rejectBuiltInCargo;
    private boolean rejectBuiltInBag;
    private int rejectedBuiltInBags;
    private final List<ItemStack> deathDrops = new ArrayList<>();
    private boolean rejectGrave;
    private boolean rejectBackpackDrop;
    private int rejectedReturns;
    private BackpackExtensionFixture.Data detachedData;
    private int detachedTicks;
    private boolean done;
    private boolean successful;
    private Throwable failure;

    public boolean isDone() {
        return done;
    }

    public boolean successful() {
        return successful;
    }

    public Throwable failure() {
        return failure;
    }

    private int tick;

    public void preInit(FMLPreInitializationEvent event) {
        DedicatedAcceptanceSmoke.verifyIndependentAddon();
    }

    public void init(FMLInitializationEvent event) {
        if (false) throw new AssertionError("Dedicated-only fixture");
        else {
            FMLCommonHandler.instance()
                .bus()
                .register(this);
            MinecraftForge.EVENT_BUS.register(this);
        }
    }

    @SubscribeEvent
    public void tombstone(MaidTombstoneEvent event) {
        if (event.getMaid() == deathProbe) grave = event.getTombstone();
        if (event.getMaid() == builtInDeathProbe) builtInGrave = event.getTombstone();
    }

    @SubscribeEvent
    public void join(EntityJoinWorldEvent event) {
        if (event.entity instanceof EntityItem item && this.builtInProbe != null) {
            ItemStack stack = item.getEntityItem();
            if (this.rejectBuiltInBag && stack.getItem() == this.builtInBag) {
                ++this.rejectedBuiltInBags;
                event.setCanceled(true);
                return;
            }
            if (isBuiltInCargo(stack)) {
                require(
                    countPlayer(this.builtInBag) == 1,
                    "built-in body backpack is delivered before dedicated-slot drops");
                require(
                    this.builtInId.equals(this.builtInProbe.getMaidBackpackId()),
                    "dedicated slot drops happen before backpack type switches");
                int slot = stack.getTagCompound()
                    .getInteger("DedicatedUnloadSlot");
                require(
                    this.builtInInventory()
                        .getStackInSlot(slot) == null,
                    "dedicated source slot is extracted before native join callback");
                this.builtInDrops.add(item);
                if (this.rejectBuiltInCargo) event.setCanceled(true);
            }
        }
        if (rejectBackpackDrop && event.entity instanceof EntityItem rejected
            && rejected.getEntityItem()
                .getItem() == BackpackExtensionFixture.ITEM) {
            event.setCanceled(true);
            ++rejectedReturns;
        }
        if (deathProbe == null) return;
        if (rejectGrave && event.entity instanceof EntityTombstone) event.setCanceled(true);
        if (event.entity instanceof EntityItem item) deathDrops.add(
            item.getEntityItem()
                .copy());
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            ++tick;
            if (tick == 20) prepare();
            if (tick == 45) checkPersistenceAndGui();
            if (tick == 46) {
                detachedData = (BackpackExtensionFixture.Data) maid.getBackpackData();
                owner.inventory.setInventorySlotContents(0, new ItemStack(Items.shears));
                require(interact(), "shears remove extension");
                detachedTicks = detachedData.ticks;
                require(detachedData.cargo == null, "take-off hook drains custom cargo");
                require(maid.getBackpackData() == null, "detached data not retained");
                require(BackpackExtensionFixture.takes == 1, "take-off callback exactly once");
                ItemStack bag = findBag();
                require(
                    bag != null && bag.getTagCompound()
                        .getInteger("Value") == 73,
                    "custom removal stack keeps state");
                int loose = 0;
                for (Object entity : world.loadedEntityList) {
                    if (entity instanceof EntityItem item && item.getEntityItem()
                        .getItem() == Items.emerald) loose += item.getEntityItem().stackSize;
                }
                require(loose == 3, "take-off custom cargo conserved as actual drops");
            }
            if (tick == 70) {
                require(detachedData.ticks == detachedTicks, "detached data stops ticking");
                ItemStack bag = findBag();
                for (int i = 0; i < owner.inventory.getSizeInventory(); i++) {
                    if (owner.inventory.getStackInSlot(i) == bag) owner.inventory.setInventorySlotContents(i, null);
                }
                owner.inventory.setInventorySlotContents(0, bag);
                require(interact(), "returned bag can be equipped");
                require(
                    ((BackpackExtensionFixture.Data) maid.getBackpackData()).value == 73,
                    "item restores custom data");
                checkRejectedRemoval();
                checkDeath();
                checkBuiltInTakeOff();
                successful = true;
                System.out.println("MAID_BACKPACK_EXTENSION_SERVER_PASS");
                stop();
            }
        } catch (Throwable failure) {
            this.failure = failure;
            System.out.println("MAID_BACKPACK_EXTENSION_FAIL tick=" + tick);
            failure.printStackTrace();
            stop();
        }
    }

    private void prepare() throws Exception {
        world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        // World#updateEntityWithOptionalForce requires the full 32-block neighbourhood.
        // The owner is registered only around synchronous GUI checks, so packet dispatch
        // never treats this fake as a connected client during actual world ticks.
        for (int x = 0; x <= 4; x++) for (int z = 0; z <= 4; z++) world.theChunkProviderServer.loadChunk(x, z);
        for (int x = 30; x < 36; x++) for (int z = 30; z < 36; z++) world.setBlock(x, 79, z, Blocks.stone);
        owner = new FakePlayer(world, new GameProfile(UUID.randomUUID(), "BackpackOwner"));
        owner.setPosition(32.5, 80, 32.5);
        owner.playerNetServerHandler = new net.minecraft.network.NetHandlerPlayServer(
            MinecraftServer.getServer(),
            new net.minecraft.network.NetworkManager(false),
            owner) {

            @Override
            public void sendPacket(net.minecraft.network.Packet packet) {}
        };
        maid = new EntityMaid(world);
        maid.setPosition(32.5, 80, 32.5);
        maid.setMaidOwner(owner);
        maid.setSitting(true);
        maid.setPickupEnabled(false);
        require(world.spawnEntityInWorld(maid), "production maid spawned");
        ItemStack initial = new ItemStack(BackpackExtensionFixture.ITEM);
        initial.setTagCompound(new NBTTagCompound());
        initial.getTagCompound()
            .setInteger("Value", 42);
        owner.inventory.setInventorySlotContents(0, initial);
        require(interact(), "extension equipped through real backpack interaction");
        require(
            owner.getHeldItem() == initial && initial.stackSize == 0,
            "direct backpack callback retains exhausted stack for native player completion");
        // This FakePlayer fixture deliberately calls only the inner backpack callback. Reset its held slot;
        // actual player completion and PlayerDestroyItemEvent are covered by MaidNativeCompletionSmoke.
        owner.inventory.setInventorySlotContents(0, null);
        require(BackpackExtensionFixture.puts == 1, "put-on callback exactly once");
        BackpackExtensionFixture.Data data = (BackpackExtensionFixture.Data) maid.getBackpackData();
        require(data.value == 42 && data == maid.getBackpackData(), "cached entity data initialized from item");
        data.cargo = new ItemStack(Items.emerald, 3);
        EntityMaid other = new EntityMaid(world);
        other.setMaidBackpackId(BackpackExtensionFixture.ID);
        require(data != other.getBackpackData(), "each maid owns distinct data");
    }

    private void checkPersistenceAndGui() throws Exception {
        BackpackExtensionFixture.Data data = (BackpackExtensionFixture.Data) maid.getBackpackData();
        require(data.ticks > 10, "actual server entity ticks invoke data callback");
        data.value = 73;
        NBTTagCompound saved = new NBTTagCompound();
        maid.writeToNBT(saved);
        require(
            saved.getCompoundTag(EntityMaid.BACKPACK_DATA_NBT)
                .getInteger("Value") == 73,
            "dedicated data tag saved");
        EntityMaid restored = new EntityMaid(world);
        restored.readFromNBT(saved);
        BackpackExtensionFixture.Data loaded = (BackpackExtensionFixture.Data) restored.getBackpackData();
        require(loaded.value == 73 && loaded.ticks == data.ticks, "NBT restores custom fields");
        require(loaded.cargo != null && loaded.cargo.stackSize == 3, "NBT restores custom inventory");
        restored.readFromNBT(saved);
        require(restored.getBackpackData() != loaded, "reloading same entity recreates stale data");
        NBTTagCompound older = (NBTTagCompound) saved.copy();
        older.removeTag(EntityMaid.BACKPACK_DATA_NBT);
        EntityMaid olderCustom = new EntityMaid(world);
        olderCustom.readFromNBT(older);
        require(
            ((BackpackExtensionFixture.Data) olderCustom.getBackpackData()).value == 17,
            "old save without custom data preserves factory defaults");
        MaidGuiHandler handler = new MaidGuiHandler();
        int item = Item.getIdFromItem(BackpackExtensionFixture.ITEM);
        require(!world.playerEntities.contains(owner), "networkless fake is absent during real world ticks");
        Object gui;
        world.playerEntities.add(owner);
        try {
            gui = handler.getServerGuiElement(MaidGuiHandler.BACKPACK, owner, world, maid.getEntityId(), item, 0);
            require(gui instanceof BackpackExtensionFixture.ProbeContainer, "server GUI provider dispatched");
            FakePlayer stranger = new FakePlayer(world, new GameProfile(UUID.randomUUID(), "OtherOwner"));
            stranger.setPosition(32.5, 80, 32.5);
            require(
                handler.getServerGuiElement(MaidGuiHandler.BACKPACK, stranger, world, maid.getEntityId(), item, 0)
                    == null,
                "GUI rejects non-owner before extension hook");
            owner.setPosition(100, 80, 100);
            require(
                handler.getServerGuiElement(MaidGuiHandler.BACKPACK, owner, world, maid.getEntityId(), item, 0) == null,
                "GUI rejects distant owner");
        } finally {
            owner.setPosition(32.5, 80, 32.5);
            world.playerEntities.remove(owner);
        }
        MaidBackpackContainer container = (MaidBackpackContainer) gui;
        final int[] field = { -1 };
        ICrafting listener = (ICrafting) Proxy.newProxyInstance(
            ICrafting.class.getClassLoader(),
            new Class<?>[] { ICrafting.class },
            (proxy, method, args) -> {
                // The release runtime remaps ICrafting method names; its unique signature stays stable.
                if (Arrays.equals(method.getParameterTypes(), new Class<?>[] { Container.class, int.class, int.class })
                    && ((Integer) args[1]) == 16) field[0] = (Integer) args[2];
                if (method.getName()
                    .equals("equals")) return proxy == args[0];
                if (method.getName()
                    .equals("hashCode")) return System.identityHashCode(proxy);
                return null;
            });
        container.addCraftingToCrafters(listener);
        require(field[0] == 73, "initial custom GUI field synchronized");
        data.value = 74;
        container.detectAndSendChanges();
        require(field[0] == 74, "changed custom GUI field synchronized");
        container.updateProgressBar(16, 73);
        require(data.value == 73, "client progress dispatcher invokes custom field setter");
        for (String id : new String[] { "small_backpack", "middle_backpack", "big_backpack", "crafting_table_backpack",
            "ender_chest_backpack", "furnace_backpack", "tank_backpack" }) {
            IMaidBackpack builtIn = BackpackManager.find(id);
            restored.setMaidBackpackId(id);
            require(
                new MaidBackpackContainer(owner.inventory, restored, builtIn).getBackpackId()
                    .equals(id),
                "built-in GUI " + id);
            require(
                builtIn.getBackpackModel() != null && builtIn.getBackpackTexture() != null,
                "built-in appearance " + id);
        }
        restored.setMaidBackpackId("furnace_backpack");
        restored.getBackpackFurnace()
            .setInventorySlotContents(0, new ItemStack(Blocks.iron_ore, 2));
        NBTTagCompound legacy = new NBTTagCompound();
        restored.writeToNBT(legacy);
        legacy.removeTag(EntityMaid.BACKPACK_DATA_NBT);
        EntityMaid legacyRead = new EntityMaid(world);
        legacyRead.readFromNBT(legacy);
        require(
            legacyRead.getBackpackFurnace()
                .getStackInSlot(0).stackSize == 2,
            "legacy built-in furnace data retained");
        System.out.println("MAID_BACKPACK_EXTENSION_NBT_GUI_LEGACY_PASS");
    }

    private void checkDeath() {
        for (int mode = 0; mode < 3; mode++) {
            grave = null;
            deathDrops.clear();
            rejectGrave = mode == 1;
            deathProbe = new EntityMaid(world);
            deathProbe.setPosition(33, 80, 33);
            if (mode != 2) deathProbe.setMaidOwner(owner);
            deathProbe.setMaidBackpackId(BackpackExtensionFixture.ID);
            BackpackExtensionFixture.Data data = (BackpackExtensionFixture.Data) deathProbe.getBackpackData();
            data.value = 99;
            data.cargo = new ItemStack(Items.emerald, 3);
            int before = BackpackExtensionFixture.tombstones;
            deathProbe.setHealth(0);
            deathProbe.onDeath(DamageSource.outOfWorld);
            require(BackpackExtensionFixture.tombstones == before + 1, "death hook exactly once mode=" + mode);
            List<ItemStack> contents = mode == 0 ? Arrays.asList(grave.getItems()) : deathDrops;
            require(count(contents, BackpackExtensionFixture.ITEM) == 1, "one custom backpack mode=" + mode);
            require(count(contents, Items.emerald) == 3, "custom cargo conserved mode=" + mode);
            require(count(contents, ModItems.FILM) == 1, "one film mode=" + mode);
            for (ItemStack stack : contents)
                if (stack != null && stack.getItem() == BackpackExtensionFixture.ITEM) require(
                    stack.getTagCompound()
                        .getInteger("Value") == 99,
                    "death removal item snapshot");
            require(deathProbe.getBackpackData() == null, "data detached after death");
            if (grave != null) grave.setDead();
            deathProbe = null;
        }
        System.out.println("MAID_BACKPACK_EXTENSION_DEATH_PASS cases=3");
    }

    private void checkBuiltInTakeOff() throws Exception {
        int scenarios = 0;
        for (boolean tank : new boolean[] { false, true }) {
            for (boolean creative : new boolean[] { false, true }) {
                for (boolean replacement : new boolean[] { false, true }) {
                    unloadBuiltIn(tank, creative, replacement, false);
                    scenarios++;
                }
            }
            unloadBuiltIn(tank, false, false, true);
            scenarios++;
        }
        rejectBuiltInBag();
        builtInDeath();
        System.out.println(
            "DEDICATED_BACKPACK_UNLOAD_PASS scenarios=" + scenarios
                + " furnace/tank=true survival/creative=true shears/replacement=true maidDrop=true"
                + " pickupDelay=10 captureDrops=true joinCancel=true bodyReturnCancel=true deathTombstone=true actualSocket=false");
    }

    private void unloadBuiltIn(boolean tank, boolean creative, boolean replacement, boolean cancelCargo)
        throws Exception {
        prepareBuiltIn(tank, creative, replacement);
        this.rejectBuiltInCargo = cancelCargo;
        require(interact(builtInProbe), "built-in backpack takeoff uses the production player interaction");
        require(
            "big_backpack".equals(builtInProbe.getMaidBackpackId()) == replacement,
            "built-in takeoff clears or replaces the old backpack");
        require(countPlayer(builtInBag) == 1, "body backpack returns exactly once");
        require(countBuiltInCargoInPlayer() == 0, "dedicated cargo never enters the player inventory");
        for (int i = 0; i < builtInCargo.size(); i++) {
            require(builtInInventory().getStackInSlot(i) == null, "dedicated source slot clears " + i);
        }
        if (tank) {
            FluidStack stored = BackpackTank.getStoredFluid(findPlayerBag(builtInBag));
            require(
                stored != null && stored.getFluid() == FluidRegistry.WATER && stored.amount == 2500,
                "tank body backpack keeps its fluid snapshot");
            require(builtInTank.getFluid() == null, "detached tank clears runtime fluid");
        } else {
            require(builtInFurnace.furnaceBurnTime == 0, "detached furnace resets runtime progress");
        }
        if (replacement) {
            require(
                owner.getHeldItem() != null && owner.getHeldItem().stackSize == 1,
                "one replacement backpack is consumed");
        } else {
            require(
                owner.getHeldItem()
                    .getItemDamage() == (creative ? 0 : 1),
                "shears durability follows game mode");
        }
        require(builtInDrops.size() == builtInCargo.size(), "one native maid drop candidate per occupied slot");
        for (int i = 0; i < builtInDrops.size(); i++) {
            EntityItem drop = builtInDrops.get(i);
            require(
                matches(drop.getEntityItem(), builtInCargo.get(i)),
                "maid drop preserves slot order, count and NBT");
            require(
                drop.posX == builtInProbe.posX && drop.posY == builtInProbe.posY && drop.posZ == builtInProbe.posZ,
                "dedicated cargo drop originates at maid feet");
            require(drop.delayBeforeCanPickup == 10, "dedicated cargo keeps native pickup delay");
            require(
                world.getEntityByID(drop.getEntityId()) == (cancelCargo ? null : drop),
                "canceled cargo join does not restore slots or block backpack removal");
        }
        scenario(
            "built-in takeoff tank=" + tank
                + " creative="
                + creative
                + " replacement="
                + replacement
                + " cancelCargo="
                + cancelCargo);
        cleanupBuiltIn();
    }

    private void rejectBuiltInBag() throws Exception {
        prepareBuiltIn(false, false, false);
        for (int i = 0; i < owner.inventory.getSizeInventory(); i++) {
            owner.inventory.setInventorySlotContents(i, new ItemStack(Items.stick, 64));
        }
        ItemStack shears = new ItemStack(Items.shears);
        owner.inventory.setInventorySlotContents(0, shears);
        this.rejectBuiltInBag = true;
        int rejected = this.rejectedBuiltInBags;
        try {
            require(interact(builtInProbe), "canceled built-in body return remains handled");
            require(this.rejectedBuiltInBags == rejected + 1, "body backpack world return was actually canceled");
            require(
                "furnace_backpack".equals(builtInProbe.getMaidBackpackId()),
                "failed body return keeps equipped furnace backpack");
            for (int i = 0; i < builtInCargo.size(); i++) {
                require(
                    matches(builtInFurnace.getStackInSlot(i), builtInCargo.get(i)),
                    "failed body return preserves dedicated slot " + i);
            }
            require(
                this.builtInDrops.isEmpty() && shears.getItemDamage() == 0,
                "failed body return neither drops dedicated cargo nor damages shears");
        } finally {
            this.rejectBuiltInBag = false;
        }
        owner.inventory.setInventorySlotContents(1, null);
        require(interact(builtInProbe), "built-in body return can retry after capacity is restored");
        require(builtInDrops.size() == builtInCargo.size(), "successful retry drops every dedicated slot once");
        scenario("built-in canceled body return keeps slots and retry succeeds");
        cleanupBuiltIn();
    }

    private void builtInDeath() {
        prepareBuiltIn(false, false, false);
        this.builtInDeathProbe = builtInProbe;
        this.builtInGrave = null;
        builtInProbe.setHealth(0);
        builtInProbe.onDeath(DamageSource.outOfWorld);
        require(this.builtInGrave != null, "built-in death keeps production tombstone flow");
        for (ItemStack expected : builtInCargo) {
            int count = 0;
            for (ItemStack stack : builtInGrave.getItems()) if (matches(stack, expected)) count += stack.stackSize;
            require(count == expected.stackSize, "built-in death keeps dedicated cargo in tombstone exactly once");
        }
        require(builtInDrops.isEmpty(), "death does not redirect dedicated cargo into takeoff drops");
        scenario("built-in furnace death remains tombstone collection");
        builtInGrave.setDead();
        builtInDeathProbe = null;
        cleanupBuiltIn();
    }

    private void prepareBuiltIn(boolean tank, boolean creative, boolean replacement) {
        cleanupBuiltIn();
        owner.capabilities.isCreativeMode = creative;
        owner.inventory.currentItem = 0;
        // Each built-in scenario is an independent interaction; clear the prior
        // maid's item cooldown instead of making the fixture depend on elapsed ticks.
        owner.getEntityData()
            .removeTag("TLMBackpackItemReady");
        owner.getEntityData()
            .removeTag("TLMBackpackShearsReady.minecraft:shears");
        this.builtInId = tank ? "tank_backpack" : "furnace_backpack";
        this.builtInBag = tank ? ModItems.TANK_BACKPACK : ModItems.FURNACE_BACKPACK;
        this.builtInCargo.clear();
        this.builtInDrops.clear();
        this.builtInFurnace = null;
        this.builtInTank = null;
        owner.inventory.setItemStack(null);
        for (int i = 0; i < owner.inventory.getSizeInventory(); i++) owner.inventory.setInventorySlotContents(i, null);
        builtInProbe = new EntityMaid(world);
        builtInProbe.setPosition(36.5, 80, 36.5);
        builtInProbe.setMaidOwner(owner);
        builtInProbe.setNoAi(true);
        builtInProbe.setPickupEnabled(false);
        builtInProbe.setMaidBackpackId(builtInId);
        require(world.spawnEntityInWorld(builtInProbe), "built-in probe maid joins native world");
        if (tank) {
            builtInTank = builtInProbe.getBackpackTank();
            ItemStack body = new ItemStack(ModItems.TANK_BACKPACK);
            BackpackTank.writeToItem(body, new FluidStack(FluidRegistry.WATER, 2500));
            builtInTank.readFromItem(body);
            builtInCargo.add(builtInCargo(new ItemStack(Items.lava_bucket), 0));
            builtInCargo.add(builtInCargo(new ItemStack(Items.bucket), 1));
        } else {
            builtInFurnace = builtInProbe.getBackpackFurnace();
            builtInCargo.add(builtInCargo(new ItemStack(Blocks.iron_ore, 2), 0));
            builtInCargo.add(builtInCargo(new ItemStack(Items.coal, 3, 1), 1));
            builtInCargo.add(builtInCargo(new ItemStack(Items.iron_ingot, 4), 2));
        }
        for (int i = 0; i < builtInCargo.size(); i++) builtInInventory().setInventorySlotContents(
            i,
            builtInCargo.get(i)
                .copy());
        ItemStack held = replacement ? new ItemStack(ModItems.MAID_BACKPACK_BIG, 2) : new ItemStack(Items.shears);
        owner.inventory.setInventorySlotContents(0, held);
    }

    private ItemStack builtInCargo(ItemStack stack, int slot) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("DedicatedUnloadSlot", slot);
        stack.setTagCompound(tag);
        stack.setStackDisplayName("Dedicated Unload " + slot);
        return stack;
    }

    private IInventory builtInInventory() {
        return builtInTank == null ? builtInFurnace : builtInTank;
    }

    private boolean isBuiltInCargo(ItemStack stack) {
        return stack != null && stack.hasTagCompound()
            && stack.getTagCompound()
                .hasKey("DedicatedUnloadSlot");
    }

    private int countBuiltInCargoInPlayer() {
        int count = 0;
        for (int i = 0; i < owner.inventory.getSizeInventory(); i++) {
            ItemStack stack = owner.inventory.getStackInSlot(i);
            if (isBuiltInCargo(stack)) count += stack.stackSize;
        }
        return count;
    }

    private int countPlayer(Item item) {
        int count = 0;
        for (int i = 0; i < owner.inventory.getSizeInventory(); i++) {
            ItemStack stack = owner.inventory.getStackInSlot(i);
            if (stack != null && stack.getItem() == item) count += stack.stackSize;
        }
        return count;
    }

    private ItemStack findPlayerBag(Item item) {
        for (int i = 0; i < owner.inventory.getSizeInventory(); i++) {
            ItemStack stack = owner.inventory.getStackInSlot(i);
            if (stack != null && stack.getItem() == item) return stack;
        }
        throw new AssertionError("missing built-in returned backpack");
    }

    private static boolean matches(ItemStack actual, ItemStack expected) {
        return actual != null && actual.stackSize == expected.stackSize
            && actual.isItemEqual(expected)
            && ItemStack.areItemStackTagsEqual(actual, expected);
    }

    private void cleanupBuiltIn() {
        if (builtInProbe != null) {
            builtInProbe.captureDrops = false;
            builtInProbe.capturedDrops.clear();
            builtInProbe.setDead();
            world.removeEntity(builtInProbe);
            builtInProbe = null;
        }
        if (world != null) {
            for (EntityItem drop : world.getEntitiesWithinAABB(
                EntityItem.class,
                net.minecraft.util.AxisAlignedBB.getBoundingBox(28, 70, 28, 48, 90, 48))) {
                if (isBuiltInCargo(drop.getEntityItem()) || drop.getEntityItem()
                    .getItem() == this.builtInBag) {
                    drop.setDead();
                    world.removeEntity(drop);
                }
            }
        }
        if (owner != null) {
            owner.inventory.setItemStack(null);
            for (int i = 0; i < owner.inventory.getSizeInventory(); i++)
                owner.inventory.setInventorySlotContents(i, null);
            owner.capabilities.isCreativeMode = false;
        }
        builtInDrops.clear();
        builtInCargo.clear();
        builtInFurnace = null;
        builtInTank = null;
    }

    private void checkRejectedRemoval() throws Exception {
        EntityMaid retained = new EntityMaid(world);
        retained.setPosition(32.5, 80, 32.5);
        retained.setMaidBackpackId(BackpackExtensionFixture.ID);
        BackpackExtensionFixture.Data data = (BackpackExtensionFixture.Data) retained.getBackpackData();
        data.value = 123;
        data.cargo = new ItemStack(Items.emerald, 5);
        for (int i = 0; i < owner.inventory.getSizeInventory(); i++)
            owner.inventory.setInventorySlotContents(i, new ItemStack(Items.stick, 64));
        owner.inventory.setInventorySlotContents(0, new ItemStack(Items.shears));
        int takes = BackpackExtensionFixture.takes;
        rejectBackpackDrop = true;
        try {
            require(interact(retained), "cancelled return handled");
            require(rejectedReturns == 1, "actual backpack return spawn cancelled by Forge event");
            require(
                BackpackExtensionFixture.ID.equals(retained.getMaidBackpackId()),
                "failed return retains equipped backpack");
            require(
                retained.getBackpackData() == data && data.cargo.stackSize == 5 && data.value == 123,
                "failed return preserves custom data and inventory");
            require(BackpackExtensionFixture.takes == takes, "failed return does not invoke destructive take-off hook");
            require(
                owner.getHeldItem()
                    .getItemDamage() == 0,
                "failed return does not damage shears");
            BackpackExtensionFixture.returnCount = 2;
            ItemStack partial = BackpackExtensionFixture.BACKPACK.getTakeOffItemStack(null, owner, retained);
            partial.stackSize = 63;
            owner.inventory.setInventorySlotContents(1, partial);
            for (boolean creative : new boolean[] { false, true }) {
                owner.capabilities.isCreativeMode = creative;
                int rejectedBefore = rejectedReturns;
                require(interact(retained), "partial-capacity return handled creative=" + creative);
                require(rejectedReturns == rejectedBefore + 1, "whole removal snapshot offered to cancelled drop");
                require(partial.stackSize == 63, "partial insertion cannot duplicate snapshot items");
                require(retained.getBackpackData() == data && data.cargo.stackSize == 5, "failed snapshot keeps data");
                require(BackpackExtensionFixture.takes == takes, "partial-capacity return never detaches backpack");
            }
            owner.capabilities.isCreativeMode = false;
            partial.stackSize = 62;
            require(interact(retained), "complete merge return accepted");
            require(partial.stackSize == 64, "complete return merges the exact snapshot amount");
            require(retained.getBackpackData() == null, "successful complete return detaches custom data");
            require(BackpackExtensionFixture.takes == takes + 1, "successful return invokes take-off once");
        } finally {
            rejectBackpackDrop = false;
            BackpackExtensionFixture.returnCount = 1;
            owner.capabilities.isCreativeMode = false;
        }
        System.out.println("MAID_BACKPACK_EXTENSION_CANCELLED_RETURN_PASS partialMerge=true creative=true");
    }

    private boolean interact() throws Exception {
        return interact(maid);
    }

    private boolean interact(EntityMaid target) throws Exception {
        // Production intentionally refuses automation FakePlayers at the outer interaction layer.
        Method method = EntityMaid.class.getDeclaredMethod("interactBackpack", EntityPlayer.class);
        method.setAccessible(true);
        return (Boolean) method.invoke(target, owner);
    }

    private ItemStack findBag() {
        for (int i = 0; i < owner.inventory.getSizeInventory(); i++) {
            ItemStack stack = owner.inventory.getStackInSlot(i);
            if (stack != null && stack.getItem() == BackpackExtensionFixture.ITEM) return stack;
        }
        return null;
    }

    private static int count(List<ItemStack> items, Item item) {
        int result = 0;
        for (ItemStack stack : items) if (stack != null && stack.getItem() == item) result += stack.stackSize;
        return result;
    }

    private void scenario(String name) {
        System.out.println("DEDICATED_BACKPACK_UNLOAD_CASE " + name + " PASS");
    }

    private void stop() {
        done = true;
        if (world != null && owner != null) world.playerEntities.remove(owner);
        // Orchestrator advances to backup/altar instead of stopping the JVM.
    }

    private static void require(boolean condition, String message) {
        BackpackExtensionFixture.require(condition, message);
    }
}
