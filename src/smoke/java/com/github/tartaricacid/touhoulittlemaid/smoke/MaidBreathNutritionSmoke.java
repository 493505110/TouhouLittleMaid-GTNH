package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.potion.Potion;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidBreath;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.registry.GameRegistry;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Start-time nutrition and real-world consumption regression for the isolated swim smoke. */
final class MaidBreathNutritionSmoke implements AutoCloseable {

    private static final int FOOD_TICKS = 32;
    private static final int FINISH_TICK = 42;
    private static final ItemFood BREATH_FOOD = breathingFood(new ItemFood(6, 0.6F, false));
    private static final ItemFood SMALL_FOOD = breathingFood(new ItemFood(1, 0.0F, false));
    private static final ItemFood ZERO_DURATION_FOOD = breathingFood(new ItemFood(6, 0.6F, false) {

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return 0;
        }
    });

    private final WorldServer world;
    private final List<Scenario> scenarios = new ArrayList<>();
    private CaptureNetworkManager network;
    private EntityPlayerMP observer;
    private long startWorldTick;
    private boolean started;
    private boolean done;
    private boolean closed;
    private Scenario interrupted;
    private Scenario restarted;
    private Scenario dead;

    MaidBreathNutritionSmoke(WorldServer world) {
        this.world = world;
    }

    static void registerItems() {
        GameRegistry.registerItem(BREATH_FOOD, "breath_nutrition_food");
        GameRegistry.registerItem(SMALL_FOOD, "breath_small_nutrition_food");
        GameRegistry.registerItem(ZERO_DURATION_FOOD, "breath_zero_duration_food");
    }

    private static ItemFood breathingFood(ItemFood food) {
        return food.setPotionEffect(Potion.waterBreathing.id, 60, 0, 1.0F);
    }

    static void testStart(WorldServer world) {
        EntityMaid probe = new EntityMaid(world);
        EntityAIMaidBreath breath = new EntityAIMaidBreath(probe);
        try {
            prepare(probe, new ItemStack(BREATH_FOOD), 10.0F);
            require(breath.shouldExecute(), "nutrition food is selected by the submerged low-air goal");
            breath.startExecuting();
            require(probe.isUsingItem(), "nutrition food has started using");
            requireHealth(probe, 12.64F, "breath food immediately heals nutrition / 5");
            require(
                probe.getItemInHand(MaidInventory.OFF_HAND)
                    .getItem() == BREATH_FOOD && probe.getItemInHand(MaidInventory.OFF_HAND).stackSize == 1
                    && !probe.isPotionActive(Potion.waterBreathing.id),
                "start healing precedes consumption and water-breathing effect");
        } finally {
            breath.resetTask();
            probe.setDead();
        }
        testRandomDraw(world, SMALL_FOOD, 0L, 0, 11.0F, true);
        testRandomDraw(world, SMALL_FOOD, 6L, 1, 10.0F, true);
        testRandomDraw(world, Items.potionitem, 0L, 0, 10.0F, true);
        testRandomDraw(world, ZERO_DURATION_FOOD, 0L, 0, 10.0F, false);
        System.out.println(
            "MAID_SWIM_BREATH_NUTRITION_START_PASS immediate=12.64 total1Rolls=0,1 randomDraws=1 potionHeal=0 zeroDurationDraws=0");
    }

    private static void testRandomDraw(WorldServer world, Item item, long seed, int roll, float health,
        boolean succeeds) {
        EntityMaid probe = new EntityMaid(world);
        try {
            probe.setHealth(10.0F);
            probe.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(item));
            probe.getRNG()
                .setSeed(seed);
            Random expected = new Random(seed);
            if (succeeds) require(expected.nextInt(5) == roll, "fixed nutrition boundary seed");
            probe.startBreathingItem(MaidInventory.MAIN_HAND);
            require(probe.isUsingItem() == succeeds, "valid use duration gates breathing start");
            requireHealth(probe, health, "nutrition boundary or non-food healing");
            require(
                probe.getRNG()
                    .nextLong() == expected.nextLong(),
                "successful starts draw exactly once; zero-duration failure does not draw");
            if (succeeds) {
                long activeSeed = 417L;
                probe.getRNG()
                    .setSeed(activeSeed);
                probe.startBreathingItem(MaidInventory.MAIN_HAND);
                requireHealth(probe, health, "active-use rejection cannot heal twice");
                require(
                    probe.getRNG()
                        .nextLong() == new Random(activeSeed).nextLong(),
                    "active-use rejection does not draw");
            }
        } finally {
            probe.stopUsingItem();
            probe.setDead();
        }
    }

    void start() {
        require(!started && !closed, "nutrition fixture starts once");
        startWorldTick = world.getTotalWorldTime();
        try {
            network = new CaptureNetworkManager();
            MinecraftServer server = MinecraftServer.getServer();
            observer = new EntityPlayerMP(
                server,
                world,
                new GameProfile(UUID.fromString("8c5a4689-cb4b-4a94-9cf0-5544212bead8"), "BreathObserver"),
                new ItemInWorldManager(world));
            observer.setPosition(74.5D, 80.0D, 30.5D);
            new NetHandlerPlayServer(server, network, observer) {

                @Override
                public void sendPacket(Packet packet) {
                    capture(packet);
                }
            };
            add("consume", BREATH_FOOD, 0L, 10.0F, 1, FOOD_TICKS, 12.64F, FOOD_TICKS);
            add("fast", BREATH_FOOD, 0L, 10.0F, 2, 16, 12.64F, FOOD_TICKS);
            interrupted = add("interrupt", BREATH_FOOD, 0L, 10.0F, 1, -1, 12.64F, FOOD_TICKS);
            restarted = add("restart", BREATH_FOOD, 0L, 10.0F, 1, 37, 12.64F, FOOD_TICKS, 37);
            add("full", BREATH_FOOD, 0L, 20.0F, 1, FOOD_TICKS, 20.0F, FOOD_TICKS);
            add("small-success", SMALL_FOOD, 0L, 10.0F, 1, FOOD_TICKS, 11.0F, FOOD_TICKS);
            add("small-failure", SMALL_FOOD, 6L, 10.0F, 1, FOOD_TICKS, 10.0F);
            add("potion", Items.potionitem, 0L, 10.0F, 1, FOOD_TICKS, 10.0F);
            add("zero-duration", ZERO_DURATION_FOOD, 0L, 10.0F, 1, -1, 10.0F);
            dead = add("dead", BREATH_FOOD, 0L, 10.0F, 1, -1, 12.64F);
            Scenario sameTick = add(
                "same-tick-restart",
                BREATH_FOOD,
                0L,
                10.0F,
                1,
                FOOD_TICKS,
                12.64F,
                FOOD_TICKS,
                FOOD_TICKS);
            sameTick.maid.tasks.removeTask(sameTick.breath);
            sameTick.maid.setPosition(54.5D, 80.0D, 29.5D);
            sameTick.maid.setAir(80);
            startGoal(sameTick);
            sameTick.expectedHealth = 15.28F;
            park(sameTick);
            requireHealth(sameTick.maid, 15.28F, "two starts in one world tick heal independently");
            started = true;
        } catch (RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    private Scenario add(String name, Item item, long seed, float health, int speed, int consumeTick,
        float expectedHealth, Integer... particles) {
        Scenario scenario = new Scenario(name, new EntityMaid(world), item, consumeTick, expectedHealth, particles);
        scenarios.add(scenario);
        prepare(scenario.maid, stack(item, item == Items.potionitem ? 1 : 2), health);
        removeGoals(scenario.maid.tasks);
        removeGoals(scenario.maid.targetTasks);
        scenario.maid.getEntityAttribute(EntityMaid.MAID_USE_ITEM_SPEED)
            .setBaseValue(speed);
        scenario.maid.getRNG()
            .setSeed(seed);
        startGoal(scenario);
        requireHealth(scenario.maid, expectedHealth, "world probe start health: " + name);
        require(!scenario.maid.isPotionActive(Potion.waterBreathing.id), "no effect before consumption: " + name);
        park(scenario);
        scenario.maid.forceSpawn = true;
        require(world.spawnEntityInWorld(scenario.maid), "spawn nutrition probe: " + name);
        world.getEntityTracker()
            .func_85172_a(
                observer,
                world.getChunkFromChunkCoords(scenario.maid.chunkCoordX, scenario.maid.chunkCoordZ));
        require(
            world.getEntityTracker()
                .getTrackingPlayers(scenario.maid)
                .contains(observer),
            "real tracker observer: " + name);
        return scenario;
    }

    private static ItemStack stack(Item item, int count) {
        ItemStack stack = new ItemStack(item, count);
        if (item == Items.potionitem) stack.setItemDamage(8237);
        return stack;
    }

    private static void prepare(EntityMaid maid, ItemStack food, float health) {
        maid.setPosition(54.5D, 80.0D, 29.5D);
        maid.setHomeMode(true);
        maid.setAir(80);
        maid.setHealth(health);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.stick));
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.flint));
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, food);
    }

    private static void removeGoals(EntityAITasks tasks) {
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<>(tasks.taskEntries)) {
            tasks.removeTask(entry.action);
        }
    }

    private static void startGoal(Scenario scenario) {
        scenario.maid.tasks.addTask(0, scenario.breath);
        // The native selector only considers new starts once every three selector calls.
        for (int tick = 0; tick < 3 && !scenario.maid.isUsingItem(); tick++) {
            scenario.maid.tasks.onUpdateTasks();
        }
        require(
            scenario.maid.isUsingItem() == (scenario.item != ZERO_DURATION_FOOD),
            "native breath selector starts usable items: " + scenario.name);
        if (scenario.item == ZERO_DURATION_FOOD) requireHands(scenario, "failed start returns borrowed hands");
    }

    private void park(Scenario scenario) {
        int index = scenarios.indexOf(scenario);
        scenario.maid.setPosition(70.5D + (index % 4) * 2.0D, 80.0D, 27.5D + (index / 4) * 2.0D);
        scenario.maid.motionX = scenario.maid.motionY = scenario.maid.motionZ = 0.0D;
        scenario.maid.getNavigator()
            .clearPathEntity();
    }

    void tick() {
        if (!started || done || closed) return;
        int elapsed = (int) (world.getTotalWorldTime() - startWorldTick);
        require(elapsed > 0 && elapsed <= FINISH_TICK, "nutrition world tick advances within fixture timeout");
        if (elapsed == 5) {
            interrupted.maid.tasks.removeTask(interrupted.breath);
            requireHands(interrupted, "interruption restores displaced hands");
            require(count(interrupted, BREATH_FOOD) == 2, "interruption leaves food unconsumed");
            requireHealth(interrupted.maid, 12.64F, "interruption retains start healing");
            restarted.maid.tasks.removeTask(restarted.breath);
            requireHands(restarted, "restart interruption restores hands");
            restarted.maid.setPosition(54.5D, 80.0D, 29.5D);
            restarted.maid.setAir(80);
            startGoal(restarted);
            restarted.expectedHealth = 15.28F;
            park(restarted);
            requireHealth(restarted.maid, 15.28F, "second start heals independently after five ticks");
        }
        if (elapsed == 31) dead.maid.setHealth(0.0F);
        for (Scenario scenario : scenarios) {
            if (scenario != dead || elapsed < 31) {
                require(scenario.maid.isEntityAlive(), "nutrition probe remains alive: " + scenario.name);
                requireHealth(scenario.maid, scenario.expectedHealth, "no completion-time healing: " + scenario.name);
            }
            int expectedCount = 0;
            for (Integer tick : scenario.expectedParticles) if (tick <= elapsed) expectedCount++;
            require(
                scenario.particleTicks.equals(scenario.expectedParticles.subList(0, expectedCount)),
                "status 65 uses independent original-duration delays: " + scenario.name
                    + " elapsed="
                    + elapsed
                    + " actual="
                    + scenario.particleTicks);
            if (scenario.consumeTick > 0) checkConsumption(scenario, elapsed);
        }
        if (elapsed == FOOD_TICKS) {
            require(
                !dead.maid.isEntityAlive() && !dead.maid.isDead,
                "death suppresses due particles while corpse is still ticked");
            require(
                world.getEntityTracker()
                    .getTrackingPlayers(dead.maid)
                    .contains(observer),
                "dead probe still has its real observer when its particle delay expires");
        }
        if (elapsed == FINISH_TICK) {
            require(count(interrupted, BREATH_FOOD) == 2, "interrupted food stays unconsumed after particle delay");
            require(
                !interrupted.maid.isPotionActive(Potion.waterBreathing.id),
                "interrupted food never applies effects");
            require(count(scenarios.get(8), ZERO_DURATION_FOOD) == 2, "zero-duration failure never consumes");
            done = true;
            System.out.println(
                "MAID_SWIM_BREATH_NUTRITION_WORLD_PASS ticks=" + elapsed
                    + " consume=32 fastConsume=16 particle=32 restartParticles=32,37 sameTickParticles=32,32 interruptRetained=true fullHealthParticle=true"
                    + " potionParticle=0 failedRollParticle=0 zeroDurationParticle=0 deadParticle=0 trackerPacket=true");
        }
    }

    private static void checkConsumption(Scenario scenario, int elapsed) {
        boolean finished = elapsed >= scenario.consumeTick;
        int original = scenario.item == Items.potionitem ? 1 : 2;
        require(
            count(scenario, scenario.item) == original - (finished ? 1 : 0),
            "consume exactly one at use completion: " + scenario.name);
        require(scenario.maid.isUsingItem() != finished, "use state follows actual item speed: " + scenario.name);
        require(
            scenario.maid.isPotionActive(Potion.waterBreathing.id) == finished,
            "breathing effect starts only on consumption: " + scenario.name);
        if (finished && scenario.item == Items.potionitem)
            require(count(scenario, Items.glass_bottle) == 1, "potion returns one bottle");
        if (elapsed > scenario.consumeTick) requireHands(scenario, "native breath reset restores both hands");
    }

    private static void requireHands(Scenario scenario, String label) {
        ItemStack main = scenario.maid.getItemInHand(MaidInventory.MAIN_HAND);
        ItemStack off = scenario.maid.getItemInHand(MaidInventory.OFF_HAND);
        require(
            main != null && main.getItem() == Items.stick && off != null && off.getItem() == Items.flint,
            label + ": " + scenario.name);
    }

    private static int count(Scenario scenario, Item item) {
        int total = 0;
        MaidInventory inventory = scenario.maid.getMaidInventory();
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) total += stack.stackSize;
        }
        return total;
    }

    private void capture(Packet packet) {
        if (!(packet instanceof S19PacketEntityStatus)) return;
        // S19's getters are CLIENT-only on 1.7.10; use its common-side wire format instead.
        ByteBuf bytes = Unpooled.buffer();
        try {
            packet.writePacketData(new PacketBuffer(bytes));
            int entity = bytes.readInt();
            int status = bytes.readByte();
            if (status != 65) return;
            for (Scenario scenario : scenarios) {
                if (scenario.maid.getEntityId() == entity) {
                    scenario.particleTicks.add((int) (world.getTotalWorldTime() - startWorldTick));
                    return;
                }
            }
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot inspect entity-status packet", failure);
        } finally {
            bytes.release();
        }
    }

    boolean isDone() {
        return done;
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        if (observer != null) world.getEntityTracker()
            .removePlayerFromTrackers(observer);
        for (Scenario scenario : scenarios) {
            scenario.maid.tasks.removeTask(scenario.breath);
            scenario.breath.resetTask();
            scenario.maid.stopUsingItem();
            scenario.maid.setDead();
            world.removeEntity(scenario.maid);
        }
        if (network != null) network.close();
    }

    private static void requireHealth(EntityMaid maid, float expected, String label) {
        require(Math.abs(maid.getHealth() - expected) < 0.0001F, label + " health=" + maid.getHealth());
    }

    private static void require(boolean result, String label) {
        if (!result) throw new AssertionError(label);
    }

    private static final class Scenario {

        private final String name;
        private final EntityMaid maid;
        private final EntityAIMaidBreath breath;
        private final Item item;
        private final int consumeTick;
        private final List<Integer> expectedParticles;
        private final List<Integer> particleTicks = new ArrayList<>();
        private float expectedHealth;

        private Scenario(String name, EntityMaid maid, Item item, int consumeTick, float expectedHealth,
            Integer[] particles) {
            this.name = name;
            this.maid = maid;
            this.breath = new EntityAIMaidBreath(maid);
            this.item = item;
            this.consumeTick = consumeTick;
            this.expectedHealth = expectedHealth;
            this.expectedParticles = Arrays.asList(particles);
        }
    }

    private static final class CaptureNetworkManager extends NetworkManager {

        private final EmbeddedChannel captureChannel = new EmbeddedChannel(new ChannelInboundHandlerAdapter());

        private CaptureNetworkManager() {
            super(false);
        }

        @Override
        public Channel channel() {
            return captureChannel;
        }

        private void close() {
            captureChannel.finish();
        }
    }
}
