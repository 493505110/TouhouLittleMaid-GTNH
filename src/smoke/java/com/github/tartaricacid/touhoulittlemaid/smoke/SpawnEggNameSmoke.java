package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.ContainerRepair;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityEvent;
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

/** MIT. Real anvil output and native block-use routing exercise both production spawn eggs. */
@Mod(
    modid = "tlm_spawn_egg_name_smoke",
    name = "Spawn egg name smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class SpawnEggNameSmoke {

    private final List<Entity> created = new ArrayList<Entity>();
    private WorldServer world;
    private EntityPlayerMP player;
    private ItemStack source;
    private EntityLiving joined;
    private int ticks, checks, scenarios, interactEvents, joinEvents;
    private long fairySeed = -1, rickSeed;
    private boolean placing, cancelInteraction, cancelJoin, done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        try {
            prepare();
            for (boolean fairy : new boolean[] { false, true }) {
                for (boolean creative : new boolean[] { false, true }) {
                    placed(fairy, creative, true, 1);
                    placed(fairy, creative, false, 5);
                }
                surface(fairy, "slab-top");
                surface(fairy, "upper-slab-top");
                surface(fairy, "slab-side");
                surface(fairy, "torch");
                surface(fairy, "snow-side");
                surface(fairy, "fence-top");
                refused(fairy, false);
                refused(fairy, true);
                blocked(fairy);
                overlap(fairy);
                boat(fairy, 1, false);
                boat(fairy, 5, false);
                boat(fairy, 1, true);
            }
            require(scenarios == 34, "all named/default, surface, entity collision and refusal scenarios completed");
            System.out.println(
                "SPAWN_EGG_NAME_PASS scenarios=" + scenarios
                    + " checks="
                    + checks
                    + " anvil=native blockUse=ItemInWorldManager eggs=maid/fairy modes=survival/creative"
                    + " fairyInitializer=rick sourceNbt=true entityNbt=true forge=interact/join");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("SPAWN_EGG_NAME_FAIL " + failure);
            complete("FAIL");
        }
    }

    @SubscribeEvent
    public void constructing(EntityEvent.EntityConstructing event) {
        // Select an actual initializer path, without replacing the production entity or spawn hook.
        if (fairySeed >= 0 && event.entity instanceof EntityFairy) {
            ((EntityFairy) event.entity).getRNG()
                .setSeed(fairySeed);
        }
    }

    @SubscribeEvent
    public void interact(PlayerInteractEvent event) {
        if (!placing || event.entityPlayer != player || event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK)
            return;
        ++interactEvents;
        if (cancelInteraction) event.setCanceled(true);
    }

    @SubscribeEvent
    public void join(EntityJoinWorldEvent event) {
        if (!placing || event.world != world
            || !(event.entity instanceof EntityMaid || event.entity instanceof EntityFairy)) return;
        ++joinEvents;
        joined = (EntityLiving) event.entity;
        created.add(joined);
        if (cancelJoin) event.setCanceled(true);
    }

    private void prepare() {
        MinecraftServer server = MinecraftServer.getServer();
        world = server.worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.theChunkProviderServer.loadChunk(2, 2);
        world.setBlock(36, 80, 38, Blocks.anvil);
        player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "SpawnEggNames"),
            new ItemInWorldManager(world));
        player.setPosition(38.5, 80, 40.5);
        player.inventory.currentItem = 0;
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        rickSeed = -1;
        for (long seed = 0; seed < 1000; ++seed) {
            fairySeed = seed;
            EntityFairy probe = new EntityFairy(world);
            probe.onSpawnWithEgg(null);
            if ("rick".equals(probe.getCustomNameTag())) {
                rickSeed = seed;
                break;
            }
        }
        fairySeed = -1;
        require(rickSeed >= 0, "find reproducible real fairy initializer easter egg");
    }

    private void reset(boolean fairy, boolean creative, boolean named) {
        for (Entity entity : created) world.removeEntity(entity);
        created.clear();
        joined = null;
        placing = cancelInteraction = cancelJoin = false;
        interactEvents = joinEvents = 0;
        player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        player.inventory.setItemStack(null);
        player.experienceLevel = 1000;
        player.openContainer = player.inventoryContainer;
        Item item = fairy ? ModItems.FAIRY_SPAWN_EGG : ModItems.MAID_SPAWN_EGG;
        source = new ItemStack(item, 3);
        NBTTagCompound extra = new NBTTagCompound();
        extra.setString("UnrelatedEggData", "keep-me");
        source.setTagCompound(extra);
        if (named) source = rename(source, fairy ? "妖精蛋 Anvil \u00a7bBlue" : "女仆蛋 Anvil \u00a76Gold");
        player.inventory.setInventorySlotContents(0, source);
        fairySeed = fairy ? rickSeed : -1;
        for (int x = 39; x <= 43; ++x) {
            for (int y = 80; y <= 84; ++y) {
                for (int z = 39; z <= 42; ++z) world.setBlockToAir(x, y, z);
            }
        }
        world.setBlock(40, 80, 40, Blocks.stone);
    }

    private ItemStack rename(ItemStack original, String name) {
        ContainerRepair anvil = new ContainerRepair(player.inventory, world, 36, 80, 38, player);
        player.openContainer = anvil;
        anvil.getSlot(0)
            .putStack(original);
        anvil.updateItemName(name);
        require(
            anvil.maximumCost > 0 && anvil.getSlot(2)
                .canTakeStack(player),
            "native anvil offers renamed egg output");
        anvil.slotClick(2, 0, 0, player);
        ItemStack output = player.inventory.getItemStack();
        require(
            output != null && output.hasDisplayName() && name.equals(output.getDisplayName()),
            "take actual renamed anvil output");
        require(
            output.stackSize == original.stackSize && anvil.getSlot(0)
                .getStack() == null,
            "anvil moves the whole egg stack once");
        require(
            "keep-me".equals(
                output.getTagCompound()
                    .getString("UnrelatedEggData")),
            "anvil preserves unrelated source NBT");
        player.inventory.setItemStack(null);
        player.openContainer = player.inventoryContainer;
        return output;
    }

    private boolean use(int side) {
        placing = true;
        try {
            return player.theItemInWorldManager
                .activateBlockOrUseItem(player, world, source, 40, 80, 40, side, 0.5F, 1, 0.5F);
        } finally {
            placing = false;
            fairySeed = -1;
        }
    }

    private void placed(boolean fairy, boolean creative, boolean named, int side) {
        reset(fairy, creative, named);
        ItemStack original = source.copy();
        require(use(side), "native block-use succeeds");
        require(interactEvents == 1 && joinEvents == 1 && joined != null, "one block interaction and one entity spawn");
        require(
            joined.getClass() == (fairy ? EntityFairy.class : EntityMaid.class),
            "spawn uses exact production entity type");
        require(
            world.loadedEntityList.contains(joined) && world.getEntityByID(joined.getEntityId()) == joined,
            "spawn is indexed in actual world");
        String expected = named ? original.getDisplayName() : fairy ? "rick" : "";
        require(
            expected.equals(joined.getCustomNameTag()),
            "spawn inherits egg name after initialization, or keeps default name");
        require(joined.hasCustomNameTag() == !expected.isEmpty(), "entity custom-name flag follows actual stored name");
        require(source.stackSize == (creative ? 3 : 2), "successful survival use consumes exactly one egg");
        require(
            ItemStack.areItemStackTagsEqual(original, source),
            "source quantity changes preserve name and unrelated NBT");
        require(
            joined.posX == (side == 1 ? 40.5 : 41.5) && joined.posY == (side == 1 ? 81 : 80) && joined.posZ == 40.5,
            "native clicked face determines spawn location");
        NBTTagCompound saved = new NBTTagCompound();
        joined.writeToNBT(saved);
        EntityLiving loaded = fairy ? new EntityFairy(world) : new EntityMaid(world);
        loaded.readFromNBT(saved);
        require(expected.equals(loaded.getCustomNameTag()), "spawn name survives actual entity NBT round trip");
        if (fairy) {
            int bonuses = 0;
            for (AttributeModifier modifier : joined.getEntityAttribute(SharedMonsterAttributes.followRange)
                .func_111122_c()) {
                if ("Random spawn bonus".equals(modifier.getName())) ++bonuses;
            }
            require(bonuses == 1, "fairy normal spawn initialization executes once");
        }
        scenario("placed fairy=" + fairy + " creative=" + creative + " named=" + named + " side=" + side);
    }

    private void refused(boolean fairy, boolean atJoin) {
        reset(fairy, false, true);
        ItemStack original = source.copy();
        cancelJoin = atJoin;
        cancelInteraction = !atJoin;
        require(use(1) == atJoin, "only block-interaction cancellation prevents the upstream item-use branch");
        require(interactEvents == 1 && joinEvents == (atJoin ? 1 : 0), "refusal reaches only intended native hooks");
        require(
            player.getHeldItem() == source && source.stackSize == (atJoin ? 2 : 3)
                && ItemStack.areItemStackTagsEqual(original, source),
            "join cancellation consumes the created entity's egg; block cancellation preserves it");
        if (atJoin) {
            require(
                joined != null && !world.loadedEntityList.contains(joined)
                    && world.getEntityByID(joined.getEntityId()) == null,
                "rejected candidate is absent from world indexes");
        }
        scenario("refused fairy=" + fairy + " atJoin=" + atJoin);
    }

    private void blocked(boolean fairy) {
        reset(fairy, false, true);
        ItemStack original = source.copy();
        world.setBlock(40, 81, 40, Blocks.stone);
        require(use(1), "solid target cell raises the entity onto its surface");
        require(
            interactEvents == 1 && joinEvents == 1 && joined.posY == 82,
            "solid target surface determines initial feet height");
        require(
            ItemStack.areItemStackTagsEqual(original, source) && source.stackSize == 2,
            "raised placement preserves source name and NBT and consumes once");
        scenario("blocked fairy=" + fairy);
    }

    private void surface(boolean fairy, String shape) {
        reset(fairy, false, true);
        int side = 1;
        double expectedX = 40.5, expectedY = 81;
        if (shape.equals("slab-top")) {
            world.setBlock(40, 80, 40, Blocks.stone_slab, 0, 3);
            expectedY = 80.5;
        } else if (shape.equals("upper-slab-top")) {
            world.setBlock(40, 80, 40, Blocks.stone_slab, 8, 3);
        } else if (shape.equals("slab-side")) {
            world.setBlock(41, 80, 40, Blocks.stone_slab, 0, 3);
            side = 5;
            expectedX = 41.5;
            expectedY = 80.5;
        } else if (shape.equals("torch")) {
            world.setBlock(40, 79, 40, Blocks.stone);
            world.setBlock(40, 80, 40, Blocks.torch, 5, 3);
            side = 5;
            expectedY = 80;
        } else if (shape.equals("snow-side")) {
            world.setBlock(40, 79, 40, Blocks.stone);
            world.setBlock(40, 80, 40, Blocks.snow_layer, 4, 3);
            side = 5;
            expectedX = 41.5;
            expectedY = 80;
        } else if (shape.equals("fence-top")) {
            world.setBlock(40, 80, 40, Blocks.fence);
            expectedY = 81.5;
        } else throw new AssertionError(shape);
        require(use(side) && joined != null, "native egg use handles " + shape);
        require(
            joined.posX == expectedX && joined.posY == expectedY && joined.posZ == 40.5,
            "actual initial coordinates follow clicked collision shape and downward surface offset: " + shape);
        require(
            source.stackSize == 2 && source.getDisplayName()
                .equals(joined.getCustomNameTag()),
            "surface placement preserves name and consumes once");
        scenario("surface fairy=" + fairy + " shape=" + shape);
    }

    private void overlap(boolean fairy) {
        reset(fairy, false, true);
        EntityMaid existing = new EntityMaid(world);
        existing.setPosition(40.5, 81, 40.5);
        require(world.spawnEntityInWorld(existing), "overlap fixture occupies real target cell");
        created.add(existing);
        require(
            use(1) && joined != null && joined != existing,
            "upstream egg creates a second entity in occupied cell");
        require(
            joined.posX == existing.posX && joined.posY == existing.posY && joined.posZ == existing.posZ,
            "ordinary living entity has no solid collision surface for placement offset");
        require(source.stackSize == 2, "overlapping successful placement consumes once");
        scenario("overlap fairy=" + fairy);
    }

    private void boat(boolean fairy, int side, boolean dead) {
        reset(fairy, false, true);
        double x = side == 1 ? 40.5 : 41.5;
        double floor = side == 1 ? 81 : 80;
        EntityBoat boat = new EntityBoat(world);
        boat.setPosition(x, floor + boat.yOffset, 40.5);
        require(world.spawnEntityInWorld(boat), "real boat occupies the target cell");
        created.add(boat);
        require(boat.getBoundingBox() == boat.boundingBox, "native boat exposes its solid collision surface");
        double top = boat.boundingBox.maxY;
        if (dead) boat.setDead();
        require(use(side) && joined != null, "native egg use constructs entity beside solid boat");
        require(
            joined.posX == x && joined.posY == (dead ? floor : top) && joined.posZ == 40.5,
            "live boat raises initial feet to solid top; dead boat does not affect offset");
        require(source.stackSize == 2, "boat surface placement consumes one egg");
        scenario("boat fairy=" + fairy + " side=" + side + " dead=" + dead);
    }

    private void require(boolean condition, String message) {
        ++checks;
        if (!condition) throw new AssertionError(message);
    }

    private void scenario(String message) {
        ++scenarios;
        System.out.println("SPAWN_EGG_NAME_CASE " + message + " PASS");
    }

    private void complete(String result) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write spawn egg name result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
