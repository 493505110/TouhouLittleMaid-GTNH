package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidPickupEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.PickType;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.mixin.accessor.ArrowAccessor;
import com.github.tartaricacid.touhoulittlemaid.util.MaidBaubleHelper;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** MIT. AUD131 real multi-target batch queries through nearby, magnet and the existing large-range fallback. */
public final class DedicatedPickupBatchChecks implements AutoCloseable {

    private static final List<String> SCENARIOS = List.of(
        "order",
        "actual-disable",
        "actual-type",
        "actual-untame",
        "actual-dead",
        "query-disable",
        "query-type",
        "query-untame",
        "query-dead",
        "cancel-sim",
        "cancel-actual",
        "kill-next",
        "capacity",
        "spawn-actual",
        "sim-override");
    private final List<Entity> fixtures = new ArrayList<>();
    private final Map<Entity, String> names = new LinkedHashMap<>();
    private final List<String> trace = new ArrayList<>();
    private WorldServer world;
    private EntityMaid maid;
    private Entity late;
    private String scenario;
    private int actual;
    private int simulated;
    private int posted;
    private int cases;
    private int checks;
    private int invocations;
    private boolean started;
    private boolean closed;

    public int completedCases() {
        return this.cases;
    }

    public void run(WorldServer world, String mode) {
        if (this.started) throw new IllegalStateException("batch checks run once");
        this.started = true;
        this.world = world;
        MinecraftForge.EVENT_BUS.register(this);
        check(
            List.of("all", "nearby-negative", "magnet-negative", "large-negative")
                .contains(mode),
            "known pickup batch mode");
        if (mode.equals("all")) {
            for (Collector collector : Collector.values())
                for (String scenario : SCENARIOS) exercise(collector, scenario);
        } else {
            Collector collector = switch (mode) {
                case "nearby-negative" -> Collector.NEARBY;
                case "magnet-negative" -> Collector.MAGNET;
                default -> Collector.LARGE;
            };
            exercise(collector, "order");
        }
        int expected = mode.equals("all") ? 45 : 1;
        check(this.cases == expected && this.invocations == expected, "exact pickup batch case/invocation counts");
        System.out.println(
            "MAID_PICKUP_BATCH_PASS mode=" + mode
                + " cases="
                + this.cases
                + " checks="
                + this.checks
                + " collectorInvocations="
                + this.invocations
                + " nativeWorldSelection=true exactEventTrace=true mixedEntityOrder=true schedulerDriven=false manualWorldUpdates=0 directGoalCalls=0");
    }

    private void exercise(Collector collector, String scenario) {
        prepare(collector, scenario);
        List<String> nativeOrder = new ArrayList<>();
        AxisAlignedBB bounds = this.maid.boundingBox.expand(
            collector == Collector.MAGNET ? 6.0D : collector == Collector.LARGE ? 65.0D : 0.5D,
            collector == Collector.MAGNET ? 6.0D : collector == Collector.LARGE ? 65.0D : 0.5D,
            collector == Collector.MAGNET ? 6.0D : collector == Collector.LARGE ? 65.0D : 0.5D);
        for (Entity entity : this.world.getEntitiesWithinAABBExcludingEntity(this.maid, bounds)) {
            if (this.names.containsKey(entity)) nativeOrder.add(this.names.get(entity));
        }
        check(
            nativeOrder.equals(List.of("a", "b", "c", "d", "e", "f")),
            "native loaded-chunk selection preserves the deliberately mixed fixture order");
        invoke(collector);
        List<String> expected = expectedTrace(scenario);
        System.out.println(
            "MAID_PICKUP_BATCH_TRACE collector=" + collector.label
                + " scenario="
                + scenario
                + " expected="
                + expected
                + " actual="
                + this.trace);
        check(
            this.trace.equals(expected),
            "AUD131 " + collector.label + " queries the complete native mixed batch before actual pickups");
        check(
            this.simulated == countPrefix(expected, "sim:") && this.actual == countPrefix(expected, "act:"),
            "exact simulated/actual callback counts");
        check(
            this.late == null || !this.late.isDead,
            "an entity spawned during an actual callback waits for the next candidate batch");
        checkResults(scenario);
        ++this.cases;
        System.out.println("MAID_PICKUP_BATCH_CASE_PASS case=" + collector.label + "-" + scenario);
    }

    private List<String> expectedTrace(String scenario) {
        List<String> simulation = List.of("sim:a", "sim:b", "sim:e", "sim:f");
        List<String> actual = List.of("act:a", "act:b", "act:c", "act:d", "act:e", "act:f");
        if (scenario.equals("query-disable")) return List.of("sim:a", "act:a");
        if (scenario.equals("query-type")) return List.of("sim:a", "act:a", "act:c", "act:d");
        if (scenario.equals("query-dead")) return simulation;
        if (scenario.equals("cancel-sim")) actual = List.of("act:b", "act:c", "act:d", "act:e", "act:f");
        if (scenario.equals("capacity")) actual = List.of("act:b", "act:c", "act:d", "act:e");
        List<String> result = new ArrayList<>(simulation);
        result.addAll(actual);
        return result;
    }

    private void checkResults(String scenario) {
        List<String> dead = switch (scenario) {
            case "query-disable" -> List.of("a");
            case "query-type" -> List.of("a", "c", "d");
            case "query-dead" -> List.of();
            case "cancel-sim", "cancel-actual", "sim-override" -> List.of("b", "c", "d", "e", "f");
            case "capacity" -> List.of("b", "c", "d");
            default -> List.of("a", "b", "c", "d", "e", "f");
        };
        for (Map.Entry<Entity, String> entry : this.names.entrySet()) {
            check(
                entry.getKey().isDead == dead.contains(entry.getValue()),
                "exact target liveness after the selected batch: " + entry.getValue());
        }
        int expectedItems = switch (scenario) {
            case "query-disable", "query-type", "query-dead" -> 0;
            case "kill-next" -> 3;
            case "capacity" -> 64;
            default -> 5;
        };
        int expectedArrows = switch (scenario) {
            case "query-dead", "capacity" -> 0;
            case "query-disable", "query-type", "cancel-sim", "cancel-actual", "sim-override" -> 1;
            default -> 2;
        };
        int expectedXp = scenario.equals("query-disable") || scenario.equals("query-dead") ? 0 : 10;
        int expectedPosts = scenario.equals("query-disable") || scenario.equals("query-type")
            || scenario.equals("query-dead") ? 0 : scenario.equals("kill-next") ? 1 : 2;
        check(
            count(Items.stick) == expectedItems && count(Items.arrow) == expectedArrows
                && this.maid.getExperience() == expectedXp,
            "exact item/arrow/XP transfer conservation");
        check(this.posted == expectedPosts, "only actual inserted item portions publish post events");
        if (scenario.equals("capacity")) check(
            ((EntityItem) named("e")).getEntityItem().stackSize == 2,
            "second snapshot-admitted item keeps its real partial remainder");
    }

    private void prepare(Collector collector, String scenario) {
        cleanup();
        int x = 3072 + this.cases * 16;
        int z = 2048;
        for (int cx = (x >> 4) - 5; cx <= (x >> 4) + 5; ++cx) {
            for (int cz = (z >> 4) - 5; cz <= (z >> 4) + 5; ++cz) this.world.theChunkProviderServer.loadChunk(cx, cz);
        }
        this.maid = new EntityMaid(this.world);
        this.maid.setTamed(true);
        this.maid.setNoAi(true);
        this.maid.setPickupEnabled(true);
        this.maid.setPickupType(PickType.ALL);
        this.maid.setExperience(0);
        this.maid.setPosition(x + 0.5D, 120.0D, z + 0.5D);
        this.maid.getEntityAttribute(EntityMaid.MAID_PICKUP_RANGE)
            .setBaseValue(collector == Collector.LARGE ? 65.0D : 0.5D);
        this.fixtures.add(this.maid);
        if (collector == Collector.MAGNET) {
            this.maid.getBaubleInventory()
                .setInventorySlotContents(0, new ItemStack(ModItems.ITEM_MAGNET_BAUBLE));
            this.maid.ticksExisted = 60;
        }
        add(arrow(), "a");
        add(item(2), "b");
        EntityXPOrb xp = new EntityXPOrb(this.world, this.maid.posX + 0.1D, this.maid.posY, this.maid.posZ, 5);
        xp.ticksExisted = 3;
        add(xp, "c");
        add(new EntityPowerPoint(this.world, this.maid.posX + 0.1D, this.maid.posY, this.maid.posZ, 20), "d");
        add(item(3), "e");
        add(arrow(), "f");
        if (scenario.equals("capacity")) {
            MaidInventory inventory = this.maid.getMaidInventory();
            for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < inventory.getAvailableMaxIndex(); ++slot)
                inventory.setInventorySlotContents(slot, new ItemStack(Items.flint, 64));
            inventory.setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, new ItemStack(Items.stick, 61));
        }
        if (scenario.equals("sim-override")) ((EntityArrow) named("a")).canBePickedUp = 0;
        this.scenario = scenario;
        this.trace.clear();
        this.simulated = this.actual = this.posted = 0;
    }

    private EntityItem item(int count) {
        EntityItem item = new EntityItem(
            this.world,
            this.maid.posX + 0.1D,
            this.maid.posY,
            this.maid.posZ,
            new ItemStack(Items.stick, count));
        item.delayBeforeCanPickup = 0;
        return item;
    }

    private EntityArrow arrow() {
        EntityArrow arrow = new EntityArrow(this.world, this.maid.posX + 0.1D, this.maid.posY, this.maid.posZ);
        NBTTagCompound data = new NBTTagCompound();
        arrow.writeEntityToNBT(data);
        data.setByte("inGround", (byte) 1);
        data.setByte("pickup", (byte) 1);
        data.setByte("shake", (byte) 0);
        arrow.readEntityFromNBT(data);
        check(((ArrowAccessor) arrow).tlmInGround(), "real test arrow is embedded");
        return arrow;
    }

    private void add(Entity target, String name) {
        target.forceSpawn = true;
        check(this.world.spawnEntityInWorld(target), "real batch target enters a loaded server chunk");
        this.fixtures.add(target);
        this.names.put(target, name);
    }

    private Entity named(String name) {
        return this.names.entrySet()
            .stream()
            .filter(
                entry -> entry.getValue()
                    .equals(name))
            .findFirst()
            .orElseThrow()
            .getKey();
    }

    private int count(Item type) {
        int count = 0;
        for (int slot = 0; slot < this.maid.getMaidInventory()
            .getSizeInventory(); ++slot) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == type) count += stack.stackSize;
        }
        return count;
    }

    private int countPrefix(List<String> expected, String prefix) {
        int count = 0;
        for (String entry : expected) if (entry.startsWith(prefix)) ++count;
        return count;
    }

    private void invoke(Collector collector) {
        ++this.invocations;
        if (collector == Collector.MAGNET) {
            MaidBaubleHelper.tick(this.maid);
            return;
        }
        try {
            Method nearby = EntityMaid.class.getDeclaredMethod("pickupNearbyItems");
            nearby.setAccessible(true);
            nearby.invoke(this.maid);
        } catch (InvocationTargetException failure) {
            throw new AssertionError("native batch collector failed", failure.getCause());
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("native nearby entry exists", failure);
        }
    }

    @SubscribeEvent
    public void preItem(MaidPickupEvent.ItemResultPre event) {
        prePickup(event);
    }

    @SubscribeEvent
    public void preArrow(MaidPickupEvent.ArrowResult event) {
        prePickup(event);
    }

    @SubscribeEvent
    public void preExperience(MaidPickupEvent.ExperienceResult event) {
        prePickup(event);
    }

    @SubscribeEvent
    public void prePowerPoint(MaidPickupEvent.PowerPointResult event) {
        prePickup(event);
    }

    private void prePickup(MaidPickupEvent event) {
        if (event.getMaid() != this.maid || event instanceof MaidPickupEvent.ItemResultPost) return;
        Entity target;
        if (event instanceof MaidPickupEvent.ItemResultPre item) target = item.getEntityItem();
        else if (event instanceof MaidPickupEvent.ArrowResult arrow) target = arrow.getArrow();
        else if (event instanceof MaidPickupEvent.ExperienceResult xp) target = xp.getExperienceOrb();
        else if (event instanceof MaidPickupEvent.PowerPointResult power) target = power.getPowerPoint();
        else return;
        String name = this.names.get(target);
        if (name == null) return;
        boolean first = event.isSimulate() ? this.simulated++ == 0 : this.actual++ == 0;
        this.trace.add((event.isSimulate() ? "sim:" : "act:") + name);
        if (!first) return;
        if (event.isSimulate() && this.scenario.startsWith("query-")) mutate(this.scenario.substring(6));
        if (!event.isSimulate() && this.scenario.startsWith("actual-")) mutate(this.scenario.substring(7));
        if (event.isSimulate() && this.scenario.equals("cancel-sim")) event.setCanceled(true);
        if (!event.isSimulate() && this.scenario.equals("cancel-actual")) event.setCanceled(true);
        if (event.isSimulate() && this.scenario.equals("sim-override")) {
            event.setCanPickup(true);
            event.setCanceled(true);
        }
        if (!event.isSimulate() && this.scenario.equals("kill-next")) named("b").setDead();
        if (!event.isSimulate() && this.scenario.equals("spawn-actual")) {
            EntityXPOrb late = new EntityXPOrb(this.world, this.maid.posX + 0.1D, this.maid.posY, this.maid.posZ, 5);
            late.ticksExisted = 3;
            late.forceSpawn = true;
            check(this.world.spawnEntityInWorld(late), "actual callback spawns an additional real XP orb");
            this.fixtures.add(late);
            this.late = late;
        }
    }

    private void mutate(String policy) {
        switch (policy) {
            case "disable" -> this.maid.setPickupEnabled(false);
            case "type" -> this.maid.setPickupType(PickType.ONLY_XP);
            case "untame" -> this.maid.setTamed(false);
            case "dead" -> this.maid.setHealth(0.0F);
            default -> throw new AssertionError("unknown batch mutation");
        }
    }

    @SubscribeEvent
    public void post(MaidPickupEvent.ItemResultPost event) {
        if (event.getMaid() == this.maid) ++this.posted;
    }

    private void check(boolean value, String message) {
        ++this.checks;
        if (!value) throw new AssertionError(message);
    }

    private void cleanup() {
        this.maid = null;
        this.late = null;
        this.names.clear();
        for (Entity fixture : this.fixtures) {
            fixture.setDead();
            if (fixture.addedToChunk) this.world.removeEntity(fixture);
        }
        this.fixtures.clear();
    }

    @Override
    public void close() {
        if (this.closed) return;
        this.closed = true;
        if (this.started) {
            MinecraftForge.EVENT_BUS.unregister(this);
            cleanup();
        }
    }

    private enum Collector {

        NEARBY("nearby"),
        MAGNET("magnet"),
        LARGE("large");

        private final String label;

        Collector(String label) {
            this.label = label;
        }
    }
}
