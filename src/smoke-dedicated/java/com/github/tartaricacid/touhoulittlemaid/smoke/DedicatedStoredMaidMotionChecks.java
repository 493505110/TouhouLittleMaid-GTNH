package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.item.EntityItem;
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
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAndItemTransformEvent;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarIngredient;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.github.tartaricacid.touhoulittlemaid.item.ItemCamera;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;
import com.github.tartaricacid.touhoulittlemaid.item.ItemSmartSlab;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Real item transformations with join-time observations, before any physics tick can alter the result. */
public final class DedicatedStoredMaidMotionChecks {

    private static final int X = 896;
    private static final int Y = 100;
    private static final int Z = 656;
    private static final String[] ALL = { "camera", "backup", "photo", "slab", "legacy", "film", "altar" };
    private static final State STORED = new State(0.125D, -0.25D, 0.375D, 7.5F);
    private static final State EVENT = new State(-0.375D, 0.5D, -0.625D, 3.25F);
    private static final State ZERO = new State(0, 0, 0, 0);

    private final String selection;
    private final String[] cases;
    private final List<Entity> fixtures = new ArrayList<>();
    private WorldServer world;
    private EntityPlayerMP player;
    private EmbeddedChannel channel;
    private int index;
    private boolean started;
    private boolean closed;
    private boolean awaitingSlab;
    private long slabReady;
    private ItemStack slab;
    private UUID slabId;
    private UUID itemSourceId;
    private NBTTagCompound itemEventData;
    private ItemStack transformSource;
    private int transformEvents;
    private UUID expectedJoinId;
    private boolean observeJoin;
    private boolean rewriteRestoreData;
    private EntityMaid joined;
    private State joinState;
    private boolean joinBeforeWorldInsertion;
    private EntityMaid cameraSource;
    private EntityItem photoDrop;
    private boolean cancelPhotoDrop;
    private int assertions;

    public DedicatedStoredMaidMotionChecks(String selection) {
        this.selection = selection;
        this.cases = "all".equals(selection) ? ALL : new String[] { selection };
        for (String value : this.cases) {
            boolean known = "slab-release".equals(value);
            for (String candidate : ALL) known |= candidate.equals(value);
            require(known, "known stored-motion scenario: " + value);
        }
    }

    /** Called from the server END tick; slab capture waits the actual twenty world ticks before release. */
    public boolean step(WorldServer world) {
        if (this.closed) return true;
        if (!this.started) {
            this.world = world;
            this.started = true;
            MinecraftForge.EVENT_BUS.register(this);
            this.player = createPlayer();
        }
        String current = this.cases[this.index];
        int x = X + this.index * 8;
        if (this.awaitingSlab) {
            if (world.getTotalWorldTime() < this.slabReady) return false;
            releaseSlab(x);
            this.awaitingSlab = false;
        } else {
            resetObservers();
            prepareFloor(x);
            switch (current) {
                case "camera" -> camera(x);
                case "backup" -> backup(x);
                case "photo" -> photo(x, false);
                case "slab", "slab-release" -> {
                    captureSlab(x, "slab-release".equals(current));
                    return false;
                }
                case "legacy" -> photo(x, true);
                case "film" -> film(x);
                case "altar" -> altar(x);
                default -> throw new AssertionError(current);
            }
        }
        System.out.println("DEDICATED_STORED_MAID_MOTION_CASE_PASS case=" + current + " joinImmediate=true");
        if (++this.index < this.cases.length) return false;
        if ("all".equals(this.selection)) {
            System.out.println(
                "DEDICATED_STORED_MAID_MOTION_PASS cases=7 selection=all nativeCamera=true nativeBlockUse=true"
                    + " eventBeforeLoad=true joinImmediate=true filmAltarFresh=true actualSocket=false assertions="
                    + this.assertions);
        } else {
            System.out.println(
                "DEDICATED_STORED_MAID_MOTION_PASS cases=1 selection=" + this.selection
                    + " actualSocket=false assertions="
                    + this.assertions);
        }
        close();
        return true;
    }

    @SubscribeEvent
    public void toItem(MaidAndItemTransformEvent.ToItem event) {
        if (this.itemSourceId != null && this.itemSourceId.equals(
            event.getMaid()
                .getUniqueID())) {
            this.itemEventData = (NBTTagCompound) event.getData()
                .copy();
        }
    }

    @SubscribeEvent
    public void toMaid(MaidAndItemTransformEvent.ToMaid event) {
        if (event.getItem() != this.transformSource) return;
        this.transformEvents++;
        check(this.joined == null, "transform event precedes native join");
        if (this.rewriteRestoreData) {
            check(
                !this.expectedJoinId.equals(
                    event.getMaid()
                        .getUniqueID()),
                "photo transform precedes root UUID load");
            EVENT.write(event.getData());
        }
    }

    @SubscribeEvent
    public void joining(EntityJoinWorldEvent event) {
        if (event.world != this.world) return;
        if (this.cameraSource != null && event.entity instanceof EntityItem dropped
            && dropped.getEntityItem()
                .getItem() == ModItems.PHOTO) {
            NBTTagCompound data = AbstractStoreMaidItem.getMaidData(dropped.getEntityItem());
            if (uuid(data).equals(this.cameraSource.getUniqueID())) {
                check(this.photoDrop == null, "one native photo drop per camera operation");
                this.photoDrop = dropped;
                if (this.cancelPhotoDrop) event.setCanceled(true);
                else this.fixtures.add(dropped);
            }
        }
        if (!this.observeJoin || !(event.entity instanceof EntityMaid maid)
            || this.expectedJoinId != null && !this.expectedJoinId.equals(maid.getUniqueID())) return;
        check(this.joined == null, "one maid joins per observed release");
        this.joined = maid;
        this.joinState = State.read(maid);
        this.joinBeforeWorldInsertion = !this.world.loadedEntityList.contains(maid);
        this.fixtures.add(maid);
    }

    private void camera(int x) {
        this.player.setPosition(x + 2.5D, Y, Z + 0.5D);
        EntityMaid source = source(x + 0.5D);
        check(this.world.spawnEntityInWorld(source), "camera source joins native world");
        this.cameraSource = source;
        this.itemSourceId = source.getUniqueID();
        ItemStack camera = new ItemStack(ModItems.CAMERA);
        this.player.inventory.setInventorySlotContents(0, camera);
        this.cancelPhotoDrop = true;
        this.player.rotationYaw = -90.0F;
        this.player.rotationPitch = 0.0F;
        check(this.player.interactWith(source), "owned interaction consumes the click even facing away");
        check(this.photoDrop == null && this.itemEventData == null, "direct interaction cannot bypass aim");
        this.player.rotationYaw = 90.0F;
        this.player.rotationPitch = 15.0F;
        this.world.setBlock(x + 1, Y + 1, Z, Blocks.stone);
        try {
            ModItems.CAMERA.onItemRightClick(camera, this.world, this.player);
            check(this.photoDrop == null && this.itemEventData == null, "wall blocks the camera");
        } finally {
            this.world.setBlockToAir(x + 1, Y + 1, Z);
        }
        this.player.setPosition(x + 6.5D, Y, Z + 6.5D);
        this.player.rotationYaw = 135.0F;
        this.player.rotationPitch = 4.0F;
        check(this.player.getDistanceSqToEntity(source) > 64, "diagonal target beyond eight-block sphere");
        this.world.setBlock(x + 3, Y + 1, Z + 3, Blocks.stone);
        try {
            ModItems.CAMERA.onItemRightClick(camera, this.world, this.player);
            check(this.photoDrop == null && this.itemEventData == null, "diagonal wall blocks the camera");
        } finally {
            this.world.setBlockToAir(x + 3, Y + 1, Z + 3);
        }
        check(this.player.interactWith(source), "native player interaction dispatches the camera");
        check(
            this.photoDrop != null && !this.world.loadedEntityList.contains(this.photoDrop),
            "photo drop was canceled");
        check(source.isEntityAlive() && this.world.loadedEntityList.contains(source), "canceled camera retains source");
        STORED.check(source, this, "canceled camera preserves live root state");
        check(camera.getItemDamage() == 0, "canceled camera does not damage held item");
        this.photoDrop = null;
        this.itemEventData = null;
        this.cancelPhotoDrop = false;
        this.player.setPosition(x + 2.5D, Y, Z + 0.5D);
        this.player.rotationYaw = 90.0F;
        this.player.rotationPitch = 15.0F;
        check(this.player.interactWith(source), "same native camera retries immediately after canceled drop");
        check(this.photoDrop != null && source.isDead, "successful camera emits a photo and removes source");
        check(this.itemEventData != null, "camera ToItem event observed");
        STORED.check(this.itemEventData, this, "camera event snapshot");
        STORED.check(AbstractStoreMaidItem.getMaidData(this.photoDrop.getEntityItem()), this, "camera written photo");
        check(camera.getItemDamage() == 1, "successful camera consumes one durability");
        this.cameraSource = null;
    }

    private void backup(int x) {
        EntityMaid source = source(x + 30.5D);
        NBTTagCompound data = snapshot(source);
        NBTTagCompound original = (NBTTagCompound) data.copy();
        this.itemSourceId = source.getUniqueID();
        ItemStack photo = ItemCamera.createMaidPhoto(this.world, data);
        check(photo != null && this.itemEventData != null, "backup conversion emits photo and transformation");
        STORED.check(this.itemEventData, this, "backup event snapshot");
        STORED.check(AbstractStoreMaidItem.getMaidData(photo), this, "backup written photo");
        check(original.equals(data), "backup conversion leaves source snapshot detached");
        this.player.inventory.setInventorySlotContents(0, null);
        check(ItemCamera.giveMaidPhoto(this.world, data, this.player), "backup delivery uses actual owner inventory");
        ItemStack delivered = this.player.inventory.getStackInSlot(0);
        check(delivered != null && delivered.getItem() == ModItems.PHOTO, "native inventory receives backup photo");
        STORED.check(AbstractStoreMaidItem.getMaidData(delivered), this, "delivered backup photo");
    }

    private void photo(int x, boolean legacy) {
        EntityMaid source = source(x + 30.5D);
        NBTTagCompound data = snapshot(source);
        data.setInteger("Dimension", this.world.provider.dimensionId + 10);
        if (legacy) {
            data.removeTag("Motion");
            data.removeTag("FallDistance");
        }
        ItemStack photo = new ItemStack(ModItems.PHOTO);
        AbstractStoreMaidItem.setMaidData(photo, data);
        this.transformSource = photo;
        this.expectedJoinId = source.getUniqueID();
        this.observeJoin = true;
        this.rewriteRestoreData = !legacy;
        this.player.inventory.setInventorySlotContents(0, photo);
        check(!ModItems.PHOTO.onItemUse(photo, null, this.world, x, Y - 1, Z, 1, 0.25F, 1, 0.75F), "no player");
        check(
            !ModItems.PHOTO.onItemUse(photo, this.player, this.world, x, Y - 1, Z, 3, 0.25F, 1, 0.75F),
            "side face rejected");
        check(photo.stackSize == 1 && this.transformEvents == 0, "rejected photo unchanged");
        check(use(photo, x, 0.25F, 0.75F), "native block use dispatches a manually authored stored photo");
        check(this.transformEvents == 1, "photo transform occurs exactly once before loading");
        verifyJoined(legacy ? ZERO : EVENT, x + 0.25D, Y, Z + 0.75D, 73.0F, -19.0F);
        check(
            this.joined.getUniqueID()
                .equals(source.getUniqueID()),
            "photo retains full stored identity");
        if (!legacy) STORED.check(AbstractStoreMaidItem.getMaidData(photo), this, "ToMaid edits a detached snapshot");
        check(photo.stackSize == 0, "successful photo consumed");
    }

    private void captureSlab(int x, boolean releaseOnly) {
        this.player.setPosition(x + 2.5D, Y, Z + 0.5D);
        EntityMaid source = source(x + 0.5D);
        check(this.world.spawnEntityInWorld(source), "stored slab source joins world");
        this.itemSourceId = source.getUniqueID();
        this.player.inventory.setInventorySlotContents(0, new ItemStack(ModItems.SMART_SLAB_EMPTY));
        check(this.player.interactWith(source), "native maid interaction captures with actual empty slab");
        this.slab = this.player.getHeldItem();
        check(this.slab != null && this.slab.getItem() == ModItems.SMART_SLAB_HAS_MAID, "capture replaces held slab");
        check(source.isDead, "capture removes live maid before release");
        this.slabId = source.getUniqueID();
        if (releaseOnly) {
            // An externally authored valid stored slab isolates the reader from the old writer defect.
            STORED.write(
                this.slab.getTagCompound()
                    .getCompoundTag(AbstractStoreMaidItem.MAID_INFO));
        } else {
            check(this.itemEventData != null, "slab capture ToItem event observed");
            STORED.check(this.itemEventData, this, "slab event snapshot");
            STORED.check(AbstractStoreMaidItem.getMaidData(this.slab), this, "actual captured slab data");
        }
        this.slabReady = this.world.getTotalWorldTime() + 20;
        this.awaitingSlab = true;
    }

    private void releaseSlab(int x) {
        this.transformSource = this.slab;
        this.expectedJoinId = this.slabId;
        this.observeJoin = true;
        check(this.player.getHeldItem() == this.slab, "stored slab remains held across actual cooldown ticks");
        for (String owner : new String[] { null, "", UUID.randomUUID()
            .toString() }) {
            ItemStack invalid = this.slab.copy();
            NBTTagCompound snapshot = invalid.getTagCompound()
                .getCompoundTag(AbstractStoreMaidItem.MAID_INFO);
            if (owner == null) {
                snapshot.removeTag("OwnerUUID");
            } else {
                snapshot.setString("OwnerUUID", owner);
            }
            this.player.inventory.setInventorySlotContents(0, invalid);
            check(!use(invalid, x, 0.5F, 0.5F), "reject missing, empty or foreign owner");
            check(
                this.player.getHeldItem() == invalid && this.joined == null && this.transformEvents == 0,
                "rejected slab stays held without transformation or join");
        }
        this.player.inventory.setInventorySlotContents(0, this.slab);
        check(use(this.slab, x, 0.5F, 0.5F), "native block use releases actual captured slab after cooldown");
        check(this.transformEvents == 1, "stored slab transformation precedes full load");
        verifyJoined(STORED, x + 0.5D, Y, Z + 0.5D, 0, 0);
        check(this.joined.getClass() == EntityMaid.class, "stored slab constructs a base maid");
        check(
            this.joined.getUniqueID()
                .equals(this.slabId),
            "stored slab retains root identity");
        check(
            this.player.getHeldItem()
                .getItem() == ModItems.SMART_SLAB_EMPTY,
            "release replaces slab with empty variant");
        ItemStack initial = new ItemStack(ModItems.SMART_SLAB_INIT);
        this.player.inventory.setInventorySlotContents(0, initial);
        ItemSmartSlab.setInitMaidOwner(
            initial,
            UUID.randomUUID()
                .toString());
        check(!use(initial, x, 0.5F, 0.5F) && this.player.getHeldItem() == initial, "foreign initial lock");
        ItemSmartSlab.setInitMaidOwner(initial, new UUID(0, 0).toString());
        check(
            use(initial, x, 0.5F, 0.5F) && this.player.getHeldItem()
                .getItem() == ModItems.SMART_SLAB_EMPTY,
            "nil initial owner permits summoning");
    }

    private void film(int x) {
        EntityMaid source = source(x + 30.5D);
        ItemStack film = ItemFilm.maidToFilm(source);
        NBTTagCompound data = AbstractStoreMaidItem.getMaidData(film);
        check(!data.hasKey("Motion") && !data.hasKey("FallDistance"), "death film intentionally removes root physics");
        this.observeJoin = true;
        check(ItemFilm.filmToMaid(film, this.world, x, Y, Z, this.player), "production film resurrection succeeds");
        check(this.joined != null && this.joinBeforeWorldInsertion, "film observed immediately before world insertion");
        ZERO.check(this.joinState, this, "film creates fresh root physics");
        check(
            !source.getUniqueID()
                .equals(this.joined.getUniqueID()),
            "film creates fresh root UUID");
        check(
            this.joined.posX == x && this.joined.posY == Y && this.joined.posZ == Z,
            "film integer placement retained");
    }

    private void altar(int x) {
        EntityMaid source = source(x + 30.5D);
        ItemStack photo = new ItemStack(ModItems.PHOTO);
        AbstractStoreMaidItem.setMaidData(photo, snapshot(source));
        AltarIngredient input = AltarIngredient.of(ModItems.PHOTO, 0);
        AltarRecipe recipe = AltarRecipe.ofMaid("smoke:stored_motion_root_boundary", 0, input, input);
        this.observeJoin = true;
        check(
            recipe.spawnOutput(this.world, x + 0.5D, Y, Z + 0.5D, List.of(photo)),
            "real altar output uses shared production spawn");
        check(
            this.joined != null && this.joinBeforeWorldInsertion,
            "altar observed immediately before world insertion");
        ZERO.check(this.joinState, this, "altar generic spawn still resets root physics");
        check(
            !source.getUniqueID()
                .equals(this.joined.getUniqueID()),
            "altar loads only additional data and creates fresh root UUID");
        check(
            this.player.getUniqueID()
                .toString()
                .equals(this.joined.func_152113_b()),
            "altar retains stored owner additional data");
        check(
            Float.isFinite(this.joined.rotationYaw) && this.joined.rotationYaw >= 0.0F
                && this.joined.rotationYaw <= (float) (Math.PI * 2.0D)
                && this.joined.rotationPitch == 0.0F
                && this.joined.rotationYawHead == this.joined.rotationYaw
                && this.joined.rotationYaw != source.rotationYaw
                && this.joined.rotationPitch != source.rotationPitch
                && this.joined.dimension == this.world.provider.dimensionId,
            "altar keeps random constructor yaw and zero pitch instead of stored angles");
        check(
            this.joined.posX == x + 0.5D && this.joined.posY == Y && this.joined.posZ == Z + 0.5D,
            "altar placement retained");
    }

    private void verifyJoined(State expected, double x, double y, double z, float yaw, float pitch) {
        check(
            this.joined != null && this.joinBeforeWorldInsertion,
            "release state captured before native world insertion");
        expected.check(this.joinState, this, "join-time root physics");
        check(
            this.joined.posX == x && this.joined.posY == y && this.joined.posZ == z,
            "destination wins over stored Pos");
        check(this.joined.dimension == this.world.provider.dimensionId, "destination dimension wins");
        check(
            this.joined.rotationYaw == yaw && this.joined.rotationPitch == pitch,
            "photo retains rotation / slab resets it");
        check(
            this.player.getUniqueID()
                .toString()
                .equals(this.joined.func_152113_b()),
            "stored owner retained");
        check(this.world.loadedEntityList.contains(this.joined), "real world accepts released maid");
    }

    private EntityMaid source(double x) {
        EntityMaid maid = new EntityMaid(this.world);
        maid.setMaidOwner(this.player);
        maid.setNoAi(true);
        maid.setPositionAndRotation(x, Y, Z + 0.5D, 73.0F, -19.0F);
        STORED.apply(maid);
        this.fixtures.add(maid);
        return maid;
    }

    private static NBTTagCompound snapshot(EntityMaid maid) {
        NBTTagCompound data = new NBTTagCompound();
        maid.writeToNBT(data);
        data.setString("id", EntityList.classToStringMapping.get(EntityMaid.class));
        return data;
    }

    private boolean use(ItemStack stack, int x, float hitX, float hitZ) {
        return this.player.theItemInWorldManager
            .activateBlockOrUseItem(this.player, this.world, stack, x, Y - 1, Z, 1, hitX, 1.0F, hitZ);
    }

    private EntityPlayerMP createPlayer() {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP owner = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "StoredMotion"),
            new ItemInWorldManager(this.world));
        owner.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        owner.inventory.currentItem = 0;
        owner.setPosition(X + 2.5D, Y, Z + 0.5D);
        owner.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), owner) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        this.channel = new EmbeddedChannel(owner.playerNetServerHandler.netManager);
        prepareFloor(X);
        check(this.world.spawnEntityInWorld(owner), "real world resolves the fixture owner");
        this.fixtures.add(owner);
        return owner;
    }

    private void prepareFloor(int x) {
        for (int cx = (x - 2) >> 4; cx <= (x + 2) >> 4; cx++) {
            for (int cz = (Z - 2) >> 4; cz <= (Z + 2) >> 4; cz++) {
                this.world.theChunkProviderServer.loadChunk(cx, cz);
            }
        }
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            this.world.setBlock(x + dx, Y - 1, Z + dz, Blocks.stone, 0, 2);
            for (int dy = 0; dy <= 2; dy++) this.world.setBlockToAir(x + dx, Y + dy, Z + dz);
        }
    }

    private void resetObservers() {
        this.itemSourceId = null;
        this.itemEventData = null;
        this.transformSource = null;
        this.transformEvents = 0;
        this.expectedJoinId = null;
        this.observeJoin = false;
        this.rewriteRestoreData = false;
        this.joined = null;
        this.joinState = null;
        this.joinBeforeWorldInsertion = false;
        this.cameraSource = null;
        this.photoDrop = null;
        this.cancelPhotoDrop = false;
        this.player.inventory.setInventorySlotContents(0, null);
    }

    public void close() {
        if (this.closed) return;
        this.closed = true;
        MinecraftForge.EVENT_BUS.unregister(this);
        if (this.world != null) for (Entity entity : this.fixtures) {
            this.world.removeEntity(entity);
            entity.setDead();
        }
        if (this.channel != null) this.channel.close();
    }

    private static UUID uuid(NBTTagCompound data) {
        return new UUID(data.getLong("UUIDMost"), data.getLong("UUIDLeast"));
    }

    private void check(boolean value, String message) {
        require(value, this.selection + "/" + this.cases[this.index] + ": " + message);
        this.assertions++;
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private record State(double x, double y, double z, float fall) {

        private static State read(EntityMaid maid) {
            return new State(maid.motionX, maid.motionY, maid.motionZ, maid.fallDistance);
        }

        private void apply(EntityMaid maid) {
            maid.motionX = this.x;
            maid.motionY = this.y;
            maid.motionZ = this.z;
            maid.fallDistance = this.fall;
        }

        private void write(NBTTagCompound data) {
            NBTTagList motion = new NBTTagList();
            motion.appendTag(new NBTTagDouble(this.x));
            motion.appendTag(new NBTTagDouble(this.y));
            motion.appendTag(new NBTTagDouble(this.z));
            data.setTag("Motion", motion);
            data.setFloat("FallDistance", this.fall);
        }

        private void check(NBTTagCompound data, DedicatedStoredMaidMotionChecks checks, String label) {
            checks.check(data.hasKey("Motion", 9), label + " retains Motion list");
            NBTTagList values = data.getTagList("Motion", 6);
            checks.check(values.tagCount() == 3, label + " retains three motion components");
            check(
                new State(
                    values.func_150309_d(0),
                    values.func_150309_d(1),
                    values.func_150309_d(2),
                    data.getFloat("FallDistance")),
                checks,
                label);
        }

        private void check(EntityMaid maid, DedicatedStoredMaidMotionChecks checks, String label) {
            check(read(maid), checks, label);
        }

        private void check(State actual, DedicatedStoredMaidMotionChecks checks, String label) {
            checks.check(equals(actual), label + " expected=" + this + " actual=" + actual);
        }
    }
}
