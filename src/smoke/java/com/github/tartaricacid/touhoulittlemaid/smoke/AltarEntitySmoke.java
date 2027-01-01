package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.EntityLeashKnot;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.item.EntityPainting;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.block.multiblock.MultiBlockAltar;
import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarIngredient;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBox;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemEntityPlaceholder;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;
import com.github.tartaricacid.touhoulittlemaid.util.MultiBlockStructure;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.EntityRegistry;
import minetweaker.MineTweakerImplementationAPI;

/** MIT. Actual entity NBT, CraftTweaker overloads/reload and altar failure conservation. */
@Mod(
    modid = "tlm_altar_entity_smoke",
    name = "Altar entity smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid;required-after:MineTweaker3")
public final class AltarEntitySmoke {

    private int ticks;
    private boolean done;
    private boolean cancelPig;
    private Entity lastSpawn;
    private int maidAttempts;
    private boolean cancelMaid;
    private int pigJoinAttempts;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        EntityRegistry.registerModEntity(SpawnSideEffectPig.class, "side_effect_pig", 0, this, 64, 1, false);
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void joining(EntityJoinWorldEvent event) {
        if (event.world.isRemote) return;
        lastSpawn = event.entity;
        if (event.entity instanceof EntityMaid) {
            maidAttempts++;
            if (cancelMaid) event.setCanceled(true);
        }
        if (event.entity instanceof EntityPig) ++pigJoinAttempts;
        if (cancelPig && event.entity instanceof EntityPig) event.setCanceled(true);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks != 30) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            for (int x = -2; x <= 5; ++x) for (int z = -2; z <= 5; ++z) world.theChunkProviderServer.loadChunk(x, z);
            customData(world);
            noSpawnSideEffects(world);
            hangingOutputs(world);
            scriptedRecipes(world);
            actualAltar(world);
            placeholderOutputs(world);
            Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
            System.out.println("ALTAR_ENTITY_COMPLETE_PASS");
        } catch (Throwable failure) {
            System.out.println("ALTAR_ENTITY_FAIL");
            failure.printStackTrace();
        } finally {
            done = true;
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private void customData(WorldServer world) {
        AltarIngredient carrot = AltarIngredient.of(Items.carrot, 0);
        NBTTagCompound base = new NBTTagCompound();
        base.setBoolean("Saddle", true);
        base.setLong("UUIDMost", 1);
        base.setLong("UUIDLeast", 2);
        base.setTag("Pos", vector(1000, -1000, 1000));
        base.setTag("Motion", vector(3, 4, 5));
        NBTTagCompound baseForge = new NBTTagCompound();
        baseForge.setString("Base", "retained");
        base.setTag("ForgeData", baseForge);
        ItemStack input = new ItemStack(Items.carrot);
        NBTTagCompound copied = new NBTTagCompound();
        copied.setString("CustomName", "copied-pig");
        copied.setLong("UUIDMost", 0);
        copied.setLong("UUIDLeast", 0);
        copied.setInteger("Dimension", -1);
        copied.setLong("PersistentIDMSB", 0);
        copied.setLong("PersistentIDLSB", 0);
        copied.setTag("Pos", vector(-2000, -2000, -2000));
        copied.setTag("Motion", vector(6, 7, 8));
        NBTTagCompound copiedForge = new NBTTagCompound();
        copiedForge.setString("Copied", "yes");
        copied.setTag("ForgeData", copiedForge);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("Payload", copied);
        input.setTagCompound(root);
        NBTTagCompound untouched = (NBTTagCompound) root.copy();
        AltarRecipe recipe = AltarRecipe.ofEntity("smoke:java", 0, "Pig", base, carrot, "Payload", carrot);
        base.setBoolean("Saddle", false);
        require(recipe.spawnOutput(world, 4.5, 80, 4.5, Collections.singletonList(input)), "custom entity spawn");
        EntityPig pig = (EntityPig) lastSpawn;
        require(pig.getSaddled() && "copied-pig".equals(pig.getCustomNameTag()), "base + copied tag");
        require(
            "retained".equals(
                pig.getEntityData()
                    .getString("Base"))
                && "yes".equals(
                    pig.getEntityData()
                        .getString("Copied")),
            "recursive ForgeData merge");
        require(pig.posX == 4.5 && pig.posY == 80 && pig.posZ == 4.5 && pig.dimension == 0, "altar placement wins");
        require(pig.motionX == 0 && pig.motionY == 0 && pig.motionZ == 0, "base and copied motion ignored");
        require(pig.getHealth() == pig.getMaxHealth() && pig.getHealth() > 0, "fresh default health retained");
        require(
            !new UUID(0, 0).equals(pig.getUniqueID()) && !new UUID(1, 2).equals(pig.getUniqueID()),
            "fresh UUID survives base, copied and legacy Forge NBT");
        UUID first = pig.getUniqueID();
        pig.setDead();
        require(recipe.spawnOutput(world, 7.5, 80, 4.5, Collections.singletonList(input)), "second spawn");
        require(!first.equals(lastSpawn.getUniqueID()), "recipe does not clone entity identity");
        require(untouched.equals(input.getTagCompound()) && input.stackSize == 1, "input NBT and count untouched");
        lastSpawn.setDead();
        input.setTagCompound(copied);
        AltarRecipe all = AltarRecipe.ofEntity("smoke:all", 0, "Pig", null, carrot, "", carrot);
        require(all.spawnOutput(world, 9.5, 80, 4.5, Collections.singletonList(input)), "whole root copied");
        require("copied-pig".equals(((EntityPig) lastSpawn).getCustomNameTag()), "whole-tag value");
        lastSpawn.setDead();
        world.setBlock(11, 80, 4, Blocks.stone);
        require(!all.spawnOutput(world, 11.5, 80, 4.5, Collections.singletonList(input)), "blocked entity rejected");
        try {
            AltarRecipe.ofEntity("smoke:invalid", 0, "missing:entity", null, null, "", carrot);
            throw new AssertionError("invalid entity accepted");
        } catch (IllegalArgumentException expected) {
            require(
                expected.getMessage()
                    .contains("entity"),
                "invalid ID diagnosed");
        }
        System.out.println("ALTAR_ENTITY_NBT_UUID_COLLISION_PASS");
    }

    private void noSpawnSideEffects(WorldServer world) {
        AltarIngredient carrot = AltarIngredient.of(Items.carrot, 0);
        AltarRecipe recipe = AltarRecipe
            .ofEntity("smoke:side_effect", 0, "tlm_altar_entity_smoke.side_effect_pig", null, null, "", carrot);
        ItemStack input = new ItemStack(Items.carrot);
        int before = liveItems(world);
        SpawnSideEffectPig.spawnInitializations = 0;
        require(recipe.spawnOutput(world, 17.5, 80, 4.5, Collections.singletonList(input)), "custom pig output");
        require(
            lastSpawn instanceof SpawnSideEffectPig && ((EntityPig) lastSpawn).getHealth() > 0,
            "custom entity uses healthy constructor defaults");
        lastSpawn.setDead();
        cancelPig = true;
        try {
            require(
                !recipe.spawnOutput(world, 19.5, 80, 4.5, Collections.singletonList(input)),
                "custom pig cancellation");
        } finally {
            cancelPig = false;
        }
        world.setBlock(21, 80, 4, Blocks.stone);
        require(!recipe.spawnOutput(world, 21.5, 80, 4.5, Collections.singletonList(input)), "custom pig blocked");
        require(
            SpawnSideEffectPig.spawnInitializations == 0 && liveItems(world) == before && input.stackSize == 1,
            "success, cancellation and collision never run side-effectful spawn initialization");
        AltarRecipe broken = AltarRecipe.ofEntity("smoke:bad_nbt", 0, "Pig", malformedData(), null, "", carrot);
        require(
            !broken.spawnOutput(world, 23.5, 80, 4.5, Collections.singletonList(input)),
            "bad vanilla NBT fails closed");
        require(liveItems(world) == before && input.stackSize == 1, "bad NBT has no output or input mutation");
        System.out.println(
            "ALTAR_ENTITY_NO_SPAWN_SIDE_EFFECT_PASS success=true cancel=true collision=true malformedNbt=true");
    }

    private void hangingOutputs(WorldServer world) {
        AltarIngredient carrot = AltarIngredient.of(Items.carrot, 0);
        ItemStack input = new ItemStack(Items.carrot);
        for (int direction = 0; direction < 4; direction++) {
            int x = 26 + direction * 3;
            world.setBlock(x, 80, 8, Blocks.stone);
            NBTTagCompound data = new NBTTagCompound();
            if (direction > 0) data.setByte("Direction", (byte) direction);
            data.setInteger("TileX", -500);
            data.setInteger("TileY", -500);
            data.setInteger("TileZ", -500);
            AltarRecipe recipe = AltarRecipe
                .ofEntity("smoke:painting_" + direction, 0, "Painting", data, null, "", carrot);
            require(
                recipe.spawnOutput(world, x + 0.5, 80, 8.5, Collections.singletonList(input)),
                "painting surface " + direction);
            EntityPainting painting = (EntityPainting) lastSpawn;
            require(
                painting.art == EntityPainting.EnumArt.Kebab && painting.hangingDirection == direction,
                "painting default art and chosen direction");
            require(
                painting.field_146063_b == x && painting.field_146064_c == 80
                    && painting.field_146062_d == 8
                    && painting.onValidSurface(),
                "painting anchor fixed to altar output");
            painting.setDead();
        }
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setByte("Dir", (byte) 0);
        world.setBlock(38, 80, 8, Blocks.stone);
        AltarRecipe legacyPainting = AltarRecipe.ofEntity("smoke:legacy_dir", 0, "Painting", legacy, null, "", carrot);
        require(
            legacyPainting.spawnOutput(world, 38.5, 80, 8.5, Collections.singletonList(input)),
            "legacy direction surface");
        require(((EntityHanging) lastSpawn).hangingDirection == 2, "legacy Dir overrides default Direction");
        lastSpawn.setDead();
        NBTTagCompound frameData = new NBTTagCompound();
        frameData.setByte("Direction", (byte) 3);
        frameData.setTag("Item", new ItemStack(Items.diamond).writeToNBT(new NBTTagCompound()));
        world.setBlock(41, 80, 8, Blocks.stone);
        AltarRecipe frame = AltarRecipe.ofEntity("smoke:frame", 0, "ItemFrame", frameData, null, "", carrot);
        require(frame.spawnOutput(world, 41.5, 80, 8.5, Collections.singletonList(input)), "item frame surface");
        require(
            lastSpawn instanceof EntityItemFrame && ((EntityItemFrame) lastSpawn).onValidSurface()
                && ((EntityItemFrame) lastSpawn).getDisplayedItem()
                    .getItem() == Items.diamond,
            "item frame item and bounds");
        lastSpawn.setDead();
        require(
            !frame.spawnOutput(world, 44.5, 80, 8.5, Collections.singletonList(input)),
            "unsupported hanging entity rejected");
        frameData.setByte("Direction", (byte) 4);
        AltarRecipe invalid = AltarRecipe.ofEntity("smoke:bad_direction", 0, "Painting", frameData, null, "", carrot);
        require(
            !invalid.spawnOutput(world, 41.5, 80, 8.5, Collections.singletonList(input)),
            "invalid hanging direction rejected");
        world.setBlock(47, 80, 8, Blocks.fence);
        AltarRecipe knotRecipe = AltarRecipe.ofEntity("smoke:knot", 0, "LeashKnot", null, null, "", carrot);
        require(knotRecipe.spawnOutput(world, 47.2, 80.1, 8.8, Collections.singletonList(input)), "fence knot output");
        EntityLeashKnot knot = (EntityLeashKnot) lastSpawn;
        EntityLeashKnot vanilla = new EntityLeashKnot(world, 47, 80, 8);
        require(
            knot.onValidSurface() && knot.field_146063_b == 47 && knot.field_146064_c == 80 && knot.field_146062_d == 8,
            "knot fence anchor fixed to output");
        require(
            knot.posX == vanilla.posX && knot.posY == vanilla.posY
                && knot.posZ == vanilla.posZ
                && knot.boundingBox.minX == vanilla.boundingBox.minX
                && knot.boundingBox.maxY == vanilla.boundingBox.maxY,
            "knot uses exact vanilla constructor position and bounds");
        require(
            !knotRecipe.spawnOutput(world, 47.5, 80, 8.5, Collections.singletonList(input)),
            "duplicate knot rejected");
        require(
            !knotRecipe.spawnOutput(world, 50.5, 80, 8.5, Collections.singletonList(input)),
            "knot without fence rejected");
        knot.setDead();
        require(input.stackSize == 1, "all direct hanging probes preserve input count");
        System.out.println(
            "ALTAR_ENTITY_HANGING_PASS paintingDirections=4 defaultArt=true legacyDir=true frame=true knot=true invalidSurface=true");
    }

    private void scriptedRecipes(WorldServer world) {
        require(
            AltarRecipes.getRecipes()
                .size() == 45,
            "43 builtins + two ZenScript recipes");
        for (int reload = 0; reload < 2; reload++) {
            MineTweakerImplementationAPI.reload();
            require(
                AltarRecipes.getRecipes()
                    .size() == 45,
                "reload replaces without duplicate recipes");
        }
        AltarRecipe item = recipe("smoke:entity_item");
        ItemStack shown = item.getDisplayOutput();
        require(
            item.isItemCraft() && shown.getItem() == Items.diamond && shown.stackSize == 2,
            "Item entity recipe exposes its real item output");
        shown.stackSize = 64;
        require(item.getDisplayOutput().stackSize == 2, "display output is defensive copy");
        require(
            item.spawnOutput(world, 14.5, 80, 4.5, Collections.singletonList(new ItemStack(Items.stick))),
            "scripted item entity");
        require(lastSpawn instanceof EntityItem, "non-living arbitrary entity");
        ItemStack output = ((EntityItem) lastSpawn).getEntityItem();
        require(output.getItem() == Items.diamond && output.stackSize == 2, "script IData parsed and applied");
        lastSpawn.setDead();
        System.out.println("ALTAR_ENTITY_ZENSCRIPT_RELOAD_PASS");
    }

    private void actualAltar(WorldServer world) {
        FakePlayer player = new FakePlayer(world, new GameProfile(UUID.randomUUID(), "AltarSmoke"));
        int ox = 48, oy = 80, oz = 48;
        MultiBlockAltar builder = new MultiBlockAltar();
        ForgeDirection direction = ForgeDirection.WEST;
        MultiBlockStructure structure = builder.getStructure(direction);
        for (int x = 0; x < 8; x++) for (int y = 0; y < 6; y++) for (int z = 0; z < 8; z++) {
            int cell = structure.get(x, y, z);
            if (cell == MultiBlockStructure.TORII) world.setBlock(ox + x, oy + y, oz + z, Blocks.wool, 14, 3);
            if (cell == MultiBlockStructure.PILLAR) world.setBlock(ox + x, oy + y, oz + z, Blocks.log, 1, 3);
        }
        require(builder.isMatch(world, ox, oy, oz, direction, structure), "altar shape");
        builder.build(world, ox, oy, oz, direction, structure);
        int[] origin = builder.getCenterOffset(direction);
        TileEntityAltar core = (TileEntityAltar) world.getTileEntity(ox - origin[0], oy - origin[1], oz - origin[2]);
        int[] positions = core.getCanPlaceItemPosList();
        TileEntityAltar slot = (TileEntityAltar) world.getTileEntity(positions[0], positions[1], positions[2]);
        PowerCapability.set(player, 1);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.carrot));
        cancelPig = true;
        ModBlocks.ALTAR.onBlockActivated(world, positions[0], positions[1], positions[2], player, 1, 0, 0, 0);
        require(PowerCapability.get(player) == 1 && slot.getStorageItem() != null, "canceled spawn retains cost/input");
        cancelPig = false;
        AltarIngredient carrot = AltarIngredient.of(Items.carrot, 0);
        cancelPig = true;
        try {
            failedAltar(
                world,
                player,
                positions,
                slot,
                AltarRecipe
                    .ofEntity("smoke:pig", 0.1F, "tlm_altar_entity_smoke.side_effect_pig", null, null, "", carrot));
        } finally {
            cancelPig = false;
        }
        failedAltar(
            world,
            player,
            positions,
            slot,
            AltarRecipe.ofEntity("smoke:pig", 0.1F, "Pig", malformedData(), null, "", carrot));
        failedAltar(
            world,
            player,
            positions,
            slot,
            AltarRecipe.ofEntity("smoke:pig", 0.1F, "Painting", null, null, "", carrot));
        require(SpawnSideEffectPig.spawnInitializations == 0, "failed real altar has no initialization side effects");
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.stick));
        ModBlocks.ALTAR.onBlockActivated(world, positions[0], positions[1], positions[2], player, 1, 0, 0, 0);
        require(
            Math.abs(PowerCapability.get(player) - 0.9F) < 0.0001F && slot.getStorageItem() == null,
            "successful entity craft spends once");
        require(lastSpawn instanceof EntityPig && ((EntityPig) lastSpawn).getSaddled(), "real altar uses custom data");
        System.out.println("ALTAR_ENTITY_REAL_ALTAR_CONSERVATION_PASS");
    }

    private void placeholderOutputs(WorldServer world) {
        EntityPlayerMP player = placeholderPlayer(world);
        world.setBlock(24, 79, 24, Blocks.stone);
        for (int y = 80; y <= 82; y++) world.setBlockToAir(24, y, 24);
        for (boolean creative : new boolean[] { false, true }) {
            player.theItemInWorldManager
                .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
            ItemStack source = placeholder("smoke:pig");
            NBTTagCompound original = (NBTTagCompound) source.getTagCompound()
                .copy();
            int attempts = pigJoinAttempts;
            require(usePlaceholder(player, source, 1), "native placeholder entity spawn");
            require(source.stackSize == (creative ? 1 : 0), "native manager restores only creative placeholder count");
            require(original.equals(source.getTagCompound()), "successful placeholder preserves recipe NBT");
            require(pigJoinAttempts == attempts + 1 && lastSpawn instanceof EntityPig, "one pig spawn attempt");
            EntityPig pig = (EntityPig) lastSpawn;
            require(pig.getSaddled(), "placeholder applies scripted recipe entity NBT without copying ingredients");
            require(pig.posX == 24.5 && pig.posY == 80 && pig.posZ == 24.5, "placeholder spawns above clicked block");
            require(world.loadedEntityList.contains(pig), "successful placeholder output enters the real world");
            pig.setDead();

            source = placeholder("smoke:pig");
            ItemStack unchanged = source.copy();
            attempts = pigJoinAttempts;
            cancelPig = true;
            try {
                require(!usePlaceholder(player, source, 1), "canceled placeholder spawn fails");
            } finally {
                cancelPig = false;
            }
            require(pigJoinAttempts == attempts + 1, "Forge receives the actual canceled output");
            require(!world.loadedEntityList.contains(lastSpawn), "canceled placeholder output never enters the world");
            require(ItemStack.areItemStacksEqual(unchanged, source), "canceled spawn preserves count and recipe NBT");
        }

        player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        ItemStack source = placeholder("smoke:pig");
        int attempts = pigJoinAttempts;
        for (int side : new int[] { 0, 2, 3, 4, 5 }) {
            require(!usePlaceholder(player, source, side), "non-top face rejects placeholder output");
        }
        require(source.stackSize == 1 && pigJoinAttempts == attempts, "non-top faces preserve item without spawning");
        for (String id : new String[] { null, "smoke:missing", "smoke:entity_item" }) {
            source = placeholder(id);
            ItemStack unchanged = source.copy();
            require(!usePlaceholder(player, source, 1), "missing or non-entity recipe rejected");
            require(ItemStack.areItemStacksEqual(unchanged, source), "rejected recipe preserves exact item");
        }
        source = placeholder("smoke:pig");
        source.stackSize = 0;
        require(!usePlaceholder(player, source, 1), "empty placeholder cannot spawn another entity");
        require(pigJoinAttempts == attempts, "invalid recipe and empty item never attempt entity creation");

        world.setBlock(24, 80, 24, Blocks.stone);
        source = placeholder("smoke:pig");
        require(!usePlaceholder(player, source, 1), "blocked placeholder output fails collision check");
        require(source.stackSize == 1 && pigJoinAttempts == attempts, "blocked spawn preserves item before Forge join");
        world.setBlockToAir(24, 80, 24);

        int before = maidAttempts;
        source = placeholder("spawn_box");
        require(usePlaceholder(player, source, 1), "builtin summoning-box placeholder");
        require(
            source.stackSize == 0 && lastSpawn instanceof EntityBox,
            "box placeholder creates one box and spends once");
        EntityBox box = (EntityBox) lastSpawn;
        require(box.riddenByEntity == null && maidAttempts == before, "closed box defers passenger creation");
        cancelMaid = true;
        try {
            box.interactFirst(player);
            require(box.getStage() == EntityBox.CLOSED && maidAttempts == before + 1, "rejected release stays closed");
        } finally {
            cancelMaid = false;
        }
        box.interactFirst(player);
        require(box.getStage() == EntityBox.OPEN && lastSpawn instanceof EntityMaid, "retry releases maid");
        Entity released = lastSpawn;
        box.interactFirst(player);
        require(box.getStage() == EntityBox.COLLAPSED && maidAttempts == before + 2, "no duplicate maid");
        released.setDead();
        box.setDead();
        source = placeholder("reborn_maid");
        require(usePlaceholder(player, source, 1), "maid placeholder has no altar ingredient inventory");
        require(source.stackSize == 0 && lastSpawn instanceof EntityMaid, "maid placeholder creates a fresh maid");
        require(
            ((EntityMaid) lastSpawn).getHealth() > 0 && !((EntityMaid) lastSpawn).isTamed(),
            "fresh maid is healthy and ownerless");
        lastSpawn.setDead();
        require(
            !recipe("reborn_maid").spawnOutput(world, 24.5, 80, 24.5, Collections.<ItemStack>emptyList()),
            "actual altar inventory still requires the film to copy");
        ItemStack film = new ItemStack(ModItems.FILM);
        before = maidAttempts;
        require(
            !recipe("reborn_maid").spawnOutput(world, 24.5, 80, 24.5, Collections.singletonList(film)),
            "blank film cannot create a free maid");
        require(maidAttempts == before && !film.hasTagCompound() && film.stackSize == 1, "blank film remains intact");
        System.out.println("ALTAR_BOX_RETRY_AND_BLANK_FILM_PASS");
        System.out.println(
            "ALTAR_ENTITY_PLACEHOLDER_PASS nativePlayerEntry=true survival=true creative=true cancel=true invalidRecipe=true topFaceOnly=true collision=true box=true maid=true");
    }

    private static ItemStack placeholder(String recipeId) {
        ItemStack stack = new ItemStack(ModItems.ENTITY_PLACEHOLDER);
        if (recipeId != null) ItemEntityPlaceholder.setRecipeId(stack, recipeId);
        return stack;
    }

    private static boolean usePlaceholder(EntityPlayerMP player, ItemStack source, int side) {
        player.inventory.setInventorySlotContents(0, source);
        return player.theItemInWorldManager
            .activateBlockOrUseItem(player, player.worldObj, source, 24, 79, 24, side, 0.5F, 1.0F, 0.5F);
    }

    private static EntityPlayerMP placeholderPlayer(WorldServer world) {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "PlaceholderSmoke"),
            new ItemInWorldManager(world));
        player.setPosition(24.5, 80, 20.5);
        player.inventory.currentItem = 0;
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        return player;
    }

    private static void failedAltar(WorldServer world, FakePlayer player, int[] positions, TileEntityAltar slot,
        AltarRecipe failed) {
        Runnable undo = AltarRecipes.editRecipe("smoke:pig", failed);
        try {
            player.inventory.setInventorySlotContents(0, new ItemStack(Items.stick));
            ModBlocks.ALTAR.onBlockActivated(world, positions[0], positions[1], positions[2], player, 1, 0, 0, 0);
            require(
                PowerCapability.get(player) == 1 && slot.getStorageItem() != null
                    && slot.getStorageItem()
                        .getItem() == Items.carrot
                    && slot.getStorageItem().stackSize == 1,
                "failed entity initialization/surface retains exact real altar input and P cost");
        } finally {
            undo.run();
        }
    }

    private static NBTTagCompound malformedData() {
        NBTTagCompound data = new NBTTagCompound();
        NBTTagList chances = new NBTTagList();
        // Vanilla 1.7.10 reads every DropChances element into a fixed five-slot array.
        for (int i = 0; i < 6; i++) chances.appendTag(new NBTTagFloat(0));
        data.setTag("DropChances", chances);
        return data;
    }

    private static NBTTagList vector(double x, double y, double z) {
        NBTTagList vector = new NBTTagList();
        vector.appendTag(new NBTTagDouble(x));
        vector.appendTag(new NBTTagDouble(y));
        vector.appendTag(new NBTTagDouble(z));
        return vector;
    }

    private static int liveItems(WorldServer world) {
        int count = 0;
        for (Object value : world.loadedEntityList)
            if (value instanceof EntityItem && !((Entity) value).isDead) count++;
        return count;
    }

    public static final class SpawnSideEffectPig extends EntityPig {

        private static int spawnInitializations;

        public SpawnSideEffectPig(World world) {
            super(world);
        }

        @Override
        public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
            spawnInitializations++;
            worldObj.spawnEntityInWorld(new EntityItem(worldObj, posX, posY, posZ, new ItemStack(Items.diamond)));
            return super.onSpawnWithEgg(data);
        }
    }

    private static AltarRecipe recipe(String id) {
        for (AltarRecipe recipe : AltarRecipes.getRecipes()) if (id.equals(recipe.getId())) return recipe;
        throw new AssertionError("missing script recipe " + id);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
