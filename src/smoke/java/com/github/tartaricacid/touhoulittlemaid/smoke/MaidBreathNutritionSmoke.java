package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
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
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidBreath;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.network.MaidHealParticleMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.network.FMLOutboundHandler;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Start-time nutrition and real-world consumption regression for the isolated swim smoke. */
final class MaidBreathNutritionSmoke implements AutoCloseable {

    private static final int FOOD_TICKS = 32;
    private static final int FINISH_TICK = 42;
    private static final String CAPTURE_HANDLER = "maid-breath-nutrition-capture";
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
    private EmbeddedChannel messageChannel;
    private EntityPlayerMP observer;
    private boolean observerWatching;
    private Throwable captureFailure;
    private int healMessageCount;
    private int recipientMessageCount;
    private EntityMaid lateWatcherProbe;
    private final List<Integer> lateWatcherMessageTicks = new ArrayList<>();
    private final List<Integer> lateWatcherLegacyParticleTicks = new ArrayList<>();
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

    private static void registerIsolatedTask() {
        MaidTaskManager.register(new IMaidTask() {

            @Override
            public String getId() {
                return "tlm_breath_meal_smoke:isolated";
            }

            @Override
            public boolean enableEating(EntityMaid maid) {
                return false;
            }

            @Override
            public net.minecraft.entity.ai.EntityAIBase createTask(EntityMaid maid) {
                return null;
            }
        });
    }

    static void registerItems() {
        registerIsolatedTask();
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
            installMessageCapture();
            world.playerEntities.add(observer);
            watchObserver(false);
            testRecipients();
            add("consume", BREATH_FOOD, 0L, 10.0F, 1, FOOD_TICKS, 12.64F, 0);
            add("fast", BREATH_FOOD, 0L, 10.0F, 2, 16, 12.64F, 0);
            interrupted = add("interrupt", BREATH_FOOD, 0L, 10.0F, 1, -1, 12.64F, 0);
            restarted = add("restart", BREATH_FOOD, 0L, 10.0F, 1, 37, 12.64F, 0, 5);
            add("full", BREATH_FOOD, 0L, 20.0F, 1, FOOD_TICKS, 20.0F, 0);
            add("small-success", SMALL_FOOD, 0L, 10.0F, 1, FOOD_TICKS, 11.0F, 0);
            add("small-failure", SMALL_FOOD, 6L, 10.0F, 1, FOOD_TICKS, 10.0F);
            add("potion", Items.potionitem, 0L, 10.0F, 1, FOOD_TICKS, 10.0F);
            add("zero-duration", ZERO_DURATION_FOOD, 0L, 10.0F, 1, -1, 10.0F);
            dead = add("dead", BREATH_FOOD, 0L, 10.0F, 1, -1, 12.64F, 0);
            Scenario sameTick = add("same-tick-restart", BREATH_FOOD, 0L, 10.0F, 1, FOOD_TICKS, 12.64F, 0, 0);
            sameTick.maid.tasks.removeTask(sameTick.breath);
            requireBorrowedHands(sameTick, "goal reset preserves same-tick borrowing");
            sameTick.maid.stopUsingItem();
            sameTick.maid.setPosition(54.5D, 80.0D, 29.5D);
            sameTick.maid.setAir(80);
            startGoal(sameTick);
            sameTick.expectedHealth = 15.28F;
            park(sameTick);
            requireHealth(sameTick.maid, 15.28F, "two starts in one world tick heal independently");
            checkMessages(0);
            started = true;
            prepareNextEntityTick();
        } catch (RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    private Scenario add(String name, Item item, long seed, float health, int speed, int consumeTick,
        float expectedHealth, Integer... messages) {
        Scenario scenario = new Scenario(name, new EntityMaid(world), item, consumeTick, expectedHealth, messages);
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

    private void installMessageCapture() {
        try {
            Field channels = SimpleNetworkWrapper.class.getDeclaredField("channels");
            channels.setAccessible(true);
            Object channel = ((Map<?, ?>) channels.get(CommonProxy.NETWORK)).get(Side.SERVER);
            require(channel instanceof EmbeddedChannel, "real SimpleNetworkWrapper server embedded channel");
            messageChannel = (EmbeddedChannel) channel;
            messageChannel.pipeline()
                .addLast(CAPTURE_HANDLER, new ChannelOutboundHandlerAdapter() {

                    @Override
                    public void write(ChannelHandlerContext context, Object message, ChannelPromise promise)
                        throws Exception {
                        if (message instanceof MaidHealParticleMessage) {
                            MaidHealParticleMessage healMessage = (MaidHealParticleMessage) message;
                            try {
                                require(
                                    context.channel()
                                        .attr(FMLOutboundHandler.FML_MESSAGETARGET)
                                        .get() == FMLOutboundHandler.OutboundTarget.PLAYER,
                                    "heal message uses real NETWORK.sendTo PLAYER target");
                                require(
                                    context.channel()
                                        .attr(FMLOutboundHandler.FML_MESSAGETARGETARGS)
                                        .get() == observer,
                                    "heal message targets the actual world observer");
                                capture(healMessage);
                            } catch (RuntimeException | Error failure) {
                                captureFailure = failure;
                            }
                        }
                        // Continue through FML's actual codec; its unattached dispatcher safely drops the packet.
                        context.write(message, promise);
                    }
                });
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot inspect real SimpleNetworkWrapper server channel", failure);
        }
    }

    private void watchObserver(boolean delivered) {
        require(!observerWatching, "observer registers with player manager once");
        world.getPlayerManager()
            .addPlayer(observer);
        observerWatching = true;
        if (delivered) observer.loadedChunks.clear();
    }

    private void unwatchObserver() {
        if (!observerWatching) return;
        world.getPlayerManager()
            .removePlayer(observer);
        observerWatching = false;
    }

    private void testRecipients() {
        ChunkCoordIntPair startChunk = new ChunkCoordIntPair(3, 1);
        require(
            observer.loadedChunks.contains(startChunk) && !world.getPlayerManager()
                .isPlayerWatchingChunk(observer, 3, 1),
            "pending chunk subscriber is queued before its initial chunk delivery");
        testRecipient("pending", 54.5D, 80.0D, 29.5D, true);
        observer.loadedChunks.clear();
        require(
            world.getPlayerManager()
                .isPlayerWatchingChunk(observer, 3, 1),
            "delivered chunk subscriber is a real player-manager watcher");
        testRecipient("delivered", 54.5D, 80.0D, 29.5D, true);

        // Keep the real chunk subscription fixed; distance uses the maid's integer block origin (54, 80, 29).
        observer.setPosition(54.0D, 271.999D, 29.0D);
        testRecipient("inside-192", 54.5D, 80.0D, 29.5D, true);
        observer.setPosition(54.0D, 272.0D, 29.0D);
        testRecipient("at-192", 54.5D, 80.0D, 29.5D, false);
        observer.setPosition(54.0D, 272.001D, 29.0D);
        testRecipient("outside-192", 54.5D, 80.0D, 29.5D, false);

        unwatchObserver();
        observer.setPosition(-64.5D, 80.0D, 29.5D);
        world.theChunkProviderServer.loadChunk(-1, 1);
        watchObserver(true);
        require(
            world.getPlayerManager()
                .isPlayerWatchingChunk(observer, -1, 1)
                && !world.getPlayerManager()
                    .isPlayerWatchingChunk(observer, 0, 1),
            "negative-coordinate fixture distinguishes floor chunk -1 from truncation chunk 0");
        testRecipient("negative-floor", -0.5D, 80.0D, 29.5D, true);

        unwatchObserver();
        observer.setPosition(74.5D, 80.0D, 30.5D);
        require(
            !world.getPlayerManager()
                .isPlayerWatchingChunk(observer, 3, 1) && !observer.loadedChunks.contains(startChunk),
            "non-watcher has neither delivered nor pending chunk subscription");
        testRecipient("non-watcher", 54.5D, 80.0D, 29.5D, false);
        lateWatcherProbe = recipientProbe(54.5D, 80.0D, 29.5D);
        lateWatcherProbe.startBreathingItem(MaidInventory.MAIN_HAND);
        requireHealth(lateWatcherProbe, 12.64F, "unwatched start still heals immediately");
        require(lateWatcherMessageTicks.isEmpty(), "unwatched start sends no heal message");
        lateWatcherProbe.setPosition(78.5D, 80.0D, 31.5D);
        lateWatcherProbe.forceSpawn = true;
        require(world.spawnEntityInWorld(lateWatcherProbe), "spawn late-watcher probe for real world ticking");
        watchObserver(true);
        world.getEntityTracker()
            .func_85172_a(
                observer,
                world.getChunkFromChunkCoords(lateWatcherProbe.chunkCoordX, lateWatcherProbe.chunkCoordZ));
        require(
            world.getEntityTracker()
                .getTrackingPlayers(lateWatcherProbe)
                .contains(observer),
            "late observer really tracks probe after its healing start");
        requireCaptureHealthy();
        recipientMessageCount = healMessageCount;
        require(recipientMessageCount == 4, "pending, delivered, inside-radius and negative-floor starts send once");
        System.out.println(
            "MAID_SWIM_BREATH_HEAL_RECIPIENT_PASS pending=true delivered=true nonWatcher=false"
                + " strict192=true negativeFloor=true messages=4 wireInts=2 target=observer outbound=realSendTo");
    }

    private void testRecipient(String label, double x, double y, double z, boolean receives) {
        EntityMaid probe = recipientProbe(x, y, z);
        int before = healMessageCount;
        try {
            probe.startBreathingItem(MaidInventory.MAIN_HAND);
            require(probe.isUsingItem(), "recipient probe starts real breathing use: " + label);
            requireHealth(probe, 12.64F, "recipient probe heals at start: " + label);
            requireCaptureHealthy();
            require(
                healMessageCount == before + (receives ? 1 : 0),
                "real sendTo recipient filter: " + label + " messages=" + (healMessageCount - before));
        } finally {
            probe.stopUsingItem();
            probe.setDead();
        }
    }

    private EntityMaid recipientProbe(double x, double y, double z) {
        EntityMaid probe = new EntityMaid(world);
        require(
            probe.setTask("tlm_breath_meal_smoke:isolated"),
            "recipient probe isolates breathing messages from CORE meals");
        removeGoals(probe.tasks);
        removeGoals(probe.targetTasks);
        probe.setPosition(x, y, z);
        probe.setHomeMode(true);
        probe.setHealth(10.0F);
        probe.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(BREATH_FOOD));
        probe.getRNG()
            .setSeed(0L);
        return probe;
    }

    private static ItemStack stack(Item item, int count) {
        ItemStack stack = new ItemStack(item, count);
        if (item == Items.potionitem) stack.setItemDamage(8237);
        return stack;
    }

    private static void prepare(EntityMaid maid, ItemStack food, float health) {
        require(
            maid.setTask("tlm_breath_meal_smoke:isolated"),
            "BREATH fixture isolates nutrition timing from CORE meal starts");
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
        if (scenario.item == ZERO_DURATION_FOOD)
            requireBorrowedHands(scenario, "failed start retains the borrowed and hidden hands");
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
            requireBorrowedHands(interrupted, "goal reset preserves interrupted borrowing");
            require(interrupted.maid.isUsingItem(), "goal removal does not cancel the independent item-use timer");
            interrupted.maid.stopUsingItem();
            require(count(interrupted, BREATH_FOOD) == 2, "interruption leaves food unconsumed");
            requireHealth(interrupted.maid, 12.64F, "interruption retains start healing");
            restarted.maid.tasks.removeTask(restarted.breath);
            requireBorrowedHands(restarted, "goal reset retains the restart hand and hidden original");
            restarted.maid.stopUsingItem();
            restarted.maid.setPosition(54.5D, 80.0D, 29.5D);
            restarted.maid.setAir(80);
            startGoal(restarted);
            restarted.expectedHealth = 15.28F;
            park(restarted);
            requireHealth(restarted.maid, 15.28F, "second start heals independently after five ticks");
        }
        if (elapsed == 31) dead.maid.setHealth(0.0F);
        checkMessages(elapsed);
        for (Scenario scenario : scenarios) {
            if (scenario != dead || elapsed < 31) {
                require(scenario.maid.isEntityAlive(), "nutrition probe remains alive: " + scenario.name);
                requireHealth(scenario.maid, scenario.expectedHealth, "no completion-time healing: " + scenario.name);
            }
            if (scenario.consumeTick > 0) checkConsumption(scenario, elapsed);
        }
        if (elapsed == FOOD_TICKS) {
            require(
                !dead.maid.isEntityAlive() && !dead.maid.isDead,
                "dead probe remains a ticked corpse at its original particle deadline");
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
            int scenarioMessages = 0;
            for (Scenario scenario : scenarios) scenarioMessages += scenario.expectedMessageTicks.size();
            require(
                healMessageCount == recipientMessageCount + scenarioMessages,
                "no extra messages after successful starts or later watcher subscription");
            done = true;
            System.out.println(
                "MAID_SWIM_BREATH_NUTRITION_WORLD_PASS ticks=" + elapsed
                    + " consume=32 fastConsume=16 startMessageTick=0 delay=32 restartMessages=0,5 sameTickMessages=0,0 interruptRetained=true fullHealthMessage=true"
                    + " potionMessageCount=0 failedRollMessageCount=0 zeroDurationMessageCount=0 deadMessageTick=0 deadMessageCount=1 legacyStatus65=0 outbound=realSendTo");
            System.out.println(
                "MAID_SWIM_BREATH_HEAL_NO_REPLAY_PASS ticks=" + elapsed
                    + " lateWatcherMessage=0 lateWatcherStatus65=0 clientWallClock=separateAcceptance");
        }
        prepareNextEntityTick();
    }

    private void prepareNextEntityTick() {
        // Real world ticks still drive consumption; isolate exact health checks from passive randomRestoreHealth.
        for (Scenario scenario : scenarios) scenario.maid.getRNG()
            .setSeed(0L);
        if (lateWatcherProbe != null) lateWatcherProbe.getRNG()
            .setSeed(0L);
    }

    private void checkMessages(int elapsed) {
        requireCaptureHealthy();
        require(lateWatcherMessageTicks.isEmpty(), "later chunk watching does not replay a past healing start");
        require(
            lateWatcherLegacyParticleTicks.isEmpty(),
            "later chunk watching receives no legacy delayed status 65: " + lateWatcherLegacyParticleTicks);
        for (Scenario scenario : scenarios) {
            int expectedCount = 0;
            for (Integer tick : scenario.expectedMessageTicks) if (tick <= elapsed) expectedCount++;
            require(
                scenario.messageTicks.equals(scenario.expectedMessageTicks.subList(0, expectedCount)),
                "healing start immediately sends one original-duration message: " + scenario.name
                    + " elapsed="
                    + elapsed
                    + " actual="
                    + scenario.messageTicks);
            require(
                scenario.messageDelayTicks.size() == expectedCount && scenario.messageDelayTicks.stream()
                    .allMatch(delay -> delay == FOOD_TICKS),
                "message delay stays at original duration regardless of item-use speed: " + scenario.name);
            require(
                scenario.legacyParticleTicks.isEmpty(),
                "breathing never sends legacy status 65: " + scenario.name + " actual=" + scenario.legacyParticleTicks);
        }
    }

    private void requireCaptureHealthy() {
        if (captureFailure != null) throw new AssertionError("Heal-message outbound capture failed", captureFailure);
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

    private static void requireBorrowedHands(Scenario scenario, String label) {
        ItemStack main = scenario.maid.getItemInHand(MaidInventory.MAIN_HAND);
        ItemStack off = scenario.maid.getItemInHand(MaidInventory.OFF_HAND);
        ItemStack hidden = scenario.maid.getHideInv()
            .getStackInSlot(0);
        require(
            main != null && main.getItem() == Items.stick
                && off != null
                && off.getItem() == scenario.item
                && hidden != null
                && hidden.getItem() == Items.flint,
            label + ": " + scenario.name);
    }

    private static void requireHands(Scenario scenario, String label) {
        ItemStack main = scenario.maid.getItemInHand(MaidInventory.MAIN_HAND);
        ItemStack off = scenario.maid.getItemInHand(MaidInventory.OFF_HAND);
        require(
            main != null && main.getItem() == Items.stick
                && off != null
                && off.getItem() == Items.flint
                && scenario.maid.getHideInv()
                    .getStackInSlot(0) == null,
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
            int elapsed = (int) (world.getTotalWorldTime() - startWorldTick);
            if (lateWatcherProbe != null && lateWatcherProbe.getEntityId() == entity) {
                lateWatcherLegacyParticleTicks.add(elapsed);
                return;
            }
            for (Scenario scenario : scenarios) {
                if (scenario.maid.getEntityId() == entity) {
                    scenario.legacyParticleTicks.add(elapsed);
                    return;
                }
            }
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot inspect entity-status packet", failure);
        } finally {
            bytes.release();
        }
    }

    private void capture(MaidHealParticleMessage message) {
        require(message.getDelayTicks() == FOOD_TICKS, "outbound breathing message carries original use duration 32");
        ByteBuf bytes = Unpooled.buffer();
        try {
            message.toBytes(bytes);
            require(bytes.readableBytes() == 8, "heal-message wire format contains exactly two integers");
            MaidHealParticleMessage decoded = new MaidHealParticleMessage();
            decoded.fromBytes(bytes);
            require(
                decoded.getEntityId() == message.getEntityId() && decoded.getDelayTicks() == message.getDelayTicks()
                    && !bytes.isReadable(),
                "actual outbound entityId and delayTicks survive serialization roundtrip");
        } finally {
            bytes.release();
        }
        healMessageCount++;
        int elapsed = (int) (world.getTotalWorldTime() - startWorldTick);
        if (lateWatcherProbe != null && message.getEntityId() == lateWatcherProbe.getEntityId()) {
            lateWatcherMessageTicks.add(elapsed);
        }
        for (Scenario scenario : scenarios) {
            if (scenario.maid.getEntityId() == message.getEntityId()) {
                scenario.messageTicks.add(elapsed);
                scenario.messageDelayTicks.add(message.getDelayTicks());
                return;
            }
        }
    }

    boolean isDone() {
        return done;
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        if (messageChannel != null) messageChannel.pipeline()
            .remove(CAPTURE_HANDLER);
        if (observer != null) {
            unwatchObserver();
            world.getEntityTracker()
                .removePlayerFromTrackers(observer);
            world.playerEntities.remove(observer);
        }
        for (Scenario scenario : scenarios) {
            scenario.maid.tasks.removeTask(scenario.breath);
            scenario.breath.resetTask();
            scenario.maid.stopUsingItem();
            scenario.maid.setDead();
            world.removeEntity(scenario.maid);
        }
        if (lateWatcherProbe != null) {
            lateWatcherProbe.stopUsingItem();
            lateWatcherProbe.setDead();
            world.removeEntity(lateWatcherProbe);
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
        private final List<Integer> expectedMessageTicks;
        private final List<Integer> messageTicks = new ArrayList<>();
        private final List<Integer> messageDelayTicks = new ArrayList<>();
        private final List<Integer> legacyParticleTicks = new ArrayList<>();
        private float expectedHealth;

        private Scenario(String name, EntityMaid maid, Item item, int consumeTick, float expectedHealth,
            Integer[] messages) {
            this.name = name;
            this.maid = maid;
            this.breath = new EntityAIMaidBreath(maid);
            this.item = item;
            this.consumeTick = consumeTick;
            this.expectedHealth = expectedHealth;
            this.expectedMessageTicks = Arrays.asList(messages);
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
