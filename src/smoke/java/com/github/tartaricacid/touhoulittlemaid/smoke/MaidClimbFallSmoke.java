// MIT. Real server-tick navigation, ladder exit, and runtime fall-protection regression.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEvent.LivingJumpEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

@Mod(
    modid = "tlm_climb_fall_smoke",
    name = "Maid climb fall regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidClimbFallSmoke {

    private static final int Y = 80;
    private static final int Z = 24;
    private static final String[] CASES = { "ACTIVE_PROTECTED", "ACTIVE_EXPIRED", "CLIMB_DISABLED", "HORIZONTAL_PATH",
        "NO_PATH", "ZERO_RISE_PAUSE", "LADDER_TURN", "LOWER_SLAB", "UPPER_SLAB", "FENCE", "SLAB_FENCE" };
    private int jumps;

    @SubscribeEvent
    public void jump(LivingJumpEvent event) {
        if (event.entityLiving == maid) jumps++;
    }

    private final List<String> observations = new ArrayList<String>();
    private WorldServer world;
    private EntityMaid maid;
    private Field delayField;
    private int ticks;
    private int checks;
    private int scenario = -1;
    private int phase;
    private int startTick;
    private int startAge;
    private int phaseTick;
    private int initialDelay;
    private int fallHits;
    private int supportY;
    private float fallDamage;
    private double peakY;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void hurt(LivingHurtEvent event) {
        if (event.entityLiving == this.maid && event.source == DamageSource.fall) {
            ++this.fallHits;
            this.fallDamage += event.ammount;
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done) return;
        try {
            if (event.phase == TickEvent.Phase.START) {
                if (this.world != null) loadNeighborhood();
                return;
            }
            if (++this.ticks < 40) return;
            if (this.world == null) {
                prepare();
                nextScenario();
                return;
            }
            require(
                this.maid.ticksExisted - this.startAge == this.ticks - this.startTick,
                "real entity tick advances exactly once per server tick");
            require(this.maid.isEntityAlive(), "test maid remains alive");
            require(this.ticks - this.startTick < 220, "scenario completes before timeout");
            if (scenario >= 6) checkExit();
            else if (this.phase == 0) approach();
            else if (this.phase == 1) awaitExpiration();
            else if (this.phase == 3) awaitPausedRefresh();
            else awaitLanding();
        } catch (Throwable failure) {
            failure.printStackTrace();
            record("FAIL " + failure);
            finish("FAIL");
        }
    }

    private void prepare() throws Exception {
        this.world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        this.world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        this.world.setWorldTime(1000L);
        this.delayField = EntityMaid.class.getDeclaredField("climbFallDelayTicks");
        this.delayField.setAccessible(true);
        loadNeighborhood();
    }

    private void loadNeighborhood() {
        // Native World.updateEntity requires the 32-block neighborhood even when no players are logged in.
        for (int x = -1; x <= 11; ++x) for (int z = -1; z <= 4; ++z) this.world.theChunkProviderServer.loadChunk(x, z);
    }

    private int x() {
        return 24 + this.scenario * 12;
    }

    private void nextScenario() throws Exception {
        if (this.maid != null) this.maid.setDead();
        if (++this.scenario == CASES.length) {
            System.out.println(
                "MAID_CLIMB_FALL_PASS checks=" + this.checks
                    + " cases=11 naturalClimb=true protectedExit=true exactCountdown=30 expirationDamage=true"
                    + " disabled/horizontal/noPath=true zeroRisePause=true runtimeOnly=true noBaubles=true");
            finish("PASS");
            return;
        }
        for (int x = x() - 3; x <= x() + 4; ++x)
            for (int z = Z - 3; z <= Z + 4; ++z) for (int y = Y - 1; y <= Y + 12; ++y)
                this.world.setBlock(x, y, z, y == Y - 1 ? Blocks.stone : Blocks.air, 0, 2);
        if (scenario == 6) {
            for (int z = Z + 1; z <= Z + 4; z++) world.setBlock(x(), Y + 7, z, Blocks.stone);
        } else if (scenario > 6) {
            for (int z = Z - 2; z <= Z + 4; z++) for (int y = Y; y <= Y + 3; y++) {
                world.setBlock(x() - 1, y, z, Blocks.stone);
                world.setBlock(x() + 1, y, z, Blocks.stone);
                if (z == Z - 2 || z == Z + 4) world.setBlock(x(), y, z, Blocks.stone);
            }
            if (scenario != 9) world.setBlock(x(), Y, Z + 1, Blocks.stone_slab, scenario == 8 ? 8 : 0, 2);
            if (scenario >= 9) world.setBlock(x(), Y, Z + 2, Blocks.fence);
        }
        if (scenario <= 6) for (int y = Y; y <= Y + 9; ++y) {
            this.world.setBlock(x() + 1, y, Z, Blocks.stone, 0, 2);
            this.world.setBlock(x(), y, Z, Blocks.ladder, 4, 2);
        }
        this.maid = new EntityMaid(this.world);
        this.maid.setActiveClimbing(this.scenario != 2);
        this.maid.setPickupEnabled(false);
        this.maid.setHomeMode(false);
        this.maid.getRNG()
            .setSeed(0);
        clearGoals(this.maid.tasks);
        clearGoals(this.maid.targetTasks);
        for (int slot = 0; slot < this.maid.getBaubleInventory()
            .getSizeInventory(); ++slot)
            require(
                this.maid.getBaubleInventory()
                    .getStackInSlot(slot) == null,
                "ordinary maid has no fall bauble");
        boolean active = this.scenario < 2 || scenario >= 6;
        double feet = active ? Y : Y + 5.15D;
        this.maid.setPosition(x() + 0.5D, feet, Z + 0.5D);
        this.maid.onGround = active;
        if (!active) for (int z = Z; z <= Z + 3; ++z) this.world.setBlock(x(), Y + 4, z, Blocks.stone, 0, 2);
        PathEntity path = null;
        jumps = 0;
        if (scenario >= 6) {
            path = maid.getNavigator()
                .getPathToXYZ(x() + 0.5D, scenario == 6 ? Y + 8 : Y, Z + 3.5D);
            boolean reached = path != null && path.getFinalPathPoint().zCoord == Z + 3;
            require(reached == (scenario != 9), "route endpoint " + CASES[scenario] + " path=" + path);
            if (scenario == 6) require(vertical(path), "turn route uses ladder");
        } else if (active || this.scenario == 2) path = this.maid.getNavigator()
            .getPathToXYZ(x() + 0.5D, Y + 8, Z + 0.5D);
        if (this.scenario == 3) {
            path = this.maid.getNavigator()
                .getPathToXYZ(x() + 0.5D, Y + 5, Z + 2.5D);
            require(path != null && path.getCurrentPathLength() >= 2, "real horizontal path exists beside ladder");
            require(!vertical(path), "horizontal route has no same-column vertical segment");
        }
        if (active && scenario < 6) {
            require(path != null && vertical(path), "real production navigation finds a vertical ladder path");
            require(path.getFinalPathPoint().yCoord == Y + 8, "ladder path reaches the requested height");
        }
        if (path != null) require(
            this.maid.getNavigator()
                .setPath(path, 0.8D),
            "install normal navigator path");
        require(delay() == 0, "new maid starts without a fall-protection window");
        this.maid.forceSpawn = true;
        require(this.world.spawnEntityInWorld(this.maid), "spawn actual production maid");
        this.startTick = this.ticks;
        this.startAge = this.maid.ticksExisted;
        this.phase = 0;
        this.phaseTick = this.ticks;
        this.fallHits = 0;
        this.fallDamage = 0;
        this.peakY = feet;
        record("START " + CASES[this.scenario] + " actualEntity=true hasPath=" + (path != null));
    }

    private void checkExit() throws Exception {
        peakY = Math.max(peakY, maid.boundingBox.minY);
        int elapsed = ticks - startTick;
        if (elapsed % 30 == 0) record(
            CASES[scenario] + " y=" + maid.boundingBox.minY + " z=" + maid.posZ + " jumps=" + jumps + " peak=" + peakY);
        if (scenario == 9) {
            require(maid.posZ < Z + 2.5D, "fence not crossed");
            if (elapsed < 60) return;
            require(peakY == Y && jumps == 0, "no jump over fence");
        } else {
            if (maid.posZ < Z + 3 || !maid.onGround) return;
            if (scenario == 6) require(maid.boundingBox.minY == Y + 8 && fallHits == 0, "safe turn onto ledge");
            if (scenario == 7) require(peakY == Y + 0.5D && jumps == 0, "step onto lower slab");
            if (scenario == 8) require(peakY >= Y + 1 && jumps > 0, "jump onto upper slab");
            if (scenario == 10) require(peakY >= Y + 1.5D && jumps > 0, "jump from slab over fence");
        }
        record("PASS " + CASES[scenario] + " jumps=" + jumps + " peak=" + peakY + " z=" + maid.posZ);
        nextScenario();
    }

    private void approach() throws Exception {
        this.peakY = Math.max(this.peakY, this.maid.boundingBox.minY);
        if (this.scenario < 2) {
            if (this.maid.boundingBox.minY < Y + 5.25D) return;
            require(delay() == 30, "successful natural vertical navigation renews exactly 30 ticks");
            require(this.maid.getHealth() == this.maid.getMaxHealth(), "natural ascent has not hurt the maid");
            verifyNbt();
            this.maid.getNavigator()
                .clearPathEntity();
            this.maid.setNoAi(true);
            this.maid.motionX = this.maid.motionY = this.maid.motionZ = 0;
            if (this.scenario == 1) {
                this.supportY = MathHelper.floor_double(this.maid.boundingBox.minY) - 1;
                this.world.setBlock(x(), this.supportY, Z, Blocks.stone, 0, 2);
                this.initialDelay = delay();
                this.phaseTick = this.ticks;
                this.phase = 1;
                removeLadders();
                record("HOLD_AT_TOP y=" + this.maid.boundingBox.minY + " delay=" + this.initialDelay);
                return;
            }
            removeLadders();
            this.phaseTick = this.ticks;
            this.phase = 2;
            record("LEAVE_LADDER y=" + this.maid.boundingBox.minY + " delay=" + delay());
            return;
        }
        require(delay() == 0, "disabled, horizontal, or absent navigation never starts the window");
        if (this.scenario == 5) {
            if (this.ticks - this.phaseTick < 31) return;
            require(this.maid.onGround, "pause fixture has settled at the real ladder support");
            require(
                Math.abs(this.maid.boundingBox.minY - (Y + 5)) < 0.00001D,
                "paused ladder movement has exactly zero rise to its current path node");
            PathEntity paused = new PathEntity(
                new PathPoint[] { new PathPoint(x(), Y + 5, Z), new PathPoint(x(), Y + 5, Z + 1),
                    new PathPoint(x(), Y + 6, Z + 1) });
            this.world.setBlock(x() + 1, Y + 5, Z + 1, Blocks.stone, 0, 2);
            this.world.setBlock(x() + 1, Y + 6, Z + 1, Blocks.stone, 0, 2);
            this.world.setBlock(x(), Y + 5, Z + 1, Blocks.ladder, 4, 2);
            this.world.setBlock(x(), Y + 6, Z + 1, Blocks.ladder, 4, 2);
            require(
                this.maid.getNavigator()
                    .setPath(paused, 0.8D),
                "install public navigator pause-boundary route");
            require(
                paused.getCurrentPathIndex() == 0 && vertical(paused),
                "pause has a horizontal next step and a nearby vertical ladder segment");
            this.phase = 3;
            this.phaseTick = this.ticks;
            record("ZERO_RISE_START noPathTicks=31 initialDelay=0 publicPath=true");
            return;
        }
        if (this.ticks - this.phaseTick < 5) return;
        this.maid.setNoAi(true);
        removeLadders();
        for (int z = Z; z <= Z + 3; ++z) this.world.setBlockToAir(x(), Y + 4, z);
        this.maid.motionX = this.maid.motionY = this.maid.motionZ = 0;
        this.phaseTick = this.ticks;
        this.phase = 2;
        record("CONTROL_FALL y=" + this.maid.boundingBox.minY + " delay=" + delay());
    }

    private void awaitExpiration() throws Exception {
        int elapsed = this.ticks - this.phaseTick;
        require(
            delay() == Math.max(0, this.initialDelay - elapsed),
            "runtime countdown decrements once per real base tick including its 30th tick");
        require(this.maid.getHealth() == this.maid.getMaxHealth(), "supported expiry wait does not hurt maid");
        if (elapsed < 31) return;
        require(this.maid.onGround, "expiry wait reaches its actual support block");
        require(delay() == 0, "protection has expired before the comparison fall");
        this.world.setBlockToAir(x(), this.supportY, Z);
        this.maid.motionX = this.maid.motionY = this.maid.motionZ = 0;
        this.phaseTick = this.ticks;
        this.phase = 2;
        record("EXPIRED_FALL y=" + this.maid.boundingBox.minY + " delay=0");
    }

    private void awaitPausedRefresh() throws Exception {
        require(this.ticks - this.phaseTick == 1, "pause probe uses one real production navigation tick");
        require(delay() == 30, "touching a ladder with a valid vertical route renews protection without a climb move");
        this.maid.setNoAi(true);
        removeLadders();
        for (int z = Z; z <= Z + 3; ++z) this.world.setBlockToAir(x(), Y + 4, z);
        this.maid.motionX = this.maid.motionY = this.maid.motionZ = 0;
        this.phaseTick = this.ticks;
        this.phase = 2;
        record("ZERO_RISE_LEAVE y=" + this.maid.boundingBox.minY + " delay=30");
    }

    private void awaitLanding() throws Exception {
        if (!this.maid.onGround || this.maid.boundingBox.minY > Y + 0.01D) return;
        int fallTicks = this.ticks - this.phaseTick;
        require(this.peakY - this.maid.boundingBox.minY > 4.5D, "comparison fall exceeds normal damage threshold");
        if (this.scenario == 0 || this.scenario == 5) {
            require(fallTicks < 30, "protected fall lands inside the upstream window");
            require(
                this.fallHits == 0 && this.maid.getHealth() == this.maid.getMaxHealth(),
                "natural ladder exit takes no fall damage without a bauble");
        } else {
            require(
                this.fallHits == 1 && this.fallDamage > 0,
                "unprotected fall produces exactly one native damage event");
            require(this.maid.getHealth() < this.maid.getMaxHealth(), "unprotected fall actually reduces health");
        }
        record(
            "PASS " + CASES[this.scenario]
                + " fallTicks="
                + fallTicks
                + " fallHits="
                + this.fallHits
                + " damage="
                + this.fallDamage
                + " health="
                + this.maid.getHealth()
                + " remaining="
                + delay());
        nextScenario();
    }

    private void verifyNbt() throws Exception {
        NBTTagCompound tag = new NBTTagCompound();
        this.maid.writeToNBT(tag);
        EntityMaid reloaded = new EntityMaid(this.world);
        reloaded.readFromNBT(tag);
        require(this.delayField.getInt(reloaded) == 0, "normal NBT reload does not restore the runtime window");
        require(
            !tag.hasKey("climbFallDelayTicks") && !tag.hasKey("ClimbFallDelayTicks"),
            "runtime window is not written to entity NBT");
    }

    private void removeLadders() {
        for (int y = Y; y <= Y + 9; ++y)
            if (this.world.getBlock(x(), y, Z) == Blocks.ladder) this.world.setBlockToAir(x(), y, Z);
    }

    private int delay() throws Exception {
        return this.delayField.getInt(this.maid);
    }

    private static boolean vertical(PathEntity path) {
        for (int i = 1; i < path.getCurrentPathLength(); ++i) {
            PathPoint a = path.getPathPointFromIndex(i - 1), b = path.getPathPointFromIndex(i);
            if (a.xCoord == b.xCoord && a.zCoord == b.zCoord && a.yCoord != b.yCoord) return true;
        }
        return false;
    }

    private static void clearGoals(EntityAITasks selector) {
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            selector.taskEntries)) selector.removeTask(entry.action);
    }

    private void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        ++this.checks;
    }

    private void record(String value) {
        this.observations.add(value);
        System.out.println("MAID_CLIMB_FALL " + value);
    }

    private void finish(String result) {
        this.done = true;
        try {
            if (this.maid != null) this.maid.setDead();
            Files.write(Paths.get("observations.txt"), this.observations, StandardCharsets.UTF_8);
            Files.write(Paths.get("result.txt"), (result + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            failure.printStackTrace();
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }
}
