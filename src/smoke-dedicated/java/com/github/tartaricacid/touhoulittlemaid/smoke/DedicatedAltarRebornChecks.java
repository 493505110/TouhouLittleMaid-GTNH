package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.api.backpack.IBackpackData;
import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAndItemTransformEvent;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.block.multiblock.MultiBlockAltar;
import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;
import com.github.tartaricacid.touhoulittlemaid.util.MultiBlockStructure;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** MIT. Built-in six-ingredient reborn_maid through the real multiblock and block activation path. */
public final class DedicatedAltarRebornChecks {

    private static final int X = 1008;
    private static final int Y = 100;
    private static final int Z = 704;
    private static final String ROOT_MARKER = "AltarRebornRootMustNotLoad";
    private static final String LOAD_BACKPACK_ID = "tlm_altar_additional_load_names_smoke:probe";
    private final IMaidBackpack additionalNameBackpack = new AdditionalNameBackpack();
    private final List<EntityMaid> attempted = new ArrayList<>();
    private WorldServer world;
    private FakePlayer owner;
    private EntityMaid source;
    private EntityMaid joined;
    private NBTTagCompound atJoin;
    private boolean canceled;
    private boolean observing;
    private boolean done;
    private ItemStack renameOnFilm;
    private boolean namedFilmEventSeen;
    private ItemStack loadNamedFilm;
    private boolean additionalLoadSeen;
    private boolean additionalLoadSawCurrentVisibility;
    private final String selection;
    private String assertionCase = "reborn/reborn";

    public DedicatedAltarRebornChecks() {
        this("all");
    }

    public DedicatedAltarRebornChecks(String selection) {
        this.selection = selection;
    }

    private int assertions;

    public static void run(WorldServer world) {
        DedicatedAltarRebornChecks checks = new DedicatedAltarRebornChecks();
        try {
            checks.step(world);
        } finally {
            checks.close();
        }
    }

    public boolean step(WorldServer world) {
        if (this.done) return true;
        this.world = world;
        MinecraftForge.EVENT_BUS.register(this);
        try {
            check(
                List.of("reborn", "film-photo-names", "all")
                    .contains(this.selection),
                "known altar additional-data selection");
            boolean builtIn = !"film-photo-names".equals(this.selection);
            boolean names = !"reborn".equals(this.selection);
            if (builtIn) {
                checkActualAltar();
                System.out.println("DEDICATED_ALTAR_REBORN_CASE_PASS case=reborn joinImmediate=true");
            }
            if (names) {
                this.assertionCase = "film/photo-names";
                checkFilmPhotoNames();
                System.out.println("DEDICATED_ALTAR_REBORN_CASE_PASS case=film-photo-names joinImmediate=true");
            }
            this.done = true;
            System.out.println(
                "DEDICATED_ALTAR_REBORN_PASS cases=" + ("all".equals(this.selection) ? 2 : 1)
                    + " selection="
                    + this.selection
                    + " builtIn="
                    + builtIn
                    + " ingredients="
                    + (builtIn ? 6 : 0)
                    + " freshIdentity=true rootForgeIgnored=true owner=true livingState=true materialPowerConservation="
                    + builtIn
                    + " canceledThenRetry="
                    + builtIn
                    + " immutableFilm=true namesIgnored=true fullPhotoPreserved="
                    + names
                    + " additionalLoadNames="
                    + names
                    + " actualSocket=false assertions="
                    + this.assertions);
            return true;
        } finally {
            this.observing = false;
            MinecraftForge.EVENT_BUS.unregister(this);
        }
    }

    @SubscribeEvent
    public void joining(EntityJoinWorldEvent event) {
        if (!this.observing || event.world != this.world || !(event.entity instanceof EntityMaid maid)) return;
        check(this.joined == null, "one maid join event per actual altar attempt");
        check(!this.world.loadedEntityList.contains(maid), "join event observes the output before world insertion");
        this.joined = maid;
        this.atJoin = new NBTTagCompound();
        maid.writeToNBT(this.atJoin);
        this.attempted.add(maid);
        if (this.canceled) event.setCanceled(true);
    }

    private void checkActualAltar() {
        this.owner = new FakePlayer(this.world, new GameProfile(UUID.randomUUID(), "AltarRebornOwner"));
        this.owner.capabilities.isCreativeMode = false;
        this.owner.inventory.currentItem = 0;
        this.owner.setSneaking(false);
        this.owner.setPosition(X - 2.5D, Y + 3, Z + 3.5D);
        this.source = new EntityMaid(this.world);
        this.source.setMaidOwner(this.owner);
        this.source.setCustomNameTag("Built-in altar rebirth");
        this.source.setAlwaysRenderNameTag(true);
        this.source.setNoAi(true);
        this.source.setFavorability(234);
        this.source.setExperience(123);
        this.source.setPositionAndRotation(X + 40, Y + 10, Z + 40, 73, -19);
        this.source.motionX = 0.125D;
        this.source.motionY = -0.25D;
        this.source.motionZ = 0.375D;
        this.source.fallDistance = 7.5F;
        this.source.getEntityData()
            .setString(ROOT_MARKER, "source-root-data");
        this.source.getMaidInventory()
            .setInventorySlotContents(0, new ItemStack(Items.diamond, 3));
        this.source.setHealth(0);
        ItemStack film = ItemFilm.maidToFilm(this.source);
        check(
            film.getItem() == ModItems.FILM && AbstractStoreMaidItem.hasMaidData(film),
            "actual death film stores a maid");
        NBTTagCompound filmSnapshot = (NBTTagCompound) film.getTagCompound()
            .copy();
        NBTTagCompound maidData = AbstractStoreMaidItem.getMaidData(film);
        check(
            maidData.hasKey("UUIDMost", 4) && maidData.hasKey("UUIDLeast", 4),
            "input preserves dead identity for a discriminating check");
        check(
            "source-root-data".equals(
                maidData.getCompoundTag("ForgeData")
                    .getString(ROOT_MARKER)),
            "input contains real root ForgeData");

        AltarRecipe recipe = null;
        for (AltarRecipe candidate : AltarRecipes.getRecipes()) {
            if ("reborn_maid".equals(candidate.getId())) {
                check(recipe == null, "one built-in reborn_maid recipe");
                recipe = candidate;
            }
        }
        check(
            recipe != null && recipe.getIngredientCount() == 6 && recipe.getPowerCost() == 0.5F,
            "unchanged built-in six-material 0.5 P recipe exists");
        List<ItemStack> materials = List.of(
            film,
            new ItemStack(Items.dye, 1, 4),
            new ItemStack(Items.gold_ingot),
            new ItemStack(Items.redstone),
            new ItemStack(Items.iron_ingot),
            new ItemStack(Items.coal));
        check(
            AltarRecipes.findMatch(materials) == recipe,
            "actual built-in recipe uniquely matches ordinary survival ingredients");

        TileEntityAltar core = buildActualAltar();
        int[] positions = core.getCanPlaceItemPosList();
        check(positions.length == 18, "actual multiblock provides exactly six ingredient cells");
        List<ItemStack> inserted = new ArrayList<>();
        PowerCapability.set(this.owner, 1.0F);
        this.canceled = true;
        this.observing = true;
        for (int i = 0; i < materials.size(); i++) {
            ItemStack held = materials.get(i)
                .copy();
            int supplied = Math.min(2, held.getMaxStackSize());
            held.stackSize = supplied;
            this.owner.inventory.setInventorySlotContents(0, held);
            activate(positions, i);
            check(held.stackSize == supplied - 1, "native block placement takes exactly one material " + i);
            TileEntityAltar slot = slot(positions, i);
            check(
                slot.getStorageItem() != null && slot.getStorageItem().stackSize == 1,
                "material remains in the actual altar cell " + i);
            inserted.add(
                slot.getStorageItem()
                    .copy());
            if (i < 5) check(
                this.joined == null && PowerCapability.get(this.owner) == 1.0F,
                "incomplete recipe has no output or P cost");
        }
        check(
            this.joined != null && this.atJoin != null && !this.world.loadedEntityList.contains(this.joined),
            "Forge cancellation rejects actual altar output");
        assertReborn();
        UUID rejectedId = this.joined.getUniqueID();
        check(PowerCapability.get(this.owner) == 1.0F, "canceled rebirth preserves full P power");
        for (int i = 0; i < 6; i++) check(
            ItemStack.areItemStacksEqual(inserted.get(i), slot(positions, i).getStorageItem()),
            "canceled rebirth preserves exact ingredient/NBT " + i);
        check(filmSnapshot.equals(film.getTagCompound()), "canceled copy does not modify original film NBT");
        check(
            filmSnapshot.equals(
                slot(positions, 0).getStorageItem()
                    .getTagCompound()),
            "canceled copy does not modify inserted film NBT");

        this.joined = null;
        this.atJoin = null;
        this.canceled = false;
        ItemStack heldBeforeRetry = this.owner.getHeldItem();
        activate(positions, 5);
        check(
            this.joined != null && this.world.loadedEntityList.contains(this.joined),
            "retry of occupied altar cell actually spawns reborn maid");
        assertReborn();
        check(!rejectedId.equals(this.joined.getUniqueID()), "retry has a newly constructed UUID too");
        check(
            this.owner.getHeldItem() == heldBeforeRetry && heldBeforeRetry.stackSize == 1,
            "occupied-cell retry does not consume a seventh material");
        for (int i = 0; i < 6; i++) check(
            slot(positions, i).getStorageItem() == null,
            "success consumes exactly the six inserted materials " + i);
        check(PowerCapability.get(this.owner) == 0.5F, "successful built-in rebirth charges exactly 0.5 P once");
        check(filmSnapshot.equals(film.getTagCompound()), "successful copy does not modify original film NBT");
        check(this.attempted.size() == 2, "cancellation and retry create exactly two outputs");
    }

    private void assertReborn() {
        check(
            !this.source.getUniqueID()
                .equals(this.joined.getUniqueID()),
            "built-in rebirth creates a fresh UUID");
        check(
            !this.atJoin.getCompoundTag("ForgeData")
                .hasKey(ROOT_MARKER),
            "built-in rebirth ignores dead root ForgeData");
        check(
            this.owner.getUniqueID()
                .toString()
                .equals(this.joined.func_152113_b()),
            "owner survives living/maid additional-data load");
        check(
            !this.joined.hasCustomNameTag() && !this.joined.getAlwaysRenderNameTag(),
            "built-in rebirth ignores dead root custom name and visibility");
        check(
            this.joined.getFavorability() == 234 && this.joined.getModelId()
                .equals(this.source.getModelId()) && this.atJoin.getBoolean("NoAI"),
            "maid favorability, model and NoAI survive additional-data load");
        check(this.joined.getHealth() > 0 && !this.joined.isDead, "death film creates a living maid");
        check(
            this.joined.getExperience() == 0 && this.joined.getMaidInventory()
                .getStackInSlot(0) == null,
            "resurrection does not duplicate stripped experience or equipment");
        check(
            this.joined.motionX == 0 && this.joined.motionY == 0
                && this.joined.motionZ == 0
                && this.joined.fallDistance == 0,
            "rebirth keeps fresh root physics");
        check(
            Float.isFinite(this.joined.rotationYaw) && this.joined.rotationYaw >= 0.0F
                && this.joined.rotationYaw <= (float) (Math.PI * 2.0D)
                && this.joined.rotationPitch == 0.0F
                && this.joined.rotationYawHead == this.joined.rotationYaw
                && this.joined.rotationYaw != this.source.rotationYaw
                && this.joined.rotationPitch != this.source.rotationPitch
                && this.joined.dimension == this.world.provider.dimensionId,
            "rebirth keeps random constructor yaw, zero pitch and destination dimension");
        check(
            this.joined.posX == X + 4.0D && this.joined.posY == Y + 2.0D && this.joined.posZ == Z + 4.0D,
            "built-in result uses the actual altar center and pillar height");
    }

    @SubscribeEvent
    public void transformingFilm(MaidAndItemTransformEvent.ToMaid event) {
        if (this.renameOnFilm == null || event.getItem() != this.renameOnFilm) return;
        check(
            "Stored root name".equals(
                event.getData()
                    .getString("CustomName")),
            "film event still receives complete detached root name data");
        event.getData()
            .setString("CustomName", "Event payload root name");
        event.getData()
            .setBoolean("CustomNameVisible", false);
        event.getMaid()
            .setCustomNameTag("Event assigned name");
        event.getMaid()
            .setAlwaysRenderNameTag(true);
        this.namedFilmEventSeen = true;
    }

    @SubscribeEvent
    public void transformingLoadFilm(MaidAndItemTransformEvent.ToMaid event) {
        if (this.loadNamedFilm == null || event.getItem() != this.loadNamedFilm) return;
        event.getMaid()
            .setCustomNameTag("Before additional load");
        event.getMaid()
            .setAlwaysRenderNameTag(true);
        event.getData()
            .setString("MaidBackpack", LOAD_BACKPACK_ID);
        NBTTagCompound backpackData = new NBTTagCompound();
        backpackData.setString("Token", "complete-extension-data");
        backpackData.setString("Name", "Additional load assigned name");
        backpackData.setBoolean("Visible", false);
        event.getData()
            .setTag(EntityMaid.BACKPACK_DATA_NBT, backpackData);
    }

    private void checkFilmPhotoNames() {
        EntityMaid angleProbe = new EntityMaid(this.world);
        NBTTagCompound angleData = new NBTTagCompound();
        angleProbe.setPositionAndRotation(X + 32.5D, Y, Z + 16.5D, 73.0F, -19.0F);
        angleProbe.writeToNBT(angleData);
        NBTTagCompound angleSnapshot = (NBTTagCompound) angleData.copy();
        angleProbe.setPositionAndRotation(X + 32.5D, Y, Z + 16.5D, 51.5F, -17.25F);
        AbstractStoreMaidItem.readMaidAdditionalData(angleProbe, angleData);
        check(
            angleProbe.rotationYaw == 51.5F && angleProbe.rotationPitch == -17.25F,
            "additional-data helper preserves caller angle sentinels instead of stored root rotation");
        check(angleSnapshot.equals(angleData), "angle sentinel read leaves original root rotation NBT unchanged");
        int priorAttempts = this.attempted.size();
        if (this.owner == null) {
            this.owner = new FakePlayer(this.world, new GameProfile(UUID.randomUUID(), "FilmPhotoOwner"));
            this.owner.capabilities.isCreativeMode = false;
            this.owner.inventory.currentItem = 0;
            this.source = new EntityMaid(this.world);
            this.source.setMaidOwner(this.owner);
            this.source.getEntityData()
                .setString(ROOT_MARKER, "source-root-data");
            this.source.setHealth(0);
        }
        this.world.theChunkProviderServer.loadChunk((X + 16) >> 4, (Z + 16) >> 4);
        this.world.setBlock(X + 16, Y, Z + 16, Blocks.stone, 0, 2);
        this.world.setBlockToAir(X + 16, Y + 1, Z + 16);
        this.world.setBlockToAir(X + 16, Y + 2, Z + 16);
        this.source.setCustomNameTag("Stored root name");
        this.source.setAlwaysRenderNameTag(true);
        this.source.setNoAi(true);
        this.source.setMaidInvulnerable(true);
        this.canceled = false;
        this.observing = true;
        UUID firstFilmId = null;
        for (boolean eventNamed : new boolean[] { false, true }) {
            ItemStack film = ItemFilm.maidToFilm(this.source);
            NBTTagCompound snapshot = (NBTTagCompound) film.getTagCompound()
                .copy();
            NBTTagCompound stored = AbstractStoreMaidItem.getMaidData(film);
            check(
                "Stored root name".equals(stored.getString("CustomName")) && stored.getBoolean("CustomNameVisible"),
                "film input retains discriminating root name and visibility");
            check(
                stored.getBoolean("NoAI") && stored.getBoolean("MaidInvulnerable"),
                "film input retains maid NoAI and invulnerable additional data");
            this.joined = null;
            this.atJoin = null;
            this.namedFilmEventSeen = false;
            this.renameOnFilm = eventNamed ? film : null;
            this.owner.inventory.setInventorySlotContents(0, film);
            try {
                check(
                    ItemFilm.filmToMaid(film, this.world, X + 16, Y + 1, Z + 16, this.owner),
                    "public film restoration handles the stored maid");
            } finally {
                this.renameOnFilm = null;
            }
            check(
                this.joined != null && this.world.loadedEntityList.contains(this.joined),
                "public film restoration actually joins the world");
            check(
                !this.source.getUniqueID()
                    .equals(this.joined.getUniqueID()),
                "film restoration retains fresh root UUID");
            check(
                !this.atJoin.getCompoundTag("ForgeData")
                    .hasKey(ROOT_MARKER),
                "film restoration ignores dead root ForgeData");
            check(
                this.joined.getCustomNameTag()
                    .equals(eventNamed ? "Event assigned name" : "")
                    && this.joined.getAlwaysRenderNameTag() == eventNamed,
                "film additional restore ignores stored root name");
            check(
                this.namedFilmEventSeen == eventNamed,
                "film transform event configures only the selected current name");
            check(
                this.atJoin.getBoolean("NoAI") && this.joined.isMaidInvulnerable(),
                "film keeps NoAI and MaidInvulnerable additional state");
            check(
                this.owner.getUniqueID()
                    .toString()
                    .equals(this.joined.func_152113_b()) && this.joined.getHealth() > 0,
                "film keeps owner and restores a living maid");
            check(
                film.stackSize == 0 && snapshot.equals(film.getTagCompound()),
                "film consumes once without changing original stored NBT");
            if (firstFilmId == null) firstFilmId = this.joined.getUniqueID();
            else check(
                !firstFilmId.equals(this.joined.getUniqueID()),
                "each film restoration constructs a distinct identity");
        }

        // Public registry add is a plain map insert; use the same fixture instance for both host controllers.
        if (BackpackManager.find(LOAD_BACKPACK_ID) != this.additionalNameBackpack) {
            BackpackManager.add(this.additionalNameBackpack);
        }
        ItemStack loadFilm = ItemFilm.maidToFilm(this.source);
        NBTTagCompound loadFilmSnapshot = (NBTTagCompound) loadFilm.getTagCompound()
            .copy();
        this.owner.inventory.setInventorySlotContents(0, loadFilm);
        this.joined = null;
        this.atJoin = null;
        this.additionalLoadSeen = false;
        this.loadNamedFilm = loadFilm;
        try {
            check(
                ItemFilm.filmToMaid(loadFilm, this.world, X + 16, Y + 1, Z + 16, this.owner),
                "public film restoration invokes an additional-data extension");
        } finally {
            this.loadNamedFilm = null;
        }
        check(
            this.additionalLoadSeen && this.joined != null,
            "registered additional-data load callback runs before join");
        check(
            "Additional load assigned name".equals(this.joined.getCustomNameTag())
                && !this.joined.getAlwaysRenderNameTag(),
            "film additional load callback keeps its assigned name");
        check(this.additionalLoadSawCurrentVisibility, "additional-data callback sees current event visibility");
        check(
            loadFilm.stackSize == 0 && loadFilmSnapshot.equals(loadFilm.getTagCompound()),
            "additional-data callback does not mutate original film NBT or consume twice");
        check(
            !this.source.getUniqueID()
                .equals(this.joined.getUniqueID())
                && !this.atJoin.getCompoundTag("ForgeData")
                    .hasKey(ROOT_MARKER),
            "additional-data callback preserves fresh film identity and root exclusion");

        this.source.setHealth(this.source.getMaxHealth());
        ItemStack photo = new ItemStack(ModItems.PHOTO);
        AbstractStoreMaidItem.storeMaidData(photo, this.source);
        NBTTagCompound photoSnapshot = (NBTTagCompound) photo.getTagCompound()
            .copy();
        int photoX = X + 24;
        int photoZ = Z + 24;
        this.world.theChunkProviderServer.loadChunk(photoX >> 4, photoZ >> 4);
        this.world.setBlock(photoX, Y, photoZ, Blocks.stone, 0, 2);
        this.world.setBlockToAir(photoX, Y + 1, photoZ);
        this.world.setBlockToAir(photoX, Y + 2, photoZ);
        this.owner.inventory.setInventorySlotContents(0, photo);
        this.joined = null;
        this.atJoin = null;
        check(
            ModItems.PHOTO.onItemUse(photo, this.owner, this.world, photoX, Y, photoZ, 1, 0.5F, 1, 0.5F),
            "real photo onItemUse restores the stored maid");
        check(
            this.joined != null && this.world.loadedEntityList.contains(this.joined),
            "photo output actually joins the world");
        check(
            this.source.getUniqueID()
                .equals(this.joined.getUniqueID()),
            "full photo restoration retains stored UUID");
        check(
            "Stored root name".equals(this.joined.getCustomNameTag()) && this.joined.getAlwaysRenderNameTag(),
            "full photo restoration retains stored root name and visibility");
        check(
            "source-root-data".equals(
                this.atJoin.getCompoundTag("ForgeData")
                    .getString(ROOT_MARKER)),
            "full photo restoration retains stored root ForgeData");
        check(
            this.atJoin.getBoolean("NoAI") && this.joined.isMaidInvulnerable(),
            "full photo restoration retains maid additional state");
        check(
            photo.stackSize == 0 && photoSnapshot.equals(photo.getTagCompound()),
            "photo consumes once without changing original stored NBT");
        check(
            this.attempted.size() == priorAttempts + 4,
            "three films and one photo produce exactly four observed outputs");
    }

    private final class AdditionalNameBackpack implements IMaidBackpack {

        @Override
        public String getId() {
            return LOAD_BACKPACK_ID;
        }

        @Override
        public Item getItem() {
            return null;
        }

        @Override
        public int getAvailableMaxContainerIndex() {
            return MaidInventory.EQUIPMENT_SLOTS;
        }

        @Override
        public boolean hasBackpackData() {
            return true;
        }

        @Override
        public IBackpackData getBackpackData(EntityMaid maid) {
            return new IBackpackData() {

                @Override
                public void load(NBTTagCompound tag, EntityMaid target) {
                    check(
                        "complete-extension-data".equals(tag.getString("Token")),
                        "additional-data callback receives its complete original payload");
                    check(
                        "Before additional load".equals(target.getCustomNameTag()),
                        "vanilla additional read keeps the current event name");
                    additionalLoadSawCurrentVisibility = target.getAlwaysRenderNameTag();
                    target.setCustomNameTag(tag.getString("Name"));
                    target.setAlwaysRenderNameTag(tag.getBoolean("Visible"));
                    additionalLoadSeen = true;
                }

                @Override
                public void save(NBTTagCompound tag, EntityMaid target) {
                    tag.setString("Name", target.getCustomNameTag());
                    tag.setBoolean("Visible", target.getAlwaysRenderNameTag());
                }
            };
        }
    }

    private TileEntityAltar buildActualAltar() {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) this.world.theChunkProviderServer.loadChunk((X >> 4) + dx, (Z >> 4) + dz);
        for (int x = 0; x < 8; x++)
            for (int y = 0; y < 8; y++) for (int z = 0; z < 8; z++) this.world.setBlockToAir(X + x, Y + y, Z + z);
        MultiBlockAltar builder = new MultiBlockAltar();
        ForgeDirection direction = ForgeDirection.WEST;
        MultiBlockStructure structure = builder.getStructure(direction);
        for (int x = 0; x < 8; x++) for (int y = 0; y < 6; y++) for (int z = 0; z < 8; z++) {
            int cell = structure.get(x, y, z);
            if (cell == MultiBlockStructure.TORII) this.world.setBlock(X + x, Y + y, Z + z, Blocks.wool, 14, 3);
            if (cell == MultiBlockStructure.PILLAR) this.world.setBlock(X + x, Y + y, Z + z, Blocks.log, 1, 3);
        }
        check(builder.isMatch(this.world, X, Y, Z, direction, structure), "real survival altar structure matches");
        builder.build(this.world, X, Y, Z, direction, structure);
        int[] offset = builder.getCenterOffset(direction);
        check(
            this.world.getTileEntity(X - offset[0], Y - offset[1], Z - offset[2]) instanceof TileEntityAltar,
            "builder created actual render core");
        return (TileEntityAltar) this.world.getTileEntity(X - offset[0], Y - offset[1], Z - offset[2]);
    }

    private TileEntityAltar slot(int[] positions, int i) {
        return (TileEntityAltar) this.world.getTileEntity(positions[3 * i], positions[3 * i + 1], positions[3 * i + 2]);
    }

    private void activate(int[] positions, int i) {
        check(
            ModBlocks.ALTAR.onBlockActivated(
                this.world,
                positions[3 * i],
                positions[3 * i + 1],
                positions[3 * i + 2],
                this.owner,
                1,
                0.5F,
                1,
                0.5F),
            "actual altar block handles material/retry interaction");
    }

    public void close() {
        this.observing = false;
        MinecraftForge.EVENT_BUS.unregister(this);
        if (this.world != null) for (EntityMaid maid : this.attempted) {
            if (this.world.loadedEntityList.contains(maid)) this.world.removeEntity(maid);
            maid.setDead();
        }
    }

    private void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(this.assertionCase + ": " + label);
        this.assertions++;
    }
}
