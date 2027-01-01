package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.block.multiblock.MultiBlockAltar;
import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarIngredient;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;
import com.github.tartaricacid.touhoulittlemaid.util.MultiBlockStructure;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** MIT. Server-only actual TwilightForest altar, NBT, material/P conservation and Anvil restart. */
public final class DedicatedEntityChecks {

    private static final String CLASS_NAME = "twilightforest.entity.passive.EntityTFTinyBird";
    private static final String RECIPE_ID = "real_compat:tiny_bird";
    private static final String MARKER = "real-third-party-entity-v1";
    private static final Path STATE = Paths.get("dedicated-entity.properties");
    private boolean cancelOutput;
    private Entity lastOutput;
    private Class<?> entityClass;
    private String registryId;

    @SubscribeEvent
    public void joining(EntityJoinWorldEvent event) {
        if (!event.world.isRemote && this.entityClass != null && event.entity.getClass() == this.entityClass) {
            this.lastOutput = event.entity;
            if (this.cancelOutput) event.setCanceled(true);
        }
    }

    public boolean check(WorldServer world, String phase) throws Exception {
        if (this.entityClass == null) resolveRegistration();
        if ("write".equals(phase)) {
            require(!Files.exists(STATE), "fresh dedicated write phase");
            FakePlayer owner = new FakePlayer(
                world,
                new GameProfile(UUID.fromString("27272727-2727-4727-8727-272727272727"), "DedicatedAltarOwner"));
            owner.setPosition(128.5, 80, 128.5);
            Entity output = craftActualAltar(world, owner);
            assertEntity(output, null);
            Properties state = new Properties();
            state.setProperty(
                "uuid",
                output.getUniqueID()
                    .toString());
            state.setProperty("registryId", this.registryId);
            state.setProperty("chunkX", Integer.toString(((int) Math.floor(output.posX)) >> 4));
            state.setProperty("chunkZ", Integer.toString(((int) Math.floor(output.posZ)) >> 4));
            world.saveAllChunks(true, null);
            try (OutputStream stream = Files.newOutputStream(STATE)) {
                state.store(stream, "Dedicated server actual TwilightForest entity; read in another JVM");
            }
            System.out.println("DEDICATED_REAL_ENTITY_ALTAR_WRITE_PASS uuid=" + output.getUniqueID());
            return true;
        }
        Properties state = new Properties();
        try (InputStream stream = Files.newInputStream(STATE)) {
            state.load(stream);
        }
        require(
            this.registryId.equals(state.getProperty("registryId")),
            "same actual registration across dedicated JVMs");
        UUID id = UUID.fromString(state.getProperty("uuid"));
        int cx = Integer.parseInt(state.getProperty("chunkX")), cz = Integer.parseInt(state.getProperty("chunkZ"));
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) world.theChunkProviderServer.loadChunk(cx + dx, cz + dz);
        Entity found = null;
        for (Object value : world.loadedEntityList)
            if (value instanceof Entity entity && id.equals(entity.getUniqueID())) {
                require(found == null, "one persisted entity UUID");
                found = entity;
            }
        if (found == null) return false;
        assertEntity(found, id);
        System.out.println("DEDICATED_REAL_ENTITY_ANVIL_RELOAD_PASS uuid=" + id);
        return true;
    }

    private void resolveRegistration() throws Exception {
        require(Loader.isModLoaded("TwilightForest"), "actual TwilightForest mod loaded");
        for (Object value : EntityList.stringToClassMapping.entrySet()) {
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) value;
            if (entry.getValue() instanceof Class<?>type && CLASS_NAME.equals(type.getName())) {
                require(this.registryId == null, "one exact runtime registry ID for the selected real class");
                this.registryId = entry.getKey()
                    .toString();
                this.entityClass = type;
            }
        }
        require(
            this.entityClass != null && EntityLivingBase.class.isAssignableFrom(this.entityClass),
            "actual tiny-bird registration exists");
        Path source = DedicatedAcceptanceSmoke.localJarSource(this.entityClass);
        require(
            Files.isRegularFile(source) && source.getFileName()
                .toString()
                .startsWith("TwilightForest-"),
            "third-party class really loaded from its mod JAR: " + source);
        System.out.println(
            "REAL_COMPAT_ENTITY_REGISTRY_PASS actualId=" + this.registryId
                + " actualClass="
                + this.entityClass.getName()
                + " source="
                + source);
    }

    private Entity craftActualAltar(WorldServer world, EntityPlayer owner) throws Exception {
        int ox = ((int) Math.floor(owner.posX)) + 16, oy = 80, oz = (int) Math.floor(owner.posZ);
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) world.theChunkProviderServer.loadChunk((ox >> 4) + dx, (oz >> 4) + dz);
        for (int x = 0; x < 8; x++)
            for (int y = 0; y < 8; y++) for (int z = 0; z < 8; z++) world.setBlockToAir(ox + x, oy + y, oz + z);
        MultiBlockAltar builder = new MultiBlockAltar();
        ForgeDirection direction = ForgeDirection.WEST;
        MultiBlockStructure structure = builder.getStructure(direction);
        for (int x = 0; x < 8; x++) for (int y = 0; y < 6; y++) for (int z = 0; z < 8; z++) {
            int cell = structure.get(x, y, z);
            if (cell == MultiBlockStructure.TORII) world.setBlock(ox + x, oy + y, oz + z, Blocks.wool, 14, 3);
            if (cell == MultiBlockStructure.PILLAR) world.setBlock(ox + x, oy + y, oz + z, Blocks.log, 1, 3);
        }
        require(builder.isMatch(world, ox, oy, oz, direction, structure), "actual altar structure matches");
        builder.build(world, ox, oy, oz, direction, structure);
        int[] offset = builder.getCenterOffset(direction);
        TileEntityAltar core = (TileEntityAltar) world.getTileEntity(ox - offset[0], oy - offset[1], oz - offset[2]);
        int[] positions = core.getCanPlaceItemPosList();
        TileEntityAltar slot = (TileEntityAltar) world.getTileEntity(positions[0], positions[1], positions[2]);
        NBTTagCompound extra = new NBTTagCompound();
        extra.setInteger("BirdType", 2); // Verified in TwilightForest-2.7.45 EntityTFTinyBird write/read NBT bytecode.
        NBTTagCompound forge = new NBTTagCompound();
        forge.setString("RealCompatMarker", MARKER);
        extra.setTag("ForgeData", forge);
        AltarRecipe recipe = AltarRecipe
            .ofEntity(RECIPE_ID, 0.1F, this.registryId, extra, null, "", AltarIngredient.of(Items.carrot, 0));
        int recipeCount = AltarRecipes.getRecipes()
            .size();
        Runnable undo = AltarRecipes.editRecipe(RECIPE_ID, recipe);
        try {
            require(
                AltarRecipes.findMatch(Collections.singletonList(new ItemStack(Items.carrot))) == recipe,
                "unique actual ingredient recipe, no pre-existing script ambiguity");
            owner.capabilities.isCreativeMode = false;
            owner.setSneaking(false);
            owner.inventory.currentItem = 0;
            owner.inventory.setInventorySlotContents(0, new ItemStack(Items.carrot, 3));
            PowerCapability.set(owner, 1);
            this.lastOutput = null;
            this.cancelOutput = true;
            ModBlocks.ALTAR.onBlockActivated(world, positions[0], positions[1], positions[2], owner, 1, 0, 0, 0);
            require(
                this.lastOutput != null && !world.loadedEntityList.contains(this.lastOutput),
                "real third-party spawn canceled before joining world");
            require(
                slot.getStorageItem() != null && slot.getStorageItem()
                    .getItem() == Items.carrot && slot.getStorageItem().stackSize == 1,
                "failure retains exact altar input");
            require(
                owner.getHeldItem().stackSize == 2 && PowerCapability.get(owner) == 1,
                "failure conserves three materials and full P power");
            this.cancelOutput = false;
            this.lastOutput = null;
            ModBlocks.ALTAR.onBlockActivated(world, positions[0], positions[1], positions[2], owner, 1, 0, 0, 0);
            require(
                this.lastOutput != null && world.loadedEntityList.contains(this.lastOutput),
                "real third-party output actually spawned");
            require(
                slot.getStorageItem() == null && owner.getHeldItem().stackSize == 2,
                "success consumes exactly one material");
            require(Math.abs(PowerCapability.get(owner) - 0.9F) < 0.0001F, "success consumes exactly 0.1 P once");
            require(
                extra.getInteger("BirdType") == 2 && MARKER.equals(
                    extra.getCompoundTag("ForgeData")
                        .getString("RealCompatMarker")),
                "recipe NBT remains immutable");
            return this.lastOutput;
        } finally {
            this.cancelOutput = false;
            undo.run();
            require(
                AltarRecipes.getRecipes()
                    .size() == recipeCount,
                "temporary recipe removed, actual pack recipes preserved");
        }
    }

    private void assertEntity(Entity entity, UUID uuid) {
        require(
            entity.getClass() == this.entityClass && this.registryId.equals(EntityList.getEntityString(entity)),
            "actual third-party registered entity type");
        if (uuid != null) require(uuid.equals(entity.getUniqueID()), "Anvil reload preserves original UUID");
        NBTTagCompound saved = new NBTTagCompound();
        entity.writeToNBT(saved);
        require(saved.getInteger("BirdType") == 2, "TwilightForest-specific BirdType retained");
        require(
            MARKER.equals(
                saved.getCompoundTag("ForgeData")
                    .getString("RealCompatMarker")),
            "extra ForgeData survives native save/load");
    }

    private static void require(boolean value, String message) {
        DedicatedAcceptanceSmoke.require(value, message);
    }
}
