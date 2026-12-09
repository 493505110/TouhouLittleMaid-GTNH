package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityMinecartCommandBlock;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.ai.EntityMinecartMobSpawner;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.tileentity.TileEntityMobSpawner;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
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
import cpw.mods.fml.common.registry.EntityRegistry;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Real item-manager, redstone scheduler and native entity NBT checks for both production eggs. */
@Mod(
    modid = "tlm_spawn_egg_entity_tag_smoke",
    name = "Spawn egg EntityTag smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class SpawnEggEntityTagSmoke {

    private static final int X = 1024, Y = 81, Z = 1024;
    private static final UUID OVERRIDE_UUID = UUID.fromString("01234567-89ab-cdef-0123-456789abcdef");
    private final List<Entity> created = new ArrayList<>();
    private WorldServer world;
    private EntityPlayerMP player;
    private Entity joined;
    private NBTTagCompound joinedData;
    private TileEntityDispenser dispenser;
    private ItemStack pulseSource, pulseBefore;
    private int ticks, checks, scenarios, pulse, pulseTick;
    private boolean done, observing, cancelJoin;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        EntityRegistry.registerModEntity(ProbeLiving.class, "entity_tag_probe", 1, this, 32, 1, false);
        EntityList.stringToClassMapping.put("EntityTagBrokenConstructor", BrokenEntity.class);
        EntityList.classToStringMapping.put(BrokenEntity.class, "EntityTagBrokenConstructor");
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        try {
            if (world == null) {
                prepare();
                for (boolean fairy : new boolean[] { false, true }) {
                    ground(fairy);
                    fallback(fairy);
                    merge(fairy);
                    uuid(fairy);
                    failure(fairy);
                    spawner(fairy);
                    liquid(fairy, false);
                    liquid(fairy, true);
                    protectedTypes(fairy);
                }
                offspring();
                startPulse();
                return;
            }
            if (++pulseTick < 12) return;
            checkPulse();
            if (++pulse < 4) {
                startPulse();
                return;
            }
            System.out.println(
                "SPAWN_EGG_ENTITY_TAG_PASS scenarios=" + scenarios
                    + " checks="
                    + checks
                    + " nativeGround/liquid/dispenser/spawner=true recursiveNbt=true nativeUuid/Health=true"
                    + " ordinaryNonOp/op/dispenserPermission=true fairyOffspringTypeGate=true soundBeforeNbt=true");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("SPAWN_EGG_ENTITY_TAG_FAIL " + failure);
            finish("FAIL");
        }
    }

    private void prepare() {
        MinecraftServer server = MinecraftServer.getServer();
        world = server.worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        for (int cx = 63; cx <= 64; cx++)
            for (int cz = 63; cz <= 64; cz++) world.theChunkProviderServer.loadChunk(cx, cz);
        player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "EntityTagEgg"),
            new ItemInWorldManager(world));
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        player.playerNetServerHandler = new NetHandlerPlayServer(server, network, player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        player.inventory.currentItem = 0;
        require(
            !server.getConfigurationManager()
                .func_152596_g(player.getGameProfile()),
            "fixture uses ordinary non-OP");
        reset();
    }

    private void reset() {
        observing = cancelJoin = false;
        if (dispenser != null) for (int slot = 0; slot < dispenser.getSizeInventory(); slot++)
            dispenser.setInventorySlotContents(slot, null);
        for (Entity entity : created) {
            entity.setDead();
            world.removeEntity(entity);
        }
        created.clear();
        joined = null;
        joinedData = null;
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++)
            for (int dy = -1; dy <= 5; dy++) world.setBlockToAir(X + dx, Y + dy, Z + dz);
        world.setBlock(X, Y - 1, Z, Blocks.stone);
        player.setLocationAndAngles(X + 2.5, Y + 2, Z + 2.5, 0, 0);
        player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
    }

    private ItemStack egg(boolean fairy, String target) {
        ItemStack stack = new ItemStack(fairy ? ModItems.FAIRY_SPAWN_EGG : ModItems.MAID_SPAWN_EGG, 3);
        stack.setStackDisplayName("Egg Anvil Name");
        NBTTagCompound data = new NBTTagCompound();
        if (target != null) data.setString("id", target);
        stack.getTagCompound()
            .setTag("EntityTag", data);
        stack.getTagCompound()
            .setString("SourceMarker", "retained");
        return stack;
    }

    private NBTTagCompound data(ItemStack stack) {
        return stack.getTagCompound()
            .getCompoundTag("EntityTag");
    }

    private boolean use(ItemStack stack) {
        player.inventory.setInventorySlotContents(0, stack);
        observing = true;
        try {
            return player.theItemInWorldManager
                .activateBlockOrUseItem(player, world, stack, X, Y - 1, Z, 1, .5F, 1, .5F);
        } finally {
            observing = false;
        }
    }

    private void ground(boolean fairy) {
        ++scenarios;
        reset();
        ItemStack stack = egg(fairy, "Cow");
        data(stack).setString("CustomName", "NBT overrides anvil");
        data(stack).setFloat("Health", 7.5F);
        data(stack).setBoolean("PersistenceRequired", true);
        NBTTagCompound before = (NBTTagCompound) stack.getTagCompound()
            .copy();
        require(use(stack) && joined instanceof EntityCow, "real ground use redirects both egg classes to Cow");
        require(
            "NBT overrides anvil".equals(((EntityCow) joined).getCustomNameTag()),
            "EntityTag custom name wins before join event");
        require(((EntityCow) joined).getHealth() == 7.5F, "native Health-only override survives snapshot HealF");
        require(joinedData.getBoolean("PersistenceRequired"), "ordinary player imports normal entity NBT");
        require(
            stack.stackSize == 2 && before.equals(stack.getTagCompound()),
            "successful ground use consumes once and preserves source NBT");
        require(
            joined.posX == X + .5 && joined.posY == Y && joined.posZ == Z + .5,
            "partial NBT preserves normal placement coordinates");
        UUID first = joined.getUniqueID();
        reset();
        stack = egg(fairy, "Cow");
        require(
            use(stack) && !first.equals(joined.getUniqueID()),
            "unspecified UUID stays newly generated for each egg");
        data(stack).setString("CustomName", "changed after creation");
        require(
            "Egg Anvil Name".equals(((EntityCow) joined).getCustomNameTag()),
            "created entity does not alias source EntityTag");
        reset();
        stack = egg(fairy, "Cow");
        data(stack).setString("CustomName", "");
        require(use(stack) && !((EntityCow) joined).hasCustomNameTag(), "explicit empty custom name clears anvil name");
    }

    private void fallback(boolean fairy) {
        ++scenarios;
        for (String target : new String[] { null, "unknown:no_such_entity" }) {
            reset();
            ItemStack stack = egg(fairy, target);
            data(stack).setFloat("HealF", 6);
            data(stack).setFloat("Health", 2);
            require(
                use(stack) && joined.getClass() == (fairy ? EntityFairy.class : EntityMaid.class),
                "missing or unknown id falls back to egg default");
            require(((EntityLiving) joined).getHealth() == 6, "explicit native HealF takes precedence over Health");
            require(
                "Egg Anvil Name".equals(((EntityLiving) joined).getCustomNameTag()),
                "default entity preserves explicit egg name");
        }
    }

    private void merge(boolean fairy) {
        ++scenarios;
        reset();
        String registered = EntityList.classToStringMapping.get(ProbeLiving.class);
        require(
            registered != null && registered.startsWith("tlm_spawn_egg_entity_tag_smoke."),
            "real Forge custom entity has a mod-prefixed native registry name");
        ItemStack stack = egg(fairy, registered.replaceFirst("\\.", ":"));
        NBTTagCompound nested = new NBTTagCompound();
        nested.setInteger("Replace", 8);
        nested.setInteger("New", 9);
        NBTTagCompound forge = new NBTTagCompound();
        forge.setTag("Nested", nested);
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagDouble(3));
        forge.setTag("List", list);
        data(stack).setTag("ForgeData", forge);
        require(use(stack) && joined instanceof ProbeLiving, "registered custom target constructs through EntityList");
        NBTTagCompound actual = joinedData.getCompoundTag("ForgeData");
        require(
            actual.getCompoundTag("Nested")
                .getInteger("Keep") == 1
                && actual.getCompoundTag("Nested")
                    .getInteger("Replace") == 8
                && actual.getCompoundTag("Nested")
                    .getInteger("New") == 9,
            "compound recursively merges instead of replacing saved subtree");
        require(
            actual.getTagList("List", 6)
                .tagCount() == 1
                && actual.getTagList("List", 6)
                    .func_150309_d(0) == 3,
            "NBT list replaces the original list");
        require(
            actual.getBoolean("Initialized") && ((ProbeLiving) joined).sounds == 1
                && ((ProbeLiving) joined).soundSawInitialized
                && !((ProbeLiving) joined).soundSawName,
            "spawn initializer and ambient sound precede stack configuration");
        nested.setInteger("Replace", 100);
        require(
            joined.getEntityData()
                .getCompoundTag("Nested")
                .getInteger("Replace") == 8,
            "merged compound values are copied");
    }

    private void uuid(boolean fairy) {
        ++scenarios;
        reset();
        ItemStack stack = egg(fairy, "Cow");
        data(stack).setLong("UUIDMost", OVERRIDE_UUID.getMostSignificantBits());
        data(stack).setLong("UUIDLeast", OVERRIDE_UUID.getLeastSignificantBits());
        require(
            use(stack) && OVERRIDE_UUID.equals(joined.getUniqueID()),
            "explicit target-native UUID is read just as upstream load reads explicit UUID");
        NBTTagCompound saved = snapshot(joined);
        Entity loaded = EntityList.createEntityByName("Cow", world);
        loaded.readFromNBT(saved);
        require(
            loaded.getUniqueID()
                .equals(OVERRIDE_UUID),
            "native UUID persists through entity NBT round-trip");
    }

    private void failure(boolean fairy) {
        ++scenarios;
        reset();
        ItemStack stack = egg(fairy, "EntityTagBrokenConstructor");
        ItemStack before = stack.copy();
        require(
            !use(stack) && joined == null,
            "unconstructible registered target fails ground use without null dereference");
        require(
            stack.stackSize == before.stackSize && ItemStack.areItemStackTagsEqual(stack, before),
            "construction failure conserves source");
        reset();
        stack = egg(fairy, "Cow");
        cancelJoin = true;
        require(
            use(stack) && joined instanceof EntityCow && stack.stackSize == 2,
            "Forge canceled ground spawn consumes once after successful entity construction");
        require(!world.loadedEntityList.contains(joined), "canceled target is absent from real world");
    }

    private void spawner(boolean fairy) {
        ++scenarios;
        reset();
        world.setBlock(X, Y - 1, Z, Blocks.mob_spawner);
        ItemStack stack = egg(fairy, "Cow");
        data(stack).setFloat("Health", 1);
        require(use(stack) && joined == null, "spawner use changes tile instead of creating entity");
        TileEntityMobSpawner tile = (TileEntityMobSpawner) world.getTileEntity(X, Y - 1, Z);
        NBTTagCompound nbt = new NBTTagCompound();
        tile.writeToNBT(nbt);
        require("Cow".equals(nbt.getString("EntityId")), "spawner target shares EntityTag type resolution");
        require(
            !nbt.hasKey("Health") && !nbt.hasKey("SpawnData") && stack.stackSize == 2,
            "spawner does not import EntityTag attributes");
    }

    private void liquid(boolean fairy, boolean creative) {
        ++scenarios;
        reset();
        world.setBlock(X, Y - 1, Z, Blocks.water, 0, 3);
        player.setLocationAndAngles(X + .5, Y + 2, Z + .5, 0, 90);
        player.prevPosX = player.posX;
        player.prevPosY = player.posY;
        player.prevPosZ = player.posZ;
        player.prevRotationYaw = player.rotationYaw;
        player.prevRotationPitch = player.rotationPitch;
        player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        MovingObjectPosition hit = world.rayTraceBlocks(eye, eye.addVector(0, -5, 0), true);
        require(
            hit != null && hit.blockX == X && hit.blockY == Y - 1 && hit.blockZ == Z,
            "native liquid ray hits the source block");
        ItemStack stack = egg(fairy, "Cow");
        data(stack).setFloat("Health", 4);
        player.inventory.setInventorySlotContents(0, stack);
        observing = true;
        try {
            player.theItemInWorldManager.tryUseItem(player, world, stack);
        } finally {
            observing = false;
        }
        require(joined != null, "real item manager handles liquid egg use");
        require(
            joined instanceof EntityCow && ((EntityCow) joined).getHealth() == 4,
            "liquid uses shared type and target-native NBT configuration");
        require(stack.stackSize == (creative ? 3 : 2), "liquid native creative/survival consumption");
    }

    private void protectedTypes(boolean fairy) {
        for (String name : new String[] { "MinecartCommandBlock", "MinecartSpawner", "FallingSand" }) {
            for (boolean op : new boolean[] { false, true }) {
                ++scenarios;
                reset();
                MinecraftServer server = MinecraftServer.getServer();
                if (op) server.getConfigurationManager()
                    .func_152605_a(player.getGameProfile());
                try {
                    ItemStack stack = egg(fairy, name);
                    data(stack).setString("Command", "say entitytag-test");
                    data(stack).setString("EntityId", "Cow");
                    data(stack).setInteger("TileID", 1);
                    data(stack).setByte("Time", (byte) 9);
                    data(stack).setTag("ForgeData", marker());
                    require(
                        use(stack) && EntityList.stringToClassMapping.get(name)
                            .isInstance(joined),
                        "OP-only data gate does not prevent type selection");
                    require(
                        joinedData.getCompoundTag("ForgeData")
                            .getBoolean("Applied") == op,
                        "protected target imports NBT only for actual operator");
                    if (joined instanceof EntityMinecartCommandBlock) require(
                        "say entitytag-test".equals(joinedData.getString("Command")) == op,
                        "command minecart respects native OP list");
                    if (joined instanceof EntityMinecartMobSpawner) require(
                        "Cow".equals(joinedData.getString("EntityId")) == op,
                        "spawner minecart respects native OP list");
                    if (joined instanceof EntityFallingBlock)
                        require((joinedData.getByte("Time") == 9) == op, "falling block respects native OP list");
                } finally {
                    if (op) server.getConfigurationManager()
                        .func_152610_b(player.getGameProfile());
                }
            }
        }
    }

    private NBTTagCompound marker() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("Applied", true);
        return tag;
    }

    private void offspring() {
        ++scenarios;
        reset();
        EntityFairy parent = new EntityFairy(world);
        parent.setPosition(X + .5, Y, Z + .5);
        ItemStack stack = egg(true, "Cow");
        player.inventory.setInventorySlotContents(0, stack);
        observing = true;
        require(!player.interactWith(parent), "fairy offspring rejects egg redirected to different entity type");
        require(joined == null && stack.stackSize == 3, "rejected offspring does not create or consume");
        stack = egg(true, EntityList.classToStringMapping.get(EntityFairy.class));
        data(stack).setFloat("Health", 1);
        data(stack).setBoolean("IsBaby", false);
        player.inventory.setInventorySlotContents(0, stack);
        require(
            player.interactWith(parent) && joined instanceof EntityFairy && ((EntityFairy) joined).isBabyFairy(),
            "matching fairy type creates baby through native interaction");
        observing = false;
        require(
            ((EntityFairy) joined).getHealth() == 20
                && "Egg Anvil Name".equals(((EntityFairy) joined).getCustomNameTag()),
            "upstream offspring copies egg name without importing EntityTag attributes");
    }

    private void startPulse() {
        ++scenarios;
        reset();
        world.setBlock(X, Y, Z, Blocks.dispenser, 5, 3);
        world.setBlockMetadataWithNotify(X, Y, Z, 5, 2);
        dispenser = (TileEntityDispenser) world.getTileEntity(X, Y, Z);
        pulseSource = egg((pulse & 1) != 0, pulse < 2 ? "Cow" : "MinecartCommandBlock");
        data(pulseSource).setFloat("Health", 5);
        data(pulseSource).setString("Command", "say dispenser-must-not-import");
        pulseBefore = pulseSource.copy();
        dispenser.setInventorySlotContents(0, pulseSource);
        pulseTick = 0;
        observing = true;
        world.setBlock(X, Y + 1, Z, Blocks.redstone_block, 0, 3);
        require((world.getBlockMetadata(X, Y, Z) & 8) != 0 && joined == null, "real redstone edge schedules egg later");
    }

    private void checkPulse() {
        observing = false;
        require(
            joined != null && pulseSource.stackSize == 2,
            "scheduled production dispenser creates one entity and consumes once");
        require(ItemStack.areItemStackTagsEqual(pulseSource, pulseBefore), "dispenser preserves source EntityTag");
        if (pulse < 2) require(
            joined instanceof EntityCow && joinedData.getFloat("HealF") == 5,
            "both dispensed eggs redirect and configure target before world join");
        else require(
            joined instanceof EntityMinecartCommandBlock && joinedData.getString("Command")
                .isEmpty(),
            "playerless dispenser cannot import OP-only entity NBT");
    }

    @SubscribeEvent
    public void join(EntityJoinWorldEvent event) {
        if (!observing || event.world != world) return;
        joined = event.entity;
        joinedData = snapshot(joined);
        created.add(joined);
        if (cancelJoin) event.setCanceled(true);
    }

    private NBTTagCompound snapshot(Entity entity) {
        NBTTagCompound result = new NBTTagCompound();
        entity.writeToNBT(result);
        return (NBTTagCompound) result.copy();
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message + " scenario=" + scenarios + " pulse=" + pulse);
        ++checks;
    }

    private void finish(String result) {
        done = true;
        observing = false;
        try {
            Files.write(Paths.get("result.txt"), (result + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    public static class ProbeLiving extends EntityLiving {

        int sounds;
        boolean soundSawInitialized, soundSawName;

        public ProbeLiving(World world) {
            super(world);
            NBTTagCompound nested = new NBTTagCompound();
            nested.setInteger("Keep", 1);
            nested.setInteger("Replace", 2);
            getEntityData().setTag("Nested", nested);
            NBTTagList list = new NBTTagList();
            list.appendTag(new NBTTagDouble(1));
            list.appendTag(new NBTTagDouble(2));
            getEntityData().setTag("List", list);
        }

        @Override
        public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
            getEntityData().setBoolean("Initialized", true);
            return super.onSpawnWithEgg(data);
        }

        @Override
        public void playLivingSound() {
            ++sounds;
            soundSawInitialized = getEntityData().getBoolean("Initialized");
            soundSawName = hasCustomNameTag();
        }
    }

    public static class BrokenEntity extends EntityCow {

        public BrokenEntity(World world) {
            super(world);
            throw new IllegalStateException("intentional registered constructor failure");
        }
    }
}
