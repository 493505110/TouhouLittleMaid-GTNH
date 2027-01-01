// MIT. Native chair GUI entry, decoded message queue and independent recovery permissions.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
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
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.network.ChairModelMessage;
import com.github.tartaricacid.touhoulittlemaid.network.ChairModelMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.ServerTasks;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;

@Mod(
    modid = "tlm_chair_configuration_smoke",
    name = "Chair configuration smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class ChairConfigurationSmoke {

    private final List<Entity> fixtures = new ArrayList<>();
    private final List<EmbeddedChannel> channels = new ArrayList<>();
    private final List<String> failures = new ArrayList<>();
    private WorldServer world;
    private EntityPlayerMP owner;
    private EntityPlayerMP stranger;
    private int ticks, checks, scenarios;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        boolean oldChanges = GeneralConfig.chairChangeModel;
        boolean oldRecovery = GeneralConfig.chairCanDestroyedByAnyone;
        try {
            prepare();
            scenario("owner-gui", () -> openGui(this.owner, true));
            scenario("stranger-gui", () -> openGui(this.stranger, true));
            scenario("unowned-gui", () -> openGui(this.stranger, false));
            scenario("owner-settings", () -> settings(this.owner, true, true, false));
            scenario("stranger-settings", () -> settings(this.stranger, true, true, false));
            scenario("unowned-settings", () -> settings(this.stranger, false, true, false));
            scenario("disabled-survival", () -> settings(this.stranger, true, false, false));
            scenario("disabled-creative", () -> settings(this.stranger, true, false, true));
            scenario("far-message", () -> rejected("far"));
            scenario("malformed-model", () -> rejected("model"));
            scenario("dead-target", () -> rejected("dead"));
            scenario("other-entity", () -> rejected("type"));
            scenario("stranger-recovery-denied", () -> recovery(this.stranger, false, false));
            scenario("owner-recovery", () -> recovery(this.owner, false, true));
            scenario("anyone-recovery", () -> recovery(this.stranger, true, true));
            require(this.scenarios == 15, "all configuration and recovery scenarios ran");
            require(this.failures.isEmpty(), "scenario failures: " + this.failures);
            System.out.println(
                "CHAIR_CONFIGURATION_PASS scenarios=" + this.scenarios
                    + " checks="
                    + this.checks
                    + " nativePlayer=true nativeFml=true decodedMessage=true serverQueue=true"
                    + " ownershipUnchanged=true recoveryIndependent=true actualSocket=false");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("CHAIR_CONFIGURATION_FAIL " + failure);
            finish("FAIL");
        } finally {
            GeneralConfig.chairChangeModel = oldChanges;
            GeneralConfig.chairCanDestroyedByAnyone = oldRecovery;
            for (Entity fixture : this.fixtures) fixture.setDead();
            for (EmbeddedChannel channel : this.channels) {
                channel.finish();
                Object packet;
                while ((packet = channel.readOutbound()) != null) ReferenceCountUtil.release(packet);
                while ((packet = channel.readInbound()) != null) ReferenceCountUtil.release(packet);
            }
        }
    }

    private void prepare() {
        this.world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        for (int cx = 0; cx <= 4; cx++) for (int cz = 0; cz <= 4; cz++) {
            this.world.theChunkProviderServer.loadChunk(cx, cz);
        }
        for (int x = 32; x <= 47; x++) for (int z = 32; z <= 47; z++) {
            this.world.setBlock(x, 79, z, Blocks.stone);
            for (int y = 80; y <= 84; y++) this.world.setBlockToAir(x, y, z);
        }
        this.owner = player("ChairOwner76");
        this.stranger = player("ChairStranger76");
        require(
            !this.owner.getUniqueID()
                .equals(this.stranger.getUniqueID()),
            "real player UUIDs differ");
    }

    private EntityPlayerMP player(String name) {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP player = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), name),
            new ItemInWorldManager(this.world));
        player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        player.setPosition(39.5D, 80, 40.5D);
        NetworkManager network = new NetworkManager(false);
        this.channels.add(new EmbeddedChannel(network));
        player.playerNetServerHandler = new NetHandlerPlayServer(server, network, player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        require(this.world.spawnEntityInWorld(player), "spawn actual native configuration player");
        this.fixtures.add(player);
        return player;
    }

    private EntityChair chair(boolean owned) {
        EntityChair chair = new EntityChair(this.world, 40.5D, 80, 40.5D, 0);
        chair.setNoGravity(true);
        if (owned) chair.setOwner(
            this.owner.getUniqueID()
                .toString());
        require(this.world.spawnEntityInWorld(chair), "spawn actual production chair");
        this.fixtures.add(chair);
        return chair;
    }

    private void reset(EntityPlayerMP actor) {
        GeneralConfig.chairChangeModel = true;
        GeneralConfig.chairCanDestroyedByAnyone = false;
        actor.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        actor.inventory.currentItem = 0;
        actor.inventory.setInventorySlotContents(0, null);
        actor.setPosition(39.5D, 80, 40.5D);
        actor.setSneaking(true);
        actor.closeContainer();
    }

    private void openGui(EntityPlayerMP actor, boolean owned) {
        reset(actor);
        EntityChair chair = chair(owned);
        try {
            require(actor.getClass() == EntityPlayerMP.class, "use actual server player GUI entry");
            require(actor.interactWith(chair), "native sneaking chair interaction consumes action");
            require(
                actor.openContainer.getClass() == ChairContainer.class,
                "FML installs actual registered chair menu");
            require(
                actor.openContainer.windowId > 0 && actor.openContainer.canInteractWith(actor),
                "real chair window is valid");
            require(
                chair.getOwner()
                    .equals(
                        owned ? this.owner.getUniqueID()
                            .toString() : ""),
                "opening never claims ownership");
        } finally {
            actor.closeContainer();
            chair.setDead();
        }
    }

    private void settings(EntityPlayerMP actor, boolean owned, boolean enabled, boolean creative) throws Exception {
        reset(actor);
        EntityChair chair = chair(owned);
        GeneralConfig.chairChangeModel = enabled;
        actor.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        try {
            require(actor.interactWith(chair), "settings use actual player interaction before message");
            boolean opened = actor.openContainer instanceof ChairContainer;
            String ownerBefore = chair.getOwner();
            ItemChair.Data requested = new ItemChair.Data("touhou_little_maid:kotatsu", 1.25F, false, false);
            send(actor, new ChairModelMessage(chair.getEntityId(), requested), chair);
            boolean accepted = enabled || creative;
            require(
                chair.getModelId()
                    .equals(accepted ? requested.getModelId() : ItemChair.DEFAULT_MODEL_ID),
                "model follows global setting and creative bypass");
            require(
                Math.abs(chair.getMountedHeight() - (accepted ? 1.25F : 0.0F)) < 0.00001F,
                "height applies with the model");
            require(
                chair.isTameableCanRide() != accepted && chair.isNoGravity() != accepted,
                "ride and gravity settings apply together");
            require(
                chair.getOwner()
                    .equals(ownerBefore),
                "changing configuration does not reassign ownership");
            require(opened, "configuration permission does not hide the menu");
        } finally {
            actor.closeContainer();
            chair.setDead();
        }
    }

    private void rejected(String reason) throws Exception {
        reset(this.owner);
        EntityChair chair = chair(true);
        int id = chair.getEntityId();
        String model = "touhou_little_maid:kotatsu";
        if ("far".equals(reason)) this.owner.setPosition(60.5D, 80, 40.5D);
        if ("model".equals(reason)) model = "bad model id!";
        if ("dead".equals(reason)) chair.setDead();
        if ("type".equals(reason)) id = this.stranger.getEntityId();
        try {
            send(this.owner, new ChairModelMessage(id, new ItemChair.Data(model, 1.25F, false, false)), chair);
            require(
                chair.getModelId()
                    .equals(ItemChair.DEFAULT_MODEL_ID),
                "rejected " + reason + " preserves model");
            require(
                chair.getMountedHeight() == 0 && chair.isTameableCanRide() && chair.isNoGravity(),
                "rejected " + reason + " preserves settings");
            require(
                chair.getOwner()
                    .equals(
                        this.owner.getUniqueID()
                            .toString()),
                "rejected message preserves ownership");
        } finally {
            chair.setDead();
        }
    }

    private void recovery(EntityPlayerMP actor, boolean anyone, boolean accepted) {
        reset(actor);
        GeneralConfig.chairCanDestroyedByAnyone = anyone;
        EntityChair chair = chair(true);
        int before = chairDrops();
        try {
            require(
                chair.attackEntityFrom(DamageSource.causePlayerDamage(actor), 1),
                "native player damage reaches recovery");
            require(chair.isDead == accepted, "configuration access does not bypass independent recovery ownership");
            require(chairDrops() == before + (accepted ? 1 : 0), "actual recovery drops match independent permission");
            require(
                chair.getOwner()
                    .equals(
                        this.owner.getUniqueID()
                            .toString()),
                "recovery does not rewrite owner");
        } finally {
            chair.setDead();
        }
    }

    private int chairDrops() {
        int count = 0;
        for (Object value : this.world.loadedEntityList) {
            if (value instanceof EntityItem item && !item.isDead
                && item.getEntityItem()
                    .getItem() == ModItems.CHAIR)
                count++;
        }
        return count;
    }

    private void send(EntityPlayerMP actor, ChairModelMessage message, EntityChair chair) throws Exception {
        ByteBuf bytes = Unpooled.buffer();
        try {
            message.toBytes(bytes);
            ChairModelMessage decoded = new ChairModelMessage();
            decoded.fromBytes(bytes);
            Constructor<MessageContext> constructor = MessageContext.class
                .getDeclaredConstructor(INetHandler.class, Side.class);
            constructor.setAccessible(true);
            MessageContext context = constructor.newInstance(actor.playerNetServerHandler, Side.SERVER);
            String before = chair.getModelId();
            new ChairModelMessageHandler().onMessage(decoded, context);
            require(
                chair.getModelId()
                    .equals(before),
                "message handler defers mutation to server queue");
            new ServerTasks().tick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        } finally {
            bytes.release();
        }
    }

    private void scenario(String name, CheckedAction action) {
        this.scenarios++;
        try {
            action.run();
            System.out.println("CHAIR_CONFIGURATION_CASE " + name + " PASS");
        } catch (Throwable failure) {
            this.failures.add(name + ": " + failure);
            failure.printStackTrace();
            System.err.println("CHAIR_CONFIGURATION_CASE " + name + " FAIL " + failure);
        }
    }

    private void require(boolean condition, String message) {
        this.checks++;
        if (!condition) throw new AssertionError(message);
    }

    private void finish(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write chair configuration smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private interface CheckedAction {

        void run() throws Exception;
    }
}
