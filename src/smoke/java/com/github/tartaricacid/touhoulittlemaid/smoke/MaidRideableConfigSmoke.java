// MIT. Native server regression for the rideable flag's existing-passenger behavior.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.network.INetHandler;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.VehicleManager;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroomSeat;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.network.MaidConfigMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidConfigMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.ServerTasks;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;

@Mod(
    modid = "tlm_rideable_config_smoke",
    name = "Maid rideable config smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidRideableConfigSmoke {

    private int ticks;
    private int checks;
    private int cases;
    private boolean done;
    private boolean etFuturum;
    private WorldServer world;
    private EntityPlayerMP owner;
    private EntityPlayerMP stranger;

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
            this.world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            this.world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            this.world.theChunkProviderServer.loadChunk(2, 2);
            for (int x = 32; x < 48; ++x) for (int z = 32; z < 48; ++z) this.world.setBlock(x, 79, z, Blocks.stone);
            this.owner = player("RideConfigOwner");
            this.stranger = player("RideConfigStranger");
            ordinaryMount(false);
            ordinaryMount(true);
            broom(false);
            broom(true);
            entertainmentSeat();
            rejected("stranger");
            rejected("far");
            rejected("dead");
            otherSettings();
            if (Loader.isModLoaded("etfuturum")) etFuturumBoat();
            check(this.cases == (this.etFuturum ? 10 : 9), "all rideable config scenarios completed");
            System.out.println(
                "MAID_RIDEABLE_CONFIG_PASS checks=" + this.checks
                    + " cases="
                    + this.cases
                    + " nativeServer=true decodedMessage=true realOnMessage=true serverTaskQueue=true boat/chair/groundBroom=dismount airBroom/sit=retain denied=stranger/far/dead repeatFlags=true etFuturum="
                    + this.etFuturum);
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_RIDEABLE_CONFIG_FAIL " + failure);
            finish("FAIL");
        }
    }

    private void ordinaryMount(boolean chair) throws Exception {
        ++this.cases;
        EntityMaid maid = maid();
        Entity mount = chair ? new EntityChair(this.world) : new EntityBoat(this.world);
        mount.setPosition(36.5, 80, 36.5);
        check(this.world.spawnEntityInWorld(mount), "spawn native " + (chair ? "chair" : "boat"));
        maid.mountEntity(mount);
        check(maid.ridingEntity == mount && mount.riddenByEntity == maid, "normal mount attached both sides");
        byte disabled = withoutRide(maid);
        send(this.owner, MaidConfigMessage.flags(maid.getEntityId(), disabled));
        check(!maid.isRideable(), "rideable disabled by owner message");
        check(maid.ridingEntity == null && mount.riddenByEntity == null, "existing normal mount released immediately");
        long released = this.world.getTotalWorldTime();
        check(maid.isBoardingOnCooldown(), "message dismount sets the upstream native 60-tick boarding cooldown");
        this.world.getWorldInfo()
            .incrementTotalWorldTime(released + 20);
        send(this.owner, MaidConfigMessage.flags(maid.getEntityId(), disabled));
        check(maid.ridingEntity == null && !maid.isRideable(), "repeated false is idempotent");
        maid.mountEntity(mount);
        check(maid.ridingEntity == null, "disabled rideable still blocks future boarding");
        this.world.getWorldInfo()
            .incrementTotalWorldTime(released + 59);
        check(maid.isBoardingOnCooldown(), "message boarding cooldown is still active after 59 ticks");
        this.world.getWorldInfo()
            .incrementTotalWorldTime(released + 60);
        check(!maid.isBoardingOnCooldown(), "message cooldown expires at 60 and repeated false did not extend it");
        send(this.owner, MaidConfigMessage.flags(maid.getEntityId(), (byte) (disabled | 4)));
        maid.mountEntity(mount);
        check(maid.ridingEntity == mount, "re-enabling still permits normal boarding");
        send(this.owner, MaidConfigMessage.flags(maid.getEntityId(), disabled));
        check(
            maid.ridingEntity == null && mount.riddenByEntity == null,
            "second true-to-false transition releases mount");
        maid.setDead();
        mount.setDead();
    }

    private void broom(boolean flying) throws Exception {
        ++this.cases;
        EntityMaid maid = maid();
        EntityBroom broom = new EntityBroom(this.world);
        broom.setOwner(
            this.owner.getUniqueID()
                .toString());
        // Earlier cases finish within this same server tick. A dead vanilla boat remains in the chunk's
        // collision list until the next world tick, so give the production boarding search its own area.
        double x = flying ? 44.5D : 42.5D;
        broom.setPosition(x, 80.3, 42.5);
        maid.setPosition(x, 80.3, 42.5);
        this.owner.setPosition(x - 1.0D, 80.3, 42.5);
        check(this.world.spawnEntityInWorld(broom), "spawn actual broom");
        check(
            this.world.getEntitiesWithinAABB(EntityMaid.class, broom.boundingBox.expand(0.5D, 0.1D, 0.5D))
                .contains(maid),
            "real broom boarding search contains the intended maid");
        check(
            !maid.isSitting() && !maid.isSleeping() && !maid.getLeashed() && !maid.isBoardingOnCooldown(),
            "broom boarding fixture satisfies passenger state gates");
        check(
            this.world.getCollidingBoundingBoxes(broom, broom.boundingBox.addCoord(0, 1.0D, 0))
                .isEmpty(),
            "broom boarding has actual free collision space above its isolated position");
        Method attach = EntityBroom.class.getDeclaredMethod("tickPassenger");
        attach.setAccessible(true);
        attach.invoke(broom);
        check(
            maid.ridingEntity instanceof EntityBroomSeat && ((EntityBroomSeat) maid.ridingEntity).getBroom() == broom,
            "production broom auto-boarding created the actual secondary passenger seat");
        check(broom.getMaidPassenger() == maid, "broom resolves its actual maid passenger");
        Entity seat = maid.ridingEntity;
        broom.onGround = !flying;
        byte disabled = withoutRide(maid);
        send(this.owner, MaidConfigMessage.flags(maid.getEntityId(), disabled));
        check(!maid.isRideable(), "broom passenger flag disabled");
        check(maid.ridingEntity == (flying ? seat : null), "only flying broom preserves existing passenger");
        check(seat.riddenByEntity == (flying ? maid : null), "broom seat keeps reciprocal passenger state");
        check(broom.getMaidPassenger() == (flying ? maid : null), "broom passenger lookup reflects release decision");
        check(maid.isBoardingOnCooldown() != flying, "only a released broom passenger gets boarding cooldown");
        send(this.owner, MaidConfigMessage.flags(maid.getEntityId(), disabled));
        check(maid.ridingEntity == (flying ? seat : null), "repeated broom flags do not alter the decision");
        if (flying) {
            // Upstream dismounts only on the true-to-false request, not on later landing/replayed false values.
            broom.onGround = true;
            send(this.owner, MaidConfigMessage.flags(maid.getEntityId(), disabled));
            check(maid.ridingEntity == seat, "replayed false after landing is not a new ride toggle");
        }
        maid.mountEntity(null);
        maid.setDead();
        broom.setDead();
        this.owner.setPosition(35.5, 80, 35.5);
    }

    private void entertainmentSeat() throws Exception {
        ++this.cases;
        EntityMaid maid = maid();
        EntitySit seat = new EntitySit(this.world);
        seat.setJoyType(EntitySit.BOARD_GAME);
        seat.setPosition(36.5, 80, 36.5);
        check(this.world.spawnEntityInWorld(seat), "spawn actual entertainment seat");
        maid.mountEntity(seat);
        check(maid.ridingEntity == seat, "maid in entertainment seat before toggle");
        send(this.owner, MaidConfigMessage.flags(maid.getEntityId(), withoutRide(maid)));
        check(!maid.isRideable() && maid.ridingEntity == seat, "EntitySit exception retains its passenger");
        check(seat.riddenByEntity == maid, "entertainment seat reciprocal rider retained");
        check(!maid.isBoardingOnCooldown(), "retained entertainment seat does not acquire dismount cooldown");
        maid.mountEntity(null);
        maid.setDead();
        seat.setDead();
    }

    private void rejected(String reason) throws Exception {
        ++this.cases;
        EntityMaid maid = maid();
        EntityBoat boat = new EntityBoat(this.world);
        boat.setPosition(36.5, 80, 36.5);
        check(this.world.spawnEntityInWorld(boat), "spawn boat for rejected " + reason);
        maid.mountEntity(boat);
        byte before = maid.getFlags();
        EntityPlayerMP actor = "stranger".equals(reason) ? this.stranger : this.owner;
        if ("far".equals(reason)) this.owner.setPosition(60.5, 80, 36.5);
        if ("dead".equals(reason)) maid.setHealth(0);
        send(actor, MaidConfigMessage.flags(maid.getEntityId(), withoutRide(maid)));
        check(
            maid.getFlags() == before && maid.ridingEntity == boat,
            "rejected " + reason + " cannot mutate flags or passenger");
        check(boat.riddenByEntity == maid, "rejected " + reason + " preserves reciprocal passenger");
        check(!maid.isBoardingOnCooldown(), "rejected " + reason + " does not set dismount cooldown");
        this.owner.setPosition(35.5, 80, 35.5);
        maid.mountEntity(null);
        maid.setDead();
        boat.setDead();
    }

    private void otherSettings() throws Exception {
        ++this.cases;
        EntityMaid maid = maid();
        maid.setHomeMode(true);
        maid.setPickupEnabled(false);
        maid.setSchedule(MaidSchedule.NIGHT);
        maid.setShowBackpack(false);
        maid.setShowBackItem(false);
        int subConfig = maid.getSubConfig();
        byte expected = withoutRide(maid);
        send(this.owner, MaidConfigMessage.flags(maid.getEntityId(), expected));
        check(maid.getFlags() == expected, "home and pickup flags preserved while ride toggles");
        check(maid.isHomeMode() && !maid.isPickupEnabled(), "independent home and pickup settings retained");
        check(
            maid.getSchedule() == MaidSchedule.NIGHT && maid.getSubConfig() == subConfig,
            "flags do not overwrite schedule or subconfig");
        check(maid.isNoAi() && maid.isOwnedBy(this.owner), "unrelated runtime flags and ownership retained");
        check(!maid.isBoardingOnCooldown(), "toggling an unmounted maid does not create dismount cooldown");
        send(this.owner, MaidConfigMessage.subConfig(maid.getEntityId(), subConfig));
        send(this.owner, MaidConfigMessage.schedule(maid.getEntityId(), (byte) MaidSchedule.ALL.ordinal()));
        check(
            !maid.isRideable() && maid.isHomeMode() && !maid.isPickupEnabled(),
            "other config message kinds do not change rideable or flags");
        check(maid.getSchedule() == MaidSchedule.ALL, "ordinary schedule message still applies");
        maid.setDead();
    }

    private void etFuturumBoat() throws Exception {
        ++this.cases;
        this.etFuturum = true;
        EntityMaid maid = maid();
        Class<?> type = Class.forName("ganymedes01.etfuturum.entities.EntityNewBoat");
        Entity boat = (Entity) type.getConstructor(World.class)
            .newInstance(this.world);
        boat.setPosition(36.5, 80, 36.5);
        check(this.world.spawnEntityInWorld(boat), "spawn actual Et Futurum boat");
        boat.onUpdate();
        Method board = type.getMethod("addToBoat", Entity.class);
        board.invoke(boat, this.owner);
        board.invoke(boat, maid);
        Entity seat = maid.ridingEntity;
        check(
            seat != null && seat != boat && VehicleManager.INSTANCE.getVehicle(seat) == boat,
            "actual Et Futurum secondary seat resolves parent boat");
        send(this.owner, MaidConfigMessage.flags(maid.getEntityId(), withoutRide(maid)));
        check(
            !maid.isRideable() && maid.ridingEntity == null && seat.riddenByEntity == null,
            "ordinary boat proxy releases maid passenger");
        check(this.owner.ridingEntity == boat, "maid toggle does not dismount the boat's player driver");
        check(maid.isBoardingOnCooldown(), "Et Futurum proxy release sets boarding cooldown");
        this.owner.mountEntity(null);
        this.owner.setPosition(35.5, 80, 35.5);
        maid.setDead();
        seat.setDead();
        boat.setDead();
    }

    private void send(EntityPlayerMP player, MaidConfigMessage message) throws Exception {
        ByteBuf bytes = Unpooled.buffer();
        try {
            message.toBytes(bytes);
            MaidConfigMessage decoded = new MaidConfigMessage();
            decoded.fromBytes(bytes);
            Constructor<MessageContext> constructor = MessageContext.class
                .getDeclaredConstructor(INetHandler.class, Side.class);
            constructor.setAccessible(true);
            MessageContext context = constructor.newInstance(player.playerNetServerHandler, Side.SERVER);
            EntityMaid maid = (EntityMaid) this.world.getEntityByID(message.entityId);
            byte flags = maid.getFlags();
            Entity vehicle = maid.ridingEntity;
            new MaidConfigMessageHandler().onMessage(decoded, context);
            check(
                maid.getFlags() == flags && maid.ridingEntity == vehicle,
                "onMessage defers entity mutations to server queue");
            new ServerTasks().tick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        } finally {
            bytes.release();
        }
    }

    private static byte withoutRide(EntityMaid maid) {
        return (byte) (maid.getFlags() & ~4);
    }

    private EntityMaid maid() {
        EntityMaid maid = new EntityMaid(this.world);
        maid.setPosition(36.5, 80, 36.5);
        maid.setMaidOwner(this.owner);
        maid.setNoAi(true);
        maid.setRideable(true);
        check(this.world.spawnEntityInWorld(maid), "spawn owned real maid");
        return maid;
    }

    private EntityPlayerMP player(String name) {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP player = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), name),
            new ItemInWorldManager(this.world));
        player.setPosition(35.5, 80, 35.5);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        player.playerNetServerHandler = new NetHandlerPlayServer(server, network, player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        check(this.world.spawnEntityInWorld(player), "spawn owner-resolvable real player");
        return player;
    }

    private void check(boolean condition, String note) {
        ++this.checks;
        if (!condition) throw new AssertionError(note);
    }

    private void finish(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write rideable config result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
