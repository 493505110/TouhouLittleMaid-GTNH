package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real World updates exercise ordinary pet boarding independently from the maid Brain lifecycle. */
@Mod(
    modid = "tlm_chair_pets_smoke",
    name = "Chair pets smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class ChairPetsSmoke {

    private static final double X = 80.5D;
    private static final double Y = 100.0D;
    private static final double Z = 80.5D;
    private static final String OWNER = "11111111-1111-1111-1111-111111111111";
    private static final String STRANGER = "22222222-2222-2222-2222-222222222222";
    private final List<Entity> fixtures = new ArrayList<Entity>();
    private WorldServer world;
    private EntityChair chair;
    private int ticks, checks, scenarios, updates;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            this.world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            this.world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            for (int cx = 2; cx <= 8; cx++) for (int cz = 2; cz <= 8; cz++) {
                this.world.theChunkProviderServer.loadChunk(cx, cz);
            }
            for (int x = 78; x <= 83; x++) for (int z = 78; z <= 83; z++) {
                this.world.setBlock(x, 99, z, Blocks.stone, 0, 2);
            }
            // These common rejection controls must pass before the first new positive negative-baseline case.
            rejection("disabled");
            rejection("occupied");
            rejection("sitting");
            rejection("riding");
            rejection("dead");
            rejection("outside-x");
            acceptance("same-owner", true, OWNER, OWNER, 9, 0.0D);
            acceptance("wild-unowned", false, "", "", 9, 0.0D);
            acceptance("wild-owned", false, "", OWNER, 9, 0.0D);
            acceptance("stranger-owner", true, STRANGER, OWNER, 9, 0.0D);
            acceptance("first-update", true, OWNER, OWNER, 0, 0.0D);
            acceptance("headroom", true, OWNER, OWNER, 0, 0.75D);
            rejection("below");
            rejection("passenger");
            maidRegression("cadence");
            maidRegression("cooldown");
            maidRegression("disabled");
            maidRegression("sitting");
            maidRegression("hurt");
            maidRegression("work");
            maidRegression("stranger");
            require(this.scenarios == 21, "all ordinary pet cases and existing maid controls ran");
            System.out.println(
                "CHAIR_PETS_PASS scenarios=" + this.scenarios
                    + " checks="
                    + this.checks
                    + " nativeWorldUpdates="
                    + this.updates
                    + " ordinary=wild/stranger/same/first/headroom gates=disabled/occupied/sit/riding/passenger/dead/below"
                    + " maidLifecycle=preserved-not-upstream-equivalence");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("CHAIR_PETS_FAIL " + failure);
            finish("FAIL");
        }
    }

    private void reset(String chairOwner, int priorTicks) {
        for (Entity entity : this.fixtures) {
            if (entity.ridingEntity != null) entity.mountEntity(null);
            entity.setPosition(200.5D, 120.0D, 200.5D);
            entity.setDead();
        }
        this.fixtures.clear();
        this.chair = new EntityChair(this.world);
        this.chair.setPosition(X, Y, Z);
        this.chair.setNoGravity(true);
        this.chair.setOwner(chairOwner);
        this.chair.ticksExisted = priorTicks;
        spawn(this.chair);
        require(
            this.world.checkChunksExist(48, 0, 48, 112, 0, 112) && this.chair.addedToChunk,
            "fixture satisfies the actual native World chunk update gate");
    }

    private EntityWolf wolf(boolean tamed, String owner, double dy) {
        EntityWolf wolf = new EntityWolf(this.world);
        wolf.setPosition(X, Y + dy, Z);
        wolf.setTamed(tamed);
        wolf.func_152115_b(owner);
        wolf.setSitting(false);
        spawn(wolf);
        return wolf;
    }

    private void spawn(Entity entity) {
        require(
            this.world.spawnEntityInWorld(entity),
            "actual fixture joins world: " + entity.getClass()
                .getSimpleName());
        this.fixtures.add(entity);
    }

    private void update() {
        int previous = this.chair.ticksExisted;
        this.world.updateEntityWithOptionalForce(this.chair, true);
        require(
            this.chair.ticksExisted > previous && !this.chair.isDead,
            "native World update executes production chair");
        this.updates++;
    }

    private void acceptance(String name, boolean tamed, String petOwner, String chairOwner, int priorTicks, double dy) {
        reset(chairOwner, priorTicks);
        EntityWolf wolf = wolf(tamed, petOwner, dy);
        require(
            wolf.boundingBox.intersectsWith(this.chair.boundingBox.addCoord(0, 0.5D, 0)),
            "positive pet overlaps the upstream upward-only boarding volume");
        update();
        require(wolf.ridingEntity == this.chair && this.chair.riddenByEntity == wolf, name + " mounts reciprocally");
        require(
            wolf.isTamed() == tamed && petOwner.equals(wolf.func_152113_b()),
            "boarding preserves tame/owner state");
        require(chairOwner.equals(this.chair.getOwner()), "boarding preserves chair ownership");
        scenario(name);
    }

    private void rejection(String name) {
        reset(OWNER, 9);
        EntityWolf wolf = wolf(true, OWNER, "below".equals(name) ? -0.9D : 0.0D);
        Entity originalMount = null;
        Entity originalPassenger = null;
        if ("disabled".equals(name)) this.chair.setTameableCanRide(false);
        if ("occupied".equals(name)) {
            EntityPig occupant = new EntityPig(this.world);
            occupant.setPosition(X, Y, Z);
            spawn(occupant);
            occupant.mountEntity(this.chair);
            originalPassenger = occupant;
        }
        if ("sitting".equals(name)) wolf.setSitting(true);
        if ("riding".equals(name)) {
            EntityChair other = new EntityChair(this.world);
            other.setPosition(X + 4, Y, Z);
            spawn(other);
            wolf.mountEntity(other);
            originalMount = other;
        }
        if ("passenger".equals(name)) {
            EntityPig rider = new EntityPig(this.world);
            rider.setPosition(X, Y, Z);
            spawn(rider);
            rider.mountEntity(wolf);
            originalPassenger = rider;
        }
        if ("dead".equals(name)) wolf.setHealth(0);
        if ("outside-x".equals(name)) wolf.setPosition(X + 2, Y, Z);
        if ("below".equals(name)) {
            AxisAlignedBB volume = this.chair.boundingBox.addCoord(0, 0.5D, 0);
            require(!wolf.boundingBox.intersectsWith(volume), "below pet is outside upward-only boarding volume");
            require(
                wolf.boundingBox.intersectsWith(this.chair.boundingBox.expand(0, 0.5D, 0)),
                "below fixture distinguishes old symmetric expansion");
        }
        update();
        require(wolf.ridingEntity == originalMount, name + " leaves pet mount unchanged");
        require(
            this.chair.riddenByEntity == ("occupied".equals(name) ? originalPassenger : null),
            name + " leaves chair unchanged");
        if ("passenger".equals(name)) {
            require(
                wolf.riddenByEntity == originalPassenger && originalPassenger.ridingEntity == wolf,
                "pet passenger is retained");
        }
        scenario(name);
    }

    private void maidRegression(String name) {
        reset(OWNER, "cadence".equals(name) ? 0 : 9);
        EntityMaid maid = new EntityMaid(this.world);
        maid.setPosition(X, Y, Z);
        maid.func_152115_b("stranger".equals(name) ? STRANGER : OWNER);
        maid.setTamed(true);
        maid.setSitting(false);
        maid.setSchedule(MaidSchedule.DAY);
        this.world.setWorldTime(13000);
        spawn(maid);
        if ("disabled".equals(name)) maid.setRideable(false);
        if ("sitting".equals(name)) maid.setSitting(true);
        if ("hurt".equals(name)) maid.hurtTime = 5;
        if ("work".equals(name)) maid.setSchedule(MaidSchedule.ALL);
        if ("cooldown".equals(name)) {
            maid.mountEntity(this.chair);
            require(maid.ridingEntity == this.chair, "maid cooldown fixture first boards normally");
            maid.dismountByOwner();
            maid.setPosition(X, Y, Z);
            require(maid.isBoardingOnCooldown(), "owner dismount establishes native-mapped cooldown");
        }
        update();
        if ("hurt".equals(name) || "work".equals(name) || "stranger".equals(name) || "cadence".equals(name)) {
            require(
                maid.ridingEntity == this.chair && this.chair.riddenByEntity == maid,
                "upstream maid " + name + " boards without the removed chair-side gate");
            // Run the real maid tick as well: schedule / panic Brain processing must not
            // be replaced by a fixed no-AI fixture or a direct mount assertion.
            this.world.updateEntityWithOptionalForce(maid, true);
            require(
                maid.ridingEntity == this.chair && this.chair.riddenByEntity == maid,
                "upstream maid " + name + " remains seated after its native Brain tick");
        } else {
            require(
                maid.ridingEntity == null && this.chair.riddenByEntity == null,
                "existing maid " + name + " gate retained");
        }
        if ("cadence".equals(name)) {
            require(
                maid.ridingEntity == this.chair && this.chair.riddenByEntity == maid,
                "upstream maid boards on its first native chair update");
        }
        scenario("maid-existing-" + name);
    }

    private void require(boolean condition, String message) {
        this.checks++;
        if (!condition) throw new AssertionError(message);
    }

    private void scenario(String name) {
        this.scenarios++;
        System.out.println("CHAIR_PETS_CASE " + name + " PASS");
    }

    private void finish(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write chair pet result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
