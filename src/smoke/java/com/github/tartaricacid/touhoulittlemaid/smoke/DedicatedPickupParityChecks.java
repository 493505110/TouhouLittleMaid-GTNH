package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidPickupEvent;
import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.sensor.MaidPickupEntitiesSensor;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.PickType;
import com.github.tartaricacid.touhoulittlemaid.mixin.accessor.ArrowAccessor;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Shared AUD123/124/128 checks of production queries, pickup events and native entity clocks. */
public final class DedicatedPickupParityChecks implements AutoCloseable {

    private static final Item PROBE = new Item();
    private static final Item FILLER = new Item();
    private final List<Entity> fixtures = new ArrayList<>();
    private final List<EmbeddedChannel> channels = new ArrayList<>();
    private WorldServer world;
    private EntityMaid observed;
    private Entity target;
    private String policy;
    private int simulated;
    private int actual;
    private int posted;
    private int postedCount;
    private int externalCount;
    private int cases;
    private int checks;
    private int worldUpdates;
    private boolean started;
    private boolean closed;

    public static void register() {
        GameRegistry.registerItem(PROBE, "pickup_parity_probe");
        GameRegistry.registerItem(FILLER, "pickup_parity_filler");
    }

    public int completedCases() {
        return this.cases;
    }

    public void run(WorldServer world, String mode) {
        if (this.started) throw new IllegalStateException("pickup parity checks run once");
        this.started = true;
        this.world = world;
        check(
            List.of(
                "item-negative",
                "arrow-negative",
                "capacity-negative",
                "nearby-negative",
                "item-listener-negative",
                "arrow-listener-negative",
                "xp-negative",
                "xp-candidate-negative",
                "xp-event-negative",
                "xp-zero-negative",
                "power-listener-negative",
                "power-throwtime-negative",
                "pickup",
                "xp",
                "all")
                .contains(mode),
            "known pickup parity mode");
        MinecraftForge.EVENT_BUS.register(this);
        boolean pickup = mode.equals("pickup") || mode.equals("all");
        boolean xp = mode.equals("xp") || mode.equals("all");
        if (pickup || mode.equals("item-negative")) rejectSimulation(false);
        if (pickup || mode.equals("arrow-negative")) rejectSimulation(true);
        if (pickup || mode.equals("capacity-negative")) capacity(false);
        if (pickup) {
            capacity(true);
            ordinaryItem(false);
            ordinaryItem(true);
            ordinaryArrow();
            controls();
        }
        if (pickup || mode.equals("item-listener-negative")) itemListenerKillsTarget();
        if (pickup || mode.equals("arrow-listener-negative")) arrowListenerKillsTarget();
        if (pickup || mode.equals("nearby-negative")) nearby(false);
        if (pickup) nearby(true);
        if (xp || mode.equals("xp-candidate-negative")) experienceCandidate();
        if (xp || mode.equals("xp-event-negative")) experienceEarlyEvent();
        if (xp || mode.equals("xp-zero-negative")) experienceZero();
        if (xp || mode.equals("xp-negative")) experience(true, false);
        if (xp) {
            experience(false, false);
            experience(true, true);
            powerControl();
        }
        if (xp || mode.equals("power-listener-negative")) powerPointListenerKillsTarget();
        if (xp || mode.equals("power-throwtime-negative")) powerPointThrowTime();
        int expectedCases = mode.equals("all") ? 21 : mode.equals("pickup") ? 12 : mode.equals("xp") ? 9 : 1;
        int expectedUpdates = mode.equals("all") || mode.equals("xp") ? 10
            : mode.equals("xp-negative") ? 3 : mode.equals("power-throwtime-negative") ? 1 : 0;
        check(
            this.cases == expectedCases && this.worldUpdates == expectedUpdates,
            "exact pickup parity case/update count");
        boolean sensor = pickup || xp
            || List
                .of("item-negative", "arrow-negative", "capacity-negative", "xp-candidate-negative", "xp-zero-negative")
                .contains(mode);
        boolean collision = pickup || mode.equals("nearby-negative");
        boolean clock = xp || mode.equals("xp-negative");
        boolean eventBeforeAge = xp || List.of("xp-negative", "xp-event-negative")
            .contains(mode);
        boolean candidatePolicy = xp || List.of("xp-candidate-negative", "xp-zero-negative")
            .contains(mode);
        System.out.println(
            "MAID_PICKUP_PARITY_PASS mode=" + mode
                + " cases="
                + this.cases
                + " checks="
                + this.checks
                + " manualWorldUpdates="
                + this.worldUpdates
                + " productionSensor="
                + sensor
                + " productionNearby="
                + collision
                + " nativeClockBoundary="
                + clock
                + " experienceEventBeforeAge="
                + eventBeforeAge
                + " xpCandidatePolicy="
                + candidatePolicy
                + " schedulerDriven=false directGoalCalls=0 actualSocket=false");
    }

    private void rejectSimulation(boolean arrow) {
        EntityMaid maid = maid("deny-simulation");
        Entity entity = arrow ? arrow(maid) : item(maid, 3, 2.0D);
        this.target = entity;
        List<String> inventory = inventory(maid);
        MaidPickupEntitiesSensor.update(maid);
        check(
            !candidates(maid).contains(entity),
            arrow ? "AUD123 simulated arrow refusal excludes the production sensor candidate"
                : "AUD123 simulated item refusal excludes the production sensor candidate");
        check(
            this.simulated > 0 && this.actual == 0 && this.posted == 0,
            "sensor publishes only simulated query events");
        check(
            !entity.isDead && inventory.equals(inventory(maid)),
            "refused simulation leaves entity and inventory unchanged");
        if (!arrow)
            check(((EntityItem) entity).getEntityItem().stackSize == 3, "simulated item query keeps its real stack");
        passed(arrow ? "arrow-reject" : "item-reject");
    }

    private void capacity(boolean arrow) {
        EntityMaid maid = maid("external");
        fill(maid);
        Entity entity = arrow ? arrow(maid) : item(maid, 3, 2.0D);
        this.target = entity;
        List<String> inventory = inventory(maid);
        MaidPickupEntitiesSensor.update(maid);
        check(
            candidates(maid).contains(entity),
            arrow ? "AUD123 full inventory arrow override reaches the production sensor candidate"
                : "AUD123 full inventory item override reaches the production sensor candidate");
        check(
            this.simulated > 0 && this.actual == 0 && !entity.isDead,
            "external simulated capacity has no real transfer");
        check(inventory.equals(inventory(maid)), "external simulation does not write maid inventory");
        check(
            arrow ? maid.pickupArrow((EntityArrow) entity) : maid.pickupItem((EntityItem) entity),
            "real pickup honors external result");
        check(
            this.actual == 1 && this.externalCount == (arrow ? 1 : 3) && entity.isDead,
            "real external handler receives full-inventory pickup exactly once");
        check(
            this.posted == 0 && inventory.equals(inventory(maid)),
            "external handler owns transfer without default insertion or post");
        passed(arrow ? "arrow-capacity" : "item-capacity");
    }

    private void ordinaryItem(boolean partial) {
        EntityMaid maid = maid("observe");
        if (partial) {
            fill(maid);
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, new ItemStack(PROBE, 63));
        }
        EntityItem item = item(maid, 3, 2.0D);
        this.target = item;
        List<String> inventory = inventory(maid);
        MaidPickupEntitiesSensor.update(maid);
        check(candidates(maid).contains(item) && this.simulated > 0, "ordinary item uses real simulated sensor query");
        check(
            this.actual == 0 && this.posted == 0 && !item.isDead && item.getEntityItem().stackSize == 3,
            "ordinary simulated query performs no transfer or post callback");
        check(inventory.equals(inventory(maid)), "ordinary simulated query preserves full inventory snapshot");
        check(maid.pickupItem(item), "ordinary real item pickup succeeds");
        check(
            this.actual == 1 && this.posted == 1 && this.postedCount == (partial ? 1 : 3),
            "ordinary actual and post counts");
        check(count(maid, PROBE) == (partial ? 64 : 3), "ordinary insertion count is conserved");
        check(
            partial ? !item.isDead && item.getEntityItem().stackSize == 2 : item.isDead,
            "partial entity remainder is conserved");
        passed(partial ? "item-partial" : "item-basic");
    }

    private void ordinaryArrow() {
        EntityMaid maid = maid("observe");
        EntityArrow arrow = arrow(maid);
        this.target = arrow;
        MaidPickupEntitiesSensor.update(maid);
        check(
            candidates(maid).contains(arrow) && this.simulated > 0 && this.actual == 0,
            "ordinary arrow simulation selects without transfer");
        check(count(maid, Items.arrow) == 0 && !arrow.isDead, "ordinary arrow simulation has no side effects");
        check(maid.pickupArrow(arrow), "ordinary embedded allowed arrow is picked up");
        check(
            arrow.isDead && count(maid, Items.arrow) == 1 && this.actual == 1 && this.posted == 0,
            "ordinary arrow count and events");
        passed("arrow-basic");
    }

    private void controls() {
        EntityMaid maid = maid("deny-actual");
        EntityItem item = item(maid, 3, 2.0D);
        this.target = item;
        check(maid.canPickupItem(item), "actual-only cancel does not reject simulation");
        check(
            !maid.pickupItem(item) && !item.isDead && count(maid, PROBE) == 0 && this.actual == 1,
            "actual cancel retains unconsumed source and empty inventory");
        this.policy = "observe";
        item.delayBeforeCanPickup = 10;
        check(!maid.canPickupItem(item) && !item.isDead, "default pickup delay remains effective");
        item.delayBeforeCanPickup = 0;
        maid.setPickupType(PickType.ONLY_XP);
        int before = this.simulated;
        check(!maid.canPickupItem(item) && this.simulated == before, "item type policy precedes simulation event");
        maid.setPickupType(PickType.ALL);
        maid.setPickupEnabled(false);
        check(!maid.canPickupItem(item) && this.simulated == before, "disabled pickup retains outer policy");
        maid.setPickupEnabled(true);
        EntityArrow arrow = arrow(maid);
        this.target = arrow;
        arrow.canBePickedUp = 0;
        check(!maid.canPickupArrow(arrow) && !arrow.isDead, "disallowed arrow remains unconsumed");
        arrow.canBePickedUp = 1;
        arrow.arrowShake = 1;
        check(!maid.canPickupArrow(arrow), "shaking arrow remains uncollectable");
        arrow.arrowShake = 0;
        NBTTagCompound data = new NBTTagCompound();
        arrow.writeEntityToNBT(data);
        data.setByte("inGround", (byte) 0);
        arrow.readEntityFromNBT(data);
        check(!maid.canPickupArrow(arrow), "1.7.10 embedded-arrow mapping is retained");
        check(
            count(maid, PROBE) == 0 && count(maid, Items.arrow) == 0 && this.posted == 0,
            "all control refusals have no transfer");
        passed("pickup-controls");
    }

    private void itemListenerKillsTarget() {
        EntityMaid maid = maid("kill-item");
        EntityItem item = item(maid, 3, 2.0D);
        this.target = item;
        check(
            !maid.pickupItem(item) && item.isDead && count(maid, PROBE) == 0 && this.actual == 1 && this.posted == 0,
            "AUD128 actual item callback death is rechecked before default inventory insertion");
        passed("item-listener-dead");
    }

    private void arrowListenerKillsTarget() {
        EntityMaid maid = maid("kill-arrow");
        EntityArrow arrow = arrow(maid);
        this.target = arrow;
        check(
            !maid.pickupArrow(arrow) && arrow.isDead && count(maid, Items.arrow) == 0 && this.actual == 1,
            "AUD128 actual arrow callback death is rechecked before default inventory insertion");
        passed("arrow-listener-dead");
    }

    private void nearby(boolean external) {
        EntityMaid maid = maid(external ? "external" : "deny-simulation");
        if (external) fill(maid);
        EntityItem item = item(maid, 3, 0.2D);
        this.target = item;
        List<String> inventory = inventory(maid);
        try {
            // Production private collision collector is invoked directly; this is not a scheduler claim.
            Method method = EntityMaid.class.getDeclaredMethod("pickupNearbyItems");
            method.setAccessible(true);
            method.invoke(maid);
        } catch (InvocationTargetException failure) {
            throw new AssertionError("production nearby collector failed", failure.getCause());
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("production nearby collector unavailable", failure);
        }
        if (external) {
            check(
                item.isDead && this.simulated == 1 && this.actual == 1 && this.externalCount == 3,
                "nearby collector honors external full-inventory query and actual transfer");
        } else {
            check(
                !item.isDead && this.simulated == 1 && this.actual == 0,
                "AUD123 nearby collector respects simulated item refusal before actual pickup");
        }
        check(inventory.equals(inventory(maid)) && this.posted == 0, "nearby override does not run default insertion");
        passed(external ? "nearby-capacity" : "nearby-reject");
    }

    private void experienceCandidate() {
        EntityMaid maid = maid("observe");
        EntityXPOrb orb = xpOrb(maid, 0, 0, 7);
        this.target = orb;
        List<String> inventory = inventory(maid);
        check(maid.canPickupExperience(orb), "AUD124 young XP orb remains a public pickup candidate");
        MaidPickupEntitiesSensor.update(maid);
        check(candidates(maid).contains(orb), "young XP orb reaches the real production sensor candidate list");
        check(
            this.actual == 0 && this.simulated == 0 && this.posted == 0,
            "XP candidate queries publish no actual or simulated XP pickup event");
        check(
            !orb.isDead && orb.ticksExisted == 0
                && orb.xpOrbAge == 0
                && orb.xpValue == 7
                && maid.getExperience() == 0
                && inventory.equals(inventory(maid)),
            "XP candidate query has no side effects");
        passed("xp-candidate");
    }

    private void experienceEarlyEvent() {
        EntityMaid maid = maid("deny-xp");
        EntityXPOrb orb = xpOrb(maid, 0, 0, 7);
        this.target = orb;
        boolean picked = maid.pickupExperience(orb);
        check(this.actual == 1, "AUD124 actual XP event is delivered before the entity age gate");
        check(
            !picked && !orb.isDead && orb.xpValue == 7 && maid.getExperience() == 0,
            "canceled early XP event performs no transfer");
        this.policy = "kill-xp";
        orb.ticksExisted = 3;
        check(
            !maid.pickupExperience(orb) && orb.isDead && maid.getExperience() == 0 && this.actual == 2,
            "XP transfer rechecks orb alive state after the listener");
        passed("xp-event-early");
    }

    private void experienceZero() {
        EntityMaid maid = maid("observe");
        // Synthetic mature setup isolates the value gate; native 0/1/2/3 updates are covered separately below.
        EntityXPOrb orb = xpOrb(maid, 100, 3, 0);
        this.target = orb;
        check(maid.canPickupExperience(orb), "AUD124 zero-value XP orb remains a public pickup candidate");
        MaidPickupEntitiesSensor.update(maid);
        check(
            candidates(maid).contains(orb) && this.actual == 0,
            "zero-value XP sensor selection does not transfer or post an event");
        check(
            maid.pickupExperience(orb) && this.actual == 1 && orb.isDead && maid.getExperience() == 0,
            "eligible zero-value XP orb posts the actual event then is discarded without granting experience");
        passed("xp-zero");
    }

    private EntityXPOrb xpOrb(EntityMaid maid, int age, int ticks, int value) {
        EntityXPOrb orb = new EntityXPOrb(this.world, maid.posX + 2.0D, maid.posY, maid.posZ, value);
        orb.xpOrbAge = age;
        orb.ticksExisted = ticks;
        orb.motionX = orb.motionY = orb.motionZ = 0;
        orb.forceSpawn = true;
        check(this.world.spawnEntityInWorld(orb) && orb.addedToChunk, "XP probe enters a loaded real chunk");
        this.fixtures.add(orb);
        return orb;
    }

    private void experience(boolean reloaded, boolean cancel) {
        EntityMaid maid = maid(cancel ? "deny-xp" : "observe");
        EntityXPOrb original = new EntityXPOrb(this.world, maid.posX + 2.0D, maid.posY, maid.posZ, 7);
        original.xpOrbAge = reloaded ? 100 : 0;
        NBTTagCompound saved = new NBTTagCompound();
        original.writeToNBT(saved);
        EntityXPOrb orb = new EntityXPOrb(this.world);
        orb.readFromNBT(saved);
        orb.motionX = orb.motionY = orb.motionZ = 0;
        orb.forceSpawn = true;
        check(
            this.world.spawnEntityInWorld(orb) && orb.addedToChunk,
            "reconstructed XP orb enters a loaded real chunk");
        this.fixtures.add(orb);
        this.target = orb;
        check(
            orb.ticksExisted == 0 && orb.xpOrbAge == (reloaded ? 100 : 0),
            "saved lifetime and new entity clock are independent");
        boolean initial = maid.pickupExperience(orb);
        check(
            !initial && !orb.isDead && maid.getExperience() == 0,
            reloaded ? "AUD124 reloaded XP orb waits for its new entity lifetime clock"
                : "new XP orb waits before first entity update");
        check(this.actual == 1, "XP age-zero actual attempt posts one event before refusing transfer");
        for (int tick = 1; tick <= 3; tick++) {
            this.world.updateEntity(orb);
            ++this.worldUpdates;
            check(
                orb.ticksExisted == tick && orb.xpOrbAge == (reloaded ? 100 : 0) + tick,
                "native World.updateEntity advances lifetime and entity clocks separately");
            if (tick < 3) {
                check(
                    !maid.pickupExperience(orb) && !orb.isDead && maid.getExperience() == 0,
                    "XP pickup waits through the first two real entity updates");
                check(this.actual == tick + 1, "each early actual XP attempt posts one event before the age rejection");
            }
        }
        boolean picked = maid.pickupExperience(orb);
        check(
            cancel ? !picked && !orb.isDead && maid.getExperience() == 0
                : picked && orb.isDead && maid.getExperience() == 7,
            "third native world update allows XP transfer subject to the actual event");
        check(
            this.actual == 4 && this.posted == 0,
            "XP actual event is delivered once per attempt at ages zero through three");
        passed(cancel ? "xp-cancel" : reloaded ? "xp-reload" : "xp-new");
    }

    private void powerControl() {
        EntityMaid maid = maid("observe");
        EntityPowerPoint point = new EntityPowerPoint(this.world, maid.posX + 2.0D, maid.posY, maid.posZ, 20);
        this.fixtures.add(point);
        this.target = point;
        maid.pickupPowerPoint(point);
        check(
            point.isDead && maid.getExperience() == 5 && this.actual == 1,
            "P point remains independent of the XP orb clock");
        passed("power-control");
    }

    private void powerPointListenerKillsTarget() {
        EntityMaid maid = maid("kill-power");
        EntityPowerPoint point = new EntityPowerPoint(this.world, maid.posX + 2.0D, maid.posY, maid.posZ, 20);
        point.forceSpawn = true;
        check(this.world.spawnEntityInWorld(point), "P point enters a loaded real server chunk");
        this.fixtures.add(point);
        this.target = point;
        maid.pickupPowerPoint(point);
        check(
            point.isDead && this.actual == 1 && maid.getExperience() == 0,
            "AUD128 P-point callback death is rechecked before experience transfer");
        passed("power-listener-dead");
    }

    private void powerPointThrowTime() {
        EntityMaid maid = maid("observe");
        EntityPowerPoint point = new EntityPowerPoint(this.world, maid.posX + 2.0D, maid.posY, maid.posZ, 20);
        point.forceSpawn = true;
        check(this.world.spawnEntityInWorld(point), "throw-time P point enters a loaded real server chunk");
        this.fixtures.add(point);
        this.target = point;
        setThrowTime(point, 1);
        maid.pickupPowerPoint(point);
        check(
            !point.isDead && getThrowTime(point) == 1 && this.actual == 1 && maid.getExperience() == 0,
            "AUD128 P point remains uncollected while throwTime is active");
        EntityPlayerMP player = player(maid.posX + 1.0D, maid.posY, maid.posZ + 1.0D);
        PowerCapability.set(player, 0.0F);
        point.onCollideWithPlayer(player);
        check(
            !point.isDead && PowerCapability.get(player) == 0.0F && player.xpCooldown == 0,
            "AUD128 player contact waits for P-point throwTime to expire");
        setThrowTime(point, -1);
        point.onCollideWithPlayer(player);
        check(
            !point.isDead && PowerCapability.get(player) == 0.0F && player.xpCooldown == 0,
            "upstream P-point contact requires throwTime to equal zero exactly");
        setThrowTime(point, 1);
        this.world.updateEntity(point);
        ++this.worldUpdates;
        check(getThrowTime(point) == 0, "native world update expires the P-point throwTime once");
        player.xpCooldown = 1;
        point.onCollideWithPlayer(player);
        check(
            !point.isDead && PowerCapability.get(player) == 0.0F && player.xpCooldown == 1,
            "1.7.10 xpCooldown retains the upstream takeXpDelay contact gate");
        player.xpCooldown = -1;
        point.onCollideWithPlayer(player);
        check(
            !point.isDead && PowerCapability.get(player) == 0.0F && player.xpCooldown == -1,
            "upstream takeXpDelay contact gate requires the native cooldown to equal zero exactly");
        player.xpCooldown = 0;
        point.onCollideWithPlayer(player);
        check(
            point.isDead && this.actual == 1 && PowerCapability.get(player) == 0.2F && player.xpCooldown == 2,
            "player collects the P point after throwTime and xpCooldown reach zero");

        EntityPowerPoint maidPoint = new EntityPowerPoint(this.world, maid.posX + 2.0D, maid.posY, maid.posZ, 20);
        maidPoint.forceSpawn = true;
        check(this.world.spawnEntityInWorld(maidPoint), "maid throw-time P point enters a loaded real server chunk");
        this.fixtures.add(maidPoint);
        this.target = maidPoint;
        setThrowTime(maidPoint, 1);
        maid.pickupPowerPoint(maidPoint);
        check(
            !maidPoint.isDead && this.actual == 2 && maid.getExperience() == 0,
            "maid actual pickup event still observes a point during throwTime but cannot collect it");
        setThrowTime(maidPoint, 0);
        maid.pickupPowerPoint(maidPoint);
        check(
            maidPoint.isDead && this.actual == 3 && maid.getExperience() == 5,
            "maid collects the P point once throwTime reaches zero");
        passed("power-throwtime");
    }

    private EntityPlayerMP player(double x, double y, double z) {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP result = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "PickupParity"),
            new ItemInWorldManager(this.world));
        result.setPosition(x, y, z);
        NetworkManager network = new NetworkManager(false);
        result.playerNetServerHandler = new NetHandlerPlayServer(server, network, result) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        this.channels.add(new EmbeddedChannel(network));
        check(this.world.spawnEntityInWorld(result), "real MP player enters the native WorldServer");
        this.fixtures.add(result);
        return result;
    }

    private void setThrowTime(EntityPowerPoint point, int value) {
        try {
            Field field = EntityPowerPoint.class.getField("throwTime");
            field.setInt(point, value);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("AUD128 EntityPowerPoint exposes the upstream throwTime gate", failure);
        }
    }

    private int getThrowTime(EntityPowerPoint point) {
        try {
            return EntityPowerPoint.class.getField("throwTime")
                .getInt(point);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("AUD128 EntityPowerPoint exposes the upstream throwTime clock", failure);
        }
    }

    private EntityMaid maid(String policy) {
        cleanupEntities();
        int x = 1488 + this.cases * 16;
        int z = 1168;
        for (int cx = (x >> 4) - 3; cx <= (x >> 4) + 3; cx++) {
            for (int cz = (z >> 4) - 3; cz <= (z >> 4) + 3; cz++) this.world.theChunkProviderServer.loadChunk(cx, cz);
        }
        EntityMaid maid = new EntityMaid(this.world);
        maid.setTamed(true);
        maid.setNoAi(true);
        maid.setPickupEnabled(true);
        maid.setPickupType(PickType.ALL);
        maid.setPosition(x + 0.5D, 120.0D, z + 0.5D);
        maid.setHomeMode(true);
        maid.updateHomeRestriction();
        maid.setExperience(0);
        this.fixtures.add(maid);
        this.observed = maid;
        this.target = null;
        this.policy = policy;
        this.simulated = this.actual = this.posted = this.postedCount = this.externalCount = 0;
        return maid;
    }

    private EntityItem item(EntityMaid maid, int count, double offset) {
        EntityItem item = new EntityItem(
            this.world,
            maid.posX + offset,
            maid.posY,
            maid.posZ,
            new ItemStack(PROBE, count));
        item.delayBeforeCanPickup = 0;
        item.forceSpawn = true;
        check(this.world.spawnEntityInWorld(item), "real probe item enters the server world");
        this.fixtures.add(item);
        return item;
    }

    private EntityArrow arrow(EntityMaid maid) {
        EntityArrow arrow = new EntityArrow(this.world, maid.posX + 2.0D, maid.posY, maid.posZ);
        NBTTagCompound data = new NBTTagCompound();
        arrow.writeEntityToNBT(data);
        data.setByte("inGround", (byte) 1);
        data.setByte("pickup", (byte) 1);
        data.setByte("shake", (byte) 0);
        arrow.readEntityFromNBT(data);
        arrow.forceSpawn = true;
        check(((ArrowAccessor) arrow).tlmInGround(), "real arrow retains the existing embedded-state accessor");
        check(this.world.spawnEntityInWorld(arrow), "real embedded arrow enters the server world");
        this.fixtures.add(arrow);
        return arrow;
    }

    private List<Entity> candidates(EntityMaid maid) {
        return maid.getBrain()
            .getMemory(MaidPickupEntitiesSensor.VISIBLE_PICKUP_ENTITIES)
            .orElse(List.of());
    }

    private void fill(EntityMaid maid) {
        MaidInventory inventory = maid.getMaidInventory();
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < inventory.getAvailableMaxIndex(); slot++)
            inventory.setInventorySlotContents(slot, new ItemStack(FILLER, 64));
        check(
            !inventory.canInsert(new ItemStack(PROBE)) && !inventory.canInsert(new ItemStack(Items.arrow)),
            "ordinary accessible storage is completely full");
    }

    private List<String> inventory(EntityMaid maid) {
        List<String> result = new ArrayList<>();
        for (int slot = 0; slot < maid.getMaidInventory()
            .getSizeInventory(); slot++) {
            ItemStack stack = maid.getMaidInventory()
                .getStackInSlot(slot);
            NBTTagCompound tag = new NBTTagCompound();
            if (stack != null) stack.writeToNBT(tag);
            result.add(tag.toString());
        }
        return result;
    }

    private int count(EntityMaid maid, Item type) {
        int count = 0;
        for (int slot = 0; slot < maid.getMaidInventory()
            .getSizeInventory(); slot++) {
            ItemStack stack = maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == type) count += stack.stackSize;
        }
        return count;
    }

    @SubscribeEvent
    public void itemPre(MaidPickupEvent.ItemResultPre event) {
        if (event.getMaid() != this.observed || event.getEntityItem() != this.target) return;
        if (event.isSimulate()) {
            ++this.simulated;
            if (this.policy.equals("deny-simulation") || this.policy.equals("external")) {
                event.setCanPickup(this.policy.equals("external"));
                event.setCanceled(true);
            }
        } else {
            ++this.actual;
            if (this.policy.equals("external")) {
                this.externalCount += event.getEntityItem()
                    .getEntityItem().stackSize;
                event.getEntityItem()
                    .setDead();
                event.setCanPickup(true);
                event.setCanceled(true);
            } else if (this.policy.equals("deny-actual")) event.setCanceled(true);
            else if (this.policy.equals("kill-item")) event.getEntityItem()
                .setDead();
        }
    }

    @SubscribeEvent
    public void arrowPre(MaidPickupEvent.ArrowResult event) {
        if (event.getMaid() != this.observed || event.getArrow() != this.target) return;
        if (event.isSimulate()) {
            ++this.simulated;
            if (this.policy.equals("deny-simulation") || this.policy.equals("external")) {
                event.setCanPickup(this.policy.equals("external"));
                event.setCanceled(true);
            }
        } else {
            ++this.actual;
            if (this.policy.equals("external")) {
                ++this.externalCount;
                event.getArrow()
                    .setDead();
                event.setCanPickup(true);
                event.setCanceled(true);
            } else if (this.policy.equals("kill-arrow")) event.getArrow()
                .setDead();
        }
    }

    @SubscribeEvent
    public void itemPost(MaidPickupEvent.ItemResultPost event) {
        if (event.getMaid() != this.observed) return;
        ++this.posted;
        this.postedCount += event.getPickupItem().stackSize;
    }

    @SubscribeEvent
    public void experiencePre(MaidPickupEvent.ExperienceResult event) {
        if (event.getMaid() != this.observed || event.getExperienceOrb() != this.target) return;
        ++this.actual;
        check(!event.isSimulate(), "actual XP event is not a simulation");
        if (this.policy.equals("deny-xp")) event.setCanceled(true);
        if (this.policy.equals("kill-xp")) event.getExperienceOrb()
            .setDead();
    }

    @SubscribeEvent
    public void powerPre(MaidPickupEvent.PowerPointResult event) {
        if (event.getMaid() == this.observed && event.getPowerPoint() == this.target) {
            ++this.actual;
            if (this.policy.equals("kill-power")) event.getPowerPoint()
                .setDead();
        }
    }

    private void passed(String name) {
        ++this.cases;
        System.out.println("MAID_PICKUP_PARITY_CASE_PASS case=" + name);
    }

    private void check(boolean condition, String message) {
        ++this.checks;
        if (!condition) throw new AssertionError(message);
    }

    private void cleanupEntities() {
        this.observed = null;
        this.target = null;
        for (Entity entity : this.fixtures) {
            entity.setDead();
            if (entity instanceof EntityPlayerMP) {
                this.world.removePlayerEntityDangerously(entity);
            } else if (entity.addedToChunk) this.world.removeEntity(entity);
        }
        this.fixtures.clear();
        for (EmbeddedChannel channel : this.channels) channel.finish();
        this.channels.clear();
    }

    @Override
    public void close() {
        if (this.closed) return;
        this.closed = true;
        if (this.started) {
            MinecraftForge.EVENT_BUS.unregister(this);
            cleanupEntities();
        }
    }
}
