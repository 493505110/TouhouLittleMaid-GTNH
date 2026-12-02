package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.command.ICommandSender;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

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
            complete("PASS");
            System.out.println("MAID_COMMAND_XP_PASS permission=1 maid=1 wrongType=1 missing=1 negativeClamp=1");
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
