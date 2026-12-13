package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;

import com.github.tartaricacid.touhoulittlemaid.block.BlockMaidBed;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.item.ItemMaidBeacon;
import com.github.tartaricacid.touhoulittlemaid.item.ItemMaidBed;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBoard;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBed;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Semantic 1.7.10 dye cases through native block activation, plus colored-bed harvest and replacement. */
@Mod(
    modid = "tlm_bed_dye_smoke",
    name = "Maid bed dye smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBedDyeSmoke {

    private static final int X = 8, Y = 80, Z = 8;
    // Explicit old ItemDye metadata -> existing BedColor IDs, labelled by actual dye meaning.
    private static final String[] COLORS = { "white", "black", "yellow", "blue", "green", "purple", "pink" };
    private static final int[] DYE_METADATA = { 15, 0, 11, 4, 2, 5, 9 };
    private static final int[] BED_COLORS = { 0, 15, 4, 11, 13, 10, 6 };
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private WorldServer world;
    private EntityPlayerMP player;
    private int ticks, cases;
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
            this.world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            this.world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            this.world.theChunkProviderServer.loadChunk(0, 0);
            this.player = player(this.world);
            verifyMultiBlockPlacement();
            record("START entry=ItemInWorldManager.activateBlockOrUseItem java=" + System.getProperty("java.version"));
            for (int i = 0; i < COLORS.length; i++) {
                final int index = i;
                runCase(COLORS[i] + "_foot", () -> allowed(index, false));
                runCase(COLORS[i] + "_head", () -> allowed(index, true));
            }
            runCase("red_refused", () -> refused(1));
            runCase("cyan_refused", () -> refused(6));
            runCase("magenta_refused", () -> refused(13));
            runCase("same_color_preserves_dye", this::sameColor);
            runCase("creative_preserves_dye", this::creative);
            runCase("foot_harvest_replaces_color", () -> harvestAndReplace(false));
            runCase("head_harvest_replaces_color", () -> harvestAndReplace(true));
            record("SUMMARY cases=" + this.cases + " failures=" + this.failures.size());
            require(this.cases == 21 && this.failures.isEmpty(), "complete semantic bed dye matrix: " + this.failures);
            System.out
                .println("MAID_BED_DYE_PASS cases=21 semanticColors=7 nativePlayerEntry=true harvestReplacement=true");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void runCase(String name, Scenario scenario) {
        ++this.cases;
        try {
            reset();
            scenario.run();
            record("CASE " + name + " PASS");
        } catch (Throwable failure) {
            this.failures.add(name + ": " + failure);
            record("CASE " + name + " FAIL " + failure);
            failure.printStackTrace();
        }
    }

    private void allowed(int index, boolean head) {
        int expected = BED_COLORS[index];
        placeBed(expected == 6 ? 0 : 6);
        ItemStack dye = new ItemStack(Items.dye, 3, DYE_METADATA[index]);
        this.player.inventory.setInventorySlotContents(0, dye);
        require(activate(head), "actual allowed dye interaction succeeds");
        require(bed().getColor() == expected, COLORS[index] + " dye produces semantic " + COLORS[index] + " BedColor");
        require(dye.stackSize == 2, "successful survival dye interaction costs one");
        record(
            "COLOR " + COLORS[index]
                + " metadata="
                + DYE_METADATA[index]
                + " bedColor="
                + bed().getColor()
                + " entry="
                + (head ? "head" : "foot"));
    }

    private void refused(int metadata) {
        placeBed(6);
        ItemStack dye = new ItemStack(Items.dye, 3, metadata);
        this.player.inventory.setInventorySlotContents(0, dye);
        require(!activate(false), "unsupported semantic dye is refused");
        require(bed().getColor() == 6 && dye.stackSize == 3, "unsupported dye preserves bed color and inventory");
    }

    private void sameColor() {
        placeBed(0);
        ItemStack white = new ItemStack(Items.dye, 3, 15);
        this.player.inventory.setInventorySlotContents(0, white);
        activate(true);
        require(bed().getColor() == 0 && white.stackSize == 3, "white dye on white bed preserves its count");
    }

    private void creative() {
        placeBed(6);
        this.player.theItemInWorldManager.setGameType(WorldSettings.GameType.CREATIVE);
        ItemStack blue = new ItemStack(Items.dye, 3, 4);
        this.player.inventory.setInventorySlotContents(0, blue);
        require(activate(false), "creative blue dye interaction succeeds");
        require(bed().getColor() == 11 && blue.stackSize == 3, "creative recolors blue without consuming dye");
    }

    private void harvestAndReplace(boolean head) {
        placeBed(6);
        this.player.inventory.setInventorySlotContents(0, new ItemStack(Items.dye, 1, 11));
        require(activate(head) && bed().getColor() == 4, "yellow dye recolors before harvest");
        this.player.inventory.setInventorySlotContents(0, null);
        require(
            this.player.theItemInWorldManager.tryHarvestBlock(X, Y, head ? Z + 1 : Z),
            "native bed harvest succeeds");
        require(this.world.isAirBlock(X, Y, Z) && this.world.isAirBlock(X, Y, Z + 1), "both halves removed");
        List<EntityItem> drops = bedDrops();
        require(drops.size() == 1, "bed harvest drops exactly one item");
        ItemStack returned = drops.get(0)
            .getEntityItem();
        require(returned.stackSize == 1 && ItemMaidBed.getColor(returned) == 4, "dropped bed preserves yellow color");
        drops.get(0)
            .setDead();
        this.player.inventory.setInventorySlotContents(0, returned);
        require(place(returned), "native placement of harvested bed succeeds");
        require(bed().getColor() == 4 && returned.stackSize == 0, "replacement restores yellow and consumes one bed");
    }

    private void placeBed(int color) {
        ItemStack stack = new ItemStack(Item.getItemFromBlock(ModBlocks.MAID_BED));
        ItemMaidBed.setColor(stack, color);
        this.player.inventory.setInventorySlotContents(0, stack);
        require(place(stack), "native colored-bed placement succeeds");
        require(this.world.getBlock(X, Y, Z) == ModBlocks.MAID_BED, "bed foot placed");
        require(this.world.getBlock(X, Y, Z + 1) == ModBlocks.MAID_BED, "bed head placed at yaw-zero direction");
        require(bed().getColor() == color, "placement preserves BedColor input");
    }

    private void verifyMultiBlockPlacement() {
        for (Block board : new Block[] { ModBlocks.GOMOKU, ModBlocks.CCHESS, ModBlocks.WCHESS }) {
            reset();
            this.world.setBlock(X - 3, Y - 1, Z, Blocks.stone);
            ItemStack first = new ItemStack(board);
            this.player.inventory.setInventorySlotContents(0, first);
            require(place(first) && first.stackSize == 0, "place board");
            TileEntityBoard center = (TileEntityBoard) this.world.getTileEntity(X, Y, Z);
            require(center != null, "board center tile created");
            // The old metadata-zero rollback treated X-2 as LEFT_UP and reached into the first board.
            verifyBlocked(board, X - 2);
            require(this.world.getTileEntity(X, Y, Z) == center, "blocked placement preserves board tile");
            this.player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
            ItemStack second = new ItemStack(board);
            this.player.inventory.setInventorySlotContents(0, second);
            require(placeAt(second, X - 3) && second.stackSize == 0, "adjacent board");
            this.world.setBlockToAir(X - 2, Y, Z);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                require(this.world.isAirBlock(X - 3 + dx, Y, Z + dz), "removed all nine parts");
                require(
                    this.world.getBlock(X + dx, Y, Z + dz) == board
                        && this.world.getBlockMetadata(X + dx, Y, Z + dz) == 4 + dx + dz * 3,
                    "preserved adjacent part");
            }
            require(this.world.getTileEntity(X, Y, Z) == center, "neighbor removal preserves board tile");
        }
        reset();
        this.world.setBlock(X, Y, Z + 1, Blocks.stone);
        verifyBlocked(ModBlocks.MAID_BED, X);
        require(this.world.getBlock(X, Y, Z + 1) == Blocks.stone, "bed obstruction unchanged");
        reset();
        this.world.setBlock(X, Y + 1, Z, Blocks.stone);
        verifyBlocked(ModBlocks.MAID_BEACON, X);
        require(this.world.getBlock(X, Y + 1, Z) == Blocks.stone, "beacon obstruction unchanged");
        require(!ModBlocks.MAID_BEACON.canPlaceBlockAt(this.world, X, this.world.getHeight() - 1, Z), "ceiling");
        reset();
        placeBed(11);
        for (boolean occupied : new boolean[] { true, false }) {
            BlockMaidBed.setOccupied(this.world, X, Y, Z + 1, occupied);
            require(
                this.world.getBlockMetadata(X, Y, Z) == (occupied ? 5 : 1)
                    && this.world.getBlockMetadata(X, Y, Z + 1) == (occupied ? 13 : 9),
                "occupied on both halves");
            require(bed().getColor() == 11, "occupancy preserves bed color");
        }
        reset();
        for (Block block : new Block[] { ModBlocks.MAID_BED, ModBlocks.MAID_BEACON }) {
            for (int meta : new int[] { 0, 8 }) {
                this.world.setBlock(X, Y, Z, block, meta, 2);
                this.world.notifyBlockOfNeighborChange(X, Y, Z, Blocks.stone);
                require(this.world.isAirBlock(X, Y, Z), "orphan removed");
            }
        }
        System.out.println("MAID_MULTIBLOCK_PASS blocked=10 adjacentBoards=3 occupied=true orphans=4");
    }

    private void verifyBlocked(Block block, int x) {
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(X - 5, Y - 2, Z - 3, X + 4, Y + 3, Z + 5);
        for (WorldSettings.GameType mode : new WorldSettings.GameType[] { WorldSettings.GameType.SURVIVAL,
            WorldSettings.GameType.CREATIVE }) {
            this.player.theItemInWorldManager.setGameType(mode);
            ItemStack stack = new ItemStack(block);
            if (block == ModBlocks.MAID_BED) ItemMaidBed.setColor(stack, 11);
            if (block == ModBlocks.MAID_BEACON) ItemMaidBeacon.setStoragePower(stack, 32.5F);
            this.player.inventory.setInventorySlotContents(0, stack);
            ItemStack before = stack.copy();
            int drops = this.world.getEntitiesWithinAABB(EntityItem.class, area)
                .size();
            require(!placeAt(stack, x), "blocked use refused " + block + " " + mode);
            require(
                this.world.isAirBlock(x, Y, Z) && ItemStack.areItemStacksEqual(before, this.player.getHeldItem()),
                "blocked placement preserves stack and NBT");
            require(
                this.world.getEntitiesWithinAABB(EntityItem.class, area)
                    .size() == drops,
                "no extra drops");
        }
    }

    private boolean placeAt(ItemStack stack, int x) {
        return this.player.theItemInWorldManager
            .activateBlockOrUseItem(this.player, this.world, stack, x, Y - 1, Z, 1, 0.5F, 1.0F, 0.5F);
    }

    private boolean place(ItemStack stack) {
        return placeAt(stack, X);
    }

    private boolean activate(boolean head) {
        return this.player.theItemInWorldManager.activateBlockOrUseItem(
            this.player,
            this.world,
            this.player.getHeldItem(),
            X,
            Y,
            head ? Z + 1 : Z,
            1,
            0.5F,
            0.5F,
            0.5F);
    }

    private TileEntityMaidBed bed() {
        return (TileEntityMaidBed) this.world.getTileEntity(X, Y, Z + 1);
    }

    private List<EntityItem> bedDrops() {
        List<EntityItem> result = new ArrayList<EntityItem>();
        List<EntityItem> nearby = this.world.getEntitiesWithinAABB(
            EntityItem.class,
            AxisAlignedBB.getBoundingBox(X - 3, Y - 2, Z - 3, X + 4, Y + 3, Z + 5));
        for (EntityItem entity : nearby) {
            if (!entity.isDead && entity.getEntityItem()
                .getItem() == Item.getItemFromBlock(ModBlocks.MAID_BED)) result.add(entity);
        }
        return result;
    }

    private void reset() {
        for (int x = X - 2; x <= X + 2; x++) for (int z = Z - 2; z <= Z + 3; z++) {
            this.world.setBlock(x, Y - 1, z, Blocks.stone);
            for (int y = Y; y <= Y + 2; y++) this.world.setBlockToAir(x, y, z);
        }
        for (EntityItem entity : bedDrops()) entity.setDead();
        this.player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        this.player.inventory.setInventorySlotContents(0, null);
    }

    private static EntityPlayerMP player(WorldServer world) {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "BedDye"),
            new ItemInWorldManager(world));
        player.setPosition(X + 0.5D, Y, Z - 3.0D);
        player.rotationYaw = 0.0F;
        player.inventory.currentItem = 0;
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        return player;
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_BED_DYE " + line);
    }

    private void finish(Throwable failure) {
        if (this.done) return;
        this.done = true;
        if (failure != null) failure.printStackTrace();
        try {
            record(failure == null ? "PASS" : "FAIL " + failure);
            Files.write(Paths.get("observations.txt"), this.observations, StandardCharsets.UTF_8);
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable outputFailure) {
            outputFailure.printStackTrace();
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private static void require(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }

    private interface Scenario {

        void run() throws Exception;
    }
}
