package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.block.properties.GomokuPart;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGomoku;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Native collision scans, entity movement and world rays exercise the registered production blocks. */
@Mod(
    modid = "tlm_maid_block_shape_smoke",
    name = "Maid block shape smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBlockShapeSmoke {

    private static final int X = 32, Y = 80, Z = 32;
    // Upstream part rectangles, in the enum's world-oriented order.
    private static final double[][] BOARD_RECTANGLES = { { 8, 8, 16, 16 }, { 0, 8, 16, 16 }, { 0, 8, 8, 16 },
        { 8, 0, 16, 16 }, { 0, 0, 16, 16 }, { 0, 0, 8, 16 }, { 8, 0, 16, 8 }, { 0, 0, 16, 8 }, { 0, 0, 8, 8 } };
    private static final double[][] BOWLS = { { 13.5, 4.5 }, null, { 11.5, 13.5 }, null, null, null, { 4.5, 2.5 }, null,
        { 2.5, 11.5 } };
    private static final double[][] SCARECROW_UPPER = { { 4, 7.5, 12, 13.5 }, { 4, 2.5, 12, 8.5 }, { 7.5, 4, 13.5, 12 },
        { 2.5, 4, 8.5, 12 } };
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
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            world.theChunkProviderServer.loadChunk(1, 1);
            world.theChunkProviderServer.loadChunk(1, 2);
            world.theChunkProviderServer.loadChunk(2, 1);
            world.theChunkProviderServer.loadChunk(2, 2);
            thinBlocks(world);
            gomoku(world);
            scarecrow(world);
            System.out.println(
                "MAID_BLOCK_SHAPE_PASS checks=" + checks
                    + " beds=16 chess=18 gomoku=36 scarecrow=8 query=initial/stale/cross-half world=native movement=stand/pass/block ray=world/composite");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_BLOCK_SHAPE_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void thinBlocks(WorldServer world) {
        Block[] blocks = { ModBlocks.MAID_BED, ModBlocks.CCHESS, ModBlocks.WCHESS };
        for (Block block : blocks) {
            double height = block == ModBlocks.MAID_BED ? 9.0 / 16 : 2.0 / 16;
            int variants = block == ModBlocks.MAID_BED ? 16 : 9;
            for (int metadata = 0; metadata < variants; metadata++) {
                place(world, X, Y, Z, block, metadata);
                block.setBlockBounds(0, 0, 0, 1, 1, 1);
                box(
                    block.getCollisionBoundingBoxFromPool(world, X, Y, Z),
                    X,
                    Y,
                    Z,
                    X + 1,
                    Y + height,
                    Z + 1,
                    "thin collision independent of stale bounds " + block + " meta=" + metadata);
                mask(world, X, Y, Z, 0.1, height + 0.01, 0.1, 0.9, height + 0.1, 0.9, 0, "space above thin block");
                mask(world, X, Y, Z, 0.1, 0.01, 0.1, 0.9, height - 0.01, 0.9, 1, "thin body collides");
                ray(world, X, Y, Z, 0.5, 1.2, 0.5, 0.5, -0.1, 0.5, Y + height, "world ray selects thin top");
                stand(world, X, Y, Z, height, "native downward movement stands at thin top");
                horizontal(world, X, Y, Z, height + 0.01, 0.5, false, "move above thin block");
                horizontal(world, X, Y, Z, height - 0.01, 0.5, true, "thin top still blocks intersecting entity");
            }
            world.setBlockToAir(X, Y, Z);
        }
    }

    private void gomoku(WorldServer world) {
        Block block = ModBlocks.GOMOKU;
        for (int facing = 0; facing < 4; facing++) {
            for (GomokuPart part : GomokuPart.values()) {
                place(world, X + part.getPosX(), Y, Z + part.getPosY(), block, part.ordinal());
            }
            TileEntityGomoku board = (TileEntityGomoku) world.getTileEntity(X, Y, Z);
            board.setFacingFromYaw(-facing * 90.0F);
            require(board.getFacing() == facing, "production board facing " + facing);
            for (GomokuPart part : GomokuPart.values()) {
                int x = X + part.getPosX(), z = Z + part.getPosY();
                double[] rectangle = BOARD_RECTANGLES[part.ordinal()];
                double centerX = (rectangle[0] + rectangle[2]) / 32;
                double centerZ = (rectangle[1] + rectangle[3]) / 32;
                block.setBlockBounds(0, 0, 0, 1, 1, 1);
                mask(
                    world,
                    x,
                    Y,
                    z,
                    centerX - 0.01,
                    0.01,
                    centerZ - 0.01,
                    centerX + 0.01,
                    0.1,
                    centerZ + 0.01,
                    1,
                    "gomoku playable part " + facing + "/" + part);
                ray(
                    world,
                    x,
                    Y,
                    z,
                    centerX,
                    0.8,
                    centerZ,
                    centerX,
                    -0.1,
                    centerZ,
                    Y + 2.0 / 16,
                    "gomoku playable top " + facing + "/" + part);
                if (!part.isCenter()) {
                    double emptyX = part.getPosX() < 0 ? 0.1 : part.getPosX() > 0 ? 0.9 : 0.5;
                    double emptyZ = part.getPosY() < 0 ? 0.1 : part.getPosY() > 0 ? 0.9 : 0.5;
                    mask(
                        world,
                        x,
                        Y,
                        z,
                        emptyX - 0.01,
                        0.01,
                        emptyZ - 0.01,
                        emptyX + 0.01,
                        0.1,
                        emptyZ + 0.01,
                        0,
                        "gomoku unused edge stays empty");
                }
                double[] bowl = BOWLS[part.ordinal()];
                if (bowl != null) {
                    boolean active = (part == GomokuPart.LEFT_UP || part == GomokuPart.RIGHT_DOWN) ? (facing & 1) != 0
                        : (facing & 1) == 0;
                    double bx = bowl[0] / 16, bz = bowl[1] / 16;
                    mask(
                        world,
                        x,
                        Y,
                        z,
                        bx - 0.01,
                        0.18,
                        bz - 0.01,
                        bx + 0.01,
                        0.2,
                        bz + 0.01,
                        active ? 1 : 0,
                        "facing selects correct bowl pair " + facing + "/" + part);
                    ray(
                        world,
                        x,
                        Y,
                        z,
                        bx,
                        0.8,
                        bz,
                        bx,
                        -0.1,
                        bz,
                        active ? Y + 4.0 / 16 : -1,
                        "world ray selects bowl or passes through omitted bowl");
                }
            }
            stand(world, X, Y, Z, 2.0 / 16, "native movement stands on gomoku center");
            horizontal(world, X, Y, Z, 0.3, 0.5, false, "native movement passes above gomoku center");
        }
        // Clearing one part uses the real multiblock teardown.
        world.setBlockToAir(X, Y, Z);
    }

    private void scarecrow(WorldServer world) {
        Block block = ModBlocks.SCARECROW;
        for (int facing = 0; facing < 4; facing++) {
            place(world, X, Y, Z, block, facing);
            place(world, X, Y + 1, Z, block, facing | 8);
            double[] upper = SCARECROW_UPPER[facing];
            for (int order = 0; order < 3; order++) {
                if (order == 0) block.setBlockBounds(0, 0, 0, 1, 1, 1);
                if (order == 1) block.setBlockBoundsBasedOnState(world, X, Y + 1, Z);
                if (order == 2) block.setBlockBoundsBasedOnState(world, X, Y, Z);
                mask(world, X, Y, Z, 0, 0, 0, 1, 1, 1, 3, "native world receives all three lower cuboids");
                mask(world, X, Y, Z, 0.08, 0.35, 0.08, 0.10, 0.40, 0.10, 0, "lower first ledge has empty space above");
                mask(world, X, Y, Z, 0.20, 0.65, 0.20, 0.22, 0.70, 0.22, 0, "lower second ledge has empty space above");
                mask(world, X, Y, Z, 0.49, 0.65, 0.49, 0.51, 0.70, 0.51, 1, "upper lower-half trunk still collides");
                box(
                    block.getCollisionBoundingBoxFromPool(world, X, Y + 1, Z),
                    X + upper[0] / 16,
                    Y + 1,
                    Z + upper[1] / 16,
                    X + upper[2] / 16,
                    Y + 1 + 7.5 / 16,
                    Z + upper[3] / 16,
                    "upper facing independent of lower bounds " + facing + "/" + order);
                mask(world, X, Y + 1, Z, 0.49, 0.48, 0.49, 0.51, 0.49, 0.51, 0, "space above exact 7.5/16 upper top");
                ray(
                    world,
                    X,
                    Y,
                    Z,
                    0.5,
                    2.0,
                    0.5,
                    0.5,
                    -0.1,
                    0.5,
                    Y + 1 + 7.5 / 16,
                    "world ray selects upper top after alternating lower/upper queries");
                horizontal(world, X, Y, Z, 0.65, 0.2, false, "move through lower narrow trunk corner gap");
                horizontal(world, X, Y, Z, 0.65, 0.5, true, "move into lower narrow trunk");
                MovingObjectPosition internal = block.collisionRayTrace(
                    world,
                    X,
                    Y,
                    Z,
                    Vec3.createVectorHelper(X + 0.5, Y + 0.1, Z + 0.5),
                    Vec3.createVectorHelper(X + 0.5, Y + 1.2, Z + 0.5));
                require(
                    internal != null && close(internal.hitVec.yCoord, Y + 1),
                    "ray from inside composite skips internal cuboid joins");
            }
            world.setBlockToAir(X, Y, Z);
        }
    }

    private void place(WorldServer world, int x, int y, int z, Block block, int metadata) {
        if (world.getBlock(x, y, z) == block) {
            // Native setBlock calls breakBlock even for a metadata-only replacement, tearing down board parts.
            world.setBlockMetadataWithNotify(x, y, z, metadata, 3);
        } else {
            world.setBlock(x, y, z, block, metadata, 3);
        }
        require(
            world.getBlock(x, y, z) == block && world.getBlockMetadata(x, y, z) == metadata,
            "place test block=" + block
                + " meta="
                + metadata
                + " actual="
                + world.getBlock(x, y, z)
                + "/"
                + world.getBlockMetadata(x, y, z));
    }

    private void mask(WorldServer world, int x, int y, int z, double minX, double minY, double minZ, double maxX,
        double maxY, double maxZ, int count, String message) {
        List<AxisAlignedBB> boxes = world
            .func_147461_a(AxisAlignedBB.getBoundingBox(x + minX, y + minY, z + minZ, x + maxX, y + maxY, z + maxZ));
        require(boxes.size() == count, message + " expected=" + count + " actual=" + boxes);
    }

    private void ray(WorldServer world, int x, int y, int z, double startX, double startY, double startZ, double endX,
        double endY, double endZ, double expectedY, String message) {
        MovingObjectPosition hit = world.rayTraceBlocks(
            Vec3.createVectorHelper(x + startX, y + startY, z + startZ),
            Vec3.createVectorHelper(x + endX, y + endY, z + endZ));
        require(
            expectedY < 0 ? hit == null : hit != null && close(hit.hitVec.yCoord, expectedY),
            message + " hit=" + (hit == null ? null : hit.hitVec));
    }

    private void stand(WorldServer world, int x, int y, int z, double height, String message) {
        CollisionProbe probe = new CollisionProbe(world);
        probe.setPosition(x + 0.5, y + 1.2, z + 0.5);
        probe.moveEntity(0, -2, 0);
        require(probe.onGround && close(probe.boundingBox.minY, y + height), message + " " + probe.boundingBox);
    }

    private void horizontal(WorldServer world, int x, int y, int z, double localY, double localZ, boolean blocked,
        String message) {
        CollisionProbe probe = new CollisionProbe(world);
        probe.setPosition(x - 0.1, y + localY, z + localZ);
        probe.moveEntity(1.2, 0, 0);
        require(
            blocked ? probe.isCollidedHorizontally && probe.posX < x + 1
                : !probe.isCollidedHorizontally && close(probe.posX, x + 1.1),
            message);
    }

    private void box(AxisAlignedBB actual, double minX, double minY, double minZ, double maxX, double maxY, double maxZ,
        String message) {
        require(
            actual != null && close(actual.minX, minX)
                && close(actual.minY, minY)
                && close(actual.minZ, minZ)
                && close(actual.maxX, maxX)
                && close(actual.maxY, maxY)
                && close(actual.maxZ, maxZ),
            message + " " + actual);
    }

    private static boolean close(double actual, double expected) {
        return Math.abs(actual - expected) < 0.000001;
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
            throw new IllegalStateException("write block shape smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static final class CollisionProbe extends Entity {

        private CollisionProbe(World world) {
            super(world);
            setSize(0.05F, 0.02F);
            stepHeight = 0;
        }

        @Override
        protected void entityInit() {}

        @Override
        protected void readEntityFromNBT(NBTTagCompound data) {}

        @Override
        protected void writeEntityToNBT(NBTTagCompound data) {}
    }
}
