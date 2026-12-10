package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.network.INetHandler;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.gui.ChairContainer;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;
import com.github.tartaricacid.touhoulittlemaid.network.ChairModelMessage;
import com.github.tartaricacid.touhoulittlemaid.network.ChairModelMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.ServerTasks;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Release-JAR chair configuration and native automatic boarding checks. */
public final class DedicatedChairChecks {

    private static final int X = 768, Y = 100, Z = 608;
    private final List<Entity> fixtures = new ArrayList<>();
    private WorldServer world;

    public void check(WorldServer world) throws Exception {
        this.world = world;
        for (int cx = 45; cx <= 50; cx++) for (int cz = 35; cz <= 40; cz++) {
            world.theChunkProviderServer.loadChunk(cx, cz);
        }
        for (int x = X - 3; x <= X + 8; x++) for (int z = Z - 3; z <= Z + 3; z++) {
            world.setBlock(x, Y - 1, z, Blocks.stone, 0, 2);
            for (int y = Y; y <= Y + 4; y++) world.setBlock(x, y, z, Blocks.air, 0, 2);
        }
        try {
            configuration();
            passengerGate();
            pets();
        } finally {
            for (Entity fixture : this.fixtures) fixture.setDead();
        }
    }

    private void configuration() throws Exception {
        boolean previousChange = GeneralConfig.chairChangeModel;
        boolean previousDestroy = GeneralConfig.chairCanDestroyedByAnyone;
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP stranger = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "ReleaseChair"),
            new ItemInWorldManager(this.world));
        stranger.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), stranger) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        EmbeddedChannel channel = new EmbeddedChannel(stranger.playerNetServerHandler.netManager);
        this.fixtures.add(stranger);
        EntityChair chair = chair(X + .5D, Z + .5D);
        String owner = UUID.randomUUID()
            .toString();
        chair.setOwner(owner);
        stranger.setPosition(X - 1, Y, Z + .5D);
        try {
            require(this.world.spawnEntityInWorld(stranger), "release stranger joins actual dedicated world");
            stranger.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
            stranger.setSneaking(true);
            require(stranger.interactWith(chair), "release stranger uses native chair interaction");
            require(
                stranger.openContainer instanceof ChairContainer && stranger.openContainer.windowId > 0
                    && stranger.openContainer.canInteractWith(stranger),
                "registered FML chair handler opens an actual window for a stranger");
            GeneralConfig.chairChangeModel = true;
            GeneralConfig.chairCanDestroyedByAnyone = false;
            send(stranger, chair, new ItemChair.Data("touhou_little_maid:kotatsu", .375F, false, true));
            require(
                "touhou_little_maid:kotatsu".equals(chair.getModelId()) && chair.getMountedHeight() == .375F
                    && !chair.isTameableCanRide()
                    && chair.isNoGravity()
                    && owner.equals(chair.getOwner()),
                "release queued stranger message applies settings without changing chair ownership");
            require(
                chair.attackEntityFrom(DamageSource.causePlayerDamage(stranger), 1),
                "release recovery interaction runs");
            require(!chair.isDead, "release stranger configuration does not grant owner-only recovery");
            GeneralConfig.chairChangeModel = false;
            send(stranger, chair, new ItemChair.Data("touhou_little_maid:cushion", 0, true, false));
            require(
                "touhou_little_maid:kotatsu".equals(chair.getModelId()),
                "release disabled setting rejects survival changes");
            stranger.theItemInWorldManager.setGameType(WorldSettings.GameType.CREATIVE);
            send(stranger, chair, new ItemChair.Data("touhou_little_maid:cushion", .25F, true, true));
            require(
                "touhou_little_maid:cushion".equals(chair.getModelId()) && chair.getMountedHeight() == .25F
                    && chair.isTameableCanRide(),
                "release creative stranger retains the upstream configuration override");
            System.out.println(
                "DEDICATED_CHAIR_CONFIGURATION_PASS nativeFmlWindow=true queuedHandler=true stranger=true"
                    + " settings=true ownerPreserved=true recoverySeparate=true disabled=true creative=true actualSocket=false");
        } finally {
            GeneralConfig.chairChangeModel = previousChange;
            GeneralConfig.chairCanDestroyedByAnyone = previousDestroy;
            stranger.closeContainer();
            channel.finish();
            Object message;
            while ((message = channel.readOutbound()) != null) io.netty.util.ReferenceCountUtil.release(message);
            channel.close();
            chair.setDead();
            stranger.setDead();
        }
    }

    private void send(EntityPlayerMP player, EntityChair chair, ItemChair.Data settings) throws Exception {
        ByteBuf bytes = Unpooled.buffer();
        try {
            new ChairModelMessage(chair.getEntityId(), settings).toBytes(bytes);
            ChairModelMessage decoded = new ChairModelMessage();
            decoded.fromBytes(bytes);
            Constructor<MessageContext> constructor = MessageContext.class
                .getDeclaredConstructor(INetHandler.class, Side.class);
            constructor.setAccessible(true);
            MessageContext context = constructor.newInstance(player.playerNetServerHandler, Side.SERVER);
            String before = chair.getModelId();
            new ChairModelMessageHandler().onMessage(decoded, context);
            require(
                before.equals(chair.getModelId()),
                "release chair message defers mutation to the actual server queue");
            new ServerTasks().tick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        } finally {
            bytes.release();
        }
    }

    private void pets() {
        for (boolean tamed : new boolean[] { false, true }) {
            EntityChair chair = chair(X + (tamed ? 5.5D : .5D), Z + .5D);
            chair.setOwner(
                UUID.randomUUID()
                    .toString());
            EntityWolf wolf = new EntityWolf(this.world);
            wolf.setTamed(tamed);
            if (tamed) wolf.func_152115_b(
                UUID.randomUUID()
                    .toString());
            wolf.setSitting(false);
            wolf.setPosition(chair.posX, Y, chair.posZ);
            this.fixtures.add(wolf);
            require(this.world.spawnEntityInWorld(wolf), "release pet joins actual dedicated world");
            require(chair.ticksExisted == 0, "release pet case starts on the first chair update");
            this.world.updateEntityWithOptionalForce(chair, true);
            require(chair.ticksExisted == 1, "release pet boarding runs through the actual World update");
            require(
                wolf.ridingEntity == chair && chair.riddenByEntity == wolf,
                "release wild and foreign-owned wolves board on the first update");
            wolf.mountEntity(null);
            wolf.setPosition(X + 16, Y, Z + 16);
            wolf.setDead();
            chair.setDead();
        }
        System.out.println("DEDICATED_CHAIR_PETS_PASS cases=2 wild=true foreignOwner=true firstWorldUpdate=true");
    }

    private void passengerGate() {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP rider = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "ReleaseChairTransfer"),
            new ItemInWorldManager(this.world));
        rider.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), rider) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        EmbeddedChannel channel = new EmbeddedChannel(rider.playerNetServerHandler.netManager);
        this.fixtures.add(rider);
        EntityChair oldChair = chair(X + 2.5D, Z + 2.5D);
        EntityChair newChair = chair(X + 4.5D, Z + 2.5D);
        try {
            rider.setPosition(X + 2.5D, Y, Z + 2.5D);
            require(this.world.spawnEntityInWorld(rider), "release transfer player joins actual dedicated world");
            rider.mountEntity(oldChair);
            require(
                rider.ridingEntity == oldChair && oldChair.riddenByEntity == rider,
                "release transfer starts with the native old chair relationship");
            rider.setSneaking(false);
            require(rider.interactWith(newChair), "release passenger gate uses native player chair interaction");
            require(
                rider.ridingEntity == oldChair && oldChair.riddenByEntity == rider && newChair.riddenByEntity == null,
                "upstream chair passenger gate retains the old mount and leaves the target empty");
            System.out.println(
                "DEDICATED_CHAIR_PASSENGER_GATE_PASS nativePlayer=true oldRetained=true targetEmpty=true"
                    + " actualSocket=false");
        } finally {
            rider.mountEntity(null);
            channel.finish();
            Object message;
            while ((message = channel.readOutbound()) != null) io.netty.util.ReferenceCountUtil.release(message);
            channel.close();
        }
    }

    private EntityChair chair(double x, double z) {
        EntityChair chair = new EntityChair(this.world, x, Y, z, 0);
        chair.setNoGravity(true);
        this.fixtures.add(chair);
        require(this.world.spawnEntityInWorld(chair), "release chair joins actual world");
        return chair;
    }

    private static void require(boolean value, String message) {
        DedicatedAcceptanceSmoke.require(value, message);
    }
}
