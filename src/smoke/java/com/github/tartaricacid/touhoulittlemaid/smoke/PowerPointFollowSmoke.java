package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real World updates verify the upstream independent follow clock and native entity age. */
@Mod(
    modid = "tlm_power_point_follow_smoke",
    name = "Power point follow smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class PowerPointFollowSmoke {

    private static final double X = 48.5D, Y = 90.0D, Z = 48.5D;
    private int ticks, checks, scenarios;
    private boolean done;
    private WorldServer world;
    private EntityPlayerMP first, second;
    private Field followingPlayer, followingTicks;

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
            world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            for (int x = 0; x <= 6; ++x) for (int z = 0; z <= 6; ++z) {
                world.theChunkProviderServer.loadChunk(x, z);
            }
            followingPlayer = EntityPowerPoint.class.getDeclaredField("followingPlayer");
            followingTicks = EntityPowerPoint.class.getDeclaredField("followingTicks");
            followingPlayer.setAccessible(true);
            followingTicks.setAccessible(true);
            first = player("PowerFollowOne");
            second = player("PowerFollowTwo");
            for (int remainder : new int[] { 0, 10, 19, 20, 21, 99 }) {
                timing(remainder);
            }
            lifetimeAndReload();
            System.out.println(
                "POWER_POINT_FOLLOW_PASS scenarios=" + scenarios
                    + " checks="
                    + checks
                    + " nativeWorldUpdate=true idRemainders=0/10/19/20/21/99 targetSwitch=true nbtAge=true lifetime=6000");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("POWER_POINT_FOLLOW_FAIL " + failure);
            complete("FAIL");
        } finally {
            if (first != null) first.setDead();
            if (second != null) second.setDead();
        }
    }

    private EntityPlayerMP player(String name) {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), name),
            new ItemInWorldManager(world));
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        player.setPosition(X + 20, Y, Z);
        require(world.spawnEntityInWorld(player), "native player joins the real world");
        return player;
    }

    private EntityPowerPoint point(int remainder) {
        EntityPowerPoint point = new EntityPowerPoint(world, X, Y, Z, 17);
        point.setEntityId(1000000 + remainder);
        require(world.spawnEntityInWorld(point), "production point joins a loaded native chunk");
        require(point.addedToChunk && point.ticksExisted == 0, "point starts before its first native update");
        return point;
    }

    private void timing(int remainder) throws Exception {
        EntityPowerPoint point = point(remainder);
        int lastCheck = 0;
        EntityPlayerMP expectedPlayer = null;
        int acquisitions = 0;
        try {
            for (int frame = 1; frame <= 65; ++frame) {
                first.setPosition(X + (frame < 30 ? 4 : 20), Y, Z);
                second.setPosition(X + (frame < 30 ? 20 : -4), Y, Z);
                point.setPosition(X, Y, Z);
                point.motionX = point.motionY = point.motionZ = 0;
                // U's own tickCount starts at zero, is read before increment, and advances once per entity tick.
                int upstreamClock = frame - 1;
                if (lastCheck < upstreamClock - 20 + remainder) {
                    if (expectedPlayer == null || expectedPlayer.getDistanceSqToEntity(point) > 64.0D) {
                        expectedPlayer = frame < 30 ? first : second;
                        ++acquisitions;
                    }
                    lastCheck = upstreamClock;
                }
                world.updateEntity(point);
                require(
                    followingPlayer.get(point) == expectedPlayer,
                    "native follow target matches upstream clock remainder=" + remainder + " frame=" + frame);
                require(
                    followingTicks.getInt(point) == lastCheck,
                    "follow refresh schedule matches upstream remainder=" + remainder + " frame=" + frame);
                require(
                    expectedPlayer == null ? point.motionX == 0
                        : (expectedPlayer == first ? (frame >= 30 || point.motionX > 0) : point.motionX < 0),
                    "actual attraction follows the selected player");
            }
            require(point.ticksExisted == 65, "World owns the native ticksExisted counter");
            require(acquisitions == 2, "first acquisition and replacement both occur through scheduled queries");
            NBTTagCompound saved = new NBTTagCompound();
            point.writeToNBT(saved);
            require(
                saved.getShort("Age") == 65 && saved.getShort("Value") == 17,
                "native NBT stores real elapsed age and unchanged power");
            ++scenarios;
            System.out.println("POWER_POINT_FOLLOW_CASE remainder=" + remainder + " frames=65 acquisitions=2 PASS");
        } finally {
            world.removeEntity(point);
        }
    }

    private void lifetimeAndReload() throws Exception {
        EntityPowerPoint source = new EntityPowerPoint(world, X, Y, Z, 34);
        NBTTagCompound data = new NBTTagCompound();
        source.writeToNBT(data);
        data.setShort("Age", (short) 5998);
        EntityPowerPoint point = new EntityPowerPoint(world);
        point.readFromNBT(data);
        point.setEntityId(1000100);
        require(world.spawnEntityInWorld(point), "reloaded native point joins the world");
        first.setPosition(X + 20, Y, Z);
        second.setPosition(X - 20, Y, Z);
        try {
            world.updateEntity(point);
            require(!point.isDead && point.ticksExisted == 1, "age 5999 remains alive after one native tick");
            require(
                followingPlayer.get(point) == null && followingTicks.getInt(point) == 0,
                "reload does not import elapsed age as the independent follow clock");
            NBTTagCompound firstTick = new NBTTagCompound();
            point.writeToNBT(firstTick);
            require(firstTick.getShort("Age") == 5999 && point.getValue() == 34, "reload preserves age and value");
            world.updateEntity(point);
            require(point.isDead && point.ticksExisted == 2, "exactly the 6000th age tick expires the point");
            ++scenarios;
        } finally {
            world.removeEntity(point);
        }
    }

    private void require(boolean condition, String message) {
        ++checks;
        if (!condition) throw new AssertionError(message);
    }

    private void complete(String result) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write power point follow result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
