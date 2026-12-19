package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.Explosion;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.world.BlockEvent;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.gui.PicnicBasketContainer;
import com.github.tartaricacid.touhoulittlemaid.item.ItemPicnicBasket;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Native player placement, nine-slot food conservation, harvest and Forge multi-place rollback. */
@Mod(
    modid = "tlm_picnic_placement_smoke",
    name = "Maid picnic placement smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidPicnicPlacementSmoke {

    private static final int X = 8, Y = 80, Z = 8;
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private WorldServer world;
    private EntityPlayerMP player;
    private ItemStack source;
    private int ticks, cases, placeEvents;
    private boolean cancelPlacement, done, allowEdit = true;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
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
            record("START entry=ItemInWorldManager.activateBlockOrUseItem java=" + System.getProperty("java.version"));
            runCase("survival_single_center_harvest", () -> placement(false, 1, false));
            runCase("survival_two_side_harvest", () -> placement(false, 2, true));
            runCase("creative_retains_source", () -> placement(true, 1, false));
            runCase("survival_multi_place_cancel", () -> cancellation(false));
            runCase("creative_multi_place_cancel", () -> cancellation(true));
            runCase("bottom_face_uses_lower_target", () -> bottomPlacement());
            for (int side = 2; side <= 5; side++) {
                final int clickedSide = side;
                runCase(
                    "horizontal_face_" + side + "_rejects_occupied_footprint",
                    () -> horizontalPlacement(clickedSide));
            }
            runCase("replaceable_clicked_cell_keeps_target", () -> replaceablePlacement());
            runCase("unsupported_replaceable_target_rejected", () -> unsupportedPlacement());
            runCase("lower_slab_support_rejected", () -> slabPlacement(false));
            runCase("upper_slab_support_accepted", () -> slabPlacement(true));
            runCase("edit_hook_denial_preserves_source", () -> deniedEdit());
            runCase("native_entity_collision_preserves_source", () -> collision());
            runCase("shift_food_only", this::shiftFood);
            runCase("explode_center", () -> explode(0, true));
            runCase("explode_side", () -> explode(2, true));
            runCase("no_tile_drops", () -> explode(-2, false));
            record("SUMMARY cases=" + this.cases + " failures=" + this.failures.size());
            require(this.cases == 20 && this.failures.isEmpty(), "complete picnic placement matrix: " + this.failures);
            System.out.println(
                "MAID_PICNIC_PLACEMENT_PASS cases=20 nativePlayerEntry=true nineFoodSlots=true forgeRollback=true sixFaces=true support=true editHook=true collision=true");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    @SubscribeEvent
    public void multiPlace(BlockEvent.MultiPlaceEvent event) {
        if (event.player != this.player || event.placedBlock != ModBlocks.PICNIC_MAT) return;
        ++this.placeEvents;
        require(
            event.getReplacedBlockSnapshots()
                .size() == 25,
            "native Forge event contains all 25 mat cells");
        require(event.itemInHand == this.source, "native Forge event exposes real source basket");
        if (this.cancelPlacement) event.setCanceled(true);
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

    private void placement(boolean creative, int count, boolean breakSide) {
        this.player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        this.source = basket(count);
        ItemStack original = this.source.copy();
        this.player.inventory.setInventorySlotContents(0, this.source);
        require(place(), "native player placement succeeds");
        require(this.placeEvents == 1, "exactly one native multi-place event");
        require(this.source.stackSize == (creative ? count : count - 1), "placement charges one only in survival");
        require(ItemStack.areItemStackTagsEqual(original, this.source), "source basket NBT remains intact");
        require(matCount() == 25, "all 25 mat cells placed");
        TileEntityPicnicMat center = (TileEntityPicnicMat) this.world.getTileEntity(X, Y, Z);
        require(center != null && center.isCenter(), "actual center tile exists");
        ItemStack[] expected = ItemPicnicBasket.readContainer(original);
        for (int slot = 0; slot < ItemPicnicBasket.SLOT_COUNT; slot++) {
            require(
                ItemStack.areItemStacksEqual(expected[slot], center.getStackInSlot(slot)),
                "center food slot " + slot);
        }
        require(basketDrops().isEmpty(), "placement itself produces no basket drops");
        if (creative) return;
        this.player.inventory.setInventorySlotContents(0, null);
        require(
            this.player.theItemInWorldManager.tryHarvestBlock(breakSide ? X + 2 : X, Y, Z),
            "native player harvest succeeds");
        require(matCount() == 0, "harvest removes the entire mat");
        List<EntityItem> drops = basketDrops();
        require(drops.size() == 1, "harvest returns exactly one basket entity");
        ItemStack returned = drops.get(0)
            .getEntityItem();
        require(returned.stackSize == 1, "returned basket count is one");
        ItemStack[] actual = ItemPicnicBasket.readContainer(returned);
        for (int slot = 0; slot < ItemPicnicBasket.SLOT_COUNT; slot++) {
            require(ItemStack.areItemStacksEqual(expected[slot], actual[slot]), "returned food slot " + slot);
        }
        require(this.source.stackSize + returned.stackSize == count, "basket count conserved after place and harvest");
        record(
            "CONSERVATION original=" + count
                + " source="
                + this.source.stackSize
                + " returned="
                + returned.stackSize
                + " foodSlots=9");
    }

    private void shiftFood() {
        ItemStack basket = new ItemStack(ModItems.PICNIC_BASKET);
        this.player.inventory.setInventorySlotContents(0, basket);
        PicnicBasketContainer menu = new PicnicBasketContainer(this.player.inventory, basket, 0);
        ItemStack stick = new ItemStack(Items.stick);
        this.player.inventory.setInventorySlotContents(9, stick);
        require(menu.transferStackInSlot(this.player, 9) == null && stick.stackSize == 1, "reject non-food");
        require(ItemPicnicBasket.readContainer(basket)[0] == null, "no non-food in basket");
        this.player.inventory.setInventorySlotContents(9, new ItemStack(Items.apple, 3));
        require(menu.transferStackInSlot(this.player, 9) != null, "accept food");
        require(ItemPicnicBasket.readContainer(basket)[0].stackSize == 3, "food persists");
    }

    private void explode(int offset, boolean drops) {
        ItemStack original = prepareSource();
        require(place(), "place before explosion");
        TileEntityPicnicMat center = (TileEntityPicnicMat) this.world.getTileEntity(X, Y, Z);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            require(!(this.world.getTileEntity(X + dx, Y, Z + dz) instanceof IInventory), "no hopper inventory");
        }
        List<EntitySit> seats = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            int[] pos = center.findFreeSeat();
            require(
                pos != null && Math.abs(pos[0] - X - 0.5D) == 1.5D && Math.abs(pos[1] - Z - 0.5D) == 1.5D,
                "diagonal seat");
            EntitySit seat = new EntitySit(this.world, pos[0], Y + 0.0625D, pos[1], EntitySit.HOME_MEAL, X, Y, Z);
            require(this.world.spawnEntityInWorld(seat), "spawn seat");
            seats.add(seat);
        }
        require(center.findFreeSeat() == null, "four seats occupied");
        boolean saved = this.world.getGameRules()
            .getGameRuleBooleanValue("doTileDrops");
        try {
            this.world.getGameRules()
                .setOrCreateGameRule("doTileDrops", Boolean.toString(drops));
            Explosion explosion = new Explosion(this.world, null, X + offset, Y, Z, 1.0F);
            explosion.affectedBlockPositions.add(new ChunkPosition(X + offset, Y, Z));
            explosion.doExplosionB(false);
        } finally {
            this.world.getGameRules()
                .setOrCreateGameRule("doTileDrops", Boolean.toString(saved));
        }
        for (EntitySit seat : seats) require(seat.isDead, "seat removed immediately");
        require(matCount() == 0 && basketDrops().size() == (drops ? 1 : 0), "explosion drop count");
        if (drops) {
            ItemStack[] expected = ItemPicnicBasket.readContainer(original);
            ItemStack[] actual = ItemPicnicBasket.readContainer(
                basketDrops().get(0)
                    .getEntityItem());
            for (int i = 0; i < expected.length; i++)
                require(ItemStack.areItemStacksEqual(expected[i], actual[i]), "explosion slot " + i);
        }
    }

    private void cancellation(boolean creative) {
        this.player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        this.source = basket(1);
        ItemStack original = this.source.copy();
        this.player.inventory.setInventorySlotContents(0, this.source);
        this.cancelPlacement = true;
        require(!place(), "native placement reports Forge cancellation");
        require(this.placeEvents == 1, "cancel listener receives one multi-place event");
        require(ItemStack.areItemStacksEqual(original, this.source), "cancel preserves source count and complete NBT");
        require(matCount() == 0, "cancel restores every mat cell to air");
        require(basketDrops().isEmpty(), "snapshot rollback does not drop a duplicate basket");
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            require(this.world.isAirBlock(X + dx, Y, Z + dz), "rollback air cell " + dx + "," + dz);
            require(this.world.getTileEntity(X + dx, Y, Z + dz) == null, "rollback removes tile " + dx + "," + dz);
        }
    }

    private boolean place() {
        return place(X, Y - 1, Z, 1);
    }

    private boolean place(int x, int y, int z, int side) {
        return this.player.theItemInWorldManager
            .activateBlockOrUseItem(this.player, this.world, this.source, x, y, z, side, 0.5F, 0.5F, 0.5F);
    }

    private ItemStack prepareSource() {
        this.player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        this.source = basket(1);
        this.player.inventory.setInventorySlotContents(0, this.source);
        return this.source.copy();
    }

    private void assertPlaced(ItemStack original) {
        require(this.placeEvents == 1, "one native multi-place event");
        require(this.source.stackSize == 0, "successful placement consumes exactly one basket");
        require(ItemStack.areItemStackTagsEqual(original, this.source), "successful placement retains source NBT");
        require(matCount() == 25, "all cells use expected target height");
        require(allMatCount() == 25, "no mat cells appear at an unintended height");
        TileEntityPicnicMat center = (TileEntityPicnicMat) this.world.getTileEntity(X, Y, Z);
        require(center != null && center.isCenter(), "centre uses actual resolved target");
        ItemStack[] expected = ItemPicnicBasket.readContainer(original);
        for (int slot = 0; slot < expected.length; slot++) {
            require(
                ItemStack.areItemStacksEqual(expected[slot], center.getStackInSlot(slot)),
                "resolved target food " + slot);
        }
        require(basketDrops().isEmpty(), "successful placement does not drop a basket");
    }

    private void assertRejected(ItemStack original) {
        require(this.placeEvents == 0, "rejection happens before native multi-place event");
        require(
            ItemStack.areItemStacksEqual(original, this.source),
            "rejection preserves complete basket and food NBT");
        require(allMatCount() == 0, "rejection leaves no mat cells at any candidate height");
        require(basketDrops().isEmpty(), "rejection does not drop a basket");
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            require(this.world.getTileEntity(X + dx, Y, Z + dz) == null, "rejection leaves no tile " + dx + "," + dz);
        }
    }

    private void bottomPlacement() {
        ItemStack original = prepareSource();
        this.world.setBlock(X, Y + 1, Z, Blocks.stone);
        require(place(X, Y + 1, Z, 0), "bottom face places below the clicked block");
        assertPlaced(original);
        require(this.world.getBlock(X, Y + 1, Z) == Blocks.stone, "bottom placement preserves clicked block");
    }

    private void horizontalPlacement(int side) {
        ItemStack original = prepareSource();
        this.world.setBlock(X, Y, Z, Blocks.stone);
        require(!place(X, Y, Z, side), "side target footprint includes occupied clicked block");
        assertRejected(original);
        require(this.world.getBlock(X, Y, Z) == Blocks.stone, "side rejection preserves clicked block");
    }

    private void replaceablePlacement() {
        ItemStack original = prepareSource();
        this.world.setBlock(X, Y, Z, Blocks.tallgrass, 1, 3);
        require(Blocks.tallgrass.isReplaceable(this.world, X, Y, Z), "clicked plant is replaceable");
        require(place(X, Y, Z, 3), "replaceable clicked cell does not offset toward clicked side");
        assertPlaced(original);
    }

    private void unsupportedPlacement() {
        ItemStack original = prepareSource();
        this.world.setBlockToAir(X, Y - 1, Z);
        require(!this.world.isSideSolid(X, Y - 1, Z, ForgeDirection.UP), "centre has no sturdy support");
        require(!place(X, Y, Z, 1), "unsupported replaceable centre is rejected");
        assertRejected(original);
    }

    private void slabPlacement(boolean upper) {
        ItemStack original = prepareSource();
        this.world.setBlock(X, Y - 1, Z, Blocks.stone_slab, upper ? 8 : 0, 3);
        require(this.world.isSideSolid(X, Y - 1, Z, ForgeDirection.UP) == upper, "native slab top-face solidity");
        require(place() == upper, "placement follows native sturdy-face support");
        if (upper) assertPlaced(original);
        else assertRejected(original);
    }

    private void deniedEdit() {
        ItemStack original = prepareSource();
        this.allowEdit = false;
        try {
            require(!place(), "native player edit hook can deny the resolved target");
            assertRejected(original);
        } finally {
            this.allowEdit = true;
        }
    }

    private void collision() {
        ItemStack original = prepareSource();
        EntityCow cow = new EntityCow(this.world);
        cow.setPosition(X + 0.5D, Y, Z + 0.5D);
        require(this.world.spawnEntityInWorld(cow), "native cow enters world for collision test");
        try {
            require(
                !this.world.checkNoEntityCollision(
                    ModBlocks.PICNIC_MAT.getCollisionBoundingBoxFromPool(this.world, X, Y, Z),
                    this.player),
                "native entity collision blocks centre");
            require(!place(), "native centre collision denies placement");
            assertRejected(original);
        } finally {
            cow.setDead();
        }
    }

    private int allMatCount() {
        int count = 0;
        for (int x = X - 3; x <= X + 3; x++) for (int y = Y; y <= Y + 3; y++) for (int z = Z - 3; z <= Z + 3; z++) {
            if (this.world.getBlock(x, y, z) == ModBlocks.PICNIC_MAT) ++count;
        }
        return count;
    }

    private static ItemStack basket(int count) {
        ItemStack basket = new ItemStack(ModItems.PICNIC_BASKET, count);
        ItemStack[] food = new ItemStack[ItemPicnicBasket.SLOT_COUNT];
        for (int slot = 0; slot < food.length; slot++) {
            food[slot] = new ItemStack(Items.bread, slot + 1);
            food[slot].stackTagCompound = new NBTTagCompound();
            food[slot].stackTagCompound.setString("PicnicPlacementSlot", "food-" + slot);
        }
        ItemPicnicBasket.writeContainer(basket, food);
        basket.stackTagCompound.setString("PicnicPlacementSource", "preserve-on-rollback");
        return basket;
    }

    private int matCount() {
        int count = 0;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            if (this.world.getBlock(X + dx, Y, Z + dz) == ModBlocks.PICNIC_MAT) ++count;
        }
        return count;
    }

    private List<EntityItem> basketDrops() {
        List<EntityItem> result = new ArrayList<EntityItem>();
        List<EntityItem> nearby = this.world.getEntitiesWithinAABB(
            EntityItem.class,
            AxisAlignedBB.getBoundingBox(X - 5, Y - 3, Z - 5, X + 6, Y + 4, Z + 6));
        for (EntityItem entity : nearby) {
            if (!entity.isDead && ItemPicnicBasket.isBasket(entity.getEntityItem())) result.add(entity);
        }
        return result;
    }

    private void reset() {
        this.cancelPlacement = false;
        this.allowEdit = true;
        this.placeEvents = 0;
        for (int x = X - 3; x <= X + 3; x++) for (int z = Z - 3; z <= Z + 3; z++) {
            this.world.setBlock(x, Y - 1, z, Blocks.stone);
            for (int y = Y; y <= Y + 3; y++) this.world.setBlockToAir(x, y, z);
        }
        for (EntityItem entity : basketDrops()) entity.setDead();
        this.player.inventory.setInventorySlotContents(0, null);
    }

    private EntityPlayerMP player(WorldServer world) {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "PicnicPlacement"),
            new ItemInWorldManager(world)) {

            @Override
            public boolean canPlayerEdit(int x, int y, int z, int side, ItemStack stack) {
                require(x == X && y == Y && z == Z || side >= 2 && side <= 5, "edit hook receives resolved target");
                return MaidPicnicPlacementSmoke.this.allowEdit && super.canPlayerEdit(x, y, z, side, stack);
            }
        };
        player.setPosition(X + 0.5D, Y, Z - 4.0D);
        player.inventory.currentItem = 0;
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        return player;
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_PICNIC_PLACEMENT " + line);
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
