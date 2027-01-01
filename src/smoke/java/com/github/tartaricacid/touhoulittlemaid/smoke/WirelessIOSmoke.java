package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;

import com.github.tartaricacid.touhoulittlemaid.api.ILittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.LittleMaidExtension;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.IChestType;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidWirelessIOEvent;
import com.github.tartaricacid.touhoulittlemaid.compat.ironchest.IronChestCompat;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidContainer;
import com.github.tartaricacid.touhoulittlemaid.inventory.chest.ChestManager;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.util.WirelessIOHelper;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. Real-world wireless IO integration with optional actual IronChest runtime. */
@Mod(
    modid = "tlm_wireless_smoke",
    name = "Maid wireless IO smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid;after:IronChest")
public class WirelessIOSmoke {

    private static final int STORAGE = MaidInventory.EQUIPMENT_SLOTS;
    private static Block wrappedBlock;
    private WorldServer world;
    private EntityMaid maid;
    private EntityPlayer player;
    private TileEntityChest vanilla;
    private WrappedChest wrapped;
    private ForgeChunkManager.Ticket ticket;
    private ItemStack link;
    private boolean cancel;
    private int events;
    private int ticks;
    private int passes;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        wrappedBlock = new BlockContainer(Material.wood) {

            @Override
            public TileEntity createNewTileEntity(World world, int metadata) {
                return new WrappedChest();
            }
        }.setBlockName("wireless_smoke_wrapped");
        GameRegistry.registerBlock(wrappedBlock, "wrapped_chest");
        GameRegistry.registerTileEntity(WrappedChest.class, "tlm_wireless_smoke:wrapped_chest");
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this,
            (tickets, loadedWorld) -> {
                for (ForgeChunkManager.Ticket old : tickets) ForgeChunkManager.releaseTicket(old);
            });
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void transferEvent(MaidWirelessIOEvent event) {
        if (event.getMaid() == maid) {
            events++;
            if (cancel) event.setCanceled(true);
        }
    }

    private static void require(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    private void pass(String label) {
        passes++;
        System.out.println("MAID_WIRELESS_PASS " + label);
    }

    private static void clear(IInventory inv) {
        for (int slot = 0; slot < inv.getSizeInventory(); slot++) inv.setInventorySlotContents(slot, null);
    }

    private static int count(IInventory inv) {
        int result = 0;
        for (int slot = 0; slot < inv.getSizeInventory(); slot++) {
            ItemStack item = inv.getStackInSlot(slot);
            if (item != null) result += item.stackSize;
        }
        return result;
    }

    private ItemStack bound(TileEntity tile, boolean exporting) {
        ItemStack item = new ItemStack(ModItems.WIRELESS_IO);
        ItemWirelessIO.setBindingPos(item, tile.xCoord, tile.yCoord, tile.zCoord);
        ItemWirelessIO.setMode(item, exporting);
        ItemWirelessIO.setFilterMode(item, true);
        ItemWirelessIO.setSlotConfig(item, (1L << ItemWirelessIO.SLOT_CONFIG_SIZE) - 2);
        item.getTagCompound()
            .setInteger("BindingDimension", world.provider.dimensionId);
        item.getTagCompound()
            .setInteger("BindingSide", 1);
        return item;
    }

    private void prepare(TileEntity tile, IInventory inv, boolean exporting) {
        clear(maid.getBaubleInventory());
        clear(maid.getMaidInventory());
        clear(inv);
        link = bound(tile, exporting);
        cancel = false;
        events = 0;
        maid.getBaubleInventory()
            .setInventorySlotContents(0, link);
    }

    private void pulse(IInventory inv) {
        require(maid.ticksExisted > 0 && maid.ticksExisted % 100 == 0, "actual transfer cadence");
        int before = count(inv) + count(maid.getMaidInventory());
        WirelessIOHelper.tick(maid);
        require(before == count(inv) + count(maid.getMaidInventory()), "item conservation");
    }

    private void setup() {
        world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        world.setWorldTime(1000);
        ticket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
        require(ticket != null, "chunk ticket");
        for (int x = 1; x <= 3; x++) for (int z = 1; z <= 3; z++) {
            ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(x, z));
            world.theChunkProviderServer.loadChunk(x, z);
        }
        for (int x = 28; x <= 39; x++) for (int z = 28; z <= 40; z++) world.setBlock(x, 79, z, Blocks.stone);
        world.setBlock(34, 80, 32, Blocks.chest);
        vanilla = (TileEntityChest) world.getTileEntity(34, 80, 32);
        world.setBlock(34, 80, 35, wrappedBlock);
        wrapped = (WrappedChest) world.getTileEntity(34, 80, 35);
        require(ChestManager.INSTANCE.find(wrapped) instanceof WrappedAdapter, "extension callback registration");
        player = new FakePlayer(
            world,
            FakePlayerFactory.getMinecraft(world)
                .getGameProfile()) {

            @Override
            public void addChatMessage(IChatComponent message) {}

            @Override
            public void setPositionAndUpdate(double x, double y, double z) {
                // Dedicated-server FakePlayer has no network connection for native dismount relocation.
                setPosition(x, y, z);
            }
        };
        player.setPosition(32.5, 80, 32.5);
        ((net.minecraft.entity.player.EntityPlayerMP) player).playerNetServerHandler = new net.minecraft.network.NetHandlerPlayServer(
            MinecraftServer.getServer(),
            new net.minecraft.network.NetworkManager(false),
            (net.minecraft.entity.player.EntityPlayerMP) player) {

            @Override
            public void sendPacket(net.minecraft.network.Packet packet) {}

            @Override
            public void setPlayerLocation(double x, double y, double z, float yaw, float pitch) {
                player.setLocationAndAngles(x, y, z, yaw, pitch);
            }
        };
        maid = new EntityMaid(world);
        maid.setPosition(32.5, 80, 32.5);
        maid.setMaidOwner(player);
        maid.setMaidBackpackId("big_backpack");
        maid.setSitting(true);
        require(world.spawnEntityInWorld(maid), "spawn maid");
        prepare(vanilla, vanilla, true);
        // Keep the cadence fixture inedible: the native work-meal AI consumes backpack food independently.
        maid.getMaidInventory()
            .setInventorySlotContents(STORAGE, new ItemStack(Items.stick, 19));
    }

    private void exerciseInventory(String label, TileEntity tile, IInventory inv) {
        require(
            ChestManager.INSTANCE.find(tile)
                .getInventory(world, tile.xCoord, tile.yCoord, tile.zCoord, tile) == inv,
            label + " live inventory adapter");
        prepare(tile, inv, true);
        maid.getMaidInventory()
            .setInventorySlotContents(STORAGE, new ItemStack(Items.apple, 64));
        pulse(inv);
        require(count(inv) == 64 && count(maid.getMaidInventory()) == 0 && events == 1, label + " export");
        ItemWirelessIO.setMode(link, false);
        pulse(inv);
        require(count(inv) == 0 && count(maid.getMaidInventory()) == 64 && events == 2, label + " import");
        pass(label + " bidirectional conservation");

        prepare(tile, inv, true);
        for (int slot = 0; slot < inv.getSizeInventory(); slot++)
            inv.setInventorySlotContents(slot, new ItemStack(Items.stick, 64));
        inv.setInventorySlotContents(0, new ItemStack(Items.apple, 60));
        maid.getMaidInventory()
            .setInventorySlotContents(STORAGE, new ItemStack(Items.apple, 64));
        pulse(inv);
        require(
            inv.getStackInSlot(0).stackSize == 64 && maid.getMaidInventory()
                .getStackInSlot(STORAGE).stackSize == 60,
            label + " partial export");
        pulse(inv);
        require(
            maid.getMaidInventory()
                .getStackInSlot(STORAGE).stackSize == 60,
            label + " full destination");
        pass(label + " partial and full export");

        prepare(tile, inv, false);
        inv.setInventorySlotContents(0, new ItemStack(Items.apple, 64));
        maid.getMaidInventory()
            .setInventorySlotContents(STORAGE, new ItemStack(Items.apple, 60));
        pulse(inv);
        require(
            inv.getStackInSlot(0).stackSize == 60 && maid.getMaidInventory()
                .getStackInSlot(STORAGE).stackSize == 64,
            label + " partial import");
        pass(label + " partial import");

        prepare(tile, inv, true);
        ItemStack alpha = new ItemStack(Items.apple, 3);
        alpha.setTagCompound(new NBTTagCompound());
        alpha.getTagCompound()
            .setString("SmokeTag", "alpha");
        inv.setInventorySlotContents(0, alpha);
        ItemStack beta = alpha.copy();
        beta.stackSize = 7;
        beta.getTagCompound()
            .setString("SmokeTag", "beta");
        maid.getMaidInventory()
            .setInventorySlotContents(STORAGE, beta);
        pulse(inv);
        require(
            inv.getStackInSlot(0).stackSize == 3 && inv.getStackInSlot(1).stackSize == 7
                && "beta".equals(
                    inv.getStackInSlot(1)
                        .getTagCompound()
                        .getString("SmokeTag")),
            label + " NBT separation");
        pass(label + " NBT-preserving stacks");

        for (boolean exporting : new boolean[] { true, false }) {
            prepare(tile, inv, exporting);
            (exporting ? maid.getMaidInventory() : inv)
                .setInventorySlotContents(exporting ? STORAGE : 0, new ItemStack(Items.apple, 13));
            cancel = true;
            pulse(inv);
            require(
                events == 1 && (exporting ? count(inv) == 0 : count(maid.getMaidInventory()) == 0),
                label + " cancelled transfer");
        }
        pass(label + " both cancellation directions");

        prepare(tile, inv, true);
        maid.getMaidInventory()
            .setInventorySlotContents(STORAGE, new ItemStack(Items.apple, 11));
        int viewers = ChestManager.INSTANCE.find(tile)
            .getOpenCount(tile);
        if (tile instanceof WrappedChest) ((WrappedChest) tile).viewers++;
        else inv.openInventory();
        require(
            ChestManager.INSTANCE.find(tile)
                .getOpenCount(tile) > viewers,
            label + " real viewer count");
        pulse(inv);
        require(count(inv) == 0 && events == 0, label + " open viewer pause");
        if (tile instanceof WrappedChest) ((WrappedChest) tile).viewers--;
        else inv.closeInventory();
        pulse(inv);
        require(count(inv) == 11 && events == 1, label + " close resumes transfer");
        pass(label + " viewer pause and resume");

        prepare(tile, inv, true);
        maid.getMaidInventory()
            .setInventorySlotContents(STORAGE, new ItemStack(Items.apple, 9));
        Container before = player.openContainer;
        player.openContainer = new ViewingContainer(inv);
        world.playerEntities.add(player);
        try {
            pulse(inv);
            require(count(inv) == 0 && events == 0, label + " container slot pause");
        } finally {
            world.playerEntities.remove(player);
            player.openContainer = before;
        }
        pulse(inv);
        require(count(inv) == 9, label + " container close resumes");
        pass(label + " container slot identity");
    }

    private void exerciseControls() {
        prepare(vanilla, vanilla, true);
        maid.getMaidInventory()
            .setInventorySlotContents(STORAGE, new ItemStack(Items.apple, 5));
        maid.getMaidInventory()
            .setInventorySlotContents(STORAGE + 1, new ItemStack(Items.stick, 6));
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.stick, 4));
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.stick, 3));
        pulse(vanilla);
        require(count(vanilla) == 5 && count(maid.getMaidInventory()) == 13, "slot exclusions");
        pass("storage and both hands slot exclusions");

        prepare(vanilla, vanilla, true);
        maid.getMaidInventory()
            .setInventorySlotContents(STORAGE, new ItemStack(Items.apple, 5));
        ItemWirelessIO.setFilterMode(link, false);
        pulse(vanilla);
        require(count(vanilla) == 0, "empty whitelist rejects");
        ItemWirelessIO.setFilterList(link, new ItemStack[] { new ItemStack(Items.apple) });
        pulse(vanilla);
        require(count(vanilla) == 5, "whitelist permits listed item");
        pass("whitelist filtering");

        prepare(vanilla, vanilla, true);
        maid.getMaidInventory()
            .setInventorySlotContents(STORAGE, new ItemStack(Items.apple, 8));
        Container before = player.openContainer;
        player.openContainer = new MaidContainer(player.inventory, maid);
        world.playerEntities.add(player);
        try {
            pulse(vanilla);
            require(count(vanilla) == 0 && events == 0, "open maid container pauses");
        } finally {
            world.playerEntities.remove(player);
            player.openContainer = before;
        }
        pulse(vanilla);
        require(count(vanilla) == 8, "maid container close resumes");
        pass("maid GUI pauses accessories");

        prepare(vanilla, vanilla, true);
        maid.getMaidInventory()
            .setInventorySlotContents(STORAGE, new ItemStack(Items.apple, 8));
        link.getTagCompound()
            .setInteger("BindingDimension", maid.dimension + 1);
        pulse(vanilla);
        require(count(vanilla) == 0 && events == 0, "dimension mismatch");
        link.getTagCompound()
            .setInteger("BindingDimension", maid.dimension);
        int radius = GeneralConfig.maidNonHomeRange;
        try {
            GeneralConfig.maidNonHomeRange = 1;
            pulse(vanilla);
            require(count(vanilla) == 0 && events == 0, "range rejection");
        } finally {
            GeneralConfig.maidNonHomeRange = radius;
        }
        ItemWirelessIO.setBindingPos(link, 1600, 80, 1600);
        require(
            !world.getChunkProvider()
                .chunkExists(100, 100),
            "unloaded chunk fixture");
        pulse(vanilla);
        require(
            !world.getChunkProvider()
                .chunkExists(100, 100) && events == 0,
            "no forced remote chunk load");
        pass("dimension range and unloaded chunk guards");
    }

    private void exerciseWrapped() {
        IChestType type = ChestManager.INSTANCE.find(wrapped);
        ItemStack probe = new ItemStack(ModItems.WIRELESS_IO);
        wrapped.permitted = false;
        require(
            !((ItemWirelessIO) ModItems.WIRELESS_IO).onItemUse(probe, player, world, 34, 80, 35, 1, 0, 0, 0),
            "denied wrapper binding");
        require(ItemWirelessIO.getBindingPos(probe) == null, "denied binding leaves item unbound");
        wrapped.permitted = true;
        require(
            ((ItemWirelessIO) ModItems.WIRELESS_IO).onItemUse(probe, player, world, 34, 80, 35, 1, 0, 0, 0),
            "allowed wrapper binding");
        require(type.canOpenByPlayer(wrapped, player), "adapter binding permission");
        pass("extension binding permissions");
        exerciseInventory("wrapped", wrapped, wrapped.inventory);
        wrapped.inventory.strictSides = true;
        prepare(wrapped, wrapped.inventory, true);
        maid.getMaidInventory()
            .setInventorySlotContents(STORAGE, new ItemStack(Items.apple, 12));
        pulse(wrapped.inventory);
        require(count(wrapped.inventory) == 0, "wrong side insertion");
        link.getTagCompound()
            .setInteger("BindingSide", 4);
        pulse(wrapped.inventory);
        require(
            wrapped.inventory.getStackInSlot(1).stackSize == 12 && count(maid.getMaidInventory()) == 0,
            "sided insertion");
        ItemWirelessIO.setMode(link, false);
        wrapped.inventory.extract = false;
        pulse(wrapped.inventory);
        require(count(maid.getMaidInventory()) == 0, "sided extraction veto");
        wrapped.inventory.extract = true;
        pulse(wrapped.inventory);
        require(count(maid.getMaidInventory()) == 12, "sided extraction resumes");
        wrapped.inventory.strictSides = false;
        pass("extension sided inventory contract");

        prepare(wrapped, wrapped.inventory, true);
        maid.getMaidInventory()
            .setInventorySlotContents(STORAGE, new ItemStack(Items.apple, 14));
        wrapped.alias = maid.getMaidInventory();
        pulse(wrapped.inventory);
        require(count(maid.getMaidInventory()) == 14 && events == 0, "self inventory adapter rejected");
        wrapped.alias = null;
        pass("self inventory protection");
    }

    private void exerciseDoubleChest() {
        clear(vanilla);
        world.setBlock(35, 80, 32, Blocks.chest);
        TileEntityChest other = (TileEntityChest) world.getTileEntity(35, 80, 32);
        IInventory combined = ((net.minecraft.block.BlockChest) Blocks.chest).func_149951_m(world, 34, 80, 32);
        require(combined instanceof InventoryLargeChest && combined.getSizeInventory() == 54, "actual double chest");
        prepare(vanilla, combined, false);
        other.setInventorySlotContents(26, new ItemStack(Items.apple, 17));
        other.openInventory();
        pulse(combined);
        require(count(maid.getMaidInventory()) == 0 && events == 0, "other half viewer pause");
        other.closeInventory();
        pulse(combined);
        require(count(maid.getMaidInventory()) == 17 && count(combined) == 0, "other half extraction");
        pass("double chest opposite-half viewers and extraction");
        world.setBlockToAir(35, 80, 32);
    }

    private void exerciseComposite() {
        world.setBlock(36, 80, 35, Blocks.chest);
        world.setBlock(38, 80, 35, Blocks.chest);
        TileEntityChest first = (TileEntityChest) world.getTileEntity(36, 80, 35);
        TileEntityChest second = (TileEntityChest) world.getTileEntity(38, 80, 35);
        IInventory combined = new CompositeInventory(new InventoryLargeChest("compound", first, second));
        wrapped.alias = combined;
        wrapped.parts = Arrays.<IInventory>asList(first, second);
        try {
            exerciseInventory("composite", wrapped, combined);
            for (boolean exporting : new boolean[] { true, false }) {
                prepare(wrapped, combined, exporting);
                (exporting ? maid.getMaidInventory() : second)
                    .setInventorySlotContents(exporting ? STORAGE : 0, new ItemStack(Items.apple, 15));
                second.openInventory();
                try {
                    pulse(combined);
                    require(events == 0, "component viewer must pause before event");
                    require(
                        count(exporting ? combined : maid.getMaidInventory()) == 0,
                        "component viewer pauses both directions");
                } finally {
                    second.closeInventory();
                }
                pulse(combined);
                require(count(exporting ? combined : maid.getMaidInventory()) == 15, "component close resumes");
                pass("composite component viewer " + (exporting ? "export" : "import"));

                for (IInventory part : new IInventory[] { first, second,
                    new InventoryLargeChest("overlap", first, new InventoryBasic("other", false, 9)) }) {
                    prepare(wrapped, combined, exporting);
                    (exporting ? maid.getMaidInventory() : second)
                        .setInventorySlotContents(exporting ? STORAGE : 0, new ItemStack(Items.apple, 12));
                    Container before = player.openContainer;
                    player.openContainer = new ViewingContainer(part);
                    world.playerEntities.add(player);
                    try {
                        pulse(combined);
                        require(events == 0, "component GUI pauses before event");
                        require(count(exporting ? combined : maid.getMaidInventory()) == 0, "component GUI pauses");
                    } finally {
                        world.playerEntities.remove(player);
                        player.openContainer = before;
                    }
                    pulse(combined);
                    require(count(exporting ? combined : maid.getMaidInventory()) == 12, "component GUI close resumes");
                }
                pass("composite component and overlapping GUI " + (exporting ? "export" : "import"));
            }

            prepare(wrapped, combined, true);
            maid.getMaidInventory()
                .setInventorySlotContents(STORAGE, new ItemStack(Items.apple, 9));
            Container before = player.openContainer;
            player.openContainer = new ViewingContainer(new InventoryBasic("unrelated", false, 9));
            world.playerEntities.add(player);
            try {
                pulse(combined);
                require(count(combined) == 9 && events == 1, "unrelated GUI permits transfer");
            } finally {
                world.playerEntities.remove(player);
                player.openContainer = before;
            }
            pass("composite unrelated GUI remains usable");

            prepare(wrapped, combined, true);
            maid.getMaidInventory()
                .setInventorySlotContents(STORAGE, new ItemStack(Items.apple, 10));
            wrapped.parts = Collections.emptyList();
            pulse(combined);
            require(count(combined) == 0 && events == 0, "unavailable component set pauses");
            wrapped.parts = Arrays.<IInventory>asList(first, null);
            pulse(combined);
            require(count(combined) == 0 && events == 0, "unloaded component pauses");
            wrapped.parts = Arrays.<IInventory>asList(first, second);
            pulse(combined);
            require(count(combined) == 10 && events == 1, "recovered component set resumes");
            pass("composite unavailable components pause and recover");

            for (boolean exporting : new boolean[] { true, false }) {
                prepare(wrapped, combined, exporting);
                maid.getMaidInventory()
                    .setInventorySlotContents(STORAGE, new ItemStack(Items.apple, 14));
                wrapped.alias = new CompositeInventory(
                    new InventoryLargeChest("self", maid.getMaidInventory(), second));
                wrapped.parts = Arrays.<IInventory>asList(maid.getMaidInventory(), second);
                WirelessIOHelper.tick(maid);
                require(
                    events == 0 && count(second) == 0
                        && maid.getMaidInventory()
                            .getStackInSlot(STORAGE).stackSize == 14
                        && count(maid.getMaidInventory()) == 14,
                    "composite self alias rejects before mutation");
                wrapped.alias = combined;
                wrapped.parts = Arrays.<IInventory>asList(first, second);
                pass("composite self alias " + (exporting ? "export" : "import"));
            }
        } finally {
            wrapped.alias = null;
            wrapped.parts = null;
            world.setBlockToAir(36, 80, 35);
            world.setBlockToAir(38, 80, 35);
        }
    }

    private void exerciseIronChest() throws Exception {
        boolean expected = Boolean.getBoolean("tlm.wireless.expectIronChest");
        require(Loader.isModLoaded("IronChest") == expected, "optional IronChest presence");
        if (!expected) {
            for (IChestType type : ChestManager.INSTANCE.getAllChestTypes())
                require(!(type instanceof IronChestCompat), "no optional adapter without mod");
            pass("IronChest absent optional class loading");
            return;
        }
        require(
            "6.1.13".equals(
                Loader.instance()
                    .getIndexedModList()
                    .get("IronChest")
                    .getVersion()),
            "IronChest target version");
        Block block = (Block) Class.forName("cpw.mods.ironchest.IronChest")
            .getField("ironChestBlock")
            .get(null);
        world.setBlock(34, 80, 38, block, 0, 3);
        TileEntity tile = world.getTileEntity(34, 80, 38);
        IInventory inv = (IInventory) tile;
        IChestType type = ChestManager.INSTANCE.find(tile);
        require(type instanceof IronChestCompat && inv.getSizeInventory() == 54, "real IronChest adapter priority");
        require(type.canOpenByPlayer(tile, player), "near player IronChest permission");
        player.setPosition(100.5, 80, 100.5);
        require(!type.canOpenByPlayer(tile, player), "far player IronChest permission");
        player.setPosition(32.5, 80, 32.5);
        pass("IronChest 6.1.13 identity and binding permission");
        exerciseInventory("IronChest", tile, inv);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            ticks++;
            if (ticks == 30) setup();
            if (maid == null) return;
            require(!maid.isDead, "maid retained by server");
            if (maid.ticksExisted < 100) {
                require(count(vanilla) == 0 && count(maid.getMaidInventory()) == 19, "no early automatic transfer");
                return;
            }
            require(
                maid.ticksExisted == 100 && count(vanilla) == 19 && count(maid.getMaidInventory()) == 0,
                "automatic transfer on actual entity tick 100");
            pass("native 100-tick cadence");
            exerciseInventory("vanilla", vanilla, vanilla);
            exerciseControls();
            exerciseWrapped();
            exerciseDoubleChest();
            exerciseComposite();
            exerciseIronChest();
            clear(maid.getBaubleInventory());
            ForgeChunkManager.releaseTicket(ticket);
            System.out.println(
                "MAID_WIRELESS_COMPLETE_PASS cases=" + passes
                    + " ironChest="
                    + Loader.isModLoaded("IronChest")
                    + " java="
                    + System.getProperty("java.version"));
            MaidCompatibilitySmoke.run(world, player);
            Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
            done = true;
            MinecraftServer.getServer()
                .initiateShutdown();
        } catch (Throwable failure) {
            System.out.println("MAID_WIRELESS_FAIL tick=" + ticks);
            failure.printStackTrace();
            if (ticket != null) ForgeChunkManager.releaseTicket(ticket);
            done = true;
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    @LittleMaidExtension
    public static class Extension implements ILittleMaid {

        public Extension() {}

        @Override
        public void addChestType(ChestManager manager) {
            manager.add(new WrappedAdapter());
        }

        @Override
        public void addMaidVehicle(com.github.tartaricacid.touhoulittlemaid.entity.ai.VehicleManager manager) {
            manager.add(MaidCompatibilitySmoke.extensionVehicle());
        }
    }

    public static class WrappedAdapter implements IChestType {

        @Override
        public boolean isChest(TileEntity tile) {
            return tile instanceof WrappedChest;
        }

        @Override
        public IInventory getInventory(World world, int x, int y, int z, TileEntity tile) {
            WrappedChest chest = (WrappedChest) tile;
            return chest.alias == null ? chest.inventory : chest.alias;
        }

        @Override
        public List<IInventory> getInventoryParts(TileEntity tile, IInventory inventory) {
            WrappedChest chest = (WrappedChest) tile;
            return chest.parts == null ? Collections.singletonList(inventory) : chest.parts;
        }

        @Override
        public boolean canOpenByPlayer(TileEntity tile, EntityPlayer player) {
            return ((WrappedChest) tile).permitted;
        }

        @Override
        public int getOpenCount(TileEntity tile) {
            return ((WrappedChest) tile).viewers;
        }
    }

    public static class WrappedChest extends TileEntity {

        private final ProbeInventory inventory = new ProbeInventory();
        private IInventory alias;
        private List<IInventory> parts;
        private boolean permitted = true;
        private int viewers;
    }

    /** Deliberately opaque wrapper: GUI slots can refer to its backing inventories instead. */
    public static class CompositeInventory extends InventoryBasic {

        private final IInventory delegate;

        public CompositeInventory(IInventory delegate) {
            super("wireless_smoke_composite", false, 0);
            this.delegate = delegate;
        }

        @Override
        public int getSizeInventory() {
            return delegate.getSizeInventory();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return delegate.getStackInSlot(slot);
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            return delegate.decrStackSize(slot, amount);
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return delegate.getStackInSlotOnClosing(slot);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            delegate.setInventorySlotContents(slot, stack);
        }

        @Override
        public void markDirty() {
            delegate.markDirty();
        }

        @Override
        public int getInventoryStackLimit() {
            return delegate.getInventoryStackLimit();
        }

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return delegate.isItemValidForSlot(slot, stack);
        }
    }

    public static class ProbeInventory extends InventoryBasic implements ISidedInventory {

        private boolean strictSides;
        private boolean extract = true;

        public ProbeInventory() {
            super("wireless_smoke_wrapped", false, 9);
        }

        @Override
        public int[] getAccessibleSlotsFromSide(int side) {
            return strictSides ? side == 4 ? new int[] { 1 } : new int[0] : new int[] { 0, 1, 2, 3, 4, 5, 6, 7, 8 };
        }

        @Override
        public boolean canInsertItem(int slot, ItemStack stack, int side) {
            return !strictSides || side == 4 && slot == 1 && stack.getItem() == Items.apple;
        }

        @Override
        public boolean canExtractItem(int slot, ItemStack stack, int side) {
            return !strictSides || extract && side == 4 && slot == 1;
        }
    }

    public static class ViewingContainer extends Container {

        public ViewingContainer(IInventory inventory) {
            for (int slot = 0; slot < inventory.getSizeInventory(); slot++)
                addSlotToContainer(new Slot(inventory, slot, 0, 0));
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }
}
