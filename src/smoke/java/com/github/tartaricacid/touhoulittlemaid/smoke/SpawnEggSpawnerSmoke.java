package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.tileentity.TileEntityMobSpawner;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.IWorldAccess;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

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

/** MIT. Native player use and native spawner updates exercise the actual tile and entity registration. */
@Mod(
    modid = "tlm_spawn_egg_spawner_smoke",
    name = "Spawn egg spawner smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class SpawnEggSpawnerSmoke {

    private static final int X = 1024, Y = 81, Z = 1024;
    private final List<EntityLiving> joined = new ArrayList<>();
    private WorldServer world;
    private EntityPlayerMP player;
    private IWorldAccess updates;
    private boolean done, observing, cancelInteraction;
    private int ticks, checks, scenarios, updateCount, interactions;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            prepare();
            for (boolean fairy : new boolean[] { false, true }) {
                for (boolean creative : new boolean[] { false, true }) {
                    changed(fairy, creative, false);
                    changed(fairy, creative, true);
                }
                refused(fairy, false);
                refused(fairy, true);
                nativeSpawn(fairy);
            }
            require(
                this.scenarios == 14,
                "all dual-egg survival/creative/configuration/refusal/spawn scenarios completed");
            System.out.println(
                "SPAWN_EGG_SPAWNER_PASS scenarios=" + this.scenarios
                    + " checks="
                    + this.checks
                    + " player=ordinaryNonOp nativeUse=true eggs=maid/fairy survival/creative=true"
                    + " permissions=spawnProtection/ForgeCancel type=EntityList spawnData/potentials/nbt=true nativeSpawner=true");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("SPAWN_EGG_SPAWNER_FAIL " + failure);
            finish("FAIL");
        } finally {
            this.observing = false;
            if (this.world != null && this.updates != null) this.world.removeWorldAccess(this.updates);
        }
    }

    private void prepare() {
        MinecraftServer server = MinecraftServer.getServer();
        this.world = server.worldServerForDimension(0);
        for (int cx = 63; cx <= 64; cx++)
            for (int cz = 63; cz <= 64; cz++) this.world.theChunkProviderServer.loadChunk(cx, cz);
        this.player = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "SpawnerEgg"),
            new ItemInWorldManager(this.world));
        this.player.setPosition(X + 6, Y, Z + 6);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        this.player.playerNetServerHandler = new NetHandlerPlayServer(server, network, this.player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        require(this.world.spawnEntityInWorld(this.player), "real world registers the activation player");
        require(
            this.player.getClass() == EntityPlayerMP.class,
            "ordinary EntityPlayerMP is used without permission overrides");
        require(
            !server.getConfigurationManager()
                .func_152596_g(this.player.getGameProfile()),
            "player has no operator privilege");
        this.updates = (IWorldAccess) Proxy.newProxyInstance(
            IWorldAccess.class.getClassLoader(),
            new Class<?>[] { IWorldAccess.class },
            (proxy, method, args) -> {
                if (method.getDeclaringClass() == Object.class) {
                    if (method.getName()
                        .equals("equals")) return proxy == args[0];
                    if (method.getName()
                        .equals("hashCode")) return System.identityHashCode(proxy);
                    if (method.getName()
                        .equals("toString")) return "SpawnEggSpawnerSmokeWorldAccess";
                    throw new UnsupportedOperationException(method.getName());
                }
                if (method.getName()
                    .equals("markBlockForUpdate") && (Integer) args[0] == X
                    && (Integer) args[1] == Y
                    && (Integer) args[2] == Z) ++this.updateCount;
                return null;
            });
        this.world.addWorldAccess(this.updates);
    }

    private TileEntityMobSpawner tile(boolean data) {
        this.world.setBlockToAir(X, Y, Z);
        this.world.setBlock(X, Y, Z, Blocks.mob_spawner);
        TileEntityMobSpawner tile = (TileEntityMobSpawner) this.world.getTileEntity(X, Y, Z);
        NBTTagCompound tag = snapshot(tile);
        tag.setString("EntityId", "Pig");
        tag.setShort("Delay", (short) 427);
        tag.setShort("MinSpawnDelay", (short) 300);
        tag.setShort("MaxSpawnDelay", (short) 700);
        tag.setShort("SpawnCount", (short) 1);
        tag.setShort("MaxNearbyEntities", (short) 12);
        tag.setShort("RequiredPlayerRange", (short) 16);
        tag.setShort("SpawnRange", (short) 4);
        if (data) {
            NBTTagCompound properties = new NBTTagCompound();
            properties.setString("id", "Pig");
            properties.setString("CustomName", "Existing Spawner Name");
            properties.setFloat("Health", 7);
            properties.setFloat("HealF", 7);
            properties.setBoolean("PersistenceRequired", true);
            NBTTagCompound marker = new NBTTagCompound();
            marker.setString("Fixture", "preserve nested spawn data");
            properties.setTag("SpawnerMarker", marker);
            tag.setTag("SpawnData", properties);
            NBTTagList potentials = new NBTTagList();
            NBTTagCompound potential = new NBTTagCompound();
            potential.setString("Type", "Pig");
            potential.setInteger("Weight", 9);
            NBTTagCompound alternate = new NBTTagCompound();
            alternate.setString("CustomName", "Potential Must Remain");
            potential.setTag("Properties", alternate);
            potentials.appendTag(potential);
            tag.setTag("SpawnPotentials", potentials);
        }
        tile.readFromNBT(tag);
        return tile;
    }

    private void changed(boolean fairy, boolean creative, boolean data) {
        ++this.scenarios;
        TileEntityMobSpawner tile = tile(data);
        NBTTagCompound before = snapshot(tile);
        ItemStack stack = egg(fairy);
        NBTTagCompound sourceNbt = (NBTTagCompound) stack.getTagCompound()
            .copy();
        this.player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        require(this.world.canMineBlock(this.player, X, Y, Z), "ordinary player may edit this unprotected spawner");
        require(this.player.canPlayerEdit(X, Y, Z, 1, stack), "native player edit check accepts the egg");
        this.player.inventory.setInventorySlotContents(0, stack);
        Chunk chunk = this.world.getChunkFromBlockCoords(X, Z);
        chunk.isModified = false;
        int previousUpdates = this.updateCount;
        int previousEvents = this.interactions;
        this.joined.clear();
        this.observing = true;
        boolean used = this.player.theItemInWorldManager
            .activateBlockOrUseItem(this.player, this.world, stack, X, Y, Z, 1, .5F, .5F, .5F);
        this.observing = false;
        require(used, "native item manager handles spawner interaction");
        require(this.interactions == previousEvents + 1, "native Forge block interaction fired once");
        require(this.joined.isEmpty(), "egg use changes tile without spawning an adjacent mob");
        require(
            this.world.getBlock(X, Y, Z) == Blocks.mob_spawner && this.world.getTileEntity(X, Y, Z) == tile,
            "actual spawner block and tile survive use");
        String name = EntityList.classToStringMapping.get(type(fairy));
        require(
            name != null && name.startsWith("touhou_little_maid."),
            "actual mod entity registration supplies legacy name");
        require(
            name.equals(
                tile.func_145881_a()
                    .getEntityNameToSpawn()),
            "current weighted spawn type uses egg entity class");
        require(chunk.isModified, "tile change marks its real chunk dirty");
        require(this.updateCount > previousUpdates, "real world access sees a block update");
        require(stack.stackSize == (creative ? 3 : 2), "native creative restore or one survival consumption");
        require(
            stack.getItemDamage() == 0 && sourceNbt.equals(stack.getTagCompound()),
            "source name and EntityTag remain unchanged");
        NBTTagCompound after = snapshot(tile);
        NBTTagCompound expected = (NBTTagCompound) before.copy();
        expected.setString("EntityId", name);
        if (data) expected.getCompoundTag("SpawnData")
            .setString("id", name);
        require(expected.equals(after), "only current type changes; data, potentials, delay and ranges are conserved");
        TileEntityMobSpawner reloaded = new TileEntityMobSpawner();
        reloaded.setWorldObj(this.world);
        reloaded.readFromNBT(after);
        require(
            name.equals(
                reloaded.func_145881_a()
                    .getEntityNameToSpawn())
                && snapshot(reloaded).equals(after),
            "real spawner NBT round-trip retains current type and configuration");
        require(tile.getDescriptionPacket() != null, "native spawner exposes its changed tile description packet");
        if (data) {
            require(
                "Existing Spawner Name".equals(
                    after.getCompoundTag("SpawnData")
                        .getString("CustomName")),
                "egg display name does not replace old spawned-entity custom name");
            require(
                "Pig".equals(
                    after.getTagList("SpawnPotentials", 10)
                        .getCompoundTagAt(0)
                        .getString("Type")),
                "future weighted alternatives retain old type");
        }
    }

    private void refused(boolean fairy, boolean forgeCancel) {
        ++this.scenarios;
        TileEntityMobSpawner tile = tile(true);
        NBTTagCompound before = snapshot(tile);
        ItemStack stack = egg(fairy);
        NBTTagCompound sourceNbt = (NBTTagCompound) stack.getTagCompound()
            .copy();
        this.player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        this.player.inventory.setInventorySlotContents(0, stack);
        MinecraftServer server = MinecraftServer.getServer();
        ChunkCoordinates oldSpawn = this.world.getSpawnPoint();
        GameProfile otherOp = new GameProfile(UUID.randomUUID(), "SpawnerFixtureOp");
        try {
            this.cancelInteraction = forgeCancel;
            if (!forgeCancel) {
                server.getConfigurationManager()
                    .func_152605_a(otherOp);
                this.world.setSpawnLocation(X, Y, Z);
                require(
                    !this.world.canMineBlock(this.player, X, Y, Z),
                    "native spawn protection rejects the ordinary non-OP");
            }
            int priorUpdates = this.updateCount;
            this.joined.clear();
            this.observing = true;
            boolean used = this.player.theItemInWorldManager
                .activateBlockOrUseItem(this.player, this.world, stack, X, Y, Z, 1, .5F, .5F, .5F);
            this.observing = false;
            require(!used, "native block use rejects protection or Forge cancellation");
            require(snapshot(tile).equals(before), "denied use preserves all spawner NBT");
            require(
                stack.stackSize == 3 && sourceNbt.equals(stack.getTagCompound()),
                "denied use conserves egg count and NBT");
            require(
                this.joined.isEmpty() && this.updateCount == priorUpdates,
                "denied use does not spawn or announce tile changes");
        } finally {
            this.cancelInteraction = false;
            this.observing = false;
            this.world.setSpawnLocation(oldSpawn.posX, oldSpawn.posY, oldSpawn.posZ);
            if (!forgeCancel) server.getConfigurationManager()
                .func_152610_b(otherOp);
        }
    }

    private void nativeSpawn(boolean fairy) {
        ++this.scenarios;
        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) {
            this.world.setBlock(X + dx, Y - 1, Z + dz, Blocks.grass);
            for (int dy = 0; dy <= 4; dy++) this.world.setBlockToAir(X + dx, Y + dy, Z + dz);
        }
        this.world.setWorldTime(6000);
        TileEntityMobSpawner tile = tile(true);
        ItemStack stack = egg(fairy);
        this.player.inventory.setInventorySlotContents(0, stack);
        this.player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        require(
            this.player.theItemInWorldManager
                .activateBlockOrUseItem(this.player, this.world, stack, X, Y, Z, 1, .5F, .5F, .5F),
            "native spawner test changes type through actual egg use");
        NBTTagCompound saved = snapshot(tile);
        saved.setShort("Delay", (short) 0);
        tile.readFromNBT(saved);
        require(
            tile.func_145881_a()
                .isActivated(),
            "ordinary player activates the real spawner");
        this.joined.clear();
        this.observing = true;
        for (int n = 0; n < 256 && this.joined.isEmpty(); n++) {
            // Supply the natural light environment required by each target's actual getCanSpawnHere.
            for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) for (int dy = 0; dy <= 3; dy++) {
                this.world.setLightValue(EnumSkyBlock.Sky, X + dx, Y + dy, Z + dz, fairy ? 0 : 15);
                this.world.setLightValue(EnumSkyBlock.Block, X + dx, Y + dy, Z + dz, 0);
            }
            tile.updateEntity();
        }
        this.observing = false;
        require(
            this.joined.size() == 1 && type(fairy).isInstance(this.joined.get(0)),
            "actual native spawner creates the requested maid/fairy class");
        EntityLiving entity = this.joined.get(0);
        require(
            "Existing Spawner Name".equals(entity.getCustomNameTag()) && entity.getHealth() == 7,
            "native spawned entity retains old current SpawnData properties");
        require(
            "Pig".equals(
                tile.func_145881_a()
                    .getEntityNameToSpawn()),
            "native timer reset may reselect an unchanged future potential");
        entity.setDead();
        this.world.removePlayerEntityDangerously(entity);
    }

    private ItemStack egg(boolean fairy) {
        Item item = fairy ? ModItems.FAIRY_SPAWN_EGG : ModItems.MAID_SPAWN_EGG;
        ItemStack stack = new ItemStack(item, 3);
        stack.setStackDisplayName("Egg Name Must Not Replace Spawner Data");
        NBTTagCompound entity = new NBTTagCompound();
        entity.setString("CustomName", "Do Not Import Egg EntityTag");
        stack.getTagCompound()
            .setTag("EntityTag", entity);
        return stack;
    }

    private Class<? extends Entity> type(boolean fairy) {
        return fairy ? EntityFairy.class : EntityMaid.class;
    }

    private NBTTagCompound snapshot(TileEntityMobSpawner tile) {
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        return tag;
    }

    @SubscribeEvent
    public void interact(PlayerInteractEvent event) {
        if (this.observing && event.entityPlayer == this.player
            && event.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
            ++this.interactions;
            if (this.cancelInteraction) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void join(EntityJoinWorldEvent event) {
        if (this.observing && (event.entity instanceof EntityMaid || event.entity instanceof EntityFairy))
            this.joined.add((EntityLiving) event.entity);
    }

    private void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        ++this.checks;
    }

    private void finish(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), (result + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }
}
