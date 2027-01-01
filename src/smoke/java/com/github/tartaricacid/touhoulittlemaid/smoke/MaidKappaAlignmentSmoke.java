package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.item.ItemKappaCompass;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native player interactions for upstream Kappa Compass access and SchedulePos.clear semantics. */
@Mod(
    modid = "tlm_maid_kappa_alignment_smoke",
    name = "Maid Kappa Compass alignment smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidKappaAlignmentSmoke {

    private static final String[] POINT_TYPES = { ItemKappaCompass.WORK, ItemKappaCompass.IDLE, ItemKappaCompass.REST };
    private static final int[] OLD_WORK = { 34, 80, 34 };
    private final String mode = System.getProperty("tlm.kappaAlignmentMode", "all");
    private final List<EmbeddedChannel> channels = new ArrayList<>();
    private WorldServer world;
    private TrackingPlayer owner;
    private TrackingPlayer visitor;
    private int ticks;
    private int checks;
    private int accessCases;
    private int resetCases;
    private int controlCases;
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
        done = true;
        try {
            require("access".equals(mode) || "reset".equals(mode) || "all".equals(mode), "valid kappa mode");
            world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            long originalDayTime = world.getWorldTime();
            try {
                world.getGameRules()
                    .setOrCreateGameRule("doMobSpawning", "false");
                for (int x = 1; x <= 3; x++) {
                    for (int z = 1; z <= 3; z++) world.theChunkProviderServer.loadChunk(x, z);
                }
                for (int x = 32; x <= 48; x++) {
                    for (int z = 32; z <= 48; z++) world.setBlock(x, 79, z, Blocks.stone, 0, 2);
                }
                owner = player("KappaOwner");
                visitor = player("KappaVisitor");
                if (!"reset".equals(mode)) {
                    verifyAccess();
                    verifyControls();
                }
                if (!"access".equals(mode)) verifyReset();
                System.out.println(
                    "MAID_KAPPA_ALIGNMENT_PASS mode=" + mode
                        + " accessCases="
                        + accessCases
                        + " resetCases="
                        + resetCases
                        + " controlCases="
                        + controlCases
                        + " checks="
                        + checks
                        + " nativePlayerInteraction=true accessChecked="
                        + !"reset".equals(mode)
                        + " resetChecked="
                        + !"access".equals(mode)
                        + " sittingStates=true actualSocket=false");
                complete("PASS");
            } finally {
                world.setWorldTime(originalDayTime);
            }
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_KAPPA_ALIGNMENT_FAIL mode=" + mode + " " + failure);
            complete("FAIL");
        } finally {
            if (owner != null) owner.setDead();
            if (visitor != null) visitor.setDead();
            for (EmbeddedChannel channel : channels) channel.finish();
        }
    }

    private void verifyAccess() {
        // Write cases come first so the access negative baseline is independent of the reset bug.
        for (boolean sitting : new boolean[] { true, false }) {
            for (boolean creative : new boolean[] { false, true }) {
                for (int ownership = 0; ownership < 3; ownership++) access(ownership, creative, false, sitting);
            }
        }
        for (boolean sitting : new boolean[] { true, false }) {
            for (boolean creative : new boolean[] { false, true }) {
                for (int ownership = 0; ownership < 3; ownership++) access(ownership, creative, true, sitting);
            }
        }
    }

    private void access(int ownership, boolean creative, boolean sneaking, boolean sitting) {
        EntityMaid maid = maid(ownership, false, sitting);
        TrackingPlayer actor = ownership == 0 ? owner : visitor;
        String label = "access ownership=" + ownership
            + " creative="
            + creative
            + " sneaking="
            + sneaking
            + " sitting="
            + sitting;
        boolean tamed = maid.isTamed();
        String ownerId = maid.func_152113_b();
        ItemStack compass = compass(world.provider.dimensionId);
        equip(actor, compass, creative, sneaking);
        int guiBefore = actor.guiOpens;
        try {
            require(actor.interactWith(maid), label + " native player interaction succeeds");
            if (sneaking) {
                require(!maid.isScheduleConfigured(), label + " clears configured flag");
            } else {
                for (String type : POINT_TYPES) point(maid, type, 45, 80, 43, label + " single-point fallback");
                require(maid.isScheduleConfigured(), label + " writes configuration");
                require(maid.getScheduleDimension() == world.provider.dimensionId, label + " writes current dimension");
            }
            require(maid.isTamed() == tamed && ownerId.equals(maid.func_152113_b()), label + " preserves ownership");
            require(maid.isSitting() == sitting, label + " does not toggle sitting");
            require(actor.guiOpens == guiBefore, label + " does not open maid GUI");
            require(actor.getHeldItem() == compass && compass.stackSize == 1, label + " preserves real held compass");
            accessCases++;
        } finally {
            maid.setDead();
        }
    }

    private void verifyReset() {
        for (boolean sitting : new boolean[] { true, false }) {
            for (boolean creative : new boolean[] { false, true }) {
                reset(creative, false, false, sitting);
                reset(creative, true, false, sitting);
                // Upstream constructs ZERO; the port's legacy unset work is null while home is off.
                reset(creative, false, true, sitting);
            }
        }
        EntityMaid camera = maid(0, false);
        try {
            camera.clearSchedulePoints();
            for (String type : POINT_TYPES)
                require(camera.getSchedulePoint(type) == null, "generic clear preserves null points");
            require(
                camera.getScheduleDimension() == Integer.MIN_VALUE,
                "generic clear keeps missing-dimension sentinel");
            require(!camera.isScheduleConfigured(), "generic clear resets configuration");
        } finally {
            camera.setDead();
        }
    }

    private void reset(boolean creative, boolean home, boolean missingWork, boolean sitting) {
        EntityMaid maid = maid(0, home, sitting);
        String label = "reset creative=" + creative
            + " home="
            + home
            + " missingWork="
            + missingWork
            + " sitting="
            + sitting;
        int[] expected = missingWork ? new int[] { 0, 0, 0 } : OLD_WORK;
        if (missingWork) {
            maid.clearSchedulePoints();
            require(maid.getSchedulePoint(ItemKappaCompass.WORK) == null, label + " starts with legacy absent work");
        }
        // The clear contract replaces even an earlier cross-dimension schedule with the maid's current world.
        maid.setScheduleDimension(world.provider.dimensionId + 100);
        equip(owner, new ItemStack(ModItems.KAPPA_COMPASS), creative, true);
        int guiBefore = owner.guiOpens;
        try {
            require(owner.interactWith(maid), label + " native player clear succeeds");
            for (String type : POINT_TYPES) point(maid, type, expected[0], expected[1], expected[2], label);
            require(!maid.isScheduleConfigured(), label + " configured=false");
            require(maid.getScheduleDimension() == world.provider.dimensionId, label + " dimension=current world");
            require(maid.isHomeMode() == home, label + " home mode unchanged");
            require(
                owner.guiOpens == guiBefore && maid.isSitting() == sitting,
                label + " no GUI or sitting side effect");
            if (home) {
                home(maid, 2000, expected, GeneralConfig.maidWorkRange, label + " WORK");
                home(maid, 13000, expected, GeneralConfig.maidIdleRange, label + " IDLE");
                home(maid, 18000, expected, GeneralConfig.maidSleepRange, label + " REST");
            } else {
                require(!maid.hasHome(), label + " no restriction attached while home off");
            }
            NBTTagCompound saved = new NBTTagCompound();
            maid.writeToNBT(saved);
            EntityMaid restored = new EntityMaid(world);
            restored.readFromNBT(saved);
            for (String type : POINT_TYPES)
                point(restored, type, expected[0], expected[1], expected[2], label + " NBT");
            require(
                !restored.isScheduleConfigured() && restored.getScheduleDimension() == world.provider.dimensionId,
                label + " NBT flags and dimension");
            require(restored.isHomeMode() == home, label + " NBT home mode");
            require(restored.isSitting() == sitting, label + " NBT sitting state");
            if (home) {
                // The previous REST check set the clock to 18000 before saving. Observe readFromNBT's
                // actual restriction before calling updateHomeRestriction again, so a missing load update fails.
                restriction(restored, expected, GeneralConfig.maidSleepRange, label + " NBT immediate REST");
                home(restored, 2000, expected, GeneralConfig.maidWorkRange, label + " NBT WORK");
                home(restored, 13000, expected, GeneralConfig.maidIdleRange, label + " NBT IDLE");
                home(restored, 18000, expected, GeneralConfig.maidSleepRange, label + " NBT REST");
            } else {
                require(!restored.hasHome(), label + " NBT no restriction while home off");
            }
            restored.setDead();
            if (!home) {
                world.setWorldTime(2000);
                maid.setHomeMode(true);
                int[] current = { 42, 80, 42 };
                for (String type : POINT_TYPES)
                    point(maid, type, current[0], current[1], current[2], label + " later home activation");
                home(maid, 2000, current, GeneralConfig.maidWorkRange, label + " later home activation");
            }
            resetCases++;
        } finally {
            maid.setDead();
        }
    }

    private void verifyControls() {
        for (int ownership = 0; ownership < 3; ownership++) {
            EntityMaid maid = maid(ownership, false);
            TrackingPlayer actor = ownership == 0 ? owner : visitor;
            equip(actor, null, false, false);
            int before = actor.guiOpens;
            try {
                boolean handled = actor.interactWith(maid);
                require(handled == (ownership == 0), "empty-hand owner UI gate ownership=" + ownership);
                require(actor.guiOpens == before + (ownership == 0 ? 1 : 0), "owner UI gate is unchanged");
                controlCases++;
            } finally {
                maid.setDead();
            }
        }
        for (boolean mismatch : new boolean[] { false, true }) {
            EntityMaid maid = maid(1, false);
            ItemStack compass = mismatch ? compass(world.provider.dimensionId + 100)
                : new ItemStack(ModItems.KAPPA_COMPASS);
            equip(visitor, compass, false, false);
            try {
                require(visitor.interactWith(maid), "invalid data is handled with feedback mismatch=" + mismatch);
                point(
                    maid,
                    ItemKappaCompass.WORK,
                    OLD_WORK[0],
                    OLD_WORK[1],
                    OLD_WORK[2],
                    "invalid data preserves work");
                point(maid, ItemKappaCompass.IDLE, 36, 80, 34, "invalid data preserves idle");
                point(maid, ItemKappaCompass.REST, 38, 80, 34, "invalid data preserves rest");
                require(maid.isScheduleConfigured(), "invalid compass preserves configuration");
                controlCases++;
            } finally {
                maid.setDead();
            }
        }
        EntityMaid maid = maid(1, false);
        ItemStack full = compass(world.provider.dimensionId);
        ItemKappaCompass.addPoint(ItemKappaCompass.IDLE, 44, 80, 44, full);
        ItemKappaCompass.addPoint(ItemKappaCompass.REST, 43, 80, 45, full);
        equip(visitor, full, false, false);
        try {
            require(visitor.interactWith(maid), "visitor can write all three recorded points");
            point(maid, ItemKappaCompass.WORK, 45, 80, 43, "visitor full record");
            point(maid, ItemKappaCompass.IDLE, 44, 80, 44, "visitor full record");
            point(maid, ItemKappaCompass.REST, 43, 80, 45, "visitor full record");
            controlCases++;
        } finally {
            maid.setDead();
        }
    }

    private EntityMaid maid(int ownership, boolean home) {
        return maid(ownership, home, true);
    }

    private EntityMaid maid(int ownership, boolean home, boolean sitting) {
        world.setWorldTime(2000);
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(42.5D, 80, 42.5D);
        if (ownership != 2) maid.setMaidOwner(owner);
        maid.setSitting(sitting);
        maid.setPickupEnabled(false);
        maid.setSchedule(MaidSchedule.DAY);
        maid.setSchedulePoint(ItemKappaCompass.WORK, OLD_WORK[0], OLD_WORK[1], OLD_WORK[2]);
        maid.setSchedulePoint(ItemKappaCompass.IDLE, 36, 80, 34);
        maid.setSchedulePoint(ItemKappaCompass.REST, 38, 80, 34);
        maid.setScheduleDimension(world.provider.dimensionId);
        maid.setScheduleConfigured(true);
        maid.setHomeMode(home);
        require(maid.isHomeMode() == home, "fixture home mode accepted");
        require(maid.isSitting() == sitting, "fixture sitting state accepted");
        require(world.spawnEntityInWorld(maid), "fixture maid joins native world");
        return maid;
    }

    private static ItemStack compass(int dimension) {
        ItemStack compass = new ItemStack(ModItems.KAPPA_COMPASS);
        ItemKappaCompass.addPoint(ItemKappaCompass.WORK, 45, 80, 43, compass);
        ItemKappaCompass.addDimension(dimension, compass);
        return compass;
    }

    private static void equip(TrackingPlayer player, ItemStack stack, boolean creative, boolean sneaking) {
        player.capabilities.isCreativeMode = creative;
        player.setSneaking(sneaking);
        player.inventory.currentItem = 0;
        player.inventory.setInventorySlotContents(0, stack);
    }

    private void point(EntityMaid maid, String type, int x, int y, int z, String label) {
        int[] actual = maid.getSchedulePoint(type);
        require(
            actual != null && actual.length == 3 && actual[0] == x && actual[1] == y && actual[2] == z,
            label + " " + type + " expected=" + x + "," + y + "," + z);
    }

    private void home(EntityMaid maid, long time, int[] expected, int radius, String label) {
        world.setWorldTime(time);
        maid.updateHomeRestriction();
        restriction(maid, expected, radius, label);
    }

    private void restriction(EntityMaid maid, int[] expected, int radius, String label) {
        ChunkCoordinates center = maid.getHomePosition();
        require(
            maid.hasHome() && center.posX == expected[0] && center.posY == expected[1] && center.posZ == expected[2],
            label + " native home center");
        require(maid.func_110174_bM() == radius, label + " native activity radius");
    }

    private TrackingPlayer player(String name) {
        MinecraftServer server = MinecraftServer.getServer();
        TrackingPlayer player = new TrackingPlayer(
            server,
            world,
            new GameProfile(UUID.randomUUID(), name),
            new ItemInWorldManager(world));
        player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        player.setPosition(42.5D, 80, 41.5D);
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        channels.add(new EmbeddedChannel(player.playerNetServerHandler.netManager));
        require(world.spawnEntityInWorld(player), "real player joins world " + name);
        return player;
    }

    private void require(boolean condition, String label) {
        checks++;
        if (!condition) throw new AssertionError(label);
    }

    private void complete(String result) {
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write kappa alignment result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static final class TrackingPlayer extends EntityPlayerMP {

        private int guiOpens;

        private TrackingPlayer(MinecraftServer server, WorldServer world, GameProfile profile,
            ItemInWorldManager manager) {
            super(server, world, profile, manager);
        }

        @Override
        public void openGui(Object mod, int guiId, World world, int x, int y, int z) {
            guiOpens++;
        }
    }
}
