package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.passive.EntityCow;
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
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.tileentity.TileEntityMobSpawner;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.player.EntityInteractEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.DedicatedSpawnEggPositionProbe;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Representative release-JAR spawn egg wiring through native players, dispensers and spawner tiles. */
public final class DedicatedSpawnEggChecks {

    private static final int X = 704;
    private static final int Y = 100;
    private static final int Z = 592;
    private final List<Entity> fixtures = new ArrayList<>();
    private WorldServer world;
    private EntityPlayerMP player;
    private EntityFairy offspringParent;
    private EntityFairy offspring;
    private EmbeddedChannel playerChannel;
    private String offspringJoinName;
    private boolean interacting;
    private boolean cancelOffspringJoin;
    private boolean cancelOffspringInteraction;
    private int offspringJoins;

    public void check(WorldServer world) {
        this.world = world;
        MinecraftServer server = MinecraftServer.getServer();
        for (int chunkX = 42; chunkX <= 46; chunkX++) for (int chunkZ = 35; chunkZ <= 39; chunkZ++) {
            world.theChunkProviderServer.loadChunk(chunkX, chunkZ);
        }
        this.player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "ReleaseEggs"),
            new ItemInWorldManager(world));
        this.player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        NetworkManager networkManager = new NetworkManager(false);
        this.player.playerNetServerHandler = new NetHandlerPlayServer(server, networkManager, this.player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        this.playerChannel = new EmbeddedChannel(networkManager);
        require(
            !server.getConfigurationManager()
                .func_152596_g(this.player.getGameProfile()),
            "release spawn egg fixture is a non-operator player");
        this.player.setPosition(X - 2.5D, Y, Z + 0.5D);
        require(world.spawnEntityInWorld(this.player), "spawn native release egg player");
        MinecraftForge.EVENT_BUS.register(this);
        try {
            for (Item egg : new Item[] { ModItems.MAID_SPAWN_EGG, ModItems.FAIRY_SPAWN_EGG }) {
                ground(egg);
                groundSlab(egg);
                groundBoat(egg);
                dispenser(egg);
                liquid(egg);
                spawner(egg);
                entityData(egg);
            }
            for (boolean creative : new boolean[] { false, true }) {
                offspring(creative, false, false);
                offspring(creative, true, false);
                offspring(creative, false, true);
            }
            System.out.println(
                "DEDICATED_FAIRY_OFFSPRING_PASS cases=6 nativePlayer=true joinNameBeforeExplicit=true"
                    + " canceledJoinConsumes=true outerCancelPreserves=true creative=true lastEgg=true nbt=true actualSocket=false");
            System.out.println(
                "DEDICATED_SPAWN_EGG_WIRING_PASS eggs=maid/fairy namedGround=true nativeDispenser=true"
                    + " sourceLiquid=true liquidCreative=true nonOpSpawner=true spawnerNbt=true spawnData=true"
                    + " spawnPotentials=true registryInstantiation=true slabOffset=true boatOffset=true"
                    + " nonzeroYOffset=true actualSocket=false");
            System.out.println("DEDICATED_SPAWN_EGG_Y_OFFSET_PASS nativeBoat=true floor=true lowerSlab=true");
            System.out.println(
                "DEDICATED_ENTITY_TAG_WIRING_PASS eggs=maid/fairy nativeUse=true redirectedType=true"
                    + " namePriority=true health=true forgeData=true sourceNbt=true reload=true actualSocket=false");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(this);
            for (Entity fixture : this.fixtures) fixture.setDead();
            this.player.setDead();
            if (this.playerChannel != null) {
                this.playerChannel.finish();
                Object message;
                while ((message = this.playerChannel.readOutbound()) != null) {
                    io.netty.util.ReferenceCountUtil.release(message);
                }
                this.playerChannel.close();
                this.playerChannel = null;
            }
        }
    }

    @SubscribeEvent
    public void offspringJoin(EntityJoinWorldEvent event) {
        if (!this.interacting || event.world != this.world || !(event.entity instanceof EntityFairy fairy)) return;
        this.offspringJoins++;
        this.offspring = fairy;
        this.offspringJoinName = fairy.getCustomNameTag();
        this.fixtures.add(fairy);
        if (this.cancelOffspringJoin) event.setCanceled(true);
    }

    @SubscribeEvent
    public void offspringInteraction(EntityInteractEvent event) {
        if (this.interacting && this.cancelOffspringInteraction
            && event.entityPlayer == this.player
            && event.target == this.offspringParent) event.setCanceled(true);
    }

    private void offspring(boolean creative, boolean cancelJoin, boolean cancelInteraction) {
        prepare();
        this.player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        this.offspringParent = new EntityFairy(this.world);
        this.offspringParent.setPosition(X + 0.375D, Y + 0.125D, Z + 0.625D);
        this.offspringParent.setCustomNameTag("release-parent");
        this.fixtures.add(this.offspringParent);
        require(this.world.spawnEntityInWorld(this.offspringParent), "release offspring parent joins the actual world");
        ItemStack stack = named(ModItems.FAIRY_SPAWN_EGG, "offspring");
        stack.stackSize = 1;
        stack.getTagCompound()
            .setString("ReleaseOrigin", "native-offspring");
        ItemStack original = stack.copy();
        this.player.inventory.setInventorySlotContents(0, stack);
        this.offspring = null;
        this.offspringJoinName = null;
        this.offspringJoins = 0;
        this.cancelOffspringJoin = cancelJoin;
        this.cancelOffspringInteraction = cancelInteraction;
        this.interacting = true;
        boolean handled;
        try {
            handled = this.player.interactWith(this.offspringParent);
        } finally {
            this.interacting = false;
            this.cancelOffspringJoin = this.cancelOffspringInteraction = false;
        }
        require(handled == !cancelInteraction, "release offspring return follows the outer interaction cancellation");
        require(
            stack.stackSize == (creative || cancelInteraction ? 1 : 0)
                && ItemStack.areItemStackTagsEqual(original, stack),
            "release offspring consumes the survival last egg after join cancellation and preserves source NBT");
        require(
            (creative || cancelInteraction) ? this.player.getHeldItem() == stack : this.player.getHeldItem() == null,
            "release native player preserves creative eggs and clears the consumed survival slot");
        require(
            this.offspringJoins == (cancelInteraction ? 0 : 1),
            "release offspring attempts exactly the expected join");
        require(
            "release-parent".equals(this.offspringParent.getCustomNameTag()),
            "release offspring preserves parent name");
        if (cancelInteraction) {
            require(this.offspring == null, "release outer cancellation never creates an offspring candidate");
            return;
        }
        require(
            this.offspring != null && this.offspring.isBabyFairy()
                && !original.getDisplayName()
                    .equals(this.offspringJoinName)
                && original.getDisplayName()
                    .equals(this.offspring.getCustomNameTag()),
            "release join observes initialization before the explicit egg name is applied to the baby");
        require(
            this.world.loadedEntityList.contains(this.offspring) == !cancelJoin
                && (this.world.getEntityByID(this.offspring.getEntityId()) == this.offspring) == !cancelJoin,
            "release join cancellation excludes the candidate from both actual world indexes");
        NBTTagCompound saved = new NBTTagCompound();
        require(this.offspring.writeToNBTOptional(saved), "release offspring candidate writes native NBT");
        Entity restored = EntityList.createEntityFromNBT(saved, this.world);
        require(
            restored instanceof EntityFairy fairy && fairy.isBabyFairy()
                && original.getDisplayName()
                    .equals(fairy.getCustomNameTag()),
            "release offspring retains baby state and explicit name through NBT reload");
    }

    private void prepare() {
        for (Entity fixture : this.fixtures) fixture.setDead();
        this.fixtures.clear();
        this.player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        this.player.setPosition(X - 2.5D, Y, Z + 0.5D);
        this.player.rotationYaw = this.player.prevRotationYaw = 0.0F;
        this.player.rotationPitch = this.player.prevRotationPitch = 0.0F;
        this.player.inventory.currentItem = 0;
        this.player.inventory.setInventorySlotContents(0, null);
        for (int x = X - 3; x <= X + 5; x++) for (int z = Z - 3; z <= Z + 3; z++) {
            this.world.setBlock(x, Y - 1, z, Blocks.stone, 0, 2);
            for (int y = Y; y <= Y + 5; y++) this.world.setBlock(x, y, z, Blocks.air, 0, 2);
        }
    }

    private ItemStack named(Item egg, String suffix) {
        ItemStack stack = new ItemStack(egg, 2);
        stack.setStackDisplayName("release-" + (egg == ModItems.MAID_SPAWN_EGG ? "maid-" : "fairy-") + suffix);
        return stack;
    }

    private void ground(Item egg) {
        prepare();
        ItemStack stack = named(egg, "ground");
        this.player.inventory.setInventorySlotContents(0, stack);
        require(
            this.player.theItemInWorldManager
                .activateBlockOrUseItem(this.player, this.world, stack, X, Y - 1, Z, 1, 0.5F, 1.0F, 0.5F),
            "release ground egg uses native ItemInWorldManager");
        EntityLiving spawned = onlyEggEntity(egg);
        require(
            stack.getDisplayName()
                .equals(spawned.getCustomNameTag()),
            "release ground egg applies explicit custom name");
        require(stack.stackSize == 1, "release ground egg consumes one in survival");
    }

    private void groundSlab(Item egg) {
        prepare();
        this.world.setBlock(X, Y, Z, Blocks.stone_slab, 0, 2);
        ItemStack stack = named(egg, "ground-slab");
        this.player.inventory.setInventorySlotContents(0, stack);
        require(
            this.player.theItemInWorldManager
                .activateBlockOrUseItem(this.player, this.world, stack, X, Y, Z, 1, 0.25F, 0.5F, 0.75F),
            "release native ground use handles a lower slab");
        EntityLiving spawned = onlyEggEntity(egg);
        double expectedFeet = Y + 0.5D;
        require(
            Math.abs(spawned.posX - (X + 0.5D)) < 1.0E-6D
                // EntityType#create computes the offset before finalizeSpawn;
                // the fairy resize must preserve that exact feet position.
                && Math.abs(spawned.boundingBox.minY - expectedFeet) < 1.0E-6D
                && Math.abs(spawned.posZ - (Z + 0.5D)) < 1.0E-6D,
            "release ground offset descends onto the actual slab surface egg=" + egg
                + " posY="
                + spawned.posY
                + " minY="
                + spawned.boundingBox.minY
                + " height="
                + spawned.height
                + " baby="
                + (spawned instanceof EntityFairy fairy && fairy.isBabyFairy()));
        require(stack.stackSize == 1, "release slab placement consumes one egg");
    }

    private void groundBoat(Item egg) {
        prepare();
        EntityBoat boat = new EntityBoat(this.world);
        boat.setPosition(X + 0.5D, Y + boat.yOffset, Z + 0.5D);
        Entity collisionBoat;
        if (this.world.spawnEntityInWorld(boat)) {
            collisionBoat = boat;
        } else {
            // GTNH enables Et Futurum's replaceOldBoats option. Its join hook
            // rejects the legacy EntityBoat and may already spawn its replacement.
            // Retain every replacement as a fixture so its solid box cannot leak
            // into the next egg's slab scenario.
            boat.setDead();
            collisionBoat = null;
            for (Entity existing : this.world.getEntitiesWithinAABBExcludingEntity(
                this.player,
                AxisAlignedBB.getBoundingBox(X - 2, Y - 1, Z - 2, X + 3, Y + 3, Z + 3))) {
                if (!existing.isDead && existing.getClass()
                    .getName()
                    .equals("ganymedes01.etfuturum.entities.EntityNewBoat")) {
                    this.fixtures.add(existing);
                    collisionBoat = existing;
                }
            }
            if (collisionBoat == null) collisionBoat = replacementBoat();
        }
        require(collisionBoat != null, "release boat exposes a real solid collision surface");
        this.fixtures.add(collisionBoat);
        double top = collisionBoat.boundingBox.maxY;
        ItemStack stack = named(egg, "ground-boat");
        this.player.inventory.setInventorySlotContents(0, stack);
        require(
            this.player.theItemInWorldManager
                .activateBlockOrUseItem(this.player, this.world, stack, X, Y - 1, Z, 1, 0.5F, 1.0F, 0.5F),
            "release native ground use handles a boat above the clicked block");
        EntityLiving spawned = onlyEggEntity(egg);
        require(
            Math.abs(spawned.posY - spawned.yOffset - top) < 1.0E-6D,
            "release egg feet rise onto the native boat collision surface");
        require(stack.stackSize == 1, "release boat placement consumes one egg");
    }

    private Entity replacementBoat() {
        try {
            Class<?> type = Class.forName("ganymedes01.etfuturum.entities.EntityNewBoat");
            Entity boat = (Entity) type
                .getConstructor(net.minecraft.world.World.class, double.class, double.class, double.class)
                .newInstance(this.world, X + 0.5D, Y + 0.4D, Z + 0.5D);
            require(this.world.spawnEntityInWorld(boat), "release Et Futurum boat exposes a real collision surface");
            return boat;
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("release boat exposes a real solid collision surface", exception);
        }
    }

    private void dispenser(Item egg) {
        prepare();
        this.world.setBlock(X, Y, Z, Blocks.dispenser, 5, 2);
        this.world.setBlockMetadataWithNotify(X, Y, Z, 5, 2);
        TileEntityDispenser tile = (TileEntityDispenser) this.world.getTileEntity(X, Y, Z);
        require(tile != null, "release native dispenser tile exists");
        ItemStack stack = named(egg, "dispenser");
        tile.setInventorySlotContents(0, stack);
        this.world.setBlock(X, Y, Z - 1, Blocks.redstone_block, 0, 3);
        require((this.world.getBlockMetadata(X, Y, Z) & 8) != 0, "native redstone edge schedules release dispenser");
        this.world.tickUpdates(true);
        EntityLiving spawned = onlyEggEntity(egg);
        require(
            stack.getDisplayName()
                .equals(spawned.getCustomNameTag()),
            "release registered dispenser behavior applies egg name");
        require(
            tile.getStackInSlot(0) != null && tile.getStackInSlot(0).stackSize == 1,
            "release native dispenser consumes one egg");
        tile.setInventorySlotContents(0, null);
    }

    private void liquid(Item egg) {
        prepare();
        this.world.setBlock(X, Y, Z, Blocks.water, 0, 2);
        this.player.setPosition(X + 0.5D, Y + 2.0D, Z + 0.5D);
        this.player.rotationPitch = this.player.prevRotationPitch = 90.0F;
        ItemStack stack = named(egg, "liquid");
        this.player.inventory.setInventorySlotContents(0, stack);
        require(
            this.player.theItemInWorldManager.tryUseItem(this.player, this.world, stack),
            "release native liquid right-click changes survival egg stack");
        EntityLiving spawned = onlyEggEntity(egg);
        require(
            stack.getDisplayName()
                .equals(spawned.getCustomNameTag()),
            "release liquid egg applies name after initialization");
        require(stack.stackSize == 1, "release source liquid consumes one survival egg");
        require(
            Math.abs(spawned.posX - (X + 0.5D)) < 1.0E-6D && Math.abs(spawned.posY - Y) < 1.0E-6D
                && Math.abs(spawned.posZ - (Z + 0.5D)) < 1.0E-6D,
            "release liquid spawn uses the source cell center without ground offset");
        spawned.setDead();
        this.player.theItemInWorldManager.setGameType(WorldSettings.GameType.CREATIVE);
        ItemStack creative = named(egg, "liquid-creative");
        this.player.inventory.setInventorySlotContents(0, creative);
        this.player.theItemInWorldManager.tryUseItem(this.player, this.world, creative);
        require(creative.stackSize == 2, "release creative liquid use preserves eggs");
        require(
            creative.getDisplayName()
                .equals(onlyEggEntity(egg).getCustomNameTag()),
            "release creative liquid use actually spawns the named entity");
    }

    private void spawner(Item egg) {
        prepare();
        this.world.setBlock(X, Y, Z, Blocks.mob_spawner, 0, 2);
        TileEntityMobSpawner tile = (TileEntityMobSpawner) this.world.getTileEntity(X, Y, Z);
        require(tile != null, "release native spawner tile exists");
        NBTTagCompound seed = new NBTTagCompound();
        tile.writeToNBT(seed);
        seed.setString("EntityId", "Pig");
        NBTTagCompound spawnData = new NBTTagCompound();
        spawnData.setString("CustomName", "preserved-release-spawner");
        spawnData.setFloat("Health", 7.0F);
        spawnData.setFloat("HealF", 7.0F);
        seed.setTag("SpawnData", spawnData);
        NBTTagCompound potential = new NBTTagCompound();
        potential.setString("Type", "Cow");
        potential.setInteger("Weight", 3);
        potential.setTag("Properties", new NBTTagCompound());
        NBTTagList potentials = new NBTTagList();
        potentials.appendTag(potential);
        seed.setTag("SpawnPotentials", potentials);
        tile.readFromNBT(seed);
        ItemStack stack = named(egg, "spawner");
        this.player.inventory.setInventorySlotContents(0, stack);
        require(
            this.player.theItemInWorldManager
                .activateBlockOrUseItem(this.player, this.world, stack, X, Y, Z, 1, 0.5F, 1.0F, 0.5F),
            "release non-operator native item use handles the spawner");
        require(stack.stackSize == 1, "release survival spawner edit consumes one egg");
        require(eggEntities().isEmpty(), "release spawner edit does not create an adjacent entity");
        String registered = (String) EntityList.classToStringMapping.get(type(egg));
        require(registered != null && !registered.isEmpty(), "release entity has an actual legacy registration name");
        require(
            registered.equals(
                tile.func_145881_a()
                    .getEntityNameToSpawn()),
            "release spawner current type changes despite prior SpawnData");
        NBTTagCompound saved = new NBTTagCompound();
        tile.writeToNBT(saved);
        require(
            registered.equals(saved.getString("EntityId")),
            "release spawner serializes the legacy entity registration");
        require(
            spawnData.equals(saved.getCompoundTag("SpawnData")),
            "release spawner retains unrelated existing spawn data");
        require(
            potentials.equals(saved.getTagList("SpawnPotentials", 10)),
            "release spawner retains its weighted future spawn candidates");
        tile.readFromNBT(saved);
        require(
            registered.equals(
                tile.func_145881_a()
                    .getEntityNameToSpawn()),
            "release spawner NBT reload retains changed current type");
        Entity spawned = EntityList.createEntityByName(
            tile.func_145881_a()
                .getEntityNameToSpawn(),
            this.world);
        require(
            spawned != null && spawned.getClass() == type(egg),
            "release saved spawner name resolves to the actual registered entity");
        spawned.setPosition(X + 2.5D, Y, Z + 0.5D);
        this.fixtures.add(spawned);
        tile.func_145881_a()
            .func_98265_a(spawned);
        require(
            this.world.getEntityByID(spawned.getEntityId()) == spawned,
            "native spawner creation joins the registered entity to the dedicated world");
        require(
            "preserved-release-spawner".equals(((EntityLiving) spawned).getCustomNameTag()),
            "native spawner creation applies preserved spawn data");
        require(
            Math.abs(((EntityLiving) spawned).getHealth() - 7.0F) < 0.001F,
            "native spawner creation applies preserved health");
    }

    private void entityData(Item egg) {
        prepare();
        DedicatedSpawnEggPositionProbe.check(this.world, X, Y, Z);
        prepare();
        ItemStack stack = named(egg, "entity-data");
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("id", "Cow");
        tag.setString("CustomName", "release-entity-data");
        tag.setFloat("Health", 7.0F);
        NBTTagCompound forgeData = new NBTTagCompound();
        forgeData.setString("ReleaseOrigin", "native-egg-use");
        tag.setTag("ForgeData", forgeData);
        NBTTagCompound root = stack.getTagCompound();
        root.setTag("EntityTag", tag);
        stack.setTagCompound(root);
        ItemStack expected = stack.copy();
        this.player.inventory.setInventorySlotContents(0, stack);
        require(
            this.player.theItemInWorldManager
                .activateBlockOrUseItem(this.player, this.world, stack, X, Y - 1, Z, 1, 0.5F, 1.0F, 0.5F),
            "release EntityTag uses the native player block entry");
        List<EntityCow> cows = new ArrayList<>();
        for (EntityCow cow : this.world.getEntitiesWithinAABB(
            EntityCow.class,
            AxisAlignedBB.getBoundingBox(X - 4, Y - 2, Z - 4, X + 7, Y + 8, Z + 4))) {
            if (!cow.isDead) cows.add(cow);
        }
        this.fixtures.addAll(cows);
        require(cows.size() == 1 && eggEntities().isEmpty(), "release EntityTag redirects both eggs to a native cow");
        EntityCow cow = cows.get(0);
        require("release-entity-data".equals(cow.getCustomNameTag()), "release EntityTag name overrides the egg name");
        require(Math.abs(cow.getHealth() - 7.0F) < 0.001F, "release EntityTag Health overrides the native snapshot");
        require(
            "native-egg-use".equals(
                cow.getEntityData()
                    .getString("ReleaseOrigin")),
            "release EntityTag imports the native nested ForgeData");
        require(
            stack.stackSize == 1 && ItemStack.areItemStackTagsEqual(expected, stack),
            "release EntityTag use consumes one and preserves the source NBT");
        NBTTagCompound saved = new NBTTagCompound();
        require(cow.writeToNBTOptional(saved), "release configured cow writes native entity NBT");
        Entity reloaded = EntityList.createEntityFromNBT(saved, this.world);
        require(
            reloaded instanceof EntityCow restored && "release-entity-data".equals(restored.getCustomNameTag())
                && Math.abs(restored.getHealth() - 7.0F) < 0.001F
                && "native-egg-use".equals(
                    restored.getEntityData()
                        .getString("ReleaseOrigin")),
            "release configured entity survives native NBT reload");
    }

    private Class<? extends EntityLiving> type(Item egg) {
        return egg == ModItems.MAID_SPAWN_EGG ? EntityMaid.class : EntityFairy.class;
    }

    private List<EntityLiving> eggEntities() {
        List<EntityLiving> result = new ArrayList<>();
        for (EntityLiving living : this.world.getEntitiesWithinAABB(
            EntityLiving.class,
            AxisAlignedBB.getBoundingBox(X - 4, Y - 2, Z - 4, X + 7, Y + 8, Z + 4))) {
            if (!living.isDead && (living instanceof EntityMaid || living instanceof EntityFairy)) result.add(living);
        }
        return result;
    }

    private EntityLiving onlyEggEntity(Item egg) {
        List<EntityLiving> entities = eggEntities();
        this.fixtures.addAll(entities);
        require(entities.size() == 1, "exactly one release entity is created by the native egg entry");
        EntityLiving spawned = entities.get(0);
        require(spawned.getClass() == type(egg), "release egg creates its actual registered entity type");
        return spawned;
    }

    private static void require(boolean condition, String message) {
        DedicatedAcceptanceSmoke.require(condition, message);
    }
}
