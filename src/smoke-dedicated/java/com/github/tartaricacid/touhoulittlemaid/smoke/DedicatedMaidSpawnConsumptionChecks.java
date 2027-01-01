package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.UUID;

import net.minecraft.entity.EntityList;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.Achievement;
import net.minecraft.stats.StatBase;
import net.minecraft.stats.StatList;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.capability.MaidNumCapability;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityShrine;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** MIT. Checks upstream stored-maid consumption after Forge rejects entity insertion. */
public final class DedicatedMaidSpawnConsumptionChecks {

    private static final int Y = 100;
    private static final int Z = 620;

    private WorldServer world;
    private EntityPlayerMP player;
    private boolean cancelNextMaidJoin;
    private boolean observeNextMaidJoin;
    private UUID expectedMaidId;
    private EntityMaid canceledMaid;
    private EntityMaid observedMaid;
    private boolean collisionDuringObservedJoin;
    private float healthDuringJoin;
    private int acquisitionsDuringJoin;

    public int check(WorldServer world, EntityPlayerMP player) {
        this.world = world;
        this.player = player;
        int previousGameType = player.theItemInWorldManager.getGameType()
            .getID();
        float previousHealth = player.getHealth();
        int previousMaidCount = MaidNumCapability.get(player);
        int previousMaidLimit = GeneralConfig.ownerMaxMaidNum;
        int previousCurrentItem = player.inventory.currentItem;
        ItemStack previousSlotZero = player.inventory.getStackInSlot(0);
        MinecraftForge.EVENT_BUS.register(this);
        int checks = 0;
        try {
            player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
            player.inventory.currentItem = 0;
            player.inventory.setInventorySlotContents(0, null);

            checks += shrineLowHealth();
            checks += shrineCanceledJoin();
            checks += shrineMalformedFilm();
            checks += photoCanceledJoin();
            checks += storedSlabCanceledJoin();
            checks += initSlabCanceledJoin();
            checks += photoSuccessfulJoin();
            checks += photoJoinOverlappingBlock();
            checks += invalidStoredEntityIds();
            checks += DedicatedShrineInsertionChecks.check(world, player);
            checks += DedicatedPhotoSubtypeChecks.check(world, player);
            System.out.println(
                "DEDICATED_MAID_SPAWN_CONSUMPTION_PASS scenarios=9 nativeServer=true "
                    + "shrineLowHealth=true shrineCanceled=true shrineMalformed=true photo=true storedSlab=true "
                    + "initSlab=true successfulPhoto=true photoOverlap=true invalidEntityIds=true legacyFilm=true "
                    + "filmNewIdentity=true filmIntegerPosition=true");
            return checks;
        } finally {
            this.cancelNextMaidJoin = false;
            this.observeNextMaidJoin = false;
            this.expectedMaidId = null;
            this.canceledMaid = null;
            this.observedMaid = null;
            MinecraftForge.EVENT_BUS.unregister(this);
            player.theItemInWorldManager.setGameType(WorldSettings.GameType.getByID(previousGameType));
            player.setHealth(previousHealth);
            player.inventory.setInventorySlotContents(0, previousSlotZero);
            player.inventory.currentItem = previousCurrentItem;
            GeneralConfig.ownerMaxMaidNum = previousMaidLimit;
            MaidNumCapability.set(player, previousMaidCount);
        }
    }

    @SubscribeEvent
    public void joining(EntityJoinWorldEvent event) {
        if ((!this.cancelNextMaidJoin && !this.observeNextMaidJoin) || event.world != this.world
            || !(event.entity instanceof EntityMaid maid)) {
            return;
        }
        if (this.expectedMaidId != null && !this.expectedMaidId.equals(maid.getUniqueID())) {
            return;
        }
        if (this.observeNextMaidJoin) {
            require(this.observedMaid == null, "only one maid join is observed per operation");
            this.observedMaid = maid;
            this.collisionDuringObservedJoin = !this.world.getCollidingBoundingBoxes(maid, maid.boundingBox)
                .isEmpty();
            return;
        }
        require(this.canceledMaid == null, "only one maid join is canceled per operation");
        this.canceledMaid = maid;
        this.healthDuringJoin = this.player.getHealth();
        this.acquisitionsDuringJoin = MaidNumCapability.get(this.player);
        event.setCanceled(true);
    }

    private int shrineLowHealth() {
        int x = 640;
        prepareFloor(x);
        require(this.world.setBlock(x, Y, Z, ModBlocks.SHRINE, 0, 2), "place shrine for low-health gate");
        TileEntityShrine shrine = shrine(x);
        shrine.insertStorageItem(film(x));
        this.player.setPosition(x + 1.5D, Y, Z + 0.5D);
        this.player.setHealth(1.0F);
        Achievement achievement = shrineAchievement();
        require(
            !this.player.func_147099_x()
                .hasAchievementUnlocked(achievement),
            "fresh player lacks shrine achievement");
        require(activateShrine(x), "low-health shrine interaction is handled");
        require(this.player.getHealth() == 1.0F, "low-health gate preserves player health");
        require(shrine.getStorageItem() != null, "low-health gate preserves stored film");
        require(
            !this.player.func_147099_x()
                .hasAchievementUnlocked(achievement),
            "low-health gate does not award achievement");
        require(this.canceledMaid == null, "low-health gate does not attempt a maid join");
        return 5;
    }

    private int shrineCanceledJoin() {
        int x = 644;
        prepareFloor(x);
        require(this.world.setBlock(x, Y, Z, ModBlocks.SHRINE, 0, 2), "place shrine for canceled-join case");
        TileEntityShrine shrine = shrine(x);
        ItemStack film = film(x);
        UUID maidId = storedMaidId(film);
        shrine.insertStorageItem(film);
        this.player.setPosition(x + 1.5D, Y, Z + 0.5D);
        this.player.inventory.setInventorySlotContents(0, null);
        this.player.setHealth(20.0F);
        this.expectedMaidId = null;
        this.cancelNextMaidJoin = true;
        require(activateShrine(x), "eligible shrine interaction is handled after join cancellation");
        this.cancelNextMaidJoin = false;
        requireCanceledMaid(null, "shrine");
        require(!maidId.equals(this.canceledMaid.getUniqueID()), "shrine resurrection creates a new maid UUID");
        require(
            this.canceledMaid.posX == x && this.canceledMaid.posY == Y + 1 && this.canceledMaid.posZ == Z,
            "shrine resurrection uses the supplied integer block coordinates");
        require(this.healthDuringJoin == 0.25F, "shrine charges health before the attempted join");
        require(this.player.getHealth() == 0.25F, "canceled shrine join still charges survival health");
        require(shrine.isEmpty(), "canceled shrine join still consumes the stored film");
        require(film.stackSize == 0, "canceled shrine join consumes the film stack");
        require(
            this.player.func_147099_x()
                .hasAchievementUnlocked(shrineAchievement()),
            "canceled shrine join still awards the shrine achievement");
        return 8;
    }

    private int shrineMalformedFilm() {
        int x = 648;
        prepareFloor(x);
        require(this.world.setBlock(x, Y, Z, ModBlocks.SHRINE, 0, 2), "place shrine for malformed-film case");
        TileEntityShrine shrine = shrine(x);
        ItemStack blankFilm = new ItemStack(ModItems.FILM);
        shrine.insertStorageItem(blankFilm);
        this.player.setPosition(x + 1.5D, Y, Z + 0.5D);
        this.player.inventory.setInventorySlotContents(0, null);
        this.player.setHealth(20.0F);
        this.canceledMaid = null;
        require(activateShrine(x), "occupied shrine handles malformed film as upstream does");
        require(this.player.getHealth() == 0.25F, "occupied malformed-film shrine still charges health");
        require(!shrine.isEmpty(), "malformed film remains stored because filmToMaid cannot consume it");
        require(shrine.getStorageItem() == blankFilm && blankFilm.stackSize == 1, "malformed film stack is preserved");
        require(this.canceledMaid == null, "malformed film does not attempt to join a maid");
        return 4;
    }

    private int photoCanceledJoin() {
        int x = 652;
        prepareFloor(x);
        ItemStack photo = storedItem(ModItems.PHOTO, x);
        UUID maidId = storedMaidId(photo);
        this.player.setPosition(x + 2.5D, Y, Z + 0.5D);
        this.player.inventory.setInventorySlotContents(0, photo);
        prepareCancellation(maidId);
        require(activateItem(photo, x), "photo use succeeds after the maid join is canceled");
        this.cancelNextMaidJoin = false;
        requireCanceledMaid(maidId, "photo");
        require(photo.stackSize == 0, "canceled photo join still consumes the photo");
        require(
            this.player.getHeldItem() == null || this.player.getHeldItem().stackSize == 0,
            "native item use clears the consumed photo");
        return 4;
    }

    private int storedSlabCanceledJoin() {
        int x = 656;
        prepareFloor(x);
        ItemStack slab = storedItem(ModItems.SMART_SLAB_HAS_MAID, x);
        UUID maidId = storedMaidId(slab);
        this.player.setPosition(x + 2.5D, Y, Z + 0.5D);
        this.player.inventory.setInventorySlotContents(0, slab);
        prepareCancellation(maidId);
        require(activateItem(slab, x), "stored-slab use succeeds after the maid join is canceled");
        this.cancelNextMaidJoin = false;
        requireCanceledMaid(maidId, "stored smart slab");
        require(
            this.player.getHeldItem() != null && this.player.getHeldItem()
                .getItem() == ModItems.SMART_SLAB_EMPTY,
            "canceled stored-slab join still replaces the slab");
        return 4;
    }

    private int initSlabCanceledJoin() {
        int x = 660;
        prepareFloor(x);
        int oldLimit = GeneralConfig.ownerMaxMaidNum;
        int oldCount = MaidNumCapability.get(this.player);
        try {
            GeneralConfig.ownerMaxMaidNum = Math.max(1, oldLimit);
            MaidNumCapability.set(this.player, 0);
            ItemStack slab = new ItemStack(ModItems.SMART_SLAB_INIT);
            this.player.setPosition(x + 2.5D, Y, Z + 0.5D);
            this.player.inventory.setInventorySlotContents(0, slab);
            this.expectedMaidId = null;
            this.canceledMaid = null;
            this.cancelNextMaidJoin = true;
            require(activateItem(slab, x), "init-slab use succeeds after the maid join is canceled");
            this.cancelNextMaidJoin = false;
            requireCanceledMaid(null, "initial smart slab");
            require(this.acquisitionsDuringJoin == 1, "acquisition count is incremented before the join attempt");
            require(MaidNumCapability.get(this.player) == 1, "canceled init-slab join still records acquisition");
            require(
                this.player.getHeldItem() != null && this.player.getHeldItem()
                    .getItem() == ModItems.SMART_SLAB_EMPTY,
                "canceled init-slab join still replaces the slab");
        } finally {
            GeneralConfig.ownerMaxMaidNum = oldLimit;
            MaidNumCapability.set(this.player, oldCount);
        }
        return 5;
    }

    private int photoSuccessfulJoin() {
        int x = 664;
        prepareFloor(x);
        ItemStack photo = storedItem(ModItems.PHOTO, x);
        UUID maidId = storedMaidId(photo);
        this.player.setPosition(x + 2.5D, Y, Z + 0.5D);
        this.player.inventory.setInventorySlotContents(0, photo);
        this.expectedMaidId = null;
        this.cancelNextMaidJoin = false;
        this.canceledMaid = null;
        require(activateItem(photo, x), "photo use succeeds when the maid joins normally");
        EntityMaid joined = findMaid(maidId);
        require(joined != null, "normal photo join adds the stored maid to the world");
        require(photo.stackSize == 0, "normal photo join consumes the photo once");
        this.world.removeEntity(joined);
        joined.setDead();
        return 3;
    }

    private int photoJoinOverlappingBlock() {
        int x = 668;
        int obstacleX = x + 1;
        prepareFloor(x);
        ItemStack photo = storedItem(ModItems.PHOTO, x);
        UUID maidId = storedMaidId(photo);
        require(
            this.world.setBlock(obstacleX, Y, Z, Blocks.stone, 0, 2),
            "place adjacent solid block for photo overlap case");
        this.player.setPosition(x + 2.5D, Y, Z + 0.5D);
        this.player.inventory.setInventorySlotContents(0, photo);
        this.expectedMaidId = maidId;
        this.observedMaid = null;
        this.collisionDuringObservedJoin = false;
        this.observeNextMaidJoin = true;
        try {
            require(
                activateItemAt(photo, x, 0.9F),
                "photo succeeds when the restored maid overlaps an adjacent solid block");
            this.observeNextMaidJoin = false;
            EntityMaid joined = findMaid(maidId);
            require(this.observedMaid == joined && joined != null, "overlapping photo reaches an uncanceled join");
            require(this.collisionDuringObservedJoin, "photo join candidate overlaps the adjacent solid block");
            require(photo.stackSize == 0, "overlapping photo join still consumes the photo");
        } finally {
            this.observeNextMaidJoin = false;
            this.expectedMaidId = null;
            EntityMaid joined = findMaid(maidId);
            if (joined != null) {
                this.world.removeEntity(joined);
                joined.setDead();
            }
            this.world.setBlockToAir(obstacleX, Y, Z);
        }
        return 4;
    }

    private int invalidStoredEntityIds() {
        int x = 672;
        String pigId = EntityList.classToStringMapping.get(EntityPig.class);
        require(
            pigId != null && !pigId.equals(EntityList.classToStringMapping.get(EntityMaid.class)),
            "vanilla pig has a registered non-maid entity id");

        prepareFloor(x);
        ItemStack unknownPhoto = storedItem(ModItems.PHOTO, x);
        UUID unknownPhotoMaidId = storedMaidId(unknownPhoto);
        setStoredEntityId(unknownPhoto, "missing:entity");
        this.player.setPosition(x + 2.5D, Y, Z + 0.5D);
        this.player.inventory.setInventorySlotContents(0, unknownPhoto);
        require(!activateItem(unknownPhoto, x), "photo rejects an unknown stored entity id");
        require(unknownPhoto.stackSize == 1, "photo with unknown entity id is retained");
        require(findMaid(unknownPhotoMaidId) == null, "photo with unknown entity id does not spawn a maid");

        prepareFloor(x + 4);
        ItemStack pigPhoto = storedItem(ModItems.PHOTO, x + 4);
        UUID pigPhotoMaidId = storedMaidId(pigPhoto);
        setStoredEntityId(pigPhoto, pigId);
        this.player.setPosition(x + 6.5D, Y, Z + 0.5D);
        this.player.inventory.setInventorySlotContents(0, pigPhoto);
        require(!activateItem(pigPhoto, x + 4), "photo rejects a registered non-maid entity id");
        require(pigPhoto.stackSize == 1, "photo with non-maid entity id is retained");
        require(findMaid(pigPhotoMaidId) == null, "photo with non-maid entity id does not spawn a maid");

        prepareFloor(x + 8);
        ItemStack unknownFilm = film(x + 8);
        UUID unknownFilmMaidId = storedMaidId(unknownFilm);
        setStoredEntityId(unknownFilm, "missing:entity");
        require(
            !ItemFilm.filmToMaid(unknownFilm, this.world, x + 8, Y, Z, this.player),
            "film rejects an unknown stored entity id");
        require(unknownFilm.stackSize == 1, "film with unknown entity id is retained");
        require(findMaid(unknownFilmMaidId) == null, "film with unknown entity id does not spawn a maid");

        prepareFloor(x + 12);
        ItemStack pigFilm = film(x + 12);
        UUID pigFilmMaidId = storedMaidId(pigFilm);
        setStoredEntityId(pigFilm, pigId);
        require(
            !ItemFilm.filmToMaid(pigFilm, this.world, x + 12, Y, Z, this.player),
            "film rejects a registered non-maid entity id");
        require(pigFilm.stackSize == 1, "film with non-maid entity id is retained");
        require(findMaid(pigFilmMaidId) == null, "film with non-maid entity id does not spawn a maid");

        prepareFloor(x + 16);
        ItemStack legacyFilm = film(x + 16);
        UUID legacyFilmMaidId = storedMaidId(legacyFilm);
        net.minecraft.nbt.NBTTagCompound legacyData = legacyFilm.getTagCompound()
            .getCompoundTag(AbstractStoreMaidItem.MAID_INFO);
        legacyData.removeTag("id");
        legacyData.removeTag("MaidExperience");
        require(
            legacyData.hasKey("UUIDMost", 4) && legacyData.hasKey("UUIDLeast", 4)
                && legacyData.getLong("UUIDMost") == legacyFilmMaidId.getMostSignificantBits()
                && legacyData.getLong("UUIDLeast") == legacyFilmMaidId.getLeastSignificantBits(),
            "legacy film retains the original maid identity fields after experience removal");
        require(
            ItemFilm.getRebornData(legacyFilm)
                .getString("id")
                .equals(EntityList.classToStringMapping.get(EntityMaid.class)),
            "legacy film without id or stripped experience migrates from maid identity fields");
        this.expectedMaidId = null;
        this.observedMaid = null;
        this.observeNextMaidJoin = true;
        require(
            ItemFilm.filmToMaid(legacyFilm, this.world, x + 16, Y, Z, this.player),
            "legacy film remains restorable after entity ID validation was added");
        this.observeNextMaidJoin = false;
        require(legacyFilm.stackSize == 0, "restored legacy film is consumed");
        require(
            this.observedMaid != null && !legacyFilmMaidId.equals(this.observedMaid.getUniqueID()),
            "legacy film restores maid data with a new identity through the real join event");
        // This native test player is intentionally outside world.playerEntities; getOwner cannot resolve it.
        require(
            this.player.getUniqueID()
                .toString()
                .equals(this.observedMaid.func_152113_b()),
            "legacy film restores the original owner UUID");
        require(this.observedMaid.isEntityAlive(), "legacy film restores a living maid");
        require(
            this.observedMaid.posX == x + 16 && this.observedMaid.posY == Y && this.observedMaid.posZ == Z,
            "legacy film restores at the supplied integer block coordinates");
        this.expectedMaidId = null;
        this.observedMaid = null;
        return 21;
    }

    private static void setStoredEntityId(ItemStack stack, String entityId) {
        stack.getTagCompound()
            .getCompoundTag(AbstractStoreMaidItem.MAID_INFO)
            .setString("id", entityId);
    }

    private void prepareFloor(int x) {
        // Hodgepodge throttles implicit generation in the full pack. Explicitly load every fixture chunk,
        // including the legacy film at x=688, before testing native entity insertion.
        for (int chunkX = (x - 1) >> 4; chunkX <= (x + 3) >> 4; chunkX++) {
            this.world.theChunkProviderServer.loadChunk(chunkX, Z >> 4);
            require(
                this.world.getChunkProvider()
                    .chunkExists(chunkX, Z >> 4),
                "stored-maid fixture chunk is loaded");
        }
        for (int dx = -1; dx <= 3; dx++) {
            this.world.setBlock(x + dx, Y - 1, Z, Blocks.stone, 0, 2);
            this.world.setBlockToAir(x + dx, Y, Z);
            this.world.setBlockToAir(x + dx, Y + 1, Z);
        }
    }

    private ItemStack film(int x) {
        EntityMaid maid = new EntityMaid(this.world);
        maid.setMaidOwner(this.player);
        maid.setPosition(x + 0.5D, Y + 1.0D, Z + 0.5D);
        return ItemFilm.maidToFilm(maid);
    }

    private ItemStack storedItem(Item item, int x) {
        EntityMaid maid = new EntityMaid(this.world);
        maid.setMaidOwner(this.player);
        maid.setPosition(x + 0.5D, Y + 1.0D, Z + 0.5D);
        ItemStack stack = new ItemStack(item);
        AbstractStoreMaidItem.storeMaidData(stack, maid);
        return stack;
    }

    private static UUID storedMaidId(ItemStack stack) {
        net.minecraft.nbt.NBTTagCompound data = AbstractStoreMaidItem.getMaidData(stack);
        return new UUID(data.getLong("UUIDMost"), data.getLong("UUIDLeast"));
    }

    private TileEntityShrine shrine(int x) {
        if (this.world.getTileEntity(x, Y, Z) instanceof TileEntityShrine shrine) return shrine;
        throw new AssertionError("placed shrine has a native tile entity");
    }

    private boolean activateShrine(int x) {
        return ModBlocks.SHRINE.onBlockActivated(this.world, x, Y, Z, this.player, 1, 0.5F, 0.8F, 0.5F);
    }

    private boolean activateItem(ItemStack stack, int x) {
        return activateItemAt(stack, x, 0.5F);
    }

    private boolean activateItemAt(ItemStack stack, int x, float hitX) {
        return this.player.theItemInWorldManager
            .activateBlockOrUseItem(this.player, this.world, stack, x, Y - 1, Z, 1, hitX, 1.0F, 0.5F);
    }

    private void prepareCancellation(UUID maidId) {
        this.expectedMaidId = maidId;
        this.canceledMaid = null;
        this.cancelNextMaidJoin = true;
    }

    private void requireCanceledMaid(UUID maidId, String operation) {
        EntityMaid maid = this.canceledMaid;
        require(maid != null, operation + " reaches the real Forge maid-join event");
        require(maidId == null || maidId.equals(maid.getUniqueID()), operation + " restores the stored maid UUID");
        require(
            !this.world.loadedEntityList.contains(maid) && this.world.getEntityByID(maid.getEntityId()) != maid,
            operation + " canceled candidate is absent from native world indexes");
    }

    private EntityMaid findMaid(UUID maidId) {
        for (Object entry : this.world.loadedEntityList) {
            if (entry instanceof EntityMaid maid && maid.getUniqueID()
                .equals(maidId)) return maid;
        }
        return null;
    }

    private static Achievement shrineAchievement() {
        StatBase stat = StatList.func_151177_a("achievement.touhou_little_maid.shrine_reborn_maid");
        if (stat instanceof Achievement achievement) return achievement;
        throw new AssertionError("shrine rebirth achievement is registered");
    }

    private static void require(boolean value, String message) {
        DedicatedAcceptanceSmoke.require(value, message);
    }
}
