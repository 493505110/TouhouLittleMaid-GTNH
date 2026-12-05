package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;

import net.minecraft.command.ICommandSender;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.capability.MaidNumCapability;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Isolated Forge 1.7.10 regression for the maid XP operator command. */
@Mod(
    modid = "tlm_maid_command_smoke",
    name = "Maid command smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidCommandSmoke {

    private int ticks;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) {
            return;
        }
        try {
            testCommand();
            testMaidNum();
            testAiDiagnostics();
            complete("PASS");
            System.out.println(
                "MAID_COMMAND_XP_PASS permission=1 maid=1 wrongType=1 missing=1 negativeClamp=1"
                    + " maidNumSelectors=true twoPlayers=true aiSlowLog=true disabledSilent=true noAiSilent=true");
        } catch (Throwable failure) {
            failure.printStackTrace();
            complete("FAIL");
            System.err.println("MAID_COMMAND_XP_FAIL " + failure);
        }
    }

    private void testCommand() {
        WorldServer world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.theChunkProviderServer.loadChunk(2, 2);
        for (int x = 32; x <= 37; x++) {
            for (int z = 32; z <= 36; z++) {
                world.setBlock(x, 79, z, Blocks.stone);
            }
        }

        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(33.5D, 80.0D, 33.5D);
        require(world.spawnEntityInWorld(maid), "spawn command target maid");
        EntityCow cow = new EntityCow(world);
        cow.setPosition(35.5D, 80.0D, 33.5D);
        require(world.spawnEntityInWorld(cow), "spawn non-maid target");

        CapturingSender denied = new CapturingSender(world, false);
        require(
            execute(denied, "tlm maid " + maid.getEntityId() + " xp 73") == 0,
            "existing root permission level protects the new command");
        require(maid.getExperience() == 0, "unauthorized sender cannot change maid experience");

        CapturingSender sender = new CapturingSender(world, true);
        require(
            execute(sender, "tlm maid " + maid.getEntityId() + " xp 73") == 1,
            "registered command accepts a current-dimension entity ID");
        require(maid.getExperience() == 73, "command updates the production experience value");
        require(hasTranslation(sender.messages, "commands.touhou_little_maid.maid.xp.success"), "success feedback");

        sender.messages.clear();
        require(execute(sender, "tlm maid " + cow.getEntityId() + " xp 9") == 1, "wrong target is handled");
        require(maid.getExperience() == 73, "wrong entity leaves maid experience unchanged");
        require(hasTranslation(sender.messages, "commands.touhou_little_maid.maid.not_maid"), "wrong type feedback");

        sender.messages.clear();
        require(execute(sender, "tlm maid 2147483647 xp 9") == 1, "missing target is handled");
        require(
            hasTranslation(sender.messages, "commands.touhou_little_maid.maid.entity_not_found"),
            "missing entity feedback");

        sender.messages.clear();
        require(execute(sender, "tlm maid " + maid.getEntityId() + " xp -5") == 1, "signed integer is parsed");
        require(maid.getExperience() == 0, "production setter preserves the non-negative experience invariant");
        require(
            hasTranslation(sender.messages, "commands.touhou_little_maid.maid.xp.success"),
            "clamped success feedback");
    }

    private void testMaidNum() {
        MinecraftServer server = MinecraftServer.getServer();
        WorldServer world = server.worldServerForDimension(0);
        EntityPlayerMP first = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "CountFirst"),
            new ItemInWorldManager(world));
        EntityPlayerMP second = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "CountSecond"),
            new ItemInWorldManager(world));
        List<EntityPlayerMP> players = server.getConfigurationManager().playerEntityList;
        require(players.isEmpty(), "isolated command world has no connected players");
        int originalLimit = GeneralConfig.ownerMaxMaidNum;
        try {
            players.add(first);
            players.add(second);
            GeneralConfig.ownerMaxMaidNum = 100;
            CapturingSender sender = new CapturingSender(world, true);
            require(execute(sender, "tlm maid_num set @a 10") == 1, "set accepts two native selector results");
            require(
                MaidNumCapability.get(first) == 10 && MaidNumCapability.get(second) == 10,
                "set reaches both players");
            require(execute(sender, "tlm maid_num add @a 4") == 1, "add accepts multiple players");
            require(
                MaidNumCapability.get(first) == 14 && MaidNumCapability.get(second) == 14,
                "add reaches both players");
            require(execute(sender, "tlm maid_num min @a 3") == 1, "min accepts multiple players");
            require(
                MaidNumCapability.get(first) == 11 && MaidNumCapability.get(second) == 11,
                "min reaches both players");
            sender.messages.clear();
            require(
                execute(sender, "tlm maid_num get @a") == 1 && sender.messages.size() == 2,
                "query returns one value per selected player");
            require(execute(sender, "tlm maid_num set CountFirst 4") == 1, "literal username fallback");
            require(
                MaidNumCapability.get(first) == 4 && MaidNumCapability.get(second) == 11,
                "name selects one player");
            require(execute(sender, "tlm maid_num set @a[name=CountSecond] 5") == 1, "filtered selector");
            require(
                MaidNumCapability.get(first) == 4 && MaidNumCapability.get(second) == 5,
                "filter selects one player");
            require(
                execute(new CapturingSender(world, false), "tlm maid_num set @a 0") == 0,
                "root permission still enforced");
            require(execute(sender, "tlm maid_num set @a -1") == 0, "invalid count rejected before mutation");
            require(
                execute(sender, "tlm maid_num set @a[name=MissingCount] 0") == 0,
                "empty selector reports missing player");
            require(
                MaidNumCapability.get(first) == 4 && MaidNumCapability.get(second) == 5,
                "rejected commands leave both counts intact");
        } finally {
            players.remove(first);
            players.remove(second);
            GeneralConfig.ownerMaxMaidNum = originalLimit;
        }
    }

    private void testAiDiagnostics() {
        require(!GeneralConfig.maidAiTimeDebug, "AI timing defaults off in the fresh config");
        boolean originalDebug = GeneralConfig.maidAiTimeDebug;
        int originalRange = GeneralConfig.maidNonHomeRange;
        Logger logger = (Logger) TouhouLittleMaid.LOGGER;
        CapturingAppender appender = new CapturingAppender();
        appender.start();
        logger.addAppender(appender);
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            EntityMaid maid = new EntityMaid(world);
            maid.setPosition(33.5D, 80.0D, 33.5D);
            GeneralConfig.maidNonHomeRange = 13;
            final int[] sensorCalls = { 0 };
            maid.getBrain()
                .addSensor(1, entity -> {
                    sensorCalls[0]++;
                    long deadline = System.nanoTime() + 75_000_000L;
                    while (System.nanoTime() < deadline) LockSupport.parkNanos(1_000_000L);
                });
            maid.ticksExisted++;
            maid.getBrain()
                .tick();
            require(
                sensorCalls[0] == 1 && appender.messages.isEmpty(),
                "slow sensor runs without logging when disabled");
            GeneralConfig.maidAiTimeDebug = true;
            maid.ticksExisted++;
            maid.getBrain()
                .tick();
            require(appender.messages.size() == 1, "enabled slow Brain emits one warning");
            String message = appender.messages.get(0);
            require(
                message.contains("Pos: (33,80,33)") && message.contains(
                    "Task ID: " + maid.getTask()
                        .getId())
                    && message.contains("Search Range: 13"),
                "warning carries actual position, task and non-home range");
            maid.setHomeMode(true);
            maid.setHomeArea(33, 80, 33, 19);
            maid.ticksExisted++;
            maid.getBrain()
                .tick();
            require(
                appender.messages.size() == 2 && appender.messages.get(1)
                    .contains("Search Range: 19"),
                "home diagnostic uses actual restriction radius");
            maid.setNoAi(true);
            maid.ticksExisted++;
            maid.getBrain()
                .tick();
            require(appender.messages.size() == 2 && sensorCalls[0] == 3, "NoAI skips sensors and timing log");
            EntityMaid fast = new EntityMaid(world);
            fast.setPosition(33.5D, 80.0D, 33.5D);
            fast.getBrain()
                .tick();
            require(appender.messages.size() == 2, "ordinary fast Brain does not emit a slow warning");
        } finally {
            logger.removeAppender(appender);
            appender.stop();
            GeneralConfig.maidAiTimeDebug = originalDebug;
            GeneralConfig.maidNonHomeRange = originalRange;
        }
    }

    private static final class CapturingAppender extends AbstractAppender {

        private final List<String> messages = new ArrayList<>();

        private CapturingAppender() {
            super("MaidAiTimingSmoke", null, null);
        }

        @Override
        public void append(LogEvent event) {
            String message = event.getMessage()
                .getFormattedMessage();
            if (message.startsWith("Maid's AI taking too long!")) messages.add(message);
        }
    }

    private static int execute(CapturingSender sender, String command) {
        return MinecraftServer.getServer()
            .getCommandManager()
            .executeCommand(sender, command);
    }

    private static boolean hasTranslation(List<IChatComponent> messages, String key) {
        for (IChatComponent message : messages) {
            if (message instanceof ChatComponentTranslation
                && key.equals(((ChatComponentTranslation) message).getKey())) {
                return true;
            }
        }
        return false;
    }

    private void complete(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("write maid command smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static final class CapturingSender implements ICommandSender {

        private final World world;
        private final boolean permitted;
        private final List<IChatComponent> messages = new ArrayList<>();

        private CapturingSender(World world, boolean permitted) {
            this.world = world;
            this.permitted = permitted;
        }

        @Override
        public String getCommandSenderName() {
            return "MaidCommandSmoke";
        }

        @Override
        public IChatComponent func_145748_c_() {
            return new ChatComponentText(getCommandSenderName());
        }

        @Override
        public void addChatMessage(IChatComponent message) {
            this.messages.add(message);
        }

        @Override
        public boolean canCommandSenderUseCommand(int permissionLevel, String command) {
            return this.permitted && permissionLevel <= 2;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates(33, 80, 33);
        }

        @Override
        public World getEntityWorld() {
            return this.world;
        }
    }
}
