package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLiving;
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
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native item use, player liquid raycast, protection and actual world insertion. */
@Mod(
    modid = "tlm_spawn_egg_liquid_smoke",
    name = "Spawn egg liquid smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class SpawnEggLiquidSmoke {

    private final List<EntityLiving> created = new ArrayList<>();
    private WorldServer world;
    private EntityPlayerMP player;
    private EntityLiving candidate;
    private ItemStack source;
    private boolean done, observing, cancelJoin;
    private int ticks, checks, scenarios, joins;
    private double joinedX, joinedY, joinedZ;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void join(EntityJoinWorldEvent event) {
        if (!observing || event.world != world
            || !(event.entity instanceof EntityMaid || event.entity instanceof EntityFairy)) return;
        ++joins;
        candidate = (EntityLiving) event.entity;
        created.add(candidate);
        joinedX = candidate.posX;
        joinedY = candidate.posY;
        joinedZ = candidate.posZ;
        if (cancelJoin) event.setCanceled(true);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        try {
            prepare();
            for (boolean fairy : new boolean[] { false, true }) {
                for (boolean creative : new boolean[] { false, true }) {
                    for (boolean named : new boolean[] { false, true }) {
                        placed(fairy, creative, named, Blocks.water, false, 3);
                        placed(fairy, creative, named, Blocks.lava, false, 3);
                    }
                }
                placed(fairy, false, true, Blocks.water, true, 3);
                placed(fairy, false, true, Blocks.water, false, 1);
                refused(fairy, "miss");
                refused(fairy, "flowing");
                refused(fairy, "solid");
                refused(fairy, "protected");
            }
            System.out.println(
                "SPAWN_EGG_LIQUID_PASS scenarios=" + scenarios
                    + " checks="
                    + checks
                    + " nativeUse=ItemInWorldManager nativeRay=sourceOnly liquids=water/lava eggs=maid/fairy"
                    + " names=default/custom modes=survival/creative permissions=spawnProtection joinCancel=consumes nbt=true");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("SPAWN_EGG_LIQUID_FAIL " + failure);
            finish("FAIL");
        }
    }

    private void prepare() {
        MinecraftServer server = MinecraftServer.getServer();
        world = server.worldServerForDimension(0);
        world.theChunkProviderServer.loadChunk(2, 2);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "LiquidEgg"),
            new ItemInWorldManager(world));
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        player.playerNetServerHandler = new NetHandlerPlayServer(server, network, player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        require(
            !server.getConfigurationManager()
                .func_152596_g(player.getGameProfile()),
            "ordinary native player is non-OP");
    }

    private void reset(boolean fairy, boolean creative, boolean named, Block liquid, int count) {
        ++scenarios;
        for (EntityLiving entity : created) world.removeEntity(entity);
        created.clear();
        candidate = null;
        joins = 0;
        observing = cancelJoin = false;
        player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        player.setLocationAndAngles(40.5, 82, 40.5, 0, 90);
        player.inventory.currentItem = 0;
        source = new ItemStack(fairy ? ModItems.FAIRY_SPAWN_EGG : ModItems.MAID_SPAWN_EGG, count);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("LiquidEggMarker", "preserve source");
        source.setTagCompound(tag);
        if (named) source.setStackDisplayName("Liquid \u00a7b蛋 " + scenarios);
        player.inventory.setInventorySlotContents(0, source);
        for (int x = 39; x <= 41; ++x)
            for (int y = 79; y <= 85; ++y) for (int z = 39; z <= 41; ++z) world.setBlockToAir(x, y, z);
        world.setBlock(40, 79, 40, Blocks.stone);
        if (liquid != null) world.setBlock(40, 80, 40, liquid, 0, 3);
    }

    private MovingObjectPosition ray() {
        Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        return world.func_147447_a(
            eye,
            eye.addVector(0, -player.theItemInWorldManager.getBlockReachDistance(), 0),
            true,
            false,
            false);
    }

    private void use() {
        observing = true;
        try {
            player.theItemInWorldManager.tryUseItem(player, world, source);
        } finally {
            observing = false;
        }
    }

    private void placed(boolean fairy, boolean creative, boolean named, Block liquid, boolean cancel, int count) {
        reset(fairy, creative, named, liquid, count);
        MovingObjectPosition hit = ray();
        require(
            hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                && hit.blockX == 40
                && hit.blockY == 80
                && hit.blockZ == 40,
            "native ray reaches the actual liquid source cell");
        require(
            world.canMineBlock(player, 40, 80, 40) && player.canPlayerEdit(40, 80, 40, hit.sideHit, source),
            "ordinary native permissions allow liquid use");
        ItemStack before = source.copy();
        cancelJoin = cancel;
        use();
        require(joins == 1 && candidate != null, "liquid right click constructs one production entity");
        require(
            candidate.getClass() == (fairy ? EntityFairy.class : EntityMaid.class),
            "liquid use selects production egg type");
        require(
            joinedX == 40.5 && joinedY == 80 && joinedZ == 40.5,
            "entity begins at liquid cell center without surface offset");
        require(source.stackSize == count - (creative ? 0 : 1), "survival consumes once and creative retains stack");
        require(ItemStack.areItemStackTagsEqual(source, before), "source name and unrelated NBT survive liquid use");
        require(
            count == 1 && !creative ? player.getHeldItem() == null : player.getHeldItem() == source,
            "native item manager empties only the final egg");
        require(
            cancel == !world.loadedEntityList.contains(candidate),
            "Forge cancellation controls actual world insertion");
        if (named) require(
            before.getDisplayName()
                .equals(candidate.getCustomNameTag()),
            "liquid entity inherits custom egg name after initialization");
        else if (!fairy) require(!candidate.hasCustomNameTag(), "unnamed liquid maid remains unnamed");
        else require(
            candidate.getCustomNameTag()
                .isEmpty()
                || candidate.getCustomNameTag()
                    .equals("rick"),
            "unnamed fairy keeps initializer name");
        require(
            world.getBlock(40, 80, 40) == liquid && world.getBlockMetadata(40, 80, 40) == 0,
            "liquid source remains intact");
        NBTTagCompound saved = new NBTTagCompound();
        candidate.writeToNBT(saved);
        require(
            saved.getString("CustomName")
                .equals(candidate.getCustomNameTag()),
            "liquid entity name survives NBT save");
    }

    private void refused(boolean fairy, String reason) {
        reset(fairy, false, true, Blocks.water, 3);
        MinecraftServer server = MinecraftServer.getServer();
        ChunkCoordinates oldSpawn = world.getSpawnPoint();
        GameProfile otherOp = new GameProfile(UUID.randomUUID(), "LiquidFixtureOp");
        try {
            if (reason.equals("miss")) {
                world.setBlockToAir(40, 80, 40);
                world.setBlockToAir(40, 79, 40);
                require(ray() == null, "native source ray misses empty reach");
            } else if (reason.equals("flowing")) {
                world.setBlock(40, 80, 40, Blocks.flowing_water, 1, 3);
                require(ray() != null && ray().blockY == 79, "native source-only ray skips flowing water");
            } else if (reason.equals("solid")) {
                world.setBlock(40, 81, 40, Blocks.stone);
                require(ray() != null && ray().blockY == 81, "native ray stops at solid before liquid");
            } else {
                server.getConfigurationManager()
                    .func_152605_a(otherOp);
                world.setSpawnLocation(40, 80, 40);
                require(!world.canMineBlock(player, 40, 80, 40), "native spawn protection rejects non-OP liquid use");
            }
            ItemStack before = source.copy();
            use();
            require(joins == 0 && candidate == null, "denied or missed liquid use creates no entity: " + reason);
            require(
                source.stackSize == before.stackSize && ItemStack.areItemStackTagsEqual(source, before),
                "refused liquid use conserves source: " + reason);
            require(player.getHeldItem() == source, "refused native item use retains held egg: " + reason);
        } finally {
            world.setSpawnLocation(oldSpawn.posX, oldSpawn.posY, oldSpawn.posZ);
            if (reason.equals("protected")) server.getConfigurationManager()
                .func_152610_b(otherOp);
        }
    }

    private void require(boolean condition, String message) {
        ++checks;
        if (!condition) throw new AssertionError(message + " scenario=" + scenarios);
    }

    private void finish(String result) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write liquid smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
