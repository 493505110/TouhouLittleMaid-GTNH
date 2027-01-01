package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRedstoneWire;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher.Preset;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real item placement, native redstone signals and neighbor changes verify upstream switcher controls. */
@Mod(
    modid = "tlm_maid_switcher_redstone_smoke",
    name = "Maid switcher redstone smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidSwitcherRedstoneSmoke {

    private static final int X = 40, Y = 80, Z = 40;
    // Source block directions use the native six-face API, not canConnectRedstone's horizontal API.
    private static final int[] DX = { 0, 0, 0, 0, -1, 1 };
    private static final int[] DY = { -1, 1, 0, 0, 0, 0 };
    private static final int[] DZ = { 0, 0, -1, 1, 0, 0 };
    // Raw placer yaw quadrant is retained in metadata: 0=N, 1=E, 2=S, 3=W facing the placer.
    private static final int[] FRONT = { 2, 5, 3, 4 };
    private static final int[] BACK = { 3, 4, 2, 5 };
    private static final int[] LEFT = { 4, 2, 5, 3 };
    private static final int[] RIGHT = { 5, 3, 4, 2 };

    private WorldServer world;
    private EntityPlayerMP owner;
    private EntityMaid maid;
    private TileEntityModelSwitcher switcher;
    private int ticks;
    private int checks;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        try {
            setup();
            for (int facing = 0; facing < 4; facing++) verifyFacing(facing);
            System.out.println(
                "MAID_SWITCHER_REDSTONE_PASS checks=" + checks
                    + " facings=4 nativePlacement=true nativeSignals=true left/right=true wrap=true leftPriority=true"
                    + " heldPower=true ignoredFaces=4 wireConnection=true unloadedIndex=true");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_SWITCHER_REDSTONE_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void setup() {
        MinecraftServer server = MinecraftServer.getServer();
        world = server.worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) world.theChunkProviderServer.loadChunk(x, z);
        }
        for (int x = 32; x <= 45; x++) {
            for (int z = 32; z <= 45; z++) world.setBlock(x, Y - 1, z, Blocks.stone);
        }
        owner = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "SwitcherOwner"),
            new ItemInWorldManager(world));
        owner.setPosition(35.5D, Y, 35.5D);
        owner.playerNetServerHandler = new net.minecraft.network.NetHandlerPlayServer(
            server,
            new NetworkManager(false),
            owner) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        require(world.spawnEntityInWorld(owner), "register real owner in world");
        maid = new EntityMaid(world);
        maid.setPosition(35.5D, Y, 36.5D);
        maid.setMaidOwner(owner);
        maid.setSitting(true);
        maid.setPickupEnabled(false);
        require(world.spawnEntityInWorld(maid), "spawn real bound maid");
    }

    private void verifyFacing(int facing) {
        clearSources();
        if (world.getBlock(X, Y, Z) != Blocks.air) world.setBlockToAir(X, Y, Z);
        ItemStack held = new ItemStack(ModBlocks.MODEL_SWITCHER);
        owner.inventory.setInventorySlotContents(0, held);
        require(owner.interactWith(maid), "native owner binds switcher item facing=" + facing);
        owner.rotationYaw = facing * 90.0F;
        require(
            owner.theItemInWorldManager.activateBlockOrUseItem(owner, world, held, X, Y - 1, Z, 1, 0.5F, 1, 0.5F),
            "native switcher item placement facing=" + facing);
        require(world.getBlock(X, Y, Z) == ModBlocks.MODEL_SWITCHER, "placed actual switcher block");
        require((world.getBlockMetadata(X, Y, Z) & 3) == facing, "raw placer yaw metadata=" + facing);
        switcher = (TileEntityModelSwitcher) world.getTileEntity(X, Y, Z);
        require(
            maid.getUniqueID()
                .equals(switcher.getUuid()),
            "native placement restores bound UUID");
        require(
            switcher.replacePresets(
                Arrays.asList(
                    new Preset("touhou_little_maid:hakurei_reimu", "Zero", 0),
                    new Preset("touhou_little_maid:kirisame_marisa", "One", 1),
                    new Preset("touhou_little_maid:izayoi_sakuya", "Two", 2)),
                1),
            "install three real presets");

        maid.setPosition(35.25D, Y + 0.75D, 36.25D);
        verifyConnections(facing);
        source(LEFT[facing], Blocks.redstone_block, 3);
        assertIndex(2, "left input advances");
        require(switcher.isPowered(), "left input records powered state");
        assertMaid("Two", 180.0F, "left input applies actual preset");
        require(
            maid.posX == 35.5D && maid.posY == Y && maid.posZ == 36.5D && maid.getAlwaysRenderNameTag(),
            "centered and named");
        net.minecraft.nbt.NBTTagCompound saved = new net.minecraft.nbt.NBTTagCompound();
        switcher.writeToNBT(saved);
        switcher.readFromNBT(saved);
        require(!switcher.isPowered(), "load clears the transient edge state");
        world.notifyBlockOfNeighborChange(X, Y, Z, Blocks.redstone_block);
        assertIndex(0, "first high notification after reload triggers once");
        switcher.setIndex(2);
        switcher.applyPreset(false);
        for (int i = 0; i < 4; i++) {
            world.notifyBlockOfNeighborChange(X, Y, Z, Blocks.redstone_block);
            assertIndex(2, "holding left power does not repeat");
        }
        sourceOff(LEFT[facing]);
        require(!switcher.isPowered(), "left release clears powered state");
        source(LEFT[facing], Blocks.redstone_block, 3);
        assertIndex(0, "left input wraps last to first");
        assertMaid("Zero", 0, "left wrap applies first preset");
        sourceOff(LEFT[facing]);

        source(RIGHT[facing], Blocks.redstone_block, 3);
        assertIndex(2, "right input wraps first to last");
        assertMaid("Two", 180.0F, "right wrap applies last preset");
        sourceOff(RIGHT[facing]);
        switcher.setIndex(1);
        source(RIGHT[facing], Blocks.redstone_block, 3);
        assertIndex(0, "right input retreats");
        assertMaid("Zero", 0, "right input applies actual preset");
        sourceOff(RIGHT[facing]);

        switcher.setIndex(1);
        // Flags 2 update both real signal sources before delivering one native neighbor notification.
        source(LEFT[facing], Blocks.redstone_block, 2);
        source(RIGHT[facing], Blocks.redstone_block, 2);
        assertIndex(1, "silent source placement has not delivered a rising edge");
        world.notifyBlockOfNeighborChange(X, Y, Z, Blocks.redstone_block);
        assertIndex(2, "simultaneous left and right input prefers left");
        assertMaid("Two", 180.0F, "simultaneous inputs apply left-selected preset");
        sourceOff(LEFT[facing]);
        assertIndex(2, "removing left while right remains powered does not retrigger");
        require(switcher.isPowered(), "right maintains shared powered state");
        sourceOff(RIGHT[facing]);
        require(!switcher.isPowered(), "both released clears shared powered state");

        switcher.setIndex(1);
        for (int side : new int[] { FRONT[facing], BACK[facing], 0, 1 }) {
            source(side, Blocks.redstone_block, 3);
            require(
                world.getIndirectPowerLevelTo(X + DX[side], Y + DY[side], Z + DZ[side], side) == 15,
                "ignored face still has real native power=" + side);
            assertIndex(1, "front/back/up/down source ignored=" + side);
            require(!switcher.isPowered(), "ignored source does not latch powered state=" + side);
            sourceOff(side);
        }

        UUID original = switcher.getUuid();
        switcher.setUuid(UUID.randomUUID());
        require(switcher.findMaid() == null, "bound UUID has no loaded entity");
        switcher.setIndex(1);
        source(LEFT[facing], Blocks.redstone_block, 3);
        assertIndex(2, "left advances while bound entity is unloaded");
        sourceOff(LEFT[facing]);
        source(LEFT[facing], Blocks.redstone_block, 3);
        assertIndex(0, "left wraps while bound entity is unloaded");
        sourceOff(LEFT[facing]);
        source(RIGHT[facing], Blocks.redstone_block, 3);
        assertIndex(2, "right wraps while bound entity is unloaded");
        sourceOff(RIGHT[facing]);
        assertMaid("Two", 180.0F, "unloaded target does not mutate another maid");
        switcher.setUuid(original);
        switcher.setOwner(
            UUID.randomUUID()
                .toString());
        switcher.cyclePreset(true);
        assertMaid("Two", 180.0F, "replacement owner may not modify another player's maid");
        switcher.setOwner(
            owner.getUniqueID()
                .toString());
        require(
            switcher.replacePresets(Arrays.asList(new Preset("touhou_little_maid:hakurei_reimu", "  ", 0)), 0),
            "blank preset");
        switcher.applyPreset(false);
        require(
            maid.getCustomNameTag()
                .isEmpty() && !maid.getAlwaysRenderNameTag(),
            "cleared name and visibility");
        require(switcher.replacePresets(java.util.Collections.emptyList(), 0), "empty list");
        source(RIGHT[facing], Blocks.redstone_block, 3);
        assertIndex(0, "empty right input retains safe index");
        sourceOff(RIGHT[facing]);
    }

    private void verifyConnections(int facing) {
        Block block = world.getBlock(X, Y, Z);
        for (int side = -1; side < 4; side++) {
            // Horizontal connection side encoding is 0=N, 1=E, 2=S, 3=W; only perpendicular axes connect.
            boolean expected = side >= 0 && ((side ^ facing) & 1) != 0;
            require(
                block.canConnectRedstone(world, X, Y, Z, side) == expected,
                "connection hook facing=" + facing + " side=" + side);
            require(
                BlockRedstoneWire.isPowerProviderOrWire(world, X, Y, Z, side) == expected,
                "native wire connection facing=" + facing + " side=" + side);
        }
    }

    private void source(int side, Block block, int flags) {
        require(world.setBlock(X + DX[side], Y + DY[side], Z + DZ[side], block, 0, flags), "set source side=" + side);
    }

    private void sourceOff(int side) {
        source(side, side == 0 ? Blocks.stone : Blocks.air, 3);
    }

    private void clearSources() {
        for (int side = 0; side < 6; side++) {
            world.setBlock(X + DX[side], Y + DY[side], Z + DZ[side], side == 0 ? Blocks.stone : Blocks.air, 0, 3);
        }
    }

    private void assertIndex(int expected, String message) {
        require(switcher.getIndex() == expected, message + " expected=" + expected + " actual=" + switcher.getIndex());
    }

    private void assertMaid(String name, float yaw, String message) {
        String model = "Zero".equals(name) ? "touhou_little_maid:hakurei_reimu"
            : "One".equals(name) ? "touhou_little_maid:kirisame_marisa" : "touhou_little_maid:izayoi_sakuya";
        require(
            name.equals(maid.getCustomNameTag()) && Math.abs(maid.rotationYaw - yaw) < 0.00001F
                && model.equals(maid.getSkinId()),
            message);
    }

    private void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private void complete(String result) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write switcher redstone smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
