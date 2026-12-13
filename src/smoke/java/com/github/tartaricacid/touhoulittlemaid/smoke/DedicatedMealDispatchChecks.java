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
import com.github.tartaricacid.touhoulittlemaid.util.MaidBaubleHelper;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. AUD116 public dispatch and real bauble callbacks; no copied dispatcher or completion implementation. */
public final class DedicatedMealDispatchChecks implements AutoCloseable {

    private static final int DURATION = 4;
    private static final Item CUSTOM = new Item();
    private static final Item BAUBLE = new Item();
    private static final ItemFood WORK_FOOD = new ItemFood(0, 0.0F, false) {

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return DURATION;
        }
    };
    private static final ItemFood FOOD = new ItemFood(15, 0.0F, false) {

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return DURATION;
        }
    };
    private static DedicatedMealDispatchChecks active;
    private final List<Entity> fixtures = new ArrayList<>();
    private final List<String> order = new ArrayList<>();
    private final List<Boolean> baubleUsing = new ArrayList<>();
    private Set<String> oldWorkBlacklist;
    private Set<String> oldHealBlacklist;
    private Set<String> oldHomeBlacklist;
    private List<Pattern> oldWorkRegex;
    private List<Pattern> oldHealRegex;
    private List<Pattern> oldHomeRegex;
    private WorldServer world;
    private EntityMaid observed;
    private String action;
    private ItemStack passedStack;
    private ItemStack eaten;
    private ItemStack baubleStack;
    private MaidMealType baubleType;
    private int passedHand;
    private int ruleCalls;
    private int baubleCalls;
    private int eatEvents;
    private int cases;
    private int checks;
    private int ticks;
    private boolean started;
    private boolean closed;

    public static void register() {
        GameRegistry.registerItem(CUSTOM, "meal_dispatch_custom");
        GameRegistry.registerItem(BAUBLE, "meal_dispatch_bauble");
        GameRegistry.registerItem(WORK_FOOD, "meal_dispatch_work_food");
        GameRegistry.registerItem(FOOD, "meal_dispatch_food");
        BaubleManager.bind(BAUBLE, new IMaidBauble() {

            @Override
            public void onMaidEat(EntityMaid maid, ItemStack bauble, ItemStack meal, MaidMealType type) {
                if (active == null || active.observed != maid) return;
                active.bauble(maid, meal, type);
            }
        });
        MaidMealManager.register(MaidMealType.WORK_MEAL, new IMaidMeal() {

            @Override
            public boolean canMaidEat(EntityMaid maid, ItemStack stack, int hand) {
                return active != null && active.observed == maid && stack != null && stack.getItem() == CUSTOM;
            }

            @Override
            public void onMaidEat(EntityMaid maid, ItemStack stack, int hand) {
                if (active == null || active.observed != maid) return;
                ++active.ruleCalls;
                active.passedStack = stack;
                active.passedHand = hand;
                active.order.add("rule-enter");
                if (List.of("hand", "count", "bauble-start")
                    .contains(active.action)) {
                    // An extension owns this choice, including continuing after the hook changes state.
                    MaidBaubleHelper.onMaidEat(maid, stack, MaidMealType.WORK_MEAL);
                }
                active.order.add("rule-exit");
            }
        });
    }

    public int completedCases() {
        return this.cases;
    }

    public void run(WorldServer world, String mode) {
        if (this.started) throw new IllegalStateException("meal dispatch checks run once");
        this.started = true;
        this.world = world;
        this.oldWorkBlacklist = GeneralConfig.maidWorkMealsBlockList;
        this.oldHealBlacklist = GeneralConfig.maidHealMealsBlockList;
        this.oldHomeBlacklist = GeneralConfig.maidHomeMealsBlockList;
        this.oldWorkRegex = GeneralConfig.maidWorkMealsBlockListRegex;
        this.oldHealRegex = GeneralConfig.maidHealMealsBlockListRegex;
        this.oldHomeRegex = GeneralConfig.maidHomeMealsBlockListRegex;
        GeneralConfig.maidWorkMealsBlockList = Set.of();
        GeneralConfig.maidHealMealsBlockList = Set.of();
        GeneralConfig.maidHomeMealsBlockList = Set.of();
        GeneralConfig.maidWorkMealsBlockListRegex = List.of();
        GeneralConfig.maidHealMealsBlockListRegex = List.of();
        GeneralConfig.maidHomeMealsBlockListRegex = List.of();
        active = this;
        MinecraftForge.EVENT_BUS.register(this);
        check(
            List.of("custom", "active", "hand", "count", "bauble-start", "default-repeat", "defaults", "all")
                .contains(mode),
            "known dispatch mode");
        for (String name : List.of("custom", "active", "hand", "count", "bauble-start")) {
            if (mode.equals(name) || mode.equals("all")) custom(name);
        }
        if (mode.equals("default-repeat") || mode.equals("all")) defaultRepeat();
        if (mode.equals("defaults") || mode.equals("all")) {
            for (MaidMealType type : List.of(MaidMealType.HEAL_MEAL, MaidMealType.WORK_MEAL, MaidMealType.HOME_MEAL))
                defaultMeal(type);
        }
        int expected = mode.equals("all") ? 9 : mode.equals("defaults") ? 3 : 1;
        check(this.cases == expected, "exact dispatch case count");
        System.out.println(
            "MAID_MEAL_DISPATCH_PASS mode=" + mode
                + " cases="
                + this.cases
                + " checks="
                + this.checks
                + " manualEntityTicks="
                + this.ticks
                + " realBaubleCallbacks=true publicMealDispatch=true schedulerDriven=false actualSocket=false");
    }

    private void custom(String name) {
        EntityMaid maid = maid();
        this.action = name;
        ItemStack original = new ItemStack(CUSTOM, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(1, original);
        ItemStack main = new ItemStack(FOOD, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(0, main);
        if (name.equals("active"))
            check(maid.startUsingItem(0, 0), "existing native action starts before custom dispatch");
        maid.startMeal(1, MaidMealType.WORK_MEAL);
        if (name.equals("custom")) check(this.baubleCalls == 0, "AUD116 custom rule has no implicit bauble callback");
        else if (name.equals("active"))
            check(this.ruleCalls == 1, "AUD116 custom rule runs while another item use is active");
        else check(
            this.ruleCalls == 1 && this.order.equals(List.of("rule-enter", "bauble", "rule-exit")),
            "AUD116 custom rule chooses bauble and completes its callback after " + name + " mutation");
        check(
            this.ruleCalls == 1 && this.passedStack == original && this.passedHand == 1,
            "custom dispatch passes selected original stack and hand once");
        check(
            this.eatEvents == 0 && main.stackSize == 3,
            "custom dispatch alone does not consume or finish the native action");
        if (name.equals("custom") || name.equals("active")) {
            check(
                this.baubleCalls == 0 && this.order.equals(List.of("rule-enter", "rule-exit")),
                "custom rule can omit all bauble work");
        } else {
            check(
                this.baubleCalls == 1 && this.baubleStack == original && this.baubleType == MaidMealType.WORK_MEAL,
                "custom rule chooses exactly one real bauble callback with selected arguments");
        }
        if (name.equals("hand")) check(
            maid.getItemInHand(1)
                .getItem() == Items.stick && original.stackSize == 3,
            "custom bauble hand replacement survives");
        if (name.equals("count")) check(
            original.stackSize == 0 && maid.getItemInHand(1) == original,
            "custom bauble zero quantity is visible without a dispatcher veto");
        if (name.equals("active") || name.equals("bauble-start")) {
            check(
                maid.isUsingItem(main) && maid.getUsedItemHand() == 0 && maid.getTicksUsingItem() == 0,
                "custom callback preserves the other actual native action and its timer");
        } else check(!maid.isUsingItem(), "nonusing custom rule is not forced into native item use");
        passed(name);
    }

    private void defaultRepeat() {
        EntityMaid maid = maid();
        this.action = "default-repeat";
        ItemStack food = new ItemStack(FOOD, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(0, food);
        maid.setHealth(maid.getMaxHealth() - 8.0F);
        maid.startMeal(0, MaidMealType.HEAL_MEAL);
        check(
            this.baubleCalls == 1 && maid.isUsingItem(food),
            "first default rule calls its bauble and starts native use");
        maid.startMeal(0, MaidMealType.HEAL_MEAL);
        check(this.baubleCalls == 2, "AUD116 repeated default rule reaches its own bauble while using");
        check(
            this.baubleUsing.equals(List.of(false, true)) && maid.getTicksUsingItem() == 0
                && food.stackSize == 3
                && this.eatEvents == 0,
            "default baubles observe before-start state then existing action without resetting or consuming");
        advance(maid, DURATION);
        check(
            this.eatEvents == 1 && this.eaten == food && food.stackSize == 2 && !maid.isUsingItem(),
            "repeated default dispatch still completes one actual food portion");
        passed("default-repeat");
    }

    private void defaultMeal(MaidMealType type) {
        EntityMaid maid = maid();
        this.action = "default";
        ItemStack food = new ItemStack(type == MaidMealType.WORK_MEAL ? WORK_FOOD : FOOD, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(0, food);
        float before = maid.getMaxHealth() - 7.0F;
        maid.setHealth(before);
        if (type == MaidMealType.HOME_MEAL) {
            EntitySit seat = new EntitySit(
                this.world,
                maid.posX,
                maid.posY,
                maid.posZ,
                EntitySit.HOME_MEAL,
                (int) maid.posX,
                (int) maid.posY - 1,
                (int) maid.posZ);
            check(this.world.spawnEntityInWorld(seat), "default HOME seat joins world");
            this.fixtures.add(seat);
            maid.mountEntity(seat);
        }
        maid.getRNG()
            .setSeed(0L);
        maid.startMeal(0, type);
        check(
            this.baubleCalls == 1 && this.baubleUsing.equals(List.of(false))
                && this.baubleStack == food
                && this.baubleType == type,
            "default rule owns exactly one real bauble before starting native use");
        check(
            this.ruleCalls == 0 && maid.isUsingItem(food) && food.stackSize == 3 && this.eatEvents == 0,
            "default rule starts one native use without invoking the custom rule or consuming early");
        if (type == MaidMealType.HEAL_MEAL)
            check(maid.getHealth() > before, "default HEAL keeps its own start treatment");
        if (type == MaidMealType.WORK_MEAL) {
            check(maid.getFavorability() == 1, "default WORK keeps its own reward");
            check(!maid.canTakeWorkMeal(), "default WORK starts its own cooldown");
        }
        if (type == MaidMealType.HOME_MEAL) check(
            maid.getFavorability() == 1 && !maid.canTakePicnicMeal(),
            "default HOME keeps its own reward and cooldown");
        float afterStart = maid.getHealth();
        advance(maid, DURATION);
        check(
            this.eatEvents == 1 && this.eaten == food && food.stackSize == 2 && !maid.isUsingItem(),
            "default completion consumes once and emits actual original remainder");
        check(
            maid.getHealth() == afterStart && maid.getItemInHand(0) == food,
            "ordinary completion keeps start health and current main-hand remainder");
        passed(
            "default-" + type.name()
                .toLowerCase(java.util.Locale.ROOT));
    }

    private void bauble(EntityMaid maid, ItemStack meal, MaidMealType type) {
        ++this.baubleCalls;
        this.baubleStack = meal;
        this.baubleType = type;
        this.baubleUsing.add(maid.isUsingItem());
        this.order.add("bauble");
        if ("hand".equals(this.action)) maid.getMaidInventory()
            .setInventorySlotContents(1, new ItemStack(Items.stick));
        if ("count".equals(this.action)) meal.stackSize = 0;
        if ("bauble-start".equals(this.action))
            check(maid.startUsingItem(0, 0), "real bauble starts the other native hand action");
    }

    @SubscribeEvent
    public void afterEat(MaidAfterEatEvent event) {
        if (event.getMaid() != this.observed) return;
        ++this.eatEvents;
        this.eaten = event.getFoodAfterEat();
    }

    private EntityMaid maid() {
        int x = 1328 + this.cases * 4;
        int z = 848;
        this.world.theChunkProviderServer.loadChunk(x >> 4, z >> 4);
        this.world.setBlock(x, 99, z, Blocks.stone, 0, 2);
        this.world.setBlockToAir(x, 100, z);
        this.world.setBlockToAir(x, 101, z);
        EntityMaid maid = new EntityMaid(this.world);
        maid.setNoAi(true);
        maid.setPickupEnabled(false);
        maid.setPosition(x + 0.5D, 100, z + 0.5D);
        check(this.world.spawnEntityInWorld(maid), "dispatch fixture maid enters real world");
        this.fixtures.add(maid);
        this.observed = maid;
        this.action = null;
        this.passedStack = this.eaten = this.baubleStack = null;
        this.baubleType = null;
        this.ruleCalls = this.baubleCalls = this.eatEvents = 0;
        this.passedHand = -1;
        this.order.clear();
        this.baubleUsing.clear();
        maid.getBaubleInventory()
            .setInventorySlotContents(0, new ItemStack(BAUBLE));
        return maid;
    }

    private void advance(EntityMaid maid, int count) {
        for (int tick = 0; tick < count; tick++) {
            maid.getRNG()
                .setSeed(0L);
            maid.onUpdate();
            ++this.ticks;
        }
    }

    private void passed(String name) {
        ++this.cases;
        System.out.println("MAID_MEAL_DISPATCH_CASE_PASS case=" + name);
    }

    private void check(boolean condition, String label) {
        ++this.checks;
        if (!condition) throw new AssertionError(label);
    }

    @Override
    public void close() {
        if (this.closed) return;
        this.closed = true;
        if (active == this) active = null;
        MinecraftForge.EVENT_BUS.unregister(this);
        if (this.started) {
            GeneralConfig.maidWorkMealsBlockList = this.oldWorkBlacklist;
            GeneralConfig.maidHealMealsBlockList = this.oldHealBlacklist;
            GeneralConfig.maidHomeMealsBlockList = this.oldHomeBlacklist;
            GeneralConfig.maidWorkMealsBlockListRegex = this.oldWorkRegex;
            GeneralConfig.maidHealMealsBlockListRegex = this.oldHealRegex;
            GeneralConfig.maidHomeMealsBlockListRegex = this.oldHomeRegex;
        }
        this.observed = null;
        if (this.world != null) for (Entity entity : this.fixtures) {
            this.world.removeEntity(entity);
            entity.setDead();
        }
    }
}
