package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. A real dedicated server and two independent native clients exercise production packets. */
@Mod(
    modid = "tlm_sync_smoke",
    name = "Maid two-client sync smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidSyncSmoke {

    @SidedProxy(
        clientSide = "com.github.tartaricacid.touhoulittlemaid.smoke.MaidSyncClient",
        serverSide = "com.github.tartaricacid.touhoulittlemaid.smoke.MaidSyncSmoke$Endpoint")
    public static Endpoint endpoint;
    private EntityMaid maid;
    private int stage = -1;
    private int age;
    private int ticks;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        endpoint.init();
        if (event.getSide()
            .isServer())
            FMLCommonHandler.instance()
                .bus()
                .register(this);
    }

    public static Path file(String name) {
        return Paths.get(System.getProperty("tlm.sync.directory"))
            .resolve(name);
    }

    public static void write(String name, String text) throws Exception {
        Files.write(file(name), text.getBytes(StandardCharsets.UTF_8));
    }

    private void next(int value) throws Exception {
        stage = value;
        age = 0;
        write("stage.txt", Integer.toString(stage));
        System.out.println("MAID_SYNC_STAGE " + stage);
    }

    private boolean both(int value) {
        return Files.exists(file("TlmOwner-" + value + ".txt")) && Files.exists(file("TlmObserver-" + value + ".txt"));
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            ++ticks;
            ++age;
            MinecraftServer server = MinecraftServer.getServer();
            if (ticks == 10) write("server-ready.txt", "READY");
            WorldServer world = server.worldServerForDimension(0);
            EntityPlayerMP owner = server.getConfigurationManager()
                .func_152612_a("TlmOwner");
            EntityPlayerMP observer = server.getConfigurationManager()
                .func_152612_a("TlmObserver");
            if (stage == -1 && owner != null && observer != null) {
                world.getGameRules()
                    .setOrCreateGameRule("doMobSpawning", "false");
                for (int x = 1; x <= 3; x++) for (int z = 1; z <= 3; z++) world.theChunkProviderServer.loadChunk(x, z);
                for (int x = 16; x <= 48; x++) for (int z = 16; z <= 48; z++) world.setBlock(x, 79, z, Blocks.stone);
                owner.capabilities.isCreativeMode = true;
                observer.capabilities.isCreativeMode = true;
                owner.setPositionAndUpdate(32.5, 80, 35.5);
                observer.setPositionAndUpdate(34.5, 80, 35.5);
                maid = new EntityMaid(world);
                maid.setMaidOwner(owner);
                maid.setCustomNameTag("sync-test-maid");
                maid.setPosition(32.5, 80, 32.5);
                maid.setSitting(true);
                maid.setPickupEnabled(false);
                require(world.spawnEntityInWorld(maid), "spawn synced maid");
                write("maid-entity-id.txt", Integer.toString(maid.getEntityId()));
                next(0);
            } else if (stage == 0 && both(0)) {
                next(1);
            } else if (stage == 1 && Files.exists(file("observer-sent.txt")) && age > 60) {
                require(
                    maid.getTaskId()
                        .equals(TaskIdle.ID),
                    "unauthorized observer packet must not change task");
                next(2);
            } else if (stage == 2 && maid.getTaskId()
                .equals(TaskAttack.ID)
                && maid.getSkinId()
                    .equals("winefox_blue")) {
                        maid.setSoundPackId("littlemaid_peco");
                        maid.setFavorability(100);
                        maid.getEntityAttribute(EntityMaid.MAID_HUNGER)
                            .setBaseValue(7);
                        maid.getMaidInventory()
                            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
                        maid.getMaidInventory()
                            .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.diamond, 3));
                        next(3);
                    } else
                if (stage == 3 && both(3)) {
                    next(4); // Observer actually disconnects, then reconnects to a new tracking snapshot.
                } else if (stage == 4 && observer == null) {
                    maid.setSkinId("winefox_hanfu");
                    maid.setExperience(456);
                    next(5);
                } else if (stage == 5 && both(5)) {
                    write("result-server.txt", "PASS");
                    next(6);
                    System.out.println("MAID_TWO_CLIENT_SYNC_PASS uuid=" + maid.getUniqueID());
                } else if (stage == 6 && age > 40) {
                    done = true;
                    server.initiateShutdown();
                }
            require(ticks < 12000 && (stage < 0 || age < 2400), "two-client timeout stage=" + stage);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.out.println("MAID_TWO_CLIENT_SYNC_FAIL stage=" + stage);
            done = true;
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private static void require(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }

    public static class Endpoint {

        public void init() {}
    }
}
