package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.BaubleManager;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.IMaidBauble;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAfterEatEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.IMaidMeal;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. Observes normal WorldServer entity ticks; never calls a goal, Brain.tick or EntityMaid.onUpdate. */
public final class DedicatedPeriodicMealSchedulerChecks {

    private static final String TASK_ID = "periodic_meal_scheduler_smoke:quiet";
    private static final int DURATION = 400;
    private static final ItemFood FOOD = new ItemFood(6, 0.0F, false) {

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return DURATION;
        }
    };
    private static final Item WORK_PROBE = new Item();
    private static final Item BAUBLE_PROBE = new Item();
    private static DedicatedPeriodicMealSchedulerChecks observer;
    private final Map<MaidActivity, Integer> activeEvaluations = new EnumMap<>(MaidActivity.class);
    private final Map<MaidActivity, List<Integer>> workStarts = new EnumMap<>(MaidActivity.class);
    private ForgeChunkManager.Ticket ticket;
    private WorldServer world;
    private long originalWorldTime;
    private EntityMaid maid;
    private ItemStack food;
    private String mode;
    private int scenario;
    private int ticks;
    private int checks;
    private int completed;
    private int callbacks;
    private int repeated;
    private int finished;
    private int previousElapsed;
    private int firstUseTick;
    private int sensorTick = -1;
    private int noAiSensors;
    private int noAiCallbacks;
    private int observedWorkHand = -1;

    public static void registerItemsAndRules() {
        GameRegistry.registerItem(FOOD, "periodic_scheduler_food");
        GameRegistry.registerItem(WORK_PROBE, "periodic_scheduler_work");
        GameRegistry.registerItem(BAUBLE_PROBE, "periodic_scheduler_bauble");
        BaubleManager.bind(BAUBLE_PROBE, new IMaidBauble() {

            @Override
            public void onMaidEat(EntityMaid maid, ItemStack bauble, ItemStack stack, MaidMealType type) {
                if (observer != null && observer.maid == maid) observer.defaultStart(stack, type);
            }
        });
        MaidMealManager.register(MaidMealType.WORK_MEAL, new IMaidMeal() {

            @Override
            public boolean canMaidEat(EntityMaid maid, ItemStack stack, int hand) {
                return stack.getItem() == WORK_PROBE;
            }

            @Override
            public void onMaidEat(EntityMaid maid, ItemStack stack, int hand) {
                if (observer != null && observer.maid == maid) observer.customWorkStart(stack, hand);
                // Deliberately no use/cooldown, so the task's own rate remains observable.
            }
        });
        MaidTaskManager.register(new IMaidTask() {

            @Override
            public String getId() {
                return TASK_ID;
            }

            @Override
            public boolean enableLookAndRandomWalk(EntityMaid maid) {
                return false;
            }

            @Override
            public boolean enablePanic(EntityMaid maid) {
                return false;
            }

            @Override
            public EntityAIBase createTask(EntityMaid maid) {
                return null;
            }
        });
    }

    public boolean step(WorldServer current, Object owner, String selectedMode) {
        if (world == null) {
            check(
                List.of("all", "heal", "work", "cooldown")
                    .contains(selectedMode),
                "known natural scheduler mode");
            world = current;
            originalWorldTime = world.getWorldTime();
            mode = selectedMode;
            observer = this;
            MinecraftForge.EVENT_BUS.register(this);
            ticket = ForgeChunkManager.requestTicket(owner, world, ForgeChunkManager.Type.NORMAL);
            check(ticket != null, "real forced chunk ticket exists");
            for (int cx = 0; cx <= 4; cx++) for (int cz = 0; cz <= 4; cz++) {
                world.theChunkProviderServer.loadChunk(cx, cz);
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(cx, cz));
            }
            scenario = "work".equals(mode) ? 1 : "cooldown".equals(mode) ? 2 : 0;
            setup();
            return false;
        }
        check(
            maid != null && !maid.isDead && world.loadedEntityList.contains(maid),
            "real fixture maid remains loaded");
        ++ticks;
        check(maid.ticksExisted == ticks, "one natural entity update per server observation");
        if (scenario == 0) healTick();
        else if (scenario == 1) workTick();
        else cooldownTick();
        if (maid != null) return false;
        ++completed;
        System.out.println(
            "MAID_PERIODIC_MEAL_SCHEDULER_CASE_PASS case=" + scenarioName(scenario)
                + " naturalEntityTicks="
                + ticks
                + " schedulerDriven=true directGoalCalls=0");
        if (!"all".equals(mode) || scenario == 2) {
            int expected = "all".equals(mode) ? 3 : 1;
            check(completed == expected, "exact selected natural scheduler case count");
            System.out.println(
                "MAID_PERIODIC_MEAL_SCHEDULER_PASS mode=" + mode
                    + " cases="
                    + completed
                    + " checks="
                    + checks
                    + " schedulerDriven=true directGoalCalls=0 manualEntityTicks=0"
                    + " independentWorkActivities="
                    + ("all".equals(mode) || "work".equals(mode))
                    + " sensorBeforeStart=true actualSocket=false");
            return true;
        }
        ++scenario;
        setup();
        return false;
    }

    private void setup() {
        ticks = callbacks = repeated = finished = previousElapsed = 0;
        firstUseTick = sensorTick = observedWorkHand = -1;
        activeEvaluations.clear();
        workStarts.clear();
        for (int x = 29; x <= 35; x++) for (int z = 29; z <= 35; z++) {
            world.setBlock(x, 79, z, Blocks.stone, 0, 2);
            world.setBlockToAir(x, 80, z);
            world.setBlockToAir(x, 81, z);
        }
        world.setWorldTime(14000L);
        maid = new EntityMaid(world);
        maid.setPosition(32.5D, 80.0D, 32.5D);
        maid.setTamed(true);
        maid.setPickupEnabled(false);
        maid.setMaidBackpackId("small_backpack");
        maid.setSchedule(scenario == 0 ? MaidSchedule.DAY : MaidSchedule.ALL);
        maid.setSitting(scenario == 0);
        maid.setHealth(scenario == 0 ? maid.getMaxHealth() - 10.0F : maid.getMaxHealth());
        check(maid.setTask(TASK_ID), "select actual registered quiet task");
        maid.getBaubleInventory()
            .setInventorySlotContents(0, new ItemStack(BAUBLE_PROBE));
        food = new ItemStack(scenario == 1 ? WORK_PROBE : FOOD, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(1, food);
        maid.getBrain()
            .addSensor(1, entity -> {
                sensorTick = entity.ticksExisted;
                activeEvaluations.merge(
                    entity.getBrain()
                        .getActivity(),
                    1,
                    Integer::sum);
            });
        maid.forceSpawn = true;
        check(world.spawnEntityInWorld(maid), "registered production maid joins WorldServer");
    }

    private void healTick() {
        check(
            maid.getBrain()
                .getActivity() == MaidActivity.RIDE_IDLE,
            "CORE HEAL runs while sitting in non-WORK activity");
        if (maid.isUsingItem()) {
            int elapsed = maid.getTicksUsingItem();
            check(elapsed == previousElapsed + 1, "natural repeated HEAL callbacks preserve the original use timer");
            previousElapsed = elapsed;
        }
        if (ticks == 160) {
            check(
                callbacks >= 2 && repeated >= 1,
                "natural HEAL rechecks an active long food through the registered Brain");
            check(
                food.stackSize == 3 && finished == 0 && maid.isUsingItem(food),
                "rechecks do not consume or complete early");
        }
        if (finished != 0) {
            check(
                finished == 1 && ticks == firstUseTick + DURATION - 1,
                "one native-duration completion follows all repeated starts");
            check(!maid.isUsingItem() && food.stackSize == 2, "natural completion consumes one food only");
            removeMaid();
        } else check(ticks <= 420, "natural HEAL eventually completes");
    }

    private void workTick() {
        if (ticks == 20) maid.setSitting(true);
        if (ticks == 21) check(
            starts(MaidActivity.RIDE_WORK).equals(List.of(1)),
            "first RIDE_WORK evaluation has its independent fresh rate counter");
        if (ticks == 40) maid.setSitting(false);
        if (ticks == 41) check(
            starts(MaidActivity.WORK).size() == 1,
            "returning WORK resumes its paused counter instead of reinitializing");
        if (ticks == 60) {
            noAiSensors = sensorTick;
            noAiCallbacks = callbacks;
            maid.setNoAi(true);
        }
        if (ticks > 60 && ticks <= 80) check(
            sensorTick == noAiSensors && callbacks == noAiCallbacks,
            "NoAI pauses actual Brain sensors and periodic starts");
        if (ticks == 80) maid.setNoAi(false);
        if (ticks == 180) maid.setSitting(true);
        if (ticks == 320) {
            for (MaidActivity activity : new MaidActivity[] { MaidActivity.WORK, MaidActivity.RIDE_WORK }) {
                List<Integer> starts = starts(activity);
                check(
                    starts.size() >= 2 && starts.get(0) == 1,
                    "both real work activities start and repeat " + activity);
                for (int index = 1; index < starts.size(); index++) {
                    int gap = starts.get(index) - starts.get(index - 1);
                    check(gap >= 51 && gap <= 100, "work check rate counts only its active evaluations " + activity);
                }
            }
            check(observedWorkHand == 1 && maid.canTakeWorkMeal(), "custom rule never starts default WORK cooldown");
            check(
                food.stackSize == 3 && !maid.isUsingItem() && finished == 0,
                "custom rule remains in control of use and cooldown");
            removeMaid();
        }
    }

    private void cooldownTick() {
        if (ticks == 1)
            check(callbacks == 1 && !maid.canTakeWorkMeal(), "default WORK starts the real favorability cooldown");
        if (ticks == 160) {
            check(
                callbacks == 1 && !maid.canTakeWorkMeal() && food.stackSize == 3,
                "WORK cooldown suppresses later starts during the same long use");
            removeMaid();
        }
    }

    private void defaultStart(ItemStack stack, MaidMealType type) {
        check(sensorTick == maid.ticksExisted, "production extra sensor runs before the periodic start");
        check(stack == food, "default start observes the real hand stack");
        ++callbacks;
        if (scenario == 0) {
            check(type == MaidMealType.HEAL_MEAL, "non-WORK activity invokes only HEAL");
            if (maid.isUsingItem()) {
                ++repeated;
                check(
                    maid.isUsingItem(food) && maid.getTicksUsingItem() >= 50,
                    "repeat occurs inside the original long use");
            } else {
                check(callbacks == 1, "no second action starts before the original completion");
                firstUseTick = maid.ticksExisted;
            }
        } else check(scenario == 2 && type == MaidMealType.WORK_MEAL, "healthy work fixture invokes only WORK");
    }

    private void customWorkStart(ItemStack stack, int hand) {
        check(
            hand == 1 && stack == food && maid.getItemInHand(hand) == stack,
            "custom WORK receives the configured real offhand stack and hand index");
        check(!maid.isUsingItem(), "custom WORK has no active use to hide its own check rate");
        observedWorkHand = hand;
        check(sensorTick == maid.ticksExisted, "sensor precedes custom rule start through actual Brain");
        MaidActivity activity = maid.getBrain()
            .getActivity();
        check(
            activity == MaidActivity.WORK || activity == MaidActivity.RIDE_WORK,
            "custom WORK runs only in real work activity");
        starts(activity).add(activeEvaluations.get(activity));
        System.out.println(
            "MAID_PERIODIC_MEAL_SCHEDULER_START activity=" + activity
                + " passedHand="
                + hand
                + " observedHand="
                + observedWorkHand
                + " usedHand="
                + maid.getUsedItemHand()
                + " using="
                + maid.isUsingItem()
                + " activeEvaluation="
                + activeEvaluations.get(activity));
        ++callbacks;
    }

    @SubscribeEvent
    public void ate(MaidAfterEatEvent event) {
        if (event.getMaid() != maid) return;
        ++finished;
        check(
            event.getFoodAfterEat() == food && food.stackSize == 2,
            "natural completion publishes the actual remainder once");
    }

    private List<Integer> starts(MaidActivity activity) {
        return workStarts.computeIfAbsent(activity, ignored -> new ArrayList<>());
    }

    private static String scenarioName(int selected) {
        return switch (selected) {
            case 0 -> "heal";
            case 1 -> "work";
            default -> "cooldown";
        };
    }

    private void removeMaid() {
        world.removeEntity(maid);
        maid.setDead();
        maid = null;
    }

    public String failureDetails() {
        return "mode=" + mode + " completedCases=" + completed + " case=" + scenarioName(scenario);
    }

    public void close() {
        if (maid != null) removeMaid();
        if (ticket != null) ForgeChunkManager.releaseTicket(ticket);
        ticket = null;
        MinecraftForge.EVENT_BUS.unregister(this);
        if (observer == this) {
            observer = null;
            world.setWorldTime(originalWorldTime);
        }
    }

    private void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        ++checks;
    }
}
