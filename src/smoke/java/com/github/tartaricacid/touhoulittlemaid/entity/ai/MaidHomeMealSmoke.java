package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.potion.Potion;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.BaubleManager;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.IMaidBauble;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAfterEatEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTombstoneEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.IMaidMeal;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.network.MaidHealParticleMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntitySnackCabinet;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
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

/** MIT. Real entity item-use and home AI regression; compiled only by maid-home-meal-smoke.gradle. */
@Mod(
    modid = "tlm_home_meal_smoke",
    name = "Maid home meal smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidHomeMealSmoke {

    private static final ItemFood HEAL_FOOD = new ItemFood(6, 0.6F, false)
        .setPotionEffect(Potion.waterBreathing.id, 60, 0, 1.0F);
    private static final ItemFood HEAL_SMALL_FOOD = new ItemFood(1, 0.0F, false);
    private static final ItemFood HEAL_ZERO_DURATION_FOOD = new ItemFood(6, 0.6F, false) {

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return 0;
        }
    };
    private static final Item HEAL_CALLBACK_MEAL = new Item();
    private static final Item HEAL_CALLBACK_BAUBLE = new Item();
    private static final ItemFood LONG_MEAL = new ItemFood(6, 0.6F, false) {

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return 160;
        }
    };

    private WorldServer world;
    private int serverTicks;
    private int checks;
    private int eatEvents;
    private int customCompletions;
    private boolean cancelMealDrops;
    private int cancelledMealDrops;
    private EntityItem rejectedMealDrop;
    private EntityMaid deathProbe;
    private int deathMode = -1;
    private EntityTombstone deathGrave;
    private int deathGraveEvents;
    private int deathGraveJoins;
    private final List<EntityItem> deathDrops = new ArrayList<EntityItem>();
    private HealMealFixture activeHealFixture;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        GameRegistry.registerItem(LONG_MEAL, "long_home_meal");
        GameRegistry.registerItem(HEAL_FOOD, "heal_meal_food");
        GameRegistry.registerItem(HEAL_SMALL_FOOD, "heal_small_meal_food");
        GameRegistry.registerItem(HEAL_ZERO_DURATION_FOOD, "heal_zero_duration_meal_food");
        GameRegistry.registerItem(HEAL_CALLBACK_MEAL, "heal_meal_callback_item");
        GameRegistry.registerItem(HEAL_CALLBACK_BAUBLE, "heal_meal_callback_bauble");
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
        MaidMealManager.register(MaidMealType.HOME_MEAL, new IMaidMeal() {

            @Override
            public boolean canMaidEat(EntityMaid maid, ItemStack stack, int hand) {
                return stack.getItem() == Items.paper || stack.getItem() == Items.book
                    || (stack.getItem() == Items.feather && stack.stackSize > 1);
            }

            @Override
            public void onMaidEat(EntityMaid maid, ItemStack stack, int hand) {
                if (stack.getItem() == Items.book) {
                    maid.getMaidInventory()
                        .decrStackSize(hand, 1);
                } else {
                    maid.startUsingItem(hand, 8);
                }
            }

            @Override
            public boolean onMaidFinishEating(EntityMaid maid, ItemStack stack, int hand) {
                customCompletions++;
                maid.getMaidInventory()
                    .decrStackSize(hand, 1);
                return true;
            }
        });
        MaidMealManager.register(MaidMealType.HEAL_MEAL, new IMaidMeal() {

            @Override
            public boolean canMaidEat(EntityMaid maid, ItemStack stack, int hand) {
                return stack.getItem() == HEAL_CALLBACK_MEAL;
            }

            @Override
            public void onMaidEat(EntityMaid maid, ItemStack stack, int hand) {
                HealCase probe = activeHealFixture == null ? null : activeHealFixture.find(maid.getEntityId());
                if (probe != null) probe.ruleStarts++;
                maid.startUsingItem(hand, 8);
            }

            @Override
            public boolean onMaidFinishEating(EntityMaid maid, ItemStack stack, int hand) {
                HealCase probe = activeHealFixture == null ? null : activeHealFixture.find(maid.getEntityId());
                if (probe != null) probe.ruleFinishes++;
                maid.getMaidInventory()
                    .decrStackSize(hand, 1);
                return true;
            }
        });
        BaubleManager.bind(HEAL_CALLBACK_BAUBLE, new IMaidBauble() {

            @Override
            public void onMaidEat(EntityMaid maid, ItemStack bauble, ItemStack meal, MaidMealType type) {
                if (type != MaidMealType.HEAL_MEAL || activeHealFixture == null) return;
                HealCase probe = activeHealFixture.find(maid.getEntityId());
                if (probe == null) return;
                probe.baubleCalls++;
                if (probe.rejectByBauble) maid.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.stick));
            }
        });
    }

    @SubscribeEvent
    public void ate(MaidAfterEatEvent event) {
        eatEvents++;
    }

    @SubscribeEvent
    public void joining(EntityJoinWorldEvent event) {
        if (deathProbe != null) {
            if (event.entity instanceof EntityTombstone) {
                deathGraveJoins++;
                if (deathMode == 2) {
                    event.setCanceled(true);
                }
            } else if (event.entity instanceof EntityItem) {
                deathDrops.add((EntityItem) event.entity);
            }
        }
        if (cancelMealDrops && event.entity instanceof EntityItem) {
            EntityItem item = (EntityItem) event.entity;
            if (item.getEntityItem()
                .getItem() == Items.bread) {
                rejectedMealDrop = item;
                cancelledMealDrops++;
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void tombstone(MaidTombstoneEvent event) {
        if (event.getMaid() == deathProbe) {
            deathGrave = event.getTombstone();
            deathGraveEvents++;
            if (deathMode == 1) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++serverTicks < 40) {
            return;
        }
        done = true;
        try {
            world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            world.getGameRules()
                .setOrCreateGameRule("doDaylightCycle", "false");
            world.setWorldTime(13000);
            for (int x = 0; x < 5; x++) {
                for (int z = 0; z < 5; z++) {
                    world.theChunkProviderServer.loadChunk(x, z);
                }
            }
            for (int x = 28; x <= 37; x++) {
                for (int z = 28; z <= 37; z++) {
                    world.setBlock(x, 79, z, Blocks.stone);
                }
            }
            timingAndRestore();
            capacityAndFeedback();
            cancellationAndChangedHand();
            cancelledDropRetainsFood(false);
            cancelledDropRetainsFood(true);
            soupAndFoodEffects();
            customMealCallbacks();
            inProgressReload();
            deathDuringMeal();
            randomSelection();
            cabinetGoal();
            emptyPicnicGoalAndRetry();
            longPicnicGoal();
            picnicGoalAndInterruption();
            ordinaryHealMealMessages();
            System.out.println("MAID_HOME_MEAL_PASS checks=" + checks + " eatEvents=" + eatEvents);
            Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
        } catch (Throwable failure) {
            System.out.println("MAID_HOME_MEAL_FAIL checks=" + checks);
            failure.printStackTrace();
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static void registerIsolatedTask() {
        MaidTaskManager.register(new IMaidTask() {

            @Override
            public String getId() {
                return "tlm_home_meal_smoke:isolated";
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

    private EntityMaid maid() {
        registerIsolatedTask();
        EntityMaid maid = new EntityMaid(world);
        require(
            maid.setTask("tlm_home_meal_smoke:isolated"),
            "HOME fixture isolates its direct helper from periodic meals");
        maid.setPosition(33.5D, 80.0D, 32.5D);
        maid.setSchedule(MaidSchedule.DAY);
        maid.setPickupEnabled(false);
        maid.setChatBubbleShow(true);
        maid.getRNG()
            .setSeed(Long.getLong("tlm.homeMeal.seed", 0L));
        return maid;
    }

    private void ordinaryHealMealMessages() {
        HealMealFixture fixture = new HealMealFixture();
        activeHealFixture = fixture;
        try {
            fixture.run();
        } finally {
            activeHealFixture = null;
            fixture.close();
        }
    }

    /** Manual native entity ticks exercise the server contract, not the client's wall clock. */
    private final class HealMealFixture implements AutoCloseable {

        private static final String CAPTURE_HANDLER = "maid-home-heal-meal-capture";
        private final List<HealCase> cases = new ArrayList<HealCase>();
        private HealCaptureNetworkManager network;
        private EmbeddedChannel messageChannel;
        private EntityPlayerMP observer;
        private boolean observerWatching;
        private Throwable captureFailure;
        private int elapsed;
        private int initialEatEvents;
        private HealCase restarted;

        private void run() {
            setupObserver();
            initialEatEvents = eatEvents;
            HealCase consume = create("consume", HEAL_FOOD, 10.0F, 1, 32, 1, 0);
            HealCase fast = create("fast", HEAL_FOOD, 10.0F, 2, 16, 1, 0);
            HealCase interrupted = create("interrupt", HEAL_FOOD, 10.0F, 1, -1, 1, 0);
            restarted = create("restart", HEAL_FOOD, 10.0F, 1, 37, 2, 0, 5);
            HealCase sameTick = create("same-tick-restart", HEAL_FOOD, 10.0F, 1, 32, 2, 0, 0);
            HealCase full = create("full-health", HEAL_FOOD, 20.0F, 1, 32, 1, 0);
            HealCase failedRoll = create("failed-roll", HEAL_SMALL_FOOD, 10.0F, 1, 32, 1);
            HealCase nonFood = create("non-food", Items.stick, 10.0F, 1, -1, 0);
            HealCase zeroDuration = create("zero-duration", HEAL_ZERO_DURATION_FOOD, 10.0F, 1, -1, 1, 0);
            HealCase active = create("active-use-reevaluation", HEAL_FOOD, 10.0F, 1, 32, 2, 0, 0);
            HealCase baubleRejected = create("bauble-changed-hand", HEAL_FOOD, 10.0F, 1, -1, 1, 0);
            baubleRejected.rejectByBauble = true;
            HealCase custom = create("custom-heal-rule", HEAL_CALLBACK_MEAL, 10.0F, 1, 8, 0);
            start(consume, 0L, 12.64F);
            start(fast, 0L, 12.64F);
            start(interrupted, 0L, 12.64F);
            start(restarted, 0L, 12.64F);
            start(sameTick, 0L, 12.64F);
            sameTick.maid.stopUsingItem();
            start(sameTick, 0L, 15.28F);
            start(full, 0L, 20.0F);
            start(failedRoll, 6L, 10.0F);
            Random failedRandom = new Random(6L);
            require(failedRandom.nextInt(5) == 1, "ordinary heal nutrition boundary uses a failing roll");
            require(
                failedRoll.maid.getRNG()
                    .nextLong() == failedRandom.nextLong(),
                "ordinary failed heal start draws exactly once");
            start(nonFood, 0L, 10.0F);
            start(zeroDuration, 0L, 12.64F);
            require(
                nonFood.maid.getRNG()
                    .nextLong() == new Random(0L).nextLong(),
                "ordinary non-food rejection does not draw nutrition RNG");
            Random zeroDurationRandom = new Random(0L);
            require(zeroDurationRandom.nextInt(5) < 13.2F, "zero-duration default meal nutrition roll succeeds");
            require(
                zeroDuration.maid.getRNG()
                    .nextLong() == zeroDurationRandom.nextLong() && !zeroDuration.maid.isUsingItem()
                    && zeroDuration.originalMeal.stackSize == 2,
                "accepted zero-duration meal applies start effects once without use or consumption");
            start(active, 0L, 12.64F);
            active.maid.getRNG()
                .setSeed(417L);
            active.maid.startMeal(MaidInventory.MAIN_HAND, MaidMealType.HEAL_MEAL);
            active.expectedHealth = 15.28F;
            Random repeatedRandom = new Random(417L);
            require(repeatedRandom.nextInt(5) < 13.2F, "active default meal nutrition roll succeeds");
            require(
                active.maid.getRNG()
                    .nextLong() == repeatedRandom.nextLong(),
                "active default meal reevaluation draws once without restarting its timer");
            require(
                Math.abs(active.maid.getHealth() - active.expectedHealth) < 0.0001F
                    && active.maid.getTicksUsingItem() == 0,
                "active default meal applies a second start heal while retaining its existing action");
            start(baubleRejected, 0L, 12.64F);
            require(
                baubleRejected.originalMeal.stackSize == 2 && baubleRejected.maid.getHeldItem()
                    .getItem() == Items.stick,
                "bauble hand mutation preserves the unconsumed source while the selected rule applies start effects");
            start(custom, 0L, 10.0F);
            require(custom.ruleStarts == 1 && custom.ruleFinishes == 0, "custom HEAL rule starts through real API");
            check();
            for (elapsed = 1; elapsed <= 42; elapsed++) {
                for (HealCase probe : cases) {
                    // Isolate completion checks from independent passive randomRestoreHealth.
                    probe.maid.getRNG()
                        .setSeed(0L);
                    probe.maid.onUpdate();
                }
                if (elapsed == 5) {
                    interrupted.maid.stopUsingItem();
                    restarted.maid.stopUsingItem();
                    start(restarted, 0L, 15.28F);
                }
                check();
            }
            require(custom.ruleFinishes == 1, "custom HEAL rule completion is not bypassed");
            require(
                count(interrupted.maid.getMaidInventory(), HEAL_FOOD) == 2,
                "interrupted ordinary meal stays unconsumed");
            System.out.println(
                "MAID_HEAL_MEAL_SERVER_PASS cases=12 manualEntityTicks=42 messageTick=0 delay=32 consume=32 fastConsume=16"
                    + " restartMessages=0,5 sameTickMessages=0,0 interruptRetained=true fullHealthMessage=true"
                    + " failedRollMessage=0 nonFoodMessage=0 activeMessages=0,0 changedHandMessage=0 zeroDurationMessage=0 zeroDurationDelay=0"
                    + " mealCallbacks=true baubleCallbacks=true"
                    + " legacyStatus65=0 outbound=realSendTo target=observer clientWallClock=separateAcceptance");
        }

        private void setupObserver() {
            network = new HealCaptureNetworkManager();
            MinecraftServer server = MinecraftServer.getServer();
            observer = new EntityPlayerMP(
                server,
                world,
                new GameProfile(UUID.fromString("46aca905-d150-43b8-af63-49369e0bb9f1"), "HealMealObserver"),
                new ItemInWorldManager(world));
            observer.setPosition(36.5D, 80.0D, 33.5D);
            new NetHandlerPlayServer(server, network, observer) {

                @Override
                public void sendPacket(Packet packet) {
                    captureStatus(packet);
                }
            };
            world.playerEntities.add(observer);
            world.getPlayerManager()
                .addPlayer(observer);
            observerWatching = true;
            observer.loadedChunks.clear();
            require(
                world.getPlayerManager()
                    .isPlayerWatchingChunk(observer, 2, 2),
                "ordinary heal observer really watches the loaded maid chunk");
            try {
                Field channels = SimpleNetworkWrapper.class.getDeclaredField("channels");
                channels.setAccessible(true);
                Object channel = ((Map<?, ?>) channels.get(CommonProxy.NETWORK)).get(Side.SERVER);
                require(channel instanceof EmbeddedChannel, "ordinary heal uses the real NETWORK server channel");
                messageChannel = (EmbeddedChannel) channel;
                messageChannel.pipeline()
                    .addLast(CAPTURE_HANDLER, new ChannelOutboundHandlerAdapter() {

                        @Override
                        public void write(ChannelHandlerContext context, Object message, ChannelPromise promise)
                            throws Exception {
                            if (message instanceof MaidHealParticleMessage) {
                                try {
                                    MaidHealParticleMessage heal = (MaidHealParticleMessage) message;
                                    require(
                                        context.channel()
                                            .attr(FMLOutboundHandler.FML_MESSAGETARGET)
                                            .get() == FMLOutboundHandler.OutboundTarget.PLAYER,
                                        "ordinary heal message uses real sendTo PLAYER target");
                                    require(
                                        context.channel()
                                            .attr(FMLOutboundHandler.FML_MESSAGETARGETARGS)
                                            .get() == observer,
                                        "ordinary heal message targets the actual observer");
                                    HealCase probe = find(heal.getEntityId());
                                    require(probe != null, "ordinary heal message carries the real entity id");
                                    require(
                                        heal.getDelayTicks() == probe.originalMeal.getMaxItemUseDuration(),
                                        "ordinary heal message retains the selected food's original duration");
                                    probe.messageTicks.add(elapsed);
                                } catch (RuntimeException | Error failure) {
                                    captureFailure = failure;
                                }
                            }
                            // Continue through the registered FML codec; no fake client handler is invoked.
                            context.write(message, promise);
                        }
                    });
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Cannot inspect ordinary heal NETWORK channel", failure);
            }
        }

        private HealCase create(String name, Item item, float health, int speed, int consumeTick, int baubleCalls,
            Integer... messageTicks) {
            EntityMaid entity = maid();
            for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
                entity.tasks.taskEntries)) {
                entity.tasks.removeTask(entry.action);
            }
            for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
                entity.targetTasks.taskEntries)) {
                entity.targetTasks.removeTask(entry.action);
            }
            entity.setHomeMode(true);
            int index = cases.size();
            entity.setPosition(29.5D + (index % 4) * 2.0D, 80.0D, 29.5D + (index / 4) * 2.0D);
            entity.motionX = entity.motionY = entity.motionZ = 0.0D;
            entity.setHealth(health);
            entity.getEntityAttribute(EntityMaid.MAID_USE_ITEM_SPEED)
                .setBaseValue(speed);
            entity.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(item, 2));
            entity.getBaubleInventory()
                .setInventorySlotContents(0, new ItemStack(HEAL_CALLBACK_BAUBLE));
            HealCase probe = new HealCase(name, entity, item, consumeTick, health, baubleCalls, messageTicks);
            cases.add(probe);
            entity.forceSpawn = true;
            require(world.spawnEntityInWorld(entity), "spawn ordinary heal probe: " + name);
            require(
                world.getPlayerManager()
                    .isPlayerWatchingChunk(observer, entity.chunkCoordX, entity.chunkCoordZ),
                "ordinary heal observer watches each probe's actual chunk: " + name);
            world.getEntityTracker()
                .func_85172_a(observer, world.getChunkFromChunkCoords(entity.chunkCoordX, entity.chunkCoordZ));
            require(
                world.getEntityTracker()
                    .getTrackingPlayers(entity)
                    .contains(observer),
                "ordinary heal probe has a real status-packet observer: " + name);
            return probe;
        }

        private void start(HealCase probe, long seed, float health) {
            probe.maid.getRNG()
                .setSeed(seed);
            probe.maid.startMeal(MaidInventory.MAIN_HAND, MaidMealType.HEAL_MEAL);
            probe.expectedHealth = health;
            require(
                Math.abs(probe.maid.getHealth() - health) < 0.0001F,
                "ordinary heal applies only at successful start: " + probe.name);
        }

        private void check() {
            if (captureFailure != null)
                throw new AssertionError("Ordinary heal outbound capture failed", captureFailure);
            int foodCompletions = 0;
            for (HealCase probe : cases) {
                int expectedMessages = 0;
                for (Integer tick : probe.expectedMessageTicks) if (tick <= elapsed) expectedMessages++;
                require(
                    probe.messageTicks.equals(probe.expectedMessageTicks.subList(0, expectedMessages)),
                    "ordinary heal sends independently at each successful start: " + probe.name
                        + " ticks="
                        + probe.messageTicks);
                require(probe.legacyStatusTicks.isEmpty(), "ordinary heal sends no delayed status 65: " + probe.name);
                require(
                    Math.abs(probe.maid.getHealth() - probe.expectedHealth) < 0.0001F,
                    "ordinary heal does not heal again at completion: " + probe.name);
                int callbacks = probe.expectedBaubleCalls - (probe == restarted && elapsed < 5 ? 1 : 0);
                require(probe.baubleCalls == callbacks, "ordinary meal preserves bauble callback count: " + probe.name);
                boolean finished = probe.consumeTick > 0 && elapsed >= probe.consumeTick;
                if (probe.consumeTick > 0) {
                    require(
                        count(probe.maid.getMaidInventory(), probe.item) == 2 - (finished ? 1 : 0),
                        "ordinary meal consumes exactly one only on real completion: " + probe.name);
                    require(
                        probe.maid.isUsingItem() != finished,
                        "ordinary item speed controls consumption: " + probe.name);
                } else if (probe.item != HEAL_FOOD || probe.rejectByBauble || elapsed >= 5) {
                    require(
                        !probe.maid.isUsingItem(),
                        "rejected or interrupted ordinary meal stays stopped: " + probe.name);
                }
                if (probe.item == HEAL_FOOD) {
                    require(
                        probe.maid.isPotionActive(Potion.waterBreathing.id) == finished,
                        "ordinary food effects wait for actual consumption: " + probe.name);
                }
                if (finished && probe.item instanceof ItemFood) foodCompletions++;
            }
            require(
                eatEvents == initialEatEvents + foodCompletions,
                "ordinary food completion emits exactly one after-eat event");
        }

        private HealCase find(int entityId) {
            for (HealCase probe : cases) if (probe.maid.getEntityId() == entityId) return probe;
            return null;
        }

        private void captureStatus(Packet packet) {
            if (!(packet instanceof S19PacketEntityStatus)) return;
            ByteBuf bytes = Unpooled.buffer();
            try {
                packet.writePacketData(new PacketBuffer(bytes));
                HealCase probe = find(bytes.readInt());
                if (bytes.readByte() == 65 && probe != null) probe.legacyStatusTicks.add(elapsed);
            } catch (IOException failure) {
                throw new IllegalStateException("Cannot inspect ordinary heal status packet", failure);
            } finally {
                bytes.release();
            }
        }

        @Override
        public void close() {
            if (messageChannel != null && messageChannel.pipeline()
                .get(CAPTURE_HANDLER) != null) {
                messageChannel.pipeline()
                    .remove(CAPTURE_HANDLER);
            }
            if (observer != null) {
                if (observerWatching) world.getPlayerManager()
                    .removePlayer(observer);
                world.getEntityTracker()
                    .removePlayerFromTrackers(observer);
                world.playerEntities.remove(observer);
            }
            for (HealCase probe : cases) {
                probe.maid.stopUsingItem();
                probe.maid.setDead();
                world.removeEntity(probe.maid);
            }
            if (network != null) network.captureChannel.finish();
        }
    }

    private static final class HealCase {

        private final String name;
        private final EntityMaid maid;
        private final Item item;
        private final ItemStack originalMeal;
        private final int consumeTick;
        private final int expectedBaubleCalls;
        private final List<Integer> expectedMessageTicks;
        private final List<Integer> messageTicks = new ArrayList<Integer>();
        private final List<Integer> legacyStatusTicks = new ArrayList<Integer>();
        private float expectedHealth;
        private int baubleCalls;
        private int ruleStarts;
        private int ruleFinishes;
        private boolean rejectByBauble;

        private HealCase(String name, EntityMaid maid, Item item, int consumeTick, float health, int baubleCalls,
            Integer[] messageTicks) {
            this.name = name;
            this.maid = maid;
            this.item = item;
            this.originalMeal = maid.getHeldItem();
            this.consumeTick = consumeTick;
            this.expectedHealth = health;
            this.expectedBaubleCalls = baubleCalls;
            this.expectedMessageTicks = Arrays.asList(messageTicks);
        }
    }

    private static final class HealCaptureNetworkManager extends NetworkManager {

        private final EmbeddedChannel captureChannel = new EmbeddedChannel(new ChannelInboundHandlerAdapter());

        private HealCaptureNetworkManager() {
            super(false);
        }

        @Override
        public Channel channel() {
            return captureChannel;
        }
    }

    private void timingAndRestore() {
        EntityMaid maid = maid();
        MaidInventory inventory = maid.getMaidInventory();
        ItemStack sword = new ItemStack(Items.iron_sword, 1, 17);
        ItemStack original = tagged(Items.stick, 16);
        inventory.setInventorySlotContents(MaidInventory.MAIN_HAND, sword);
        inventory.setInventorySlotContents(MaidInventory.OFF_HAND, original.copy());
        fill(inventory);
        int first = MaidInventory.EQUIPMENT_SLOTS;
        inventory.setInventorySlotContents(first, tagged(Items.stick, 60));
        inventory.setInventorySlotContents(first + 1, tagged(Items.stick, 52));
        InventoryBasic table = food(Items.bread, 3);
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        maid.setHealth(maid.getMaxHealth() - 10.0F);
        float health = maid.getHealth();
        int beforeEvents = eatEvents;
        require(meal.start(table, 0), "start with split merge capacity");
        require(maid.getUsedItemHand() == MaidInventory.OFF_HAND, "occupied hands use offhand");
        require(maid.getHeldItem() == sword, "main hand identity preserved");
        require(table.getStackInSlot(0).stackSize == 2, "borrow exactly one portion");
        int duration = maid.getItemInHand(MaidInventory.OFF_HAND)
            .getMaxItemUseDuration();
        for (int tick = 1; tick < duration; tick++) {
            maid.onUpdate();
            require(meal.isActive(), "food remains in hand until use tick " + tick);
            require(maid.getHealth() == health && eatEvents == beforeEvents, "no early completion " + tick);
        }
        maid.onUpdate();
        require(!maid.isUsingItem(), "full use duration completes");
        require(
            maid.getHealth() == health && eatEvents == beforeEvents + 1,
            "ordinary home food emits once without nutrition healing");
        meal.reset();
        require(
            ItemStack.areItemStacksEqual(original, maid.getItemInHand(MaidInventory.OFF_HAND)),
            "restore original NBT/count");
        require(
            inventory.getStackInSlot(first).stackSize == 60 && inventory.getStackInSlot(first + 1).stackSize == 52,
            "restore merged backpack quantities");
        require(table.getStackInSlot(0).stackSize == 2, "consume one portion only");
        meal.reset();
        require(count(inventory, Items.stick) == 128, "reset is idempotent");
    }

    private void capacityAndFeedback() {
        EntityMaid maid = maid();
        MaidInventory inventory = maid.getMaidInventory();
        inventory.setInventorySlotContents(0, new ItemStack(Items.iron_sword));
        inventory.setInventorySlotContents(1, tagged(Items.stick, 16));
        fill(inventory);
        inventory.setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, tagged(Items.stick, 60));
        InventoryBasic table = food(Items.bread, 2);
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        require(!meal.start(table, 0), "reject partial storage capacity");
        require(
            table.getStackInSlot(0).stackSize == 2 && inventory.getStackInSlot(1).stackSize == 16,
            "no extraction or hand mutation without full capacity");
        require(
            maid.getChatBubble()
                .endsWith("two_hand_is_full"),
            "full hands feedback");
        inventory.setInventorySlotContents(0, null);
        require(meal.start(table, 0), "empty main hand works with full backpack");
        require(maid.getUsedItemHand() == 0, "prefer empty main hand");
        meal.reset();
        require(
            maid.isUsingItem() && table.getStackInSlot(0).stackSize == 1
                && inventory.getStackInSlot(0) != null
                && inventory.getStackInSlot(0)
                    .getItem() == Items.bread,
            "task reset keeps the borrowed portion and native timer in the main hand");
        EntityMaid empty = maid();
        require(!new MaidHomeMeal(empty).start(new InventoryBasic("empty", false, 2), 0), "no food rejects");
        require(
            empty.getChatBubble()
                .endsWith("meal_is_empty"),
            "empty food feedback");
    }

    private void cancellationAndChangedHand() {
        EntityMaid maid = maid();
        MaidInventory inventory = maid.getMaidInventory();
        ItemStack original = tagged(Items.stick, 7);
        inventory.setInventorySlotContents(0, new ItemStack(Items.iron_sword));
        inventory.setInventorySlotContents(1, original.copy());
        InventoryBasic table = food(Items.bread, 2);
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        int events = eatEvents;
        require(meal.start(table, 0), "start cancellation meal");
        maid.onUpdate();
        meal.reset();
        require(maid.isUsingItem() && eatEvents == events, "task reset leaves item use active without early effects");
        require(table.getStackInSlot(0).stackSize == 1, "reset does not refund the borrowed portion");
        require(
            ItemStack.areItemStacksEqual(
                original,
                maid.getHideInv()
                    .getStackInSlot(0)),
            "reset retains the persistent hidden hand");
        require(!meal.start(table, 0), "an active item use prevents a second HOME borrowing action");
        ItemStack removedFood = inventory.getStackInSlot(1);
        ItemStack replacement = new ItemStack(Items.iron_pickaxe);
        inventory.setInventorySlotContents(1, replacement);
        maid.onUpdate();
        require(!maid.isUsingItem(), "changed hand cancels native use");
        meal.reset();
        require(inventory.getStackInSlot(1) == replacement, "do not overwrite a changed hand");
        require(
            count(inventory, Items.stick) + count(maid.getHideInv(), Items.stick) == 7
                && table.getStackInSlot(0).stackSize == 1
                && removedFood.stackSize == 1
                && eatEvents == events,
            "changed-hand items remain conserved");
    }

    private void cancelledDropRetainsFood(boolean originalInHand) {
        world.setBlock(32, 80, 32, ModBlocks.SNACK_CABINET);
        TileEntitySnackCabinet cabinet = (TileEntitySnackCabinet) world.getTileEntity(32, 80, 32);
        ItemStack portion = tagged(Items.bread, 1);
        cabinet.setInventorySlotContents(0, portion.copy());
        EntityMaid maid = maid();
        MaidInventory inventory = maid.getMaidInventory();
        fill(inventory);
        ItemStack sword = new ItemStack(Items.iron_sword, 1, 19);
        if (originalInHand) {
            inventory.setInventorySlotContents(0, sword);
            inventory.setInventorySlotContents(1, tagged(Items.stick, 4));
            inventory.setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, tagged(Items.stick, 60));
        }
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        require(meal.start(cabinet, 0), "meal starts before cancelled drop original=" + originalInHand);
        int usedHand = maid.getUsedItemHand();
        require(cabinet.getStackInSlot(0) == null, "exactly one portion borrowed before source invalidation");
        cabinet.invalidate();
        int beforeDrops = cancelledMealDrops;
        int beforeEvents = eatEvents;
        cancelMealDrops = true;
        try {
            meal.reset();
        } finally {
            cancelMealDrops = false;
        }
        require(
            cancelledMealDrops == beforeDrops && rejectedMealDrop == null,
            "reset no longer attempts a fallback output after source invalidation");
        require(maid.isUsingItem() && eatEvents == beforeEvents, "reset retains the original unfinished action");
        require(
            ItemStack.areItemStacksEqual(portion, inventory.getStackInSlot(usedHand)),
            "reset keeps the exact borrowed portion and NBT in its hand");
        require(count(inventory, Items.bread) == 1, "reset conserves one borrowed portion");
        if (originalInHand) {
            require(inventory.getStackInSlot(0) == sword, "unrelated main hand remains intact");
            require(
                count(inventory, Items.stick) == 60 && count(maid.getHideInv(), Items.stick) == 4,
                "original offhand remains hidden while simulated capacity stacks stay unchanged");
        }
        meal.reset();
        require(count(inventory, Items.bread) == 1, "repeat task reset neither refunds nor discards the portion");
        NBTTagCompound saved = new NBTTagCompound();
        maid.writeToNBT(saved);
        EntityMaid restored = maid();
        restored.readFromNBT(saved);
        require(
            ItemStack.areItemStacksEqual(
                portion,
                restored.getMaidInventory()
                    .getStackInSlot(usedHand)),
            "rejected portion survives entity NBT reload");
        require(
            !originalInHand || count(restored.getMaidInventory(), Items.stick) == 60
                && count(restored.getHideInv(), Items.stick) == 4,
            "parked original survives entity NBT reload");
        world.setBlockToAir(32, 80, 32);
    }

    private void soupAndFoodEffects() {
        EntityMaid maid = maid();
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        InventoryBasic soup = food(Items.mushroom_stew, 1);
        require(meal.start(soup, 0), "start soup");
        finish(maid);
        meal.reset();
        require(
            count(maid.getMaidInventory(), Items.bowl) == 1 && soup.getStackInSlot(0) == null,
            "one soup yields one bowl");
        EntityMaid golden = maid();
        MaidHomeMeal goldenMeal = new MaidHomeMeal(golden);
        InventoryBasic apples = food(Items.golden_apple, 1);
        require(goldenMeal.start(apples, 0), "start golden apple");
        require(!golden.isPotionActive(Potion.regeneration), "no food effect at start");
        finish(golden);
        goldenMeal.reset();
        require(
            golden.isPotionActive(Potion.regeneration) && golden.getAbsorptionAmount() >= 4.0F,
            "retain golden apple effects");
        EntityMaid drinking = maid();
        drinking.setHealth(drinking.getMaxHealth() - 10.0F);
        float health = drinking.getHealth();
        drinking.getMaidInventory()
            .setInventorySlotContents(1, new ItemStack(Items.potionitem, 1, 8197));
        require(drinking.startUsingItem(1, 0), "generic potion regression starts");
        finish(drinking);
        require(
            drinking.getHealth() > health && count(drinking.getMaidInventory(), Items.glass_bottle) == 1,
            "retain potion completion/container");
    }

    private void customMealCallbacks() {
        EntityMaid maid = maid();
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        InventoryBasic table = food(Items.paper, 2);
        int previous = customCompletions;
        require(meal.start(table, 0), "custom timed home meal starts");
        for (int tick = 1; tick < 8; tick++) {
            maid.onUpdate();
            require(meal.isActive() && customCompletions == previous, "custom timer tick " + tick);
        }
        maid.onUpdate();
        meal.reset();
        require(
            customCompletions == previous + 1 && table.getStackInSlot(0).stackSize == 1 && maid.getHeldItem() == null,
            "custom completion consumes exactly once");
        EntityMaid instant = maid();
        InventoryBasic books = food(Items.book, 2);
        require(new MaidHomeMeal(instant).start(books, 0), "custom immediate meal remains supported");
        require(
            !instant.isUsingItem() && instant.getHeldItem() == null
                && books.getStackInSlot(0).stackSize == 1
                && !instant.canTakeHomeMeal(),
            "immediate meal conserves items and starts home cooldown");
        EntityMaid occupied = maid();
        MaidInventory inv = occupied.getMaidInventory();
        inv.setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
        inv.setInventorySlotContents(MaidInventory.OFF_HAND, tagged(Items.stick, 4));
        InventoryBasic feathers = food(Items.feather, 2);
        MaidHomeMeal other = new MaidHomeMeal(occupied);
        require(
            !other.start(feathers, 0) && feathers.getStackInSlot(0).stackSize == 2
                && occupied.getHideInv()
                    .getStackInSlot(0) == null,
            "reject a single portion before displacement");
        require(
            other.start(books, 0) && books.getStackInSlot(0) == null
                && occupied.getItemInHand(MaidInventory.OFF_HAND).stackSize == 4
                && occupied.getHideInv()
                    .getStackInSlot(0) == null,
            "immediate meal restores occupied offhand");
    }

    private void randomSelection() {
        Set<Item> selected = new HashSet<Item>();
        for (int seed = 0; seed < 32; seed++) {
            EntityMaid maid = maid();
            maid.getRNG()
                .setSeed(seed);
            InventoryBasic table = food(Items.bread, 2);
            table.setInventorySlotContents(1, new ItemStack(Items.apple, 2));
            table.setInventorySlotContents(2, new ItemStack(Items.carrot, 2));
            MaidHomeMeal meal = new MaidHomeMeal(maid);
            require(meal.start(table, 0), "random meal starts " + seed);
            selected.add(
                maid.getHeldItem()
                    .getItem());
            meal.reset();
            require(
                count(table, Items.bread) + count(table, Items.apple)
                    + count(table, Items.carrot)
                    + count(maid.getMaidInventory(), Items.bread)
                    + count(maid.getMaidInventory(), Items.apple)
                    + count(maid.getMaidInventory(), Items.carrot) == 6 && maid.isUsingItem(),
                "random selection retains one borrowed portion across task reset " + seed);
        }
        require(selected.size() == 3, "random selection reaches every candidate");
    }

    private void cabinetGoal() {
        world.setBlock(32, 80, 32, ModBlocks.SNACK_CABINET);
        TileEntitySnackCabinet cabinet = (TileEntitySnackCabinet) world.getTileEntity(32, 80, 32);
        cabinet.setInventorySlotContents(0, new ItemStack(Items.bread, 2));
        EntityMaid maid = maid();
        maid.setTamed(true);
        maid.setHealth(maid.getMaxHealth() - 10.0F);
        maid.getBrain()
            .tick();
        EntityAIMaidHome goal = new EntityAIMaidHome(maid);
        require(goal.shouldExecute(), "cabinet AI locates food");
        goal.startExecuting();
        goal.updateTask();
        require(maid.isUsingItem() && goal.continueExecuting(), "cabinet goal holds during real item use");
        finish(maid);
        require(!goal.continueExecuting(), "cabinet goal ends after completion");
        goal.resetTask();
        require(
            maid.getHeldItem() == null && cabinet.getStackInSlot(0).stackSize == 1,
            "cabinet AI restores empty hand after one meal");
        world.setBlockToAir(32, 80, 32);
    }

    private void picnicGoalAndInterruption() {
        world.setBlock(32, 80, 32, ModBlocks.PICNIC_MAT, 8, 3);
        TileEntityPicnicMat mat = (TileEntityPicnicMat) world.getTileEntity(32, 80, 32);
        mat.setCenterPos(32, 80, 32);
        mat.setInventorySlotContents(TileEntityPicnicMat.FIRST_FOOD_SLOT, new ItemStack(Items.bread, 2));
        EntityMaid maid = maid();
        maid.setTamed(true);
        maid.getBrain()
            .tick();
        EntityAIMaidHome goal = new EntityAIMaidHome(maid);
        require(goal.shouldExecute(), "picnic AI locates table at idle");
        goal.startExecuting();
        goal.updateTask();
        require(maid.ridingEntity instanceof EntitySit && maid.isUsingItem(), "picnic sits and holds meal");
        require(
            maid.ridingEntity.posX == 34 && maid.ridingEntity.posY == 80.0625D && maid.ridingEntity.posZ == 34,
            "first meal seat is on the diagonal at mat height");
        maid.getBrain()
            .tick();
        require(goal.continueExecuting(), "mounted idle activity keeps picnic meal active");
        maid.hurtTime = 5;
        require(!goal.continueExecuting(), "injury interrupts picnic");
        goal.resetTask();
        require(
            maid.isUsingItem() && maid.getHeldItem() != null
                && maid.getHeldItem()
                    .getItem() == Items.bread
                && mat.getStackInSlot(TileEntityPicnicMat.FIRST_FOOD_SLOT).stackSize == 1,
            "picnic task interruption leaves the borrowed meal in the independent item-use lifecycle");
        if (maid.ridingEntity != null) {
            maid.ridingEntity.setDead();
        }
        world.setBlockToAir(32, 80, 32);
    }

    private void emptyPicnicGoalAndRetry() {
        world.setBlock(32, 80, 32, ModBlocks.SNACK_CABINET);
        EntityMaid hungry = maid();
        hungry.setTamed(true);
        hungry.setHealth(hungry.getMaxHealth() - 10.0F);
        hungry.getBrain()
            .tick();
        require(!new EntityAIMaidHome(hungry).shouldExecute(), "empty cabinet is not a healing target");
        world.setBlockToAir(32, 80, 32);

        world.setBlock(32, 80, 32, ModBlocks.PICNIC_MAT, 8, 3);
        TileEntityPicnicMat mat = (TileEntityPicnicMat) world.getTileEntity(32, 80, 32);
        mat.setCenterPos(32, 80, 32);
        EntityMaid maid = maid();
        maid.setTamed(true);
        ItemStack sword = new ItemStack(Items.iron_sword);
        ItemStack original = tagged(Items.stick, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(0, sword);
        maid.getMaidInventory()
            .setInventorySlotContents(1, original);
        maid.getBrain()
            .tick();
        EntityAIMaidHome goal = new EntityAIMaidHome(maid);
        require(goal.shouldExecute(), "empty picnic mat can be selected by the real goal");
        goal.startExecuting();
        goal.updateTask();
        require(maid.ridingEntity instanceof EntitySit && !maid.isUsingItem(), "empty picnic sits without item use");
        require(
            maid.getChatBubble()
                .endsWith("meal_is_empty"),
            "real picnic goal reports empty food");
        require(
            maid.getHeldItem() == sword && maid.getItemInHand(1) == original
                && count(maid.getMaidInventory(), Items.stick) == 3,
            "empty picnic does not move either original hand");
        require(!goal.continueExecuting(), "empty meal attempt finishes immediately");
        goal.resetTask();
        EntitySit seat = (EntitySit) maid.ridingEntity;
        for (int tick = 1; tick <= 101; tick++) {
            maid.ticksExisted = tick;
            seat.onUpdate();
        }
        require(seat.isDead && maid.ridingEntity == null, "empty picnic seat releases normally");
        mat.setInventorySlotContents(TileEntityPicnicMat.FIRST_FOOD_SLOT, new ItemStack(Items.bread, 2));
        for (int tick = 102; tick < 200; tick++) {
            maid.ticksExisted = tick;
            require(!goal.shouldExecute(), "failed meal retry stays throttled at tick " + tick);
        }
        maid.ticksExisted = 200;
        boolean retry = false;
        for (int check = 0; check < 5 && !retry; check++) {
            retry = goal.shouldExecute();
        }
        require(retry, "replenished picnic becomes selectable after the retry delay");
        goal.startExecuting();
        goal.updateTask();
        require(maid.isUsingItem(), "replenished picnic starts real timed item use");
        finish(maid);
        goal.resetTask();
        require(
            mat.getStackInSlot(TileEntityPicnicMat.FIRST_FOOD_SLOT).stackSize == 1
                && ItemStack.areItemStacksEqual(original, maid.getItemInHand(1))
                && maid.getHeldItem() == sword,
            "replenished picnic consumes once and restores original hands");
        if (maid.ridingEntity != null) {
            maid.ridingEntity.setDead();
        }
        world.setBlockToAir(32, 80, 32);
    }

    private void longPicnicGoal() {
        world.setBlock(32, 80, 32, ModBlocks.PICNIC_MAT, 8, 3);
        TileEntityPicnicMat mat = (TileEntityPicnicMat) world.getTileEntity(32, 80, 32);
        mat.setCenterPos(32, 80, 32);
        mat.setInventorySlotContents(TileEntityPicnicMat.FIRST_FOOD_SLOT, new ItemStack(LONG_MEAL, 2));
        EntityMaid maid = maid();
        maid.setTamed(true);
        maid.getMaidInventory()
            .setInventorySlotContents(0, new ItemStack(Items.iron_sword));
        ItemStack original = tagged(Items.stick, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(1, original.copy());
        maid.getBrain()
            .tick();
        EntityAIMaidHome goal = new EntityAIMaidHome(maid);
        require(goal.shouldExecute(), "long picnic AI locates table");
        goal.startExecuting();
        goal.updateTask();
        require(maid.ridingEntity instanceof EntitySit && maid.isUsingItem(), "long picnic starts seated");
        EntitySit seat = (EntitySit) maid.ridingEntity;
        int events = eatEvents;
        for (int tick = 1; tick <= 160; tick++) {
            seat.onUpdate();
            require(maid.ridingEntity == seat && !seat.isDead, "long meal retains seat tick " + tick);
            require(goal.continueExecuting(), "long picnic goal remains active tick " + tick);
            maid.onUpdate();
            if (tick < 160) {
                require(maid.isUsingItem() && eatEvents == events, "no long meal completion at tick " + tick);
            }
        }
        require(!maid.isUsingItem() && eatEvents == events + 1, "long picnic completes at full duration");
        require(!goal.continueExecuting(), "long picnic goal stops after consumption");
        goal.resetTask();
        require(
            ItemStack.areItemStacksEqual(
                original,
                maid.getMaidInventory()
                    .getStackInSlot(1)),
            "long picnic restores original hand");
        require(mat.getStackInSlot(TileEntityPicnicMat.FIRST_FOOD_SLOT).stackSize == 1, "long picnic consumes once");
        seat.onUpdate();
        require(seat.isDead && maid.ridingEntity == null, "long meal seat releases after completion");
        world.setBlockToAir(32, 80, 32);
    }

    private void inProgressReload() {
        for (int kind = 0; kind < 2; kind++) {
            Item foodItem = kind == 0 ? Items.golden_apple : Items.paper;
            EntityMaid original = maid();
            prepareSplitHand(original);
            InventoryBasic table = food(foodItem, 3);
            table.setInventorySlotContents(0, tagged(foodItem, 3));
            List<ItemStack> before = materials(original.getMaidInventory(), table);
            MaidHomeMeal running = new MaidHomeMeal(original);
            int eventsBefore = eatEvents;
            int completionsBefore = customCompletions;
            float healthBefore = original.getHealth();
            require(running.start(table, 0), "reload starts real meal kind=" + kind);
            int progress = kind == 0 ? 7 : 3;
            int duration = kind == 0 ? foodItem.getMaxItemUseDuration(new ItemStack(foodItem)) : 8;
            for (int tick = 0; tick < progress; tick++) {
                original.onUpdate();
                require(running.isActive(), "still using before NBT tick=" + tick + " kind=" + kind);
                noPrematureMealEffects(original, eventsBefore, completionsBefore, "before NBT kind=" + kind);
            }
            require(original.getTicksUsingItem() == progress, "capture nonzero unfinished use progress kind=" + kind);
            require(original.getUsedItemHand() == MaidInventory.OFF_HAND, "capture actual offhand use kind=" + kind);
            require(
                original.getMaidInventory()
                    .getStackInSlot(MaidInventory.EQUIPMENT_SLOTS).stackSize == 60
                    && original.getMaidInventory()
                        .getStackInSlot(MaidInventory.EQUIPMENT_SLOTS + 1).stackSize == 52
                    && count(original.getHideInv(), Items.stick) == 16,
                "capacity simulation leaves partial stacks untouched and stores the displaced hand in hidden NBT kind="
                    + kind);
            NBTTagCompound saved = new NBTTagCompound();
            // Do not reset/stop the goal before writing: this is the actual in-progress inventory and use state.
            original.writeToNBT(saved);
            require(
                running.isActive() && original.getTicksUsingItem() == progress,
                "saving does not cancel use kind=" + kind);
            EntityMaid restored = maid();
            restored.readFromNBT(saved);
            original.setDead();
            require(
                !restored.isUsingItem() && restored.getTicksUsingItem() == 0,
                "reload stops unpersisted use timer kind=" + kind);
            require(
                ItemStack.areItemStacksEqual(tagged(foodItem, 1), restored.getItemInHand(MaidInventory.OFF_HAND)),
                "borrowed uneaten food and NBT remain in real offhand kind=" + kind);
            require(
                count(restored.getMaidInventory(), Items.stick) == 112
                    && count(restored.getHideInv(), Items.stick) == 16
                    && count(restored.getMaidInventory(), Items.iron_sword) == 1,
                "parked original and other hand survive in-progress NBT kind=" + kind);
            requireMaterials(
                before,
                materials(restored.getMaidInventory(), restored.getHideInv(), table),
                "in-progress reload kind=" + kind);
            for (int tick = 0; tick <= duration + 2; tick++) {
                restored.onUpdate();
                require(!restored.isUsingItem(), "reload does not silently resume discarded timer kind=" + kind);
                noPrematureMealEffects(
                    restored,
                    eventsBefore,
                    completionsBefore,
                    "after NBT tick=" + tick + " kind=" + kind);
            }
            require(restored.getHealth() == healthBefore, "incomplete reloaded meal does not heal kind=" + kind);
            requireMaterials(
                before,
                materials(restored.getMaidInventory(), restored.getHideInv(), table),
                "idle after reload kind=" + kind);
            restored.setDead();
        }
        System.out.println("MAID_HOME_MEAL_IN_PROGRESS_NBT_PASS cases=2");
    }

    private void deathDuringMeal() {
        for (int mode = 0; mode < 4; mode++) {
            for (int kind = 0; kind < 2; kind++) {
                Item foodItem = kind == 0 ? Items.golden_apple : Items.paper;
                EntityMaid dying = maid();
                if (mode < 3) {
                    dying.setTamed(true);
                    dying.func_152115_b(new UUID(0L, 172L).toString());
                }
                prepareSplitHand(dying);
                InventoryBasic table = food(foodItem, 3);
                table.setInventorySlotContents(0, tagged(foodItem, 3));
                List<ItemStack> expected = materials(dying.getMaidInventory(), table);
                addMaterial(expected, new ItemStack(ModItems.MAID_BACKPACK_SMALL));
                MaidHomeMeal running = new MaidHomeMeal(dying);
                int eventsBefore = eatEvents;
                int completionsBefore = customCompletions;
                float healthBefore = dying.getHealth();
                require(running.start(table, 0), "death meal starts mode=" + mode + " kind=" + kind);
                for (int tick = 0; tick < 3; tick++) {
                    dying.onUpdate();
                    require(running.isActive(), "meal actually unfinished at death mode=" + mode + " kind=" + kind);
                    noPrematureMealEffects(
                        dying,
                        eventsBefore,
                        completionsBefore,
                        "before death mode=" + mode + " kind=" + kind);
                    require(
                        dying.getHealth() == healthBefore,
                        "no early healing before death mode=" + mode + " kind=" + kind);
                }
                require(
                    dying.getTicksUsingItem() == 3,
                    "death happens after real use ticks mode=" + mode + " kind=" + kind);
                require(table.getStackInSlot(0).stackSize == 2, "one portion is really borrowed before death");
                deathProbe = dying;
                deathMode = mode;
                deathGrave = null;
                deathDrops.clear();
                deathGraveEvents = 0;
                deathGraveJoins = 0;
                try {
                    dying.setHealth(0.0F);
                    dying.onDeath(DamageSource.outOfWorld);
                    require(!dying.isEntityAlive(), "death accepted mode=" + mode + " kind=" + kind);
                    require(deathGraveEvents == (mode < 3 ? 1 : 0), "one tombstone collection event only when owned");
                    require(
                        deathGraveJoins == (mode == 0 || mode == 2 ? 1 : 0),
                        "tombstone spawn follows cancellation policy");
                    if (mode == 0) {
                        require(
                            deathGrave != null && world.loadedEntityList.contains(deathGrave),
                            "normal grave spawned");
                    } else if (mode == 1) {
                        require(
                            deathGrave != null && !world.loadedEntityList.contains(deathGrave),
                            "cancelled grave retained by listener");
                    } else if (mode == 2) {
                        require(
                            deathGrave != null && deathGrave.isDead && !world.loadedEntityList.contains(deathGrave),
                            "rejected grave removed before loose fallback");
                    } else {
                        require(deathGrave == null, "untamed death uses loose drops without grave event");
                    }
                    if (mode < 2) {
                        require(deathDrops.isEmpty(), "normal/cancelled graves do not duplicate loose drops");
                    } else {
                        require(!deathDrops.isEmpty(), "rejected/untamed death actually spawns loose items");
                    }
                    requireDeathMaterials(expected, table, mode, kind, "before goal cleanup");
                    // The AI's ordinary reset must not mutate ItemStacks already transferred to death loot.
                    running.reset();
                    requireDeathMaterials(expected, table, mode, kind, "after goal cleanup");
                    running.reset();
                    dying.onDeath(DamageSource.outOfWorld);
                    dying.onUpdate();
                    require(!dying.isUsingItem(), "dead entity update stops use without completing it");
                    requireDeathMaterials(expected, table, mode, kind, "after repeated cleanup and death");
                    noPrematureMealEffects(
                        dying,
                        eventsBefore,
                        completionsBefore,
                        "after death mode=" + mode + " kind=" + kind);
                    require(dying.getHealth() <= 0.0F, "unfinished meal cannot heal a dead maid");
                    require(
                        table.getStackInSlot(0).stackSize == 2,
                        "death never returns an already dropped portion to the source");
                    require(
                        materials(dying.getMaidInventory()).isEmpty(),
                        "dead inventory no longer owns transferred loot");
                } finally {
                    deathProbe = null;
                    deathMode = -1;
                    if (deathGrave != null) {
                        deathGrave.setDead();
                    }
                    for (EntityItem drop : deathDrops) {
                        drop.setDead();
                    }
                    dying.setDead();
                }
            }
        }
        System.out.println("MAID_HOME_MEAL_DEATH_IN_PROGRESS_PASS cases=8");
    }

    private void prepareSplitHand(EntityMaid maid) {
        maid.setHealth(maid.getMaxHealth() - 10.0F);
        maid.setMaidBackpackId("small_backpack");
        MaidInventory inventory = maid.getMaidInventory();
        ItemStack sword = new ItemStack(Items.iron_sword, 1, 17);
        NBTTagCompound swordTag = new NBTTagCompound();
        swordTag.setString("meal_sword", "keep damage and tag");
        sword.setTagCompound(swordTag);
        inventory.setInventorySlotContents(MaidInventory.MAIN_HAND, sword);
        inventory.setInventorySlotContents(MaidInventory.OFF_HAND, tagged(Items.stick, 16));
        fill(inventory);
        inventory.setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, tagged(Items.stick, 60));
        inventory.setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS + 1, tagged(Items.stick, 52));
    }

    private void noPrematureMealEffects(EntityMaid maid, int events, int completions, String label) {
        require(eatEvents == events && customCompletions == completions, "no finish callback/event " + label);
        require(
            !maid.isPotionActive(Potion.regeneration) && maid.getAbsorptionAmount() == 0.0F,
            "no unearned apple effects " + label);
        require(
            count(maid.getMaidInventory(), Items.bowl) == 0 && count(maid.getMaidInventory(), Items.glass_bottle) == 0,
            "no early container " + label);
    }

    private void requireDeathMaterials(List<ItemStack> expected, InventoryBasic table, int mode, int kind,
        String phase) {
        List<ItemStack> actual = new ArrayList<ItemStack>();
        int films = 0;
        if (mode < 2) {
            for (ItemStack stack : deathGrave.getItems()) {
                if (stack != null && stack.getItem() == ModItems.FILM) {
                    films += stack.stackSize;
                    requireCleanFilm(stack);
                } else {
                    addMaterial(actual, stack);
                }
            }
        } else {
            for (EntityItem drop : deathDrops) {
                require(world.loadedEntityList.contains(drop) && !drop.isDead, "count actual accepted loose entity");
                // Read the live entity stack again after reset: an event-time copy would miss aliasing
                // loss/duplication.
                ItemStack stack = drop.getEntityItem();
                if (stack.getItem() == ModItems.FILM) {
                    films += stack.stackSize;
                    requireCleanFilm(stack);
                } else {
                    addMaterial(actual, stack);
                }
            }
        }
        require(films == 1, "exactly one stripped film mode=" + mode + " kind=" + kind + " " + phase);
        for (int slot = 0; slot < table.getSizeInventory(); slot++) {
            addMaterial(actual, table.getStackInSlot(slot));
        }
        requireMaterials(expected, actual, "death mode=" + mode + " kind=" + kind + " " + phase);
    }

    private void requireCleanFilm(ItemStack film) {
        NBTTagCompound reborn = ItemFilm.getRebornData(film);
        require(
            !reborn.hasKey("MaidInventory") && !reborn.hasKey("Equipment")
                && reborn.getCompoundTag("MaidHideInventory")
                    .getTagList("Items", 10)
                    .tagCount() == 0
                && reborn.getTagList("MaidRejectedHandDrops", 10)
                    .tagCount() == 0,
            "film cannot duplicate transferred inventory");
        require(!reborn.hasKey("ActiveEffects"), "film cannot grant unfinished meal effects");
    }

    private static List<ItemStack> materials(IInventory... inventories) {
        List<ItemStack> result = new ArrayList<ItemStack>();
        for (IInventory inventory : inventories) {
            for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
                addMaterial(result, inventory.getStackInSlot(slot));
            }
        }
        return result;
    }

    private static void addMaterial(List<ItemStack> totals, ItemStack incoming) {
        if (incoming == null || incoming.stackSize <= 0) {
            return;
        }
        for (ItemStack total : totals) {
            if (total.isItemEqual(incoming) && ItemStack.areItemStackTagsEqual(total, incoming)) {
                total.stackSize += incoming.stackSize;
                return;
            }
        }
        totals.add(incoming.copy());
    }

    private void requireMaterials(List<ItemStack> expected, List<ItemStack> actual, String label) {
        require(expected.size() == actual.size(), "all material/NBT kinds preserved " + label);
        for (ItemStack wanted : expected) {
            ItemStack found = null;
            for (ItemStack candidate : actual) {
                if (wanted.isItemEqual(candidate) && ItemStack.areItemStackTagsEqual(wanted, candidate)) {
                    found = candidate;
                    break;
                }
            }
            require(
                found != null && found.stackSize == wanted.stackSize,
                "exact material count " + wanted + " " + label);
        }
    }

    private static InventoryBasic food(Item food, int count) {
        InventoryBasic inventory = new InventoryBasic("home meal test", false, 9);
        inventory.setInventorySlotContents(0, new ItemStack(food, count));
        return inventory;
    }

    private static ItemStack tagged(Item item, int count) {
        ItemStack stack = new ItemStack(item, count);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("meal_restore", "preserve this tag");
        stack.setTagCompound(tag);
        return stack;
    }

    private void fill(MaidInventory inventory) {
        require(
            inventory.getAvailableMaxIndex() >= MaidInventory.EQUIPMENT_SLOTS + 2,
            "default backpack test capacity");
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < inventory.getAvailableMaxIndex(); slot++) {
            inventory.setInventorySlotContents(slot, new ItemStack(Blocks.cobblestone, 64));
        }
    }

    private void finish(EntityMaid maid) {
        for (int tick = 0; tick < 80 && maid.isUsingItem(); tick++) {
            maid.onUpdate();
        }
        require(!maid.isUsingItem(), "item use completes within duration bound");
    }

    private static int count(IInventory inventory, Item item) {
        int count = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private void require(boolean value, String label) {
        checks++;
        if (!value) {
            throw new AssertionError(label);
        }
    }
}
