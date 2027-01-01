package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAfterEatEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.IMaidMeal;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. AUD121/122: real breath selection and HOME borrowing with controlled inputs. */
public final class DedicatedMealFollowupChecks implements AutoCloseable {

    private static final int DURATION = 4;
    private static final ItemFood ZERO = new ShortFood().setPotionEffect(Potion.waterBreathing.id, 60, 0, 0.0F);
    private static final ItemFood CERTAIN = new ShortFood().setPotionEffect(Potion.waterBreathing.id, 60, 0, 1.0F);
    private static final ItemFood NON_WATER = new ShortFood().setPotionEffect(Potion.fireResistance.id, 60, 0, 1.0F);
    private static final ItemFood HOME_A = new ShortFood();
    private static final ItemFood HOME_B = new ShortFood();
    private static DedicatedMealFollowupChecks active;
    private static boolean registered;

    private final List<Entity> fixtures = new ArrayList<>();
    private WorldServer world;
    private EntityMaid observed;
    private Set<String> oldHomeBlacklist;
    private List<Pattern> oldHomeRegex;
    private ItemStack eaten;
    private int eatEvents;
    private int addonEatCalls;
    private int ruleChecks;
    private int cases;
    private int checks;
    private int ticks;
    private boolean overlap;
    private boolean started;
    private boolean closed;

    public static void register() {
        if (registered) return;
        registered = true;
        GameRegistry.registerItem(ZERO, "meal_followup_zero");
        GameRegistry.registerItem(CERTAIN, "meal_followup_certain");
        GameRegistry.registerItem(NON_WATER, "meal_followup_non_water");
        GameRegistry.registerItem(HOME_A, "meal_followup_home_a");
        GameRegistry.registerItem(HOME_B, "meal_followup_home_b");
        MaidMealManager.register(MaidMealType.HOME_MEAL, new IMaidMeal() {

            @Override
            public boolean canMaidEat(EntityMaid maid, ItemStack stack, int hand) {
                if (active == null || active.observed != maid) return false;
                ++active.ruleChecks;
                return active.overlap && stack != null && stack.stackSize > 0 && stack.getItem() == HOME_A;
            }

            @Override
            public void onMaidEat(EntityMaid maid, ItemStack stack, int hand) {
                if (active == null || active.observed != maid) return;
                ++active.addonEatCalls;
                throw new AssertionError("default HOME rule remains first after weighted selection");
            }
        });
    }

    public int completedCases() {
        return this.cases;
    }

    public void run(WorldServer world, String mode) {
        check(!this.started && active == null, "followup helper starts once without another active instance");
        this.started = true;
        this.world = world;
        check(
            List.of("breath-negative", "home-negative", "breath", "home", "all")
                .contains(mode),
            "known followup mode");
        this.oldHomeBlacklist = GeneralConfig.maidHomeMealsBlockList;
        this.oldHomeRegex = GeneralConfig.maidHomeMealsBlockListRegex;
        GeneralConfig.maidHomeMealsBlockList = Set.of();
        GeneralConfig.maidHomeMealsBlockListRegex = List.of();
        active = this;
        MinecraftForge.EVENT_BUS.register(this);
        if (mode.equals("breath-negative") || mode.equals("breath") || mode.equals("all"))
            breath(ZERO, false, "breath-zero");
        if (mode.equals("breath") || mode.equals("all")) {
            breath(CERTAIN, true, "breath-certain");
            nonWater();
        }
        if (mode.equals("home-negative") || mode.equals("home") || mode.equals("all")) home(true);
        if (mode.equals("home") || mode.equals("all")) home(false);
        int expected = mode.equals("all") ? 5 : mode.equals("breath") ? 3 : mode.equals("home") ? 2 : 1;
        check(this.cases == expected, "exact selected followup case count");
        System.out.println(
            "MAID_MEAL_FOLLOWUP_PASS mode=" + mode
                + " cases="
                + this.cases
                + " checks="
                + this.checks
                + " manualEntityTicks="
                + this.ticks
                + " productionBreathGoal="
                + !mode.startsWith("home")
                + " productionHomeBorrow="
                + !mode.startsWith("breath")
                + " schedulerDriven=false actualSocket=false");
    }

    private void breath(ItemFood food, boolean expectEffect, String name) {
        EntityMaid maid = maid(true);
        ItemStack held = new ItemStack(food, 2);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, held);
        maid.setSitting(true); // Prohibits surfacing, while the production breath task may still eat.
        maid.setAir(99);
        check(
            maid.isInsideOfMaterial(net.minecraft.block.material.Material.water),
            "breath probe is actually submerged");
        check(!maid.isPotionActive(Potion.waterBreathing.id), "breath probe begins without a water-breathing effect");
        EntityAIMaidBreath goal = new EntityAIMaidBreath(maid);
        boolean eligible = goal.shouldExecute();
        check(
            eligible,
            food == ZERO ? "AUD121 zero-probability registered water-breathing food is selected"
                : "certain water-breathing food remains selectable");
        goal.startExecuting();
        check(
            maid.isUsingItem(held) && held.stackSize == 2 && this.eatEvents == 0,
            "real breath goal starts without early consumption");
        check(!maid.isPotionActive(Potion.waterBreathing.id), "food selection alone does not grant a potion effect");
        advance(maid);
        check(
            !maid.isUsingItem() && held.stackSize == 1 && maid.getItemInHand(MaidInventory.MAIN_HAND) == held,
            "breath completion consumes exactly one original main-hand item");
        check(this.eatEvents == 1 && this.eaten == held, "breath completion emits one actual remainder event");
        check(
            maid.isPotionActive(Potion.waterBreathing.id) == expectEffect,
            "actual effect application still obeys the configured chance");
        goal.resetTask();
        passed(name);
    }

    private void nonWater() {
        EntityMaid maid = maid(true);
        ItemStack held = new ItemStack(NON_WATER, 2);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, held);
        maid.setSitting(true);
        maid.setAir(99);
        check(
            maid.isInsideOfMaterial(net.minecraft.block.material.Material.water),
            "non-water probe is actually submerged");
        check(
            !new EntityAIMaidBreath(maid).shouldExecute(),
            "non-water effect type stays ineligible when surfacing is prohibited");
        check(
            !maid.isUsingItem() && held.stackSize == 2 && this.eatEvents == 0,
            "rejected non-water food remains untouched");
        passed("breath-nonwater");
    }

    private void home(boolean weighted) {
        EntityMaid maid = maid(false);
        this.overlap = weighted;
        ItemStack main = new ItemStack(Items.stick, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, main);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.diamond, 2));
        EntitySit seat = new EntitySit(
            this.world,
            maid.posX,
            maid.posY,
            maid.posZ,
            EntitySit.HOME_MEAL,
            (int) maid.posX,
            (int) maid.posY - 1,
            (int) maid.posZ);
        check(this.world.spawnEntityInWorld(seat), "HOME seat enters actual world");
        this.fixtures.add(seat);
        maid.mountEntity(seat);
        InventoryBasic table = new InventoryBasic("meal followup source", false, 3);
        table.setInventorySlotContents(0, new ItemStack(HOME_A, 2));
        table.setInventorySlotContents(1, new ItemStack(HOME_B, 2));
        check(table.getStackInSlot(2) == null, "empty HOME slot is present");
        List<Integer> baselineCandidates = candidateSlots(table, 0, MaidInventory.OFF_HAND, false);
        List<Integer> weightedCandidates = candidateSlots(table, 0, MaidInventory.OFF_HAND, true);
        List<Integer> withoutProbeRule = new ArrayList<>(weightedCandidates);
        int probeCandidate = withoutProbeRule.lastIndexOf(0);
        check(probeCandidate >= 0, "default HOME rule accepts both distinct food slots before extension weighting");
        if (probeCandidate >= 0) withoutProbeRule.remove(probeCandidate);
        check(
            withoutProbeRule.equals(baselineCandidates),
            "test extension adds exactly one duplicate candidate for HOME_A");
        List<Integer> expectedCandidates = weighted ? weightedCandidates : baselineCandidates;
        check(!expectedCandidates.isEmpty(), "registered HOME rules produce expected source candidates");
        long selectionSeed = weighted
            ? findMultiplicitySeed(maid, weightedCandidates, new ArrayList<>(new LinkedHashSet<>(weightedCandidates)))
            : 0L;
        this.overlap = weighted;
        this.ruleChecks = 0;
        maid.getRNG()
            .setSeed(selectionSeed);
        int expectedSlot = expectedCandidates.get(
            maid.getRNG()
                .nextInt(expectedCandidates.size()));
        maid.getRNG()
            .setSeed(selectionSeed); // Replay the same entity RNG at the production candidate draw.
        MaidHomeMeal borrowing = new MaidHomeMeal(maid);
        check(borrowing.start(table, 0), "real HOME borrowing starts native use");
        ItemStack portion = maid.getItemInHand(MaidInventory.OFF_HAND);
        ItemFood expected = expectedSlot == 0 ? HOME_A : HOME_B;
        check(
            portion != null && portion.getItem() == expected,
            (weighted ? "AUD122 HOME preserves one candidate per matching rule"
                : "nonoverlapping HOME candidates remain uniform by slot") + " seed="
                + selectionSeed
                + " expectedSlot="
                + expectedSlot
                + " actual="
                + describe(portion));
        check(
            this.ruleChecks == 2 && this.addonEatCalls == 0,
            "candidate scan checks both nonempty slots while default rule alone handles the selected portion");
        check(
            maid.isUsingItem(portion) && portion.stackSize == 1 && this.eatEvents == 0,
            "selected HOME slot supplies exactly one timed portion");
        check(
            table.getStackInSlot(0).stackSize == (expectedSlot == 0 ? 1 : 2)
                && table.getStackInSlot(1).stackSize == (expectedSlot == 1 ? 1 : 2),
            "only the selected source slot loses one item");
        check(
            maid.getHideInv()
                .getStackInSlot(0) != null
                && maid.getHideInv()
                    .getStackInSlot(0)
                    .getItem() == Items.diamond
                && maid.getHideInv()
                    .getStackInSlot(0).stackSize == 2,
            "real HOME borrowing retains the displaced offhand in hidden storage");
        advance(maid);
        check(
            !maid.isUsingItem() && portion.stackSize == 0 && this.eatEvents == 1 && this.eaten == portion,
            "selected HOME portion completes once with the original zero-count event payload");
        check(
            maid.getHeldItem() == main && maid.getItemInHand(MaidInventory.OFF_HAND) != null
                && maid.getItemInHand(MaidInventory.OFF_HAND)
                    .getItem() == Items.diamond
                && maid.getItemInHand(MaidInventory.OFF_HAND).stackSize == 2
                && maid.getHideInv()
                    .getStackInSlot(0) == null,
            "ordinary completion restores hidden offhand and preserves the main hand");
        check(
            table.getStackInSlot(0).stackSize + table.getStackInSlot(1).stackSize == 3 && this.addonEatCalls == 0,
            "one source item is consumed and extra matching rules never receive duplicate eat callbacks");
        borrowing.reset();
        passed(weighted ? "home-weight" : "home-uniform");
    }

    private List<Integer> candidateSlots(InventoryBasic inventory, int start, int hand, boolean includeProbeRule) {
        boolean previousOverlap = this.overlap;
        this.overlap = includeProbeRule;
        try {
            List<Integer> candidates = new ArrayList<>();
            List<IMaidMeal> rules = MaidMealManager.getMaidMeals(MaidMealType.HOME_MEAL);
            for (int slot = start; slot < inventory.getSizeInventory(); slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (stack == null || stack.stackSize <= 0) continue;
                for (IMaidMeal rule : rules) {
                    if (rule.canMaidEat(this.observed, stack, hand)) candidates.add(slot);
                }
            }
            return candidates;
        } finally {
            this.overlap = previousOverlap;
        }
    }

    private long findMultiplicitySeed(EntityMaid maid, List<Integer> weighted, List<Integer> unique) {
        for (long seed = 0; seed < 10000; seed++) {
            maid.getRNG()
                .setSeed(seed);
            int weightedSlot = weighted.get(
                maid.getRNG()
                    .nextInt(weighted.size()));
            maid.getRNG()
                .setSeed(seed);
            int uniqueSlot = unique.get(
                maid.getRNG()
                    .nextInt(unique.size()));
            if (weightedSlot == 0 && uniqueSlot == 1) {
                check(true, "actual entity RNG distinguishes weighted and uniform HOME candidates");
                return seed;
            }
        }
        check(false, "actual entity RNG exposes a seed distinguishing weighted and uniform candidates");
        return 0L;
    }

    private static String describe(ItemStack stack) {
        if (stack == null) return "null";
        if (stack.getItem() == HOME_A) return "HOME_A";
        if (stack.getItem() == HOME_B) return "HOME_B";
        return stack.getItem()
            .toString();
    }

    private EntityMaid maid(boolean water) {
        int x = 1600 + this.cases * 8;
        int z = 832;
        this.world.theChunkProviderServer.loadChunk(x >> 4, z >> 4);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            this.world.setBlock(x + dx, 99, z + dz, Blocks.stone, 0, 2);
            for (int y = 100; y <= 102; y++)
                this.world.setBlock(x + dx, y, z + dz, water ? Blocks.water : Blocks.air, 0, 2);
        }
        EntityMaid maid = new EntityMaid(this.world);
        maid.setNoAi(true);
        maid.setPickupEnabled(false);
        maid.setMaidBackpackId("small_backpack");
        maid.setPosition(x + 0.5D, 100, z + 0.5D);
        maid.setHealth(maid.getMaxHealth());
        check(this.world.spawnEntityInWorld(maid), "fixture maid enters actual WorldServer");
        this.fixtures.add(maid);
        this.observed = maid;
        this.eaten = null;
        this.eatEvents = this.addonEatCalls = this.ruleChecks = 0;
        this.overlap = false;
        return maid;
    }

    private void advance(EntityMaid maid) {
        for (int tick = 0; tick < DURATION; tick++) {
            maid.getRNG()
                .setSeed(0L);
            maid.onUpdate();
            ++this.ticks;
            check(tick == DURATION - 1 || this.eatEvents == 0, "consumption waits for the real item duration");
        }
    }

    @SubscribeEvent
    public void afterEat(MaidAfterEatEvent event) {
        if (event.getMaid() != this.observed) return;
        ++this.eatEvents;
        this.eaten = event.getFoodAfterEat();
    }

    private void passed(String name) {
        ++this.cases;
        System.out.println("MAID_MEAL_FOLLOWUP_CASE_PASS case=" + name);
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
        if (this.oldHomeBlacklist != null) GeneralConfig.maidHomeMealsBlockList = this.oldHomeBlacklist;
        if (this.oldHomeRegex != null) GeneralConfig.maidHomeMealsBlockListRegex = this.oldHomeRegex;
        for (Entity entity : this.fixtures) {
            if (entity instanceof EntityMaid maid) {
                maid.stopUsingItem();
                maid.mountEntity(null);
            }
            this.world.removeEntity(entity);
            entity.setDead();
        }
    }

    private static final class ShortFood extends ItemFood {

        private ShortFood() {
            super(2, 0.0F, false);
        }

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return DURATION;
        }
    }
}
