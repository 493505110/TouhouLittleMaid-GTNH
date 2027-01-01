package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.BaubleManager;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.IMaidBauble;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAfterEatEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.IMaidMeal;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. Real public meal/use entry points and production ticks; no copied matcher or timer implementation. */
public final class MaidMealRuleBoundaryChecks implements AutoCloseable {

    private static final int DURATION = 4;
    private static final ItemFood ZERO_NUTRITION = food(0, DURATION);
    private static final ItemFood ZERO_DURATION = food(15, 0);
    private static final Item BAUBLE = new Item();
    private static final ItemPotion POTION = new ItemPotion() {

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return DURATION;
        }
    };
    private static final Item PROBE = new Item() {

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return DURATION;
        }
    };
    private static final MealRule OUTER = new MealRule(false);
    private static final MealRule INNER = new MealRule(true);
    private static MaidMealRuleBoundaryChecks active;
    private final List<Entity> fixtures = new ArrayList<>();
    private final Set<String> workBlacklist = GeneralConfig.maidWorkMealsBlockList;
    private final Set<String> healBlacklist = GeneralConfig.maidHealMealsBlockList;
    private final Set<String> homeBlacklist = GeneralConfig.maidHomeMealsBlockList;
    private final List<Pattern> workRegex = GeneralConfig.maidWorkMealsBlockListRegex;
    private final List<Pattern> healRegex = GeneralConfig.maidHealMealsBlockListRegex;
    private final List<Pattern> homeRegex = GeneralConfig.maidHomeMealsBlockListRegex;
    private WorldServer world;
    private EntityMaid observed;
    private String action;
    private int afterEat;
    private ItemStack eatenRemainder;
    private int outerFinishes;
    private int innerFinishes;
    private int finishHand = -1;
    private int baubleCalls;
    private MaidMealType baubleType;
    private ItemStack baubleMeal;
    private int cases;
    private int checks;
    private int ticks;

    private static ItemFood food(int nutrition, int duration) {
        return new ItemFood(nutrition, 0.0F, false) {

            @Override
            public int getMaxItemUseDuration(ItemStack stack) {
                return duration;
            }
        };
    }

    public static void register() {
        GameRegistry.registerItem(ZERO_NUTRITION, "zero_nutrition");
        GameRegistry.registerItem(ZERO_DURATION, "zero_duration");
        GameRegistry.registerItem(PROBE, "completion_probe");
        GameRegistry.registerItem(BAUBLE, "start_probe_bauble");
        GameRegistry.registerItem(POTION, "raw_start_potion");
        BaubleManager.bind(BAUBLE, new IMaidBauble() {

            @Override
            public void onMaidEat(EntityMaid maid, ItemStack bauble, ItemStack meal, MaidMealType type) {
                if (active == null || active.observed != maid) return;
                ++active.baubleCalls;
                active.baubleType = type;
                active.baubleMeal = meal;
                if (type == MaidMealType.WORK_MEAL && "zero-duration-work".equals(active.action)) {
                    // Keep this boundary probe deterministic if an installed callback used the RNG earlier.
                    maid.getRNG()
                        .setSeed(0L);
                }
                if (type == MaidMealType.HOME_MEAL && "home-bauble-potion".equals(active.action)) {
                    maid.startUsingItem(1);
                }
            }
        });
        MaidMealManager.register(MaidMealType.HEAL_MEAL, OUTER);
        MaidMealManager.register(MaidMealType.WORK_MEAL, INNER);
    }

    public int completedCases() {
        return this.cases;
    }

    public void run(WorldServer world, String mode) {
        this.world = world;
        active = this;
        GeneralConfig.maidWorkMealsBlockList = Set.of();
        GeneralConfig.maidHealMealsBlockList = Set.of();
        GeneralConfig.maidHomeMealsBlockList = Set.of();
        GeneralConfig.maidWorkMealsBlockListRegex = List.of();
        GeneralConfig.maidHealMealsBlockListRegex = List.of();
        GeneralConfig.maidHomeMealsBlockListRegex = List.of();
        MinecraftForge.EVENT_BUS.register(this);
        check(
            List.of("zero-nutrition", "zero-duration", "restart", "nested", "bridge-controls", "all")
                .contains(mode),
            "known boundary mode");
        if (mode.equals("zero-nutrition") || mode.equals("all")) zeroNutrition();
        if (mode.equals("zero-duration") || mode.equals("all")) zeroDuration();
        if (mode.equals("restart") || mode.equals("all")) restart();
        if (mode.equals("nested") || mode.equals("all")) nested();
        if (mode.equals("bridge-controls") || mode.equals("all")) controls();
        System.out.println(
            "MAID_MEAL_RULE_BOUNDARY_PASS mode=" + mode
                + " cases="
                + this.cases
                + " checks="
                + this.checks
                + " manualEntityTicks="
                + this.ticks
                + " directMealCallbacks=true schedulerDriven=false actualSocket=false");
    }

    private void zeroNutrition() {
        EntityMaid maid = maid();
        ItemStack stack = new ItemStack(ZERO_NUTRITION, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(0, stack);
        for (MaidMealType type : new MaidMealType[] { MaidMealType.HEAL_MEAL, MaidMealType.WORK_MEAL,
            MaidMealType.HOME_MEAL }) {
            check(
                MaidMealManager.findMeal(type, maid, stack, 0) != null,
                "AUD117 zero-nutrition is accepted by " + type);
        }
        maid.startMeal(0, MaidMealType.WORK_MEAL);
        check(maid.isUsingItem(stack), "AUD117 zero-nutrition starts actual native use");
        check(
            maid.getFavorability() == 1 && !maid.canTakeWorkMeal(),
            "AUD117 zero-nutrition WORK awards one point and starts cooldown");
        check(
            this.baubleCalls == 1 && this.baubleType == MaidMealType.WORK_MEAL && this.baubleMeal == stack,
            "AUD117 zero-nutrition invokes actual start bauble with original stack");
        advance(maid, DURATION);
        check(
            this.afterEat == 1 && this.eatenRemainder == stack && stack.stackSize == 2,
            "AUD117 zero-nutrition consumes one and emits actual remainder once");
        check(!maid.isUsingItem(), "AUD117 zero-nutrition finishes native use");
        passed("zero-nutrition");
    }

    private void zeroDuration() {
        EntityMaid maid = maid();
        ItemStack stack = new ItemStack(ZERO_DURATION, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(0, stack);
        for (MaidMealType type : new MaidMealType[] { MaidMealType.HEAL_MEAL, MaidMealType.WORK_MEAL,
            MaidMealType.HOME_MEAL }) {
            check(
                MaidMealManager.findMeal(type, maid, stack, 0) != null,
                "AUD117 zero-duration is accepted by " + type);
            check(
                MaidMealManager.isDefaultMeal(type, stack),
                "AUD117 zero-duration default-only classifier accepts " + type);
        }
        check(
            !maid.startUsingItem(0, 0) && !maid.isUsingItem(),
            "AUD117 zero-duration native start retains Forge positive-duration gate");
        advance(maid, DURATION);
        check(
            this.afterEat == 0 && stack.stackSize == 3 && !maid.isUsingItem(),
            "AUD117 rejected zero-duration start never completes or consumes on later ticks");
        maid.setHealth(maid.getMaxHealth() - 4.0F);
        maid.startMeal(0, MaidMealType.HEAL_MEAL);
        check(
            !maid.isUsingItem() && maid.getHealth() == maid.getMaxHealth() - 1.0F,
            "AUD117 zero-duration HEAL applies start heal despite rejected native start");
        check(
            this.baubleCalls == 1 && this.baubleType == MaidMealType.HEAL_MEAL && this.baubleMeal == stack,
            "AUD117 zero-duration HEAL fires start bauble");
        maid.getRNG()
            .setSeed(0L); // java.util.Random.nextInt(100) is 60: deterministic WORK point.
        int workRoll = maid.getRNG()
            .nextInt(100);
        maid.getRNG()
            .setSeed(0L);
        this.action = "zero-duration-work";
        maid.startMeal(0, MaidMealType.WORK_MEAL);
        int workFavorability = maid.getFavorability();
        boolean workMealReady = maid.canTakeWorkMeal();
        check(
            !maid.isUsingItem() && workFavorability == (workRoll < 15 ? 0 : 1) && !workMealReady,
            "AUD117 zero-duration WORK still awards start point and cooldown (favorability=" + workFavorability
                + ", ready="
                + workMealReady
                + ", using="
                + maid.isUsingItem()
                + ", roll="
                + workRoll
                + ")");
        check(
            this.baubleCalls == 2 && this.baubleType == MaidMealType.WORK_MEAL,
            "AUD117 zero-duration WORK fires start bauble");
        EntitySit seat = new EntitySit(
            this.world,
            maid.posX,
            maid.posY,
            maid.posZ,
            EntitySit.HOME_MEAL,
            (int) maid.posX,
            (int) maid.posY - 1,
            (int) maid.posZ);
        check(this.world.spawnEntityInWorld(seat), "AUD117 actual HOME seat joins world");
        this.fixtures.add(seat);
        maid.mountEntity(seat);
        maid.startMeal(0, MaidMealType.HOME_MEAL);
        int homeFavorability = maid.getFavorability();
        boolean picnicMealReady = maid.canTakePicnicMeal();
        check(
            !maid.isUsingItem() && homeFavorability == workFavorability + 1 && !picnicMealReady,
            "AUD117 zero-duration HOME still awards start point and cooldown (favorability=" + homeFavorability
                + ", expected="
                + (workFavorability + 1)
                + ", ready="
                + picnicMealReady
                + ", using="
                + maid.isUsingItem()
                + ")");
        check(
            this.baubleCalls == 3 && this.baubleType == MaidMealType.HOME_MEAL && this.baubleMeal == stack,
            "AUD117 zero-duration HOME fires start bauble");
        advance(maid, DURATION);
        check(
            this.afterEat == 0 && stack.stackSize == 3
                && !maid.isUsingItem()
                && maid.getHealth() == maid.getMaxHealth() - 1.0F,
            "AUD117 zero-duration has no HOME completion heal or consumption");
        passed("zero-duration");
    }

    private void restart() {
        EntityMaid maid = maid();
        ItemStack stack = new ItemStack(PROBE, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(0, stack);
        check(maid.startUsingItem(0, 0), "AUD118 original action starts");
        advance(maid, 1);
        this.action = "restart";
        maid.startMeal(0, MaidMealType.HEAL_MEAL);
        check(
            maid.isUsingItem(stack) && maid.getTicksUsingItem() == 0,
            "AUD118 rule explicitly stopped and restarted actual action");
        advance(maid, DURATION);
        check(this.outerFinishes == 1, "AUD118 restarted action receives custom completion callback");
        check(
            this.innerFinishes == 0 && this.finishHand == 0 && stack.stackSize == 2 && !maid.isUsingItem(),
            "AUD118 restarted action consumes once through selected rule");
        passed("restart");
    }

    private void nested() {
        EntityMaid maid = maid();
        ItemStack stack = new ItemStack(PROBE, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(0, stack);
        this.action = "nested";
        maid.startMeal(0, MaidMealType.HEAL_MEAL);
        check(maid.isUsingItem(stack), "AUD118 nested selected rule starts actual action");
        advance(maid, DURATION);
        check(
            this.innerFinishes == 1 && this.outerFinishes == 0,
            "AUD118 nested action keeps inner completion callback");
        check(stack.stackSize == 2 && this.finishHand == 0, "AUD118 nested selected rule consumes once");
        passed("nested");
    }

    private void controls() {
        EntityMaid maid = maid();
        ItemStack stack = new ItemStack(PROBE, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(0, stack);
        this.action = "plain";
        maid.startMeal(0, MaidMealType.WORK_MEAL);
        advance(maid, 1);
        this.action = "no-start";
        maid.startMeal(0, MaidMealType.HEAL_MEAL);
        check(maid.getTicksUsingItem() == 1, "AUD118 unchanged-action recheck does not reset native duration");
        advance(maid, DURATION - 1);
        check(
            this.innerFinishes == 1 && this.outerFinishes == 0 && stack.stackSize == 2,
            "AUD118 unchanged action retains original completion rule");
        passed("unchanged-action");

        maid = maid();
        stack = new ItemStack(PROBE, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(0, stack);
        ItemStack other = new ItemStack(PROBE, 4);
        maid.getMaidInventory()
            .setInventorySlotContents(1, other);
        check(maid.startUsingItem(0, 0), "AUD118 cross-hand original starts");
        this.action = "cross-hand";
        maid.startMeal(0, MaidMealType.HEAL_MEAL);
        check(maid.getUsedItemHand() == 1, "AUD118 rule explicitly starts replacement action on other hand");
        advance(maid, DURATION);
        check(
            this.outerFinishes == 1 && this.finishHand == 1 && other.stackSize == 3 && stack.stackSize == 3,
            "AUD118 replacement action completion follows actual new hand");
        passed("cross-hand");

        maid = maid();
        stack = new ItemStack(ZERO_DURATION, 3);
        ItemStack potion = new ItemStack(POTION);
        maid.getMaidInventory()
            .setInventorySlotContents(0, stack);
        maid.getMaidInventory()
            .setInventorySlotContents(1, potion);
        this.action = "home-bauble-potion";
        maid.startMeal(0, MaidMealType.HOME_MEAL);
        check(
            this.baubleCalls == 1 && maid.isUsingItem(potion) && maid.getUsedItemHand() == 1,
            "AUD118 HOME bauble starts actual raw potion action on other hand");
        advance(maid, DURATION);
        int bottles = 0;
        int potions = 0;
        for (int slot = 0; slot < maid.getMaidInventory()
            .getSizeInventory(); slot++) {
            ItemStack found = maid.getMaidInventory()
                .getStackInSlot(slot);
            if (found != null && found.getItem() == Items.glass_bottle) bottles += found.stackSize;
            if (found != null && found.getItem() == POTION) potions += found.stackSize;
        }
        check(
            potion.stackSize == 1 && potions == 0
                && bottles == 1
                && stack.stackSize == 3
                && !maid.isUsingItem()
                && this.afterEat == 0
                && maid.getFavorability() == 1,
            "AUD118 default HOME adapter delegates actual non-food action to native potion completion");
        passed("home-bauble-potion");
    }

    @SubscribeEvent
    public void afterEat(MaidAfterEatEvent event) {
        if (event.getMaid() == this.observed) {
            ++this.afterEat;
            this.eatenRemainder = event.getFoodAfterEat();
        }
    }

    private EntityMaid maid() {
        int x = 1104 + this.cases * 4;
        int z = 752;
        this.world.theChunkProviderServer.loadChunk(x >> 4, z >> 4);
        this.world.setBlock(x, 99, z, Blocks.stone, 0, 2);
        this.world.setBlockToAir(x, 100, z);
        this.world.setBlockToAir(x, 101, z);
        EntityMaid maid = new EntityMaid(this.world);
        maid.setNoAi(true);
        maid.setPickupEnabled(false);
        maid.setPosition(x + 0.5D, 100, z + 0.5D);
        maid.setHealth(maid.getMaxHealth());
        check(this.world.spawnEntityInWorld(maid), "boundary fixture maid enters real world");
        this.fixtures.add(maid);
        this.observed = maid;
        this.afterEat = 0;
        this.eatenRemainder = null;
        this.outerFinishes = 0;
        this.innerFinishes = 0;
        this.finishHand = -1;
        this.baubleCalls = 0;
        this.baubleType = null;
        this.baubleMeal = null;
        this.action = null;
        maid.getBaubleInventory()
            .setInventorySlotContents(0, new ItemStack(BAUBLE));
        return maid;
    }

    private void advance(EntityMaid maid, int count) {
        for (int tick = 0; tick < count; tick++) {
            // Isolate meal completion from the independent randomRestoreHealth tick.
            maid.getRNG()
                .setSeed(0L);
            maid.onUpdate();
            ++this.ticks;
        }
    }

    private void passed(String name) {
        ++this.cases;
        System.out.println("MAID_MEAL_RULE_BOUNDARY_CASE_PASS case=" + name);
    }

    private void check(boolean condition, String label) {
        ++this.checks;
        if (!condition) throw new AssertionError(label);
    }

    @Override
    public void close() {
        active = null;
        GeneralConfig.maidWorkMealsBlockList = this.workBlacklist;
        GeneralConfig.maidHealMealsBlockList = this.healBlacklist;
        GeneralConfig.maidHomeMealsBlockList = this.homeBlacklist;
        GeneralConfig.maidWorkMealsBlockListRegex = this.workRegex;
        GeneralConfig.maidHealMealsBlockListRegex = this.healRegex;
        GeneralConfig.maidHomeMealsBlockListRegex = this.homeRegex;
        this.observed = null;
        MinecraftForge.EVENT_BUS.unregister(this);
        if (this.world != null) for (Entity entity : this.fixtures) {
            this.world.removeEntity(entity);
            entity.setDead();
        }
    }

    private static final class MealRule implements IMaidMeal {

        private final boolean inner;

        private MealRule(boolean inner) {
            this.inner = inner;
        }

        @Override
        public boolean canMaidEat(EntityMaid maid, ItemStack stack, int hand) {
            return active != null && active.observed == maid && stack != null && stack.getItem() == PROBE;
        }

        @Override
        public void onMaidEat(EntityMaid maid, ItemStack stack, int hand) {
            if (active == null || active.observed != maid) return;
            if (!this.inner && "nested".equals(active.action)) {
                maid.startMeal(hand, MaidMealType.WORK_MEAL);
            } else if (!this.inner && "restart".equals(active.action)) {
                maid.stopUsingItem();
                maid.startUsingItem(hand);
            } else if (!this.inner && "cross-hand".equals(active.action)) {
                maid.stopUsingItem();
                maid.startUsingItem(1);
            } else if (!"no-start".equals(active.action)) {
                maid.startUsingItem(hand);
            }
        }

        @Override
        public boolean onMaidFinishEating(EntityMaid maid, ItemStack stack, int hand) {
            if (active == null || active.observed != maid) return false;
            active.check(
                maid.isUsingItem(stack) && maid.getUsedItemHand() == hand,
                "AUD118 completion adapter sees active actual action and hand");
            if (this.inner) ++active.innerFinishes;
            else++active.outerFinishes;
            active.finishHand = hand;
            --stack.stackSize;
            return true;
        }
    }
}
