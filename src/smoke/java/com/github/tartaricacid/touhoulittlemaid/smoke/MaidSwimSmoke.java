package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Random;

import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Isolated Forge 1.7.10 regression for the maid's underwater escape AI. */
@Mod(
    modid = "tlm_swim_smoke",
    name = "Maid swim smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidSwimSmoke {

    private static final int START_TICK = 40;
    private static final int TIMEOUT_TICKS = 600;
    private static final int WATER_MIN_Y = 80;
    private static final int WATER_MAX_Y = 86;
    private static final int CEILING_Y = 87;

    private WorldServer world;
    private EntityMaid maid;
    private ForgeChunkManager.Ticket chunkTicket;
    private int serverTicks;
    private int scenarioTicks;
    private int minimumAir = 300;
    private float startingHealth;
    private boolean started;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(this, (tickets, loadedWorld) -> {
            for (ForgeChunkManager.Ticket ticket : tickets) {
                ForgeChunkManager.releaseTicket(ticket);
            }
        });
    }

    private void setup() {
        long seed = Long.getLong("tlm.swim.seed", 0L);
        world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        world.setWorldTime(1000);

        chunkTicket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
        require(chunkTicket != null, "chunk loading ticket");
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                ForgeChunkManager.forceChunk(chunkTicket, new ChunkCoordIntPair(x, z));
            }
        }
        for (int x = 0; x <= 4; x++) {
            for (int z = 0; z <= 4; z++) {
                world.theChunkProviderServer.loadChunk(x, z);
            }
        }

        buildPool();
        Random random = new Random(seed);
        maid = new EntityMaid(world);
        maid.getRNG()
            .setSeed(seed);
        maid.setPosition(28.5D + random.nextInt(2), WATER_MIN_Y, 28.5D + random.nextInt(4));
        maid.setAir(80);
        maid.setHealth(maid.getMaxHealth());
        require(maid.isInsideOfMaterial(Material.water), "maid must start submerged");
        require(world.spawnEntityInWorld(maid), "spawn maid");
        startingHealth = maid.getHealth();
        started = true;
        System.out
            .println("MAID_SWIM_START seed=" + seed + " x=" + maid.posX + " z=" + maid.posZ + " air=" + maid.getAir());
    }

    private void buildPool() {
        for (int x = 24; x <= 40; x++) {
            for (int z = 24; z <= 38; z++) {
                world.setBlock(x, WATER_MIN_Y - 1, z, Blocks.stone);
            }
        }

        for (int x = 27; x <= 34; x++) {
            for (int z = 27; z <= 35; z++) {
                for (int y = WATER_MIN_Y; y <= WATER_MAX_Y; y++) {
                    world.setBlock(x, y, z, Blocks.water);
                }
            }
        }

        for (int y = WATER_MIN_Y; y <= WATER_MAX_Y; y++) {
            for (int z = 26; z <= 36; z++) {
                world.setBlock(26, y, z, Blocks.stone);
                if (z != 35) {
                    world.setBlock(35, y, z, Blocks.stone);
                }
            }
            for (int x = 26; x <= 35; x++) {
                world.setBlock(x, y, 26, Blocks.stone);
                world.setBlock(x, y, 36, Blocks.stone);
            }
            for (int z = 27; z <= 35; z++) {
                if (z != 34) {
                    world.setBlock(31, y, z, Blocks.stone);
                }
            }
            world.setBlock(35, y, 35, Blocks.water);
            for (int x = 36; x <= 38; x++) {
                world.setBlock(x, y, 34, Blocks.stone);
                world.setBlock(x, y, 36, Blocks.stone);
                world.setBlock(x, y, 35, Blocks.water);
            }
        }

        for (int x = 26; x <= 35; x++) {
            for (int z = 26; z <= 36; z++) {
                world.setBlock(x, CEILING_Y, z, Blocks.stone);
            }
        }
        for (int x = 36; x <= 38; x++) {
            for (int z = 34; z <= 36; z++) {
                world.setBlock(x, CEILING_Y, z, Blocks.stone);
            }
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) {
            return;
        }
        try {
            serverTicks++;
            if (!started) {
                if (serverTicks == START_TICK) {
                    setup();
                }
                return;
            }

            scenarioTicks++;
            require(maid.isEntityAlive(), "maid died during water escape");
            require(maid.getHealth() >= startingHealth, "maid lost health during water escape");
            minimumAir = Math.min(minimumAir, maid.getAir());
            if (maid.getAir() == 300 && !maid.isInsideOfMaterial(Material.water)) {
                require(minimumAir > -20, "maid must reach air before drowning damage minAir=" + minimumAir);
                require(maid.posX >= 39.0D, "maid must reach the offset east exit x=" + maid.posX);
                require(Math.abs(maid.posZ - 35.0D) < 1.5D, "maid must use the east exit z=" + maid.posZ);
                long seed = Long.getLong("tlm.swim.seed", 0L);
                System.out.println(
                    "MAID_SWIM_PASS seed=" + seed
                        + " ticks="
                        + scenarioTicks
                        + " minAir="
                        + minimumAir
                        + " x="
                        + maid.posX
                        + " z="
                        + maid.posZ
                        + " health="
                        + maid.getHealth());
                Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
                ForgeChunkManager.releaseTicket(chunkTicket);
                done = true;
                MinecraftServer.getServer()
                    .initiateShutdown();
                return;
            }
            require(
                scenarioTicks < TIMEOUT_TICKS,
                "water escape timeout pos=" + maid.posX
                    + ","
                    + maid.posY
                    + ","
                    + maid.posZ
                    + " air="
                    + maid.getAir()
                    + " minAir="
                    + minimumAir);
        } catch (Throwable failure) {
            System.out.println("MAID_SWIM_FAIL tick=" + scenarioTicks);
            failure.printStackTrace();
            if (chunkTicket != null) {
                ForgeChunkManager.releaseTicket(chunkTicket);
            }
            done = true;
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private static void require(boolean result, String label) {
        if (!result) {
            throw new AssertionError(label);
        }
    }
}
