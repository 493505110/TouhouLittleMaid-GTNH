package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.BlockDispenser;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. The actual dispenser receives a redstone edge and runs its scheduled world tick. */
@Mod(
    modid = "tlm_spawn_egg_dispenser_smoke",
    name = "Spawn egg dispenser smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class SpawnEggDispenserSmoke {

    private final List<Case> cases = new ArrayList<Case>();
    private final List<Entity> spawned = new ArrayList<Entity>();
    private WorldServer world;
    private TileEntityDispenser dispenser;
    private Case current;
    private ItemStack original, source;
    private EntityLiving candidate;
    private EntityBoat boat;
    private double boatTop;
    private double joinedX, joinedY, joinedZ;
    private int ticks, caseTick, cursor, checks, joins, drops, powerX, powerY;
    private boolean started, done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void join(EntityJoinWorldEvent event) {
        if (!started || done || current == null || event.world != world) return;
        if (event.entity instanceof EntityMaid || event.entity instanceof EntityFairy) {
            ++joins;
            candidate = (EntityLiving) event.entity;
            joinedX = candidate.posX;
            joinedY = candidate.posY;
            joinedZ = candidate.posZ;
            if (boat != null) boatTop = boat.boundingBox.maxY;
            spawned.add(candidate);
            if (current.cancel) event.setCanceled(true);
        } else if (event.entity instanceof EntityItem) {
            ++drops;
            spawned.add(event.entity);
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        try {
            if (!started) {
                prepare();
                startCase();
                return;
            }
            if (++caseTick == 4) checkPulse();
            if (caseTick < 9) return;
            require(joins == 1 && drops == 0, "held redstone does not dispense twice");
            System.out.println("SPAWN_EGG_DISPENSER_CASE " + current + " PASS");
            ++cursor;
            if (cursor < cases.size()) startCase();
            else {
                System.out.println(
                    "SPAWN_EGG_DISPENSER_PASS scenarios=" + cases.size()
                        + " checks="
                        + checks
                        + " pulse=redstoneScheduledTick directions=6 names=custom/default"
                        + " joinCancel=consumes collision=surfaceOffset sourceNbt=true");
                complete("PASS");
            }
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("SPAWN_EGG_DISPENSER_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void prepare() {
        world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.theChunkProviderServer.loadChunk(2, 2);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        for (boolean fairy : new boolean[] { false, true }) {
            for (int side = 0; side < 6; ++side) {
                cases.add(new Case(fairy, side, true, false, false, 3));
                cases.add(new Case(fairy, side, false, false, false, 3));
            }
            cases.add(new Case(fairy, 5, true, true, false, 3));
            cases.add(new Case(fairy, 5, true, false, true, 3));
            cases.add(new Case(fairy, 5, true, false, false, 1));
            cases.add(new Case(fairy, 5, true, false, false, 3, true));
            cases.add(new Case(fairy, 1, true, false, false, 3, true));
        }
        started = true;
    }

    private void startCase() {
        current = null;
        if (dispenser != null) {
            for (int slot = 0; slot < dispenser.getSizeInventory(); ++slot)
                dispenser.setInventorySlotContents(slot, null);
        }
        for (Entity entity : spawned) world.removeEntity(entity);
        spawned.clear();
        for (int x = 37; x <= 43; ++x) {
            for (int y = 87; y <= 94; ++y) {
                for (int z = 37; z <= 43; ++z) world.setBlockToAir(x, y, z);
            }
        }
        current = cases.get(cursor);
        caseTick = joins = drops = 0;
        candidate = null;
        boat = null;
        world.setBlock(40, 90, 40, Blocks.dispenser, current.side, 3);
        // onBlockAdded may choose a horizontal orientation, so set the requested native metadata afterward.
        world.setBlockMetadataWithNotify(40, 90, 40, current.side, 2);
        dispenser = (TileEntityDispenser) world.getTileEntity(40, 90, 40);
        require(dispenser != null, "actual dispenser tile exists");
        source = new ItemStack(current.fairy ? ModItems.FAIRY_SPAWN_EGG : ModItems.MAID_SPAWN_EGG, current.count);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("DispenserMarker", "retain");
        source.setTagCompound(tag);
        if (current.named) source.setStackDisplayName("Dispensed \u00a7b蛋 " + cursor);
        original = source.copy();
        dispenser.setInventorySlotContents(0, source);
        EnumFacing facing = BlockDispenser.func_149937_b(current.side);
        if (current.slab)
            world.setBlock(40 + facing.getFrontOffsetX(), 90, 40 + facing.getFrontOffsetZ(), Blocks.stone_slab, 0, 3);
        if (current.boat) {
            int targetX = 40 + facing.getFrontOffsetX();
            int targetY = 90 + facing.getFrontOffsetY();
            int targetZ = 40 + facing.getFrontOffsetZ();
            if (current.side != 1) world.setBlock(targetX, targetY - 1, targetZ, Blocks.stone);
            boat = new EntityBoat(world);
            boat.setPosition(targetX + .5, targetY + boat.yOffset, targetZ + .5);
            require(world.spawnEntityInWorld(boat), "real solid boat is present before redstone pulse");
            spawned.add(boat);
        }
        powerX = current.side < 2 ? 41 : 40;
        powerY = current.side < 2 ? 90 : 91;
        require(!world.isBlockIndirectlyGettingPowered(40, 90, 40), "redstone begins unpowered");
        world.setBlock(powerX, powerY, 40, Blocks.redstone_block, 0, 3);
        require((world.getBlockMetadata(40, 90, 40) & 8) != 0, "real redstone edge schedules dispenser");
        require(joins == 0 && source.stackSize == current.count, "egg remains until scheduled block tick");
    }

    private void checkPulse() {
        require(joins == 1 && candidate != null, "one production entity is created by scheduled dispenser pulse");
        require(drops == 0, "spawn egg is not ejected as an item");
        require(
            candidate.getClass() == (current.fairy ? EntityFairy.class : EntityMaid.class),
            "dispense uses the correct production type");
        require(source.stackSize == current.count - 1, "each dispense consumes one even when Forge rejects joining");
        require(
            ItemStack.areItemStackTagsEqual(original, source),
            "dispenser consumption preserves source name and unrelated NBT");
        require(
            current.count == 1 ? dispenser.getStackInSlot(0) == null : dispenser.getStackInSlot(0) == source,
            "native dispenser empties only the last egg");
        if (current.named) require(
            original.getDisplayName()
                .equals(candidate.getCustomNameTag()),
            "named egg supplies spawned entity name");
        else if (!current.fairy) require(!candidate.hasCustomNameTag(), "unnamed maid egg keeps the default name");
        else require(
            candidate.getCustomNameTag()
                .isEmpty() || "rick".equals(candidate.getCustomNameTag()),
            "unnamed fairy keeps initializer name");
        require(
            current.cancel == !world.loadedEntityList.contains(candidate),
            "Forge cancellation controls actual world insertion");
        if (current.cancel)
            require(world.getEntityByID(candidate.getEntityId()) == null, "canceled spawn is not indexed");
        if (!current.cancel) {
            EnumFacing facing = BlockDispenser.func_149937_b(current.side);
            require(
                Math.abs(joinedX - (40.5 + facing.getFrontOffsetX())) < 0.01
                    && Math.abs(joinedZ - (40.5 + facing.getFrontOffsetZ())) < 0.01,
                "six native dispenser directions select neighboring cell center");
            double expectedY = 90 + facing.getFrontOffsetY() + (current.slab ? 0.5 : 0);
            if (current.boat && current.side != 1) expectedY = boatTop;
            require(
                Math.abs(joinedY - expectedY) < 0.01,
                "spawn height follows block/boat surfaces, except upward dispense skips offset");
            NBTTagCompound saved = new NBTTagCompound();
            candidate.writeToNBT(saved);
            require(
                saved.getString("CustomName")
                    .equals(candidate.getCustomNameTag()),
                "dispensed custom name persists to entity NBT");
        }
    }

    private void require(boolean condition, String message) {
        ++checks;
        if (!condition) throw new AssertionError(message + " case=" + current);
    }

    private void complete(String result) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write dispenser smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static final class Case {

        final boolean fairy, named, cancel, slab, boat;
        final int side, count;

        Case(boolean fairy, int side, boolean named, boolean cancel, boolean slab, int count) {
            this(fairy, side, named, cancel, slab, count, false);
        }

        Case(boolean fairy, int side, boolean named, boolean cancel, boolean slab, int count, boolean boat) {
            this.fairy = fairy;
            this.side = side;
            this.named = named;
            this.cancel = cancel;
            this.slab = slab;
            this.count = count;
            this.boat = boat;
        }

        @Override
        public String toString() {
            return "fairy=" + fairy
                + ", side="
                + side
                + ", named="
                + named
                + ", cancel="
                + cancel
                + ", slab="
                + slab
                + ", boat="
                + boat
                + ", count="
                + count;
        }
    }
}
