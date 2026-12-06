package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.block.BlockMaidBeacon;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Native World and Entity collision queries retain the upstream beacon pole and lampshade boxes. */
@Mod(
    modid = "tlm_maid_beacon_collision_smoke",
    name = "Maid beacon collision smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBeaconCollisionSmoke {

    private static final int X = 32, Y = 80, Z = 32;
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
            world.theChunkProviderServer.loadChunk(2, 2);
            BlockMaidBeacon beacon = (BlockMaidBeacon) ModBlocks.MAID_BEACON;
            require(world.setBlock(X, Y, Z, beacon, 0, 3), "place lower beacon half");
            require(world.setBlock(X, Y + 1, Z, beacon, 8, 3), "place upper beacon half");

            // Query before any state-bound refresh, then alternate incompatible selection bounds.
            for (int order = 0; order < 4; order++) {
                if (order == 1) beacon.setBlockBoundsBasedOnState(world, X, Y + 1, Z);
                if (order == 2) beacon.setBlockBoundsBasedOnState(world, X, Y, Z);
                if (order == 3) beacon.setBlockBounds(0, 0, 0, 1, 1, 1);
                assertBox(
                    beacon.getCollisionBoundingBoxFromPool(world, X, Y, Z),
                    X + 6.5D / 16,
                    Y,
                    Z + 6.5D / 16,
                    X + 9.5D / 16,
                    Y + 26.0D / 16,
                    Z + 9.5D / 16,
                    "lower pole order " + order);
                assertBox(
                    beacon.getCollisionBoundingBoxFromPool(world, X, Y + 1, Z),
                    X + 3.0D / 16,
                    Y + 1 + 1.0D / 16,
                    Z + 3.0D / 16,
                    X + 13.0D / 16,
                    Y + 2,
                    Z + 13.0D / 16,
                    "upper lampshade order " + order);
                assertMask(world, 0.01, 0.10, 0.01, 0.10, 0.20, 0.10, 0, "lower corner is empty");
                assertMask(world, 0.45, 0.10, 0.45, 0.55, 0.20, 0.55, 1, "lower pole collides");
                assertMask(world, 0.45, 1.01, 0.45, 0.55, 1.04, 0.55, 1, "pole extends into upper cell gap");
                assertMask(world, 0.70, 1.01, 0.70, 0.75, 1.04, 0.75, 0, "upper bottom gap outside pole stays open");
                assertMask(world, 0.70, 1.10, 0.70, 0.75, 1.20, 0.75, 1, "lampshade above bottom gap collides");
                assertMask(world, 0.90, 1.10, 0.90, 0.95, 1.20, 0.95, 0, "upper outside corner stays open");
                checkMovement(world, 0.10, 0.90, false, "pass beside lower pole");
                checkMovement(world, 1.02, 0.75, false, "pass through upper bottom gap");
                checkMovement(world, 1.02, 0.50, true, "cross-cell pole blocks in upper bottom gap");
                checkMovement(world, 1.10, 0.75, true, "lampshade blocks above bottom gap");
                checkRay(world, 1.02, 0.50, Y, "world ray selects the protruding lower pole in the upper bottom gap");
                checkRay(world, 1.02, 0.75, -1, "world ray passes through the upper gap outside the pole");
                checkRay(world, 1.10, 0.75, Y + 1, "world ray selects the upper lampshade");
                checkWorldRay(
                    world,
                    0.5,
                    0.5,
                    0.5,
                    1.2,
                    0.5,
                    0.5,
                    Y,
                    X + 9.5D / 16,
                    Y + 0.5D,
                    Z + 0.5D,
                    "start inside lower pole retains its exit face");
                checkWorldRay(
                    world,
                    0.5,
                    1.02,
                    0.5,
                    1.2,
                    1.02,
                    0.5,
                    Y,
                    X + 9.5D / 16,
                    Y + 1.02D,
                    Z + 0.5D,
                    "start inside protruding pole selects its exit face");
                checkWorldRay(
                    world,
                    0.5,
                    1.3,
                    0.5,
                    1.2,
                    1.3,
                    0.5,
                    Y + 1,
                    X + 13.0D / 16,
                    Y + 1.3D,
                    Z + 0.5D,
                    "start inside overlapping lampshade retains upper exit face");
                checkWorldRay(
                    world,
                    0.5,
                    -0.2,
                    0.5,
                    0.5,
                    2.2,
                    0.5,
                    Y,
                    X + 0.5D,
                    Y,
                    Z + 0.5D,
                    "upward ray hits pole bottom");
                checkWorldRay(
                    world,
                    0.5,
                    2.2,
                    0.5,
                    0.5,
                    -0.2,
                    0.5,
                    Y + 1,
                    X + 0.5D,
                    Y + 2.0D,
                    Z + 0.5D,
                    "downward ray hits lampshade top");
                checkWorldRay(
                    world,
                    0.5,
                    1.3,
                    0.5,
                    0.5,
                    2.2,
                    0.5,
                    Y + 1,
                    X + 0.5D,
                    Y + 2.0D,
                    Z + 0.5D,
                    "upward ray from overlapping lampshade retains top exit");
                checkWorldRay(
                    world,
                    0.5,
                    1.3,
                    0.5,
                    0.5,
                    -0.2,
                    0.5,
                    Y + 1,
                    X + 0.5D,
                    Y + 1.0D + 1.0D / 16,
                    Z + 0.5D,
                    "downward ray from overlapping lampshade retains native bottom exit");
            }

            // Both upper model metadata variants use the same upstream collision shape.
            require(world.setBlockMetadataWithNotify(X, Y + 1, Z, 12, 3), "change upper model orientation");
            assertBox(
                beacon.getCollisionBoundingBoxFromPool(world, X, Y + 1, Z),
                X + 3.0D / 16,
                Y + 1 + 1.0D / 16,
                Z + 3.0D / 16,
                X + 13.0D / 16,
                Y + 2,
                Z + 13.0D / 16,
                "east-west upper lampshade");
            beacon.setBlockBoundsBasedOnState(world, X, Y, Z);
            require(close(beacon.getBlockBoundsMaxY(), 26.0D / 16), "selection lower pole keeps cross-cell height");
            beacon.setBlockBoundsBasedOnState(world, X, Y + 1, Z);
            require(close(beacon.getBlockBoundsMinY(), 1.0D / 16), "selection upper lampshade keeps bottom gap");
            // An orphan upper block must not invent the lower pole's extension.
            require(world.setBlock(X + 2, Y + 1, Z, beacon, 8, 3), "place an orphan upper half");
            MovingObjectPosition orphan = world.rayTraceBlocks(
                Vec3.createVectorHelper(X + 1.8D, Y + 1.02D, Z + 0.5D),
                Vec3.createVectorHelper(X + 3.2D, Y + 1.02D, Z + 0.5D));
            require(orphan == null, "orphan upper half does not contribute an absent pole");
            System.out.println(
                "MAID_BEACON_COLLISION_PASS checks=" + checks
                    + " query=initial/upper/lower/stale-box world=empty/pole/gap/shade movement=native ray=world/pole/gap/shade cross-cell=26/16 metadata=8/12");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_BEACON_COLLISION_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void assertMask(WorldServer world, double minX, double minY, double minZ, double maxX, double maxY,
        double maxZ, int count, String message) {
        AxisAlignedBB mask = AxisAlignedBB.getBoundingBox(X + minX, Y + minY, Z + minZ, X + maxX, Y + maxY, Z + maxZ);
        List<AxisAlignedBB> boxes = world.func_147461_a(mask);
        require(boxes.size() == count, message + " expected=" + count + " actual=" + boxes);
    }

    private void checkMovement(WorldServer world, double relativeY, double relativeZ, boolean blocked, String message) {
        CollisionProbe probe = new CollisionProbe(world);
        probe.setPosition(X - 0.2D, Y + relativeY, Z + relativeZ);
        double requested = 1.4D;
        double before = probe.posX;
        probe.moveEntity(requested, 0, 0);
        if (blocked) {
            require(probe.posX < before + requested - 0.1D && probe.isCollidedHorizontally, message);
        } else {
            require(close(probe.posX, before + requested) && !probe.isCollidedHorizontally, message);
        }
    }

    private void checkRay(WorldServer world, double relativeY, double relativeZ, int expectedY, String message) {
        MovingObjectPosition hit = world.rayTraceBlocks(
            Vec3.createVectorHelper(X - 0.2D, Y + relativeY, Z + relativeZ),
            Vec3.createVectorHelper(X + 1.2D, Y + relativeY, Z + relativeZ));
        require(
            expectedY < 0 ? hit == null : hit != null && hit.blockX == X && hit.blockY == expectedY && hit.blockZ == Z,
            message);
    }

    private void checkWorldRay(WorldServer world, double startX, double startY, double startZ, double endX, double endY,
        double endZ, int expectedY, double hitX, double hitY, double hitZ, String message) {
        MovingObjectPosition hit = world.rayTraceBlocks(
            Vec3.createVectorHelper(X + startX, Y + startY, Z + startZ),
            Vec3.createVectorHelper(X + endX, Y + endY, Z + endZ));
        require(
            hit != null && hit.blockX == X
                && hit.blockY == expectedY
                && hit.blockZ == Z
                && close(hit.hitVec.xCoord, hitX)
                && close(hit.hitVec.yCoord, hitY)
                && close(hit.hitVec.zCoord, hitZ),
            message);
    }

    private void assertBox(AxisAlignedBB box, double minX, double minY, double minZ, double maxX, double maxY,
        double maxZ, String message) {
        require(
            box != null && close(box.minX, minX)
                && close(box.minY, minY)
                && close(box.minZ, minZ)
                && close(box.maxX, maxX)
                && close(box.maxY, maxY)
                && close(box.maxZ, maxZ),
            message + " " + box);
    }

    private static boolean close(double actual, double expected) {
        return Math.abs(actual - expected) < 0.000001D;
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
            throw new IllegalStateException("write beacon collision smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    /** A small native entity isolates the 1/16 gap without stepping over the fixture. */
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
