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

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Native world collision, rays and movement verify the shrine and computer's stepped outlines. */
@Mod(
    modid = "tlm_remaining_block_shape_smoke",
    name = "Remaining maid block shape smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidRemainingBlockShapeSmoke {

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
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            for (int x = 1; x <= 2; x++) for (int z = 1; z <= 2; z++) world.theChunkProviderServer.loadChunk(x, z);
            shrine(world);
            computer(world);
            System.out.println(
                "MAID_REMAINING_BLOCK_SHAPE_PASS checks=" + this.checks
                    + " blocks=2 facings=4 collision=native-world rays=world/union movement=pass/block/stand envelope=union");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_REMAINING_BLOCK_SHAPE_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void shrine(WorldServer world) {
        Block block = ModBlocks.SHRINE;
        for (int facing = 0; facing < 4; facing++) {
            place(world, block, facing);
            envelope(world, block, 1);
            mask(world, 0, 0, 0, 1, 1, 1, 3, "world receives all shrine layers");
            mask(world, 0.04, 0.10, 0.04, 0.08, 0.20, 0.08, 1, "shrine full-width bottom collides");
            mask(world, 0.04, 0.40, 0.04, 0.08, 0.50, 0.08, 0, "shrine first ledge leaves an outer gap");
            mask(world, 0.16, 0.40, 0.16, 0.20, 0.50, 0.20, 1, "shrine middle layer collides");
            mask(world, 0.16, 0.75, 0.16, 0.20, 0.85, 0.20, 0, "shrine upper ledge leaves an outer gap");
            mask(world, 0.48, 0.75, 0.48, 0.52, 0.85, 0.52, 1, "shrine upper center collides");
            rayZ(world, 0.5, 0.1, 0, "shrine bottom front");
            rayZ(world, 0.5, 0.4, 2.0 / 16, "shrine middle front");
            rayZ(world, 0.5, 0.8, 4.0 / 16, "shrine upper front");
            rayZ(world, 1.0 / 16, 0.75, -1, "shrine upper perimeter ray passes through");
            rayZ(world, 3.0 / 16, 0.8, -1, "shrine second ledge ray passes through");
            internalRay(world, 1, "shrine internal layer joins are not selectable");
            horizontal(world, 0.75, 0.1, false, "movement passes shrine upper perimeter");
            horizontal(world, 0.75, 0.5, true, "movement hits shrine upper center");
            stand(world, 1.0 / 16, 1.0 / 16, 1.2, 5.0 / 16, "stand on shrine bottom ledge");
            stand(world, 3.0 / 16, 3.0 / 16, 1.2, 10.0 / 16, "stand on shrine middle ledge");
            stand(world, 0.5, 0.5, 1.2, 1, "stand on shrine top");
        }
        world.setBlockToAir(X, Y, Z);
    }

    private void computer(WorldServer world) {
        Block block = ModBlocks.COMPUTER;
        for (int facing = 0; facing < 4; facing++) {
            place(world, block, facing);
            envelope(world, block, 14.0 / 16);
            mask(world, 0, 0, 0, 1, 1, 1, 4, "world receives all computer layers");
            mask(world, 0.04, 0.05, 0.04, 0.08, 0.10, 0.08, 1, "computer full-width base collides");
            mask(world, 0.16, 0.35, 0.16, 0.20, 0.45, 0.20, 0, "computer pillar perimeter is empty");
            mask(world, 0.48, 0.35, 0.48, 0.52, 0.45, 0.52, 1, "computer pillar collides");
            mask(world, 0.02, 0.65, 0.02, 0.04, 0.70, 0.04, 0, "computer upper collar leaves a narrow outer gap");
            mask(world, 0.08, 0.65, 0.08, 0.12, 0.70, 0.12, 1, "computer upper collar collides");
            mask(world, 0.02, 0.80, 0.02, 0.04, 0.85, 0.04, 1, "computer top cap retains full width");
            rayZ(world, 0.5, 0.1, 0, "computer base front");
            rayZ(world, 0.5, 0.4, 6.0 / 16, "computer pillar front");
            rayZ(world, 0.5, 0.65, 1.0 / 16, "computer collar front");
            rayZ(world, 0.5, 0.8, 0, "computer cap front");
            rayZ(world, 0.2, 0.4, -1, "computer pillar perimeter ray passes through");
            rayZ(world, 0.03, 0.65, -1, "computer collar perimeter ray passes through");
            rayZ(world, 0.5, 0.9, -1, "computer ray above cap passes through");
            internalRay(world, 14.0 / 16, "computer internal layer joins are not selectable");
            horizontal(world, 0.4, 0.2, false, "movement passes computer pillar perimeter");
            horizontal(world, 0.4, 0.5, true, "movement hits computer pillar");
            stand(world, 0.2, 0.2, 0.5, 3.0 / 16, "stand on computer base under overhang");
            stand(world, 0.5, 0.5, 1.2, 14.0 / 16, "stand on computer cap");
        }
        world.setBlockToAir(X, Y, Z);
    }

    private void place(WorldServer world, Block block, int facing) {
        if (world.getBlock(X, Y, Z) == block) world.setBlockMetadataWithNotify(X, Y, Z, facing, 3);
        else world.setBlock(X, Y, Z, block, facing, 3);
        require(
            world.getBlock(X, Y, Z) == block && world.getBlockMetadata(X, Y, Z) == facing,
            "registered block placement preserves facing " + block + "/" + facing);
        require(world.getTileEntity(X, Y, Z) != null, "production tile survives shape queries");
    }

    private void envelope(WorldServer world, Block block, double height) {
        block.setBlockBounds(0.2F, 0.3F, 0.2F, 0.4F, 0.4F, 0.4F);
        AxisAlignedBB box = block.getCollisionBoundingBoxFromPool(world, X, Y, Z);
        require(
            close(box.minX, X) && close(box.minY, Y)
                && close(box.minZ, Z)
                && close(box.maxX, X + 1)
                && close(box.maxY, Y + height)
                && close(box.maxZ, Z + 1),
            "broad collision envelope is the full union despite stale shared bounds " + box);
        block.setBlockBoundsBasedOnState(world, X, Y, Z);
        require(
            close(block.getBlockBoundsMinX(), 0) && close(block.getBlockBoundsMinY(), 0)
                && close(block.getBlockBoundsMinZ(), 0)
                && close(block.getBlockBoundsMaxX(), 1)
                && close(block.getBlockBoundsMaxY(), height)
                && close(block.getBlockBoundsMaxZ(), 1),
            "state bounds use the union envelope rather than the last cuboid");
    }

    private void mask(WorldServer world, double minX, double minY, double minZ, double maxX, double maxY, double maxZ,
        int expected, String message) {
        List<AxisAlignedBB> boxes = world
            .func_147461_a(AxisAlignedBB.getBoundingBox(X + minX, Y + minY, Z + minZ, X + maxX, Y + maxY, Z + maxZ));
        require(boxes.size() == expected, message + " expected=" + expected + " actual=" + boxes);
    }

    private void rayZ(WorldServer world, double x, double y, double expectedZ, String message) {
        MovingObjectPosition hit = world.rayTraceBlocks(
            Vec3.createVectorHelper(X + x, Y + y, Z - 0.2),
            Vec3.createVectorHelper(X + x, Y + y, Z + 1.2));
        require(
            expectedZ < 0 ? hit == null
                : hit != null && hit.blockX == X
                    && hit.blockY == Y
                    && hit.blockZ == Z
                    && close(hit.hitVec.zCoord, Z + expectedZ),
            message + " hit=" + (hit == null ? null : hit.hitVec));
    }

    private void internalRay(WorldServer world, double height, String message) {
        MovingObjectPosition hit = world.rayTraceBlocks(
            Vec3.createVectorHelper(X + 0.5, Y + 0.1, Z + 0.5),
            Vec3.createVectorHelper(X + 0.5, Y + 1.2, Z + 0.5));
        require(
            hit != null && close(hit.hitVec.yCoord, Y + height),
            message + " hit=" + (hit == null ? null : hit.hitVec));
    }

    private void stand(WorldServer world, double x, double z, double startY, double height, String message) {
        CollisionProbe probe = new CollisionProbe(world);
        probe.setPosition(X + x, Y + startY, Z + z);
        probe.moveEntity(0, -2, 0);
        require(probe.onGround && close(probe.boundingBox.minY, Y + height), message + " " + probe.boundingBox);
    }

    private void horizontal(WorldServer world, double y, double z, boolean blocked, String message) {
        CollisionProbe probe = new CollisionProbe(world);
        probe.setPosition(X - 0.1, Y + y, Z + z);
        probe.moveEntity(1.2, 0, 0);
        require(
            blocked ? probe.isCollidedHorizontally && probe.posX < X + 1
                : !probe.isCollidedHorizontally && close(probe.posX, X + 1.1),
            message + " position=" + probe.posX);
    }

    private static boolean close(double actual, double expected) {
        return Math.abs(actual - expected) < 0.000001;
    }

    private void require(boolean condition, String message) {
        ++this.checks;
        if (!condition) throw new AssertionError(message);
    }

    private void complete(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write remaining block shape smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static final class CollisionProbe extends Entity {

        private CollisionProbe(World world) {
            super(world);
            setSize(0.05F, 0.02F);
            this.stepHeight = 0;
        }

        @Override
        protected void entityInit() {}

        @Override
        protected void readEntityFromNBT(NBTTagCompound data) {}

        @Override
        protected void writeEntityToNBT(NBTTagCompound data) {}
    }
}
