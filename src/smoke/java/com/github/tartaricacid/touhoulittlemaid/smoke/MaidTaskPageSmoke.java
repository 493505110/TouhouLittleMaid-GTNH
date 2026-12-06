package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.AttackTaskConfigContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidConfigContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidTaskConfigContainer;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** MIT. Real server containers and the decoded production task-apply entry point. */
@Mod(
    modid = "tlm_task_page_smoke",
    name = "Maid task page smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidTaskPageSmoke {

    private int ticks;
    private boolean done;
    private int checks;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        String result = "FAIL";
        try {
            verify();
            result = "PASS";
            System.out.println(
                "MAID_TASK_PAGE_PASS checks=" + checks
                    + " nativeContainers=true decodedPacket=true directServerApply=true");
        } catch (Throwable failure) {
            failure.printStackTrace();
        } finally {
            done = true;
            try {
                Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
            } catch (Exception failure) {
                throw new IllegalStateException(failure);
            }
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private void verify() throws Exception {
        MinecraftServer server = MinecraftServer.getServer();
        WorldServer world = server.worldServerForDimension(0);
        world.theChunkProviderServer.loadChunk(2, 2);
        TrackingPlayer player = new TrackingPlayer(server, world);
        player.setPosition(33.5, 80, 33.5);
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        check(world.spawnEntityInWorld(player), "spawn owner");
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(34.5, 80, 33.5);
        maid.setMaidOwner(player);
        maid.setSitting(true);
        check(world.spawnEntityInWorld(maid), "spawn maid");

        Container main = new MaidContainer(player.inventory, maid);
        player.openContainer = main;
        apply(player, maid, TaskAttack.ID);
        check(TaskAttack.ID.equals(maid.getTaskId()), "main-page task applied");
        check(player.openContainer == main && player.opens == 0, "main page retained");

        Container settings = new MaidConfigContainer(player.inventory, maid);
        player.openContainer = settings;
        apply(player, maid, TaskIdle.ID);
        check(TaskIdle.ID.equals(maid.getTaskId()), "maid-config task applied");
        check(player.openContainer == settings && player.opens == 0, "maid config retained");

        player.openContainer = player.inventoryContainer;
        apply(player, maid, TaskAttack.ID);
        check(TaskAttack.ID.equals(maid.getTaskId()), "task applied after close");
        check(player.openContainer == player.inventoryContainer && player.opens == 0, "closed GUI stays closed");

        player.openContainer = new MaidTaskConfigContainer(player.inventory, maid);
        apply(player, maid, TaskAttack.ID);
        check(
            player.openContainer instanceof AttackTaskConfigContainer && player.opens == 1,
            "task config rebuilt for attack even on same-task selection");
        apply(player, maid, TaskIdle.ID);
        check(
            player.openContainer.getClass() == MaidTaskConfigContainer.class && player.opens == 2,
            "attack config replaced by default config");

        Container before = player.openContainer;
        apply(player, maid, "touhou_little_maid:missing_task");
        check(
            player.openContainer == before && player.opens == 2 && TaskIdle.ID.equals(maid.getTaskId()),
            "unknown task leaves task and page untouched");
        player.setPosition(60, 80, 33.5);
        apply(player, maid, TaskAttack.ID);
        check(
            player.openContainer == before && player.opens == 2 && TaskIdle.ID.equals(maid.getTaskId()),
            "out-of-range request rejected");
    }

    private static void apply(TrackingPlayer player, EntityMaid maid, String task) throws Exception {
        ByteBuf buffer = Unpooled.buffer();
        try {
            new MaidTaskMessage(maid.getEntityId(), task).toBytes(buffer);
            MaidTaskMessage decoded = new MaidTaskMessage();
            decoded.fromBytes(buffer);
            Method apply = MaidTaskMessageHandler.class
                .getDeclaredMethod("apply", MaidTaskMessage.class, EntityPlayerMP.class);
            apply.setAccessible(true);
            apply.invoke(new MaidTaskMessageHandler(), decoded, player);
        } finally {
            buffer.release();
        }
    }

    private void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        ++checks;
    }

    private static final class TrackingPlayer extends EntityPlayerMP {

        private int opens;

        private TrackingPlayer(MinecraftServer server, WorldServer world) {
            super(server, world, new GameProfile(UUID.randomUUID(), "TaskPageOwner"), new ItemInWorldManager(world));
        }

        @Override
        public void openGui(Object mod, int id, World world, int x, int y, int z) {
            ++opens;
            openContainer = (Container) new MaidGuiHandler().getServerGuiElement(id, this, world, x, y, z);
            if (openContainer == null) throw new AssertionError("target page unavailable");
        }
    }
}
