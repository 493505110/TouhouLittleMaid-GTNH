// MIT. Native WorldClient neighbour-face decisions; never part of the production JAR.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.init.Blocks;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.EmptyChunk;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_snack_cabinet_client_smoke",
    name = "Snack cabinet neighbour-face smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidSnackCabinetClientSmoke {

    private static final int[][] SIDE_OFFSET = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 },
        { 1, 0, 0 } };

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
    public void tick(TickEvent.ClientTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++ticks;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.renderDistanceChunks = 3;
            if (ticks == 40) mc.launchIntegratedServer(
                "SnackCabinetFaces-" + System.currentTimeMillis(),
                "Snack cabinet native neighbour faces",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (ticks >= 12000) throw new AssertionError("native client bootstrap or loaded-chunk timeout");
            if (mc.theWorld == null || mc.thePlayer == null) return;
            int chunkX = MathHelper.floor_double(mc.thePlayer.posX) >> 4;
            int chunkZ = MathHelper.floor_double(mc.thePlayer.posZ) >> 4;
            Chunk chunk = mc.theWorld.getChunkFromChunkCoords(chunkX, chunkZ);
            // ChunkProviderClient#chunkExists always returns true, even for its empty fallback.
            if (chunk instanceof EmptyChunk || !chunk.isChunkLoaded) return;
            int x = (chunkX << 4) + 8;
            int z = (chunkZ << 4) + 8;
            int y = Math.max(2, Math.min(253, MathHelper.floor_double(mc.thePlayer.posY) + 4));
            verify(mc.theWorld, x, y, z);
            System.out.println(
                "MAID_SNACK_CABINET_CLIENT_PASS checks=" + checks
                    + " metadata=0/1/2/3 nativeNeighbourFaces=24/24 stoneControls=24/24"
                    + " opaque=false normal=false lightOpacity=0 world=WorldClient loadedChunk=true"
                    + " pixels=NOT_TESTED");
            finish(mc, "PASS");
        } catch (Throwable problem) {
            problem.printStackTrace();
            System.err.println("MAID_SNACK_CABINET_CLIENT_FAIL " + problem);
            finish(mc, "FAIL");
        }
    }

    private void verify(WorldClient world, int x, int y, int z) {
        require(world.isRemote, "real client world is remote");
        require(
            world.getChunkFromBlockCoords(x, z).isChunkLoaded,
            "all seven test cells lie inside the loaded player chunk");
        Block[] originals = new Block[7];
        int[] metadata = new int[7];
        for (int cell = 0; cell < 7; cell++) {
            int[] offset = cell == 0 ? new int[] { 0, 0, 0 } : SIDE_OFFSET[cell - 1];
            originals[cell] = world.getBlock(x + offset[0], y + offset[1], z + offset[2]);
            metadata[cell] = world.getBlockMetadata(x + offset[0], y + offset[1], z + offset[2]);
        }
        try {
            for (int[] offset : SIDE_OFFSET) {
                world.setBlock(x + offset[0], y + offset[1], z + offset[2], Blocks.stone, 0, 2);
                require(
                    world.getBlock(x + offset[0], y + offset[1], z + offset[2]) == Blocks.stone,
                    "actual neighbouring stone cell was placed in WorldClient");
            }
            for (int facing = 0; facing < 4; facing++) {
                require(
                    world.setBlock(x, y, z, ModBlocks.SNACK_CABINET, facing, 2),
                    "place actual cabinet metadata " + facing);
                require(world.getBlock(x, y, z) == ModBlocks.SNACK_CABINET, "WorldClient returns cabinet");
                require(world.getBlockMetadata(x, y, z) == facing, "WorldClient retains facing metadata");
                require(
                    !world.getBlock(x, y, z)
                        .isOpaqueCube(),
                    "cabinet is not opaque " + facing);
                require(
                    !world.getBlock(x, y, z)
                        .renderAsNormalBlock(),
                    "cabinet is not a normal cube " + facing);
                require(
                    world.getBlock(x, y, z)
                        .getLightOpacity(world, x, y, z) == 0,
                    "cabinet has zero light opacity " + facing);
                for (int side = 0; side < 6; side++) {
                    int[] offset = SIDE_OFFSET[side];
                    Block neighbour = world.getBlock(x - offset[0], y - offset[1], z - offset[2]);
                    require(neighbour == Blocks.stone, "tested face belongs to real neighbouring stone " + side);
                    require(
                        neighbour.shouldSideBeRendered(world, x, y, z, side),
                        "native stone face remains visible against cabinet facing=" + facing + " side=" + side);
                }
                require(world.setBlock(x, y, z, Blocks.stone, 0, 2), "place opaque control cell");
                require(world.getBlock(x, y, z) == Blocks.stone, "opaque control actually exists in WorldClient");
                for (int side = 0; side < 6; side++) {
                    int[] offset = SIDE_OFFSET[side];
                    Block neighbour = world.getBlock(x - offset[0], y - offset[1], z - offset[2]);
                    require(
                        !neighbour.shouldSideBeRendered(world, x, y, z, side),
                        "native shared stone face is culled in opaque control side=" + side);
                }
            }
        } finally {
            for (int cell = 0; cell < 7; cell++) {
                int[] offset = cell == 0 ? new int[] { 0, 0, 0 } : SIDE_OFFSET[cell - 1];
                world.setBlock(x + offset[0], y + offset[1], z + offset[2], originals[cell], metadata[cell], 2);
            }
        }
    }

    private void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private void finish(Minecraft mc, String result) {
        done = true;
        try {
            Files.writeString(
                mc.mcDataDir.toPath()
                    .resolve("result.txt"),
                result + "\n",
                StandardCharsets.UTF_8);
        } catch (Exception problem) {
            throw new IllegalStateException("write cabinet neighbour-face result", problem);
        } finally {
            mc.shutdown();
        }
    }
}
