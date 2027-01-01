package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAfterEatEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidFoodRules;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. Production item-use completion and home borrowing; manually advances real entity updates. */
public final class DedicatedMealRemainderChecks {

    private static final ItemFood WATER_FOOD = new ItemFood(6, 0.6F, false)
        .setPotionEffect(Potion.waterBreathing.id, 60, 0, 1.0F);
    private static final ItemFood CONTAINER_FOOD = new ItemFood(6, 0.6F, false)
        .setPotionEffect(Potion.waterBreathing.id, 60, 0, 1.0F);
    private static final MaidMealType[] TYPES = { MaidMealType.WORK_MEAL, MaidMealType.HEAL_MEAL,
        MaidMealType.HOME_MEAL };

    private final List<Entity> fixtures = new ArrayList<>();
    private WorldServer world;
    private Probe active;
    private int cases;
    private int checks;
    private int manualTicks;
    private String mode;
    private boolean started;

    public static void registerItems() {
        if (Boolean.getBoolean("tlm.mealRemainder.rules")) {
            MaidFoodRules.register((ItemFood) Items.bread, (maid, portion) -> {
                require(
                    portion.stackSize == 1 && "original".equals(
                        portion.getTagCompound()
                            .getString("meal_payload")),
                    "effect receives isolated tagged portion");
                portion.getTagCompound()
                    .setString("meal_payload", "changed");
                portion.stackSize = 0;
            });
        }
        CONTAINER_FOOD.setContainerItem(Items.glass_bottle);
        GameRegistry.registerItem(WATER_FOOD, "meal_event_water_food");
        GameRegistry.registerItem(CONTAINER_FOOD, "meal_event_container_food");
    }

    public int getCompletedCases() {
        return this.cases;
    }

    public void run(WorldServer world, String mode) {
        require("remainder".equals(mode) || "home-health".equals(mode) || "all".equals(mode), "known meal mode");
        require(!this.started, "meal checks run once");
        this.started = true;
        this.mode = mode;
        this.world = world;
        MinecraftForge.EVENT_BUS.register(this);
        try {
            if (!"home-health".equals(mode)) remainderCases();
            if (!"remainder".equals(mode)) homeHealthCases();
            System.out.println(
                "MAID_MEAL_REMAINDER_PASS mode=" + mode
                    + " cases="
                    + this.cases
                    + " checks="
                    + this.checks
                    + " manualEntityTicks="
                    + this.manualTicks
                    + " originalRemainder="
                    + !"home-health".equals(mode)
                    + " homeNutritionHealingAbsent="
                    + !"remainder".equals(mode)
                    + " nativeItemUse=true borrowedHomeMeal=true actualSocket=false");
        } finally {
            close();
        }
    }

    public void close() {
        this.active = null;
        MinecraftForge.EVENT_BUS.unregister(this);
        if (this.world == null) return;
        for (Entity entity : this.fixtures) {
            this.world.removeEntity(entity);
            entity.setDead();
        }
        this.fixtures.clear();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void ate(MaidAfterEatEvent event) {
        Probe probe = this.active;
        if (probe == null || event.getMaid() != probe.maid) return;
        probe.events++;
        check(probe.events == 1, probe.label + ": one completion event");
        ItemStack food = event.getFoodAfterEat();
        if (probe.inspectPayload) {
            check(food == probe.food, probe.label + ": event uses original hand stack");
            check(food.stackSize == probe.remaining, probe.label + ": event sees post-consumption remainder");
            check(probe.maid.getItemInHand(probe.hand) == food, probe.label + ": event still sees used hand reference");
            check(!event.isCancelable(), probe.label + ": completion event is not cancellable");
            check(
                food.hasTagCompound() && "original".equals(
                    food.getTagCompound()
                        .getString("meal_payload")),
                probe.label + ": original food metadata remains visible even when empty");
            if (food.getItem() == WATER_FOOD || food.getItem() == CONTAINER_FOOD) {
                check(probe.maid.isPotionActive(Potion.waterBreathing), probe.label + ": food effects precede event");
            }
            if (Boolean.getBoolean("tlm.mealRemainder.rules")) {
                if (food.getItem() == Items.bread) {
                    check(
                        probe.maid.isPotionActive(Potion.moveSpeed)
                            && probe.maid.getActivePotionEffect(Potion.moveSpeed)
                                .getAmplifier() == 1
                            && probe.maid.isPotionActive(Potion.fireResistance),
                        "multiple effects before event");
                    check(
                        !probe.maid.isPotionActive(Potion.poison) && !probe.maid.isPotionActive(Potion.moveSlowdown),
                        "invalid, zero chance, wrong metadata and cleared effects absent");
                }
                if (food.getItem() == CONTAINER_FOOD) {
                    check(probe.maid.isPotionActive(Potion.moveSpeed), "extra and native effects coexist");
                }
            }
            if (probe.mutation == 1) {
                food.stackSize += 2;
                food.getTagCompound()
                    .setBoolean("listener_changed", true);
            } else if (probe.mutation == 2) {
                probe.maid.getMaidInventory()
                    .setInventorySlotContents(probe.hand, probe.replacement);
            }
        }
    }

    private void remainderCases() {
        for (Item item : new Item[] { Items.bread, CONTAINER_FOOD }) {
            for (MaidMealType type : TYPES) for (int hand = 0; hand < 2; hand++) {
                for (int amount : new int[] { 3, 1 }) direct(item, type, hand, amount, 0, false);
            }
        }
        for (MaidMealType type : TYPES) for (int hand = 0; hand < 2; hand++) {
            for (int amount : new int[] { 3, 1 }) direct(Items.bread, type, hand, amount, 1, false);
            direct(Items.bread, type, hand, 1, 2, false);
            for (int mutation = 0; mutation < 3; mutation++) {
                direct(Items.mushroom_stew, type, hand, 1, mutation, true);
            }
            interrupted(type, hand);
        }
        for (int hand = 0; hand < 2; hand++) for (int amount : new int[] { 3, 1 }) breathing(hand, amount);
        for (boolean occupied : new boolean[] { false, true }) borrowed(CONTAINER_FOOD, occupied, true, false);
    }

    private void direct(Item item, MaidMealType type, int hand, int amount, int mutation, boolean soup) {
        EntityMaid maid = maid();
        ItemStack food = tagged(item, amount);
        ItemStack other = tagged(Items.stick, 7);
        maid.getMaidInventory()
            .setInventorySlotContents(hand, food);
        maid.getMaidInventory()
            .setInventorySlotContents(1 - hand, other);
        String label = "remainder/" + type
            + "/"
            + hand
            + "/"
            + amount
            + "/"
            + item.getUnlocalizedName()
            + "/mutation="
            + mutation;
        this.active = new Probe(maid, food, hand, amount - 1, mutation, true, label);
        maid.startMeal(hand, type);
        check(maid.isUsingItem(food), label + ": production meal starts with exact hand stack");
        float beforeCompletion = maid.getHealth();
        finish(this.active);
        if (soup && Boolean.getBoolean("tlm.mealRemainder.rules")) {
            check(
                maid.getHealth() == Math.min(maid.getMaxHealth(), beforeCompletion + 4.0F),
                label + ": instant healing applied exactly once");
        }
        ItemStack current = maid.getItemInHand(hand);
        ItemStack completed = hand == MaidInventory.MAIN_HAND ? current
            : firstStorage(maid.getMaidInventory(), mutation == 2 ? Items.stick : item);
        if (soup) {
            check(current == null, label + ": soup completion discards original or replaced food hand");
            check(count(maid.getMaidInventory(), Items.bowl) == 1, label + ": soup returns exactly one bowl");
            check(
                count(maid.getMaidInventory(), Items.mushroom_stew) == 0,
                label + ": soup native return overrides revived source count");
        } else if (mutation == 2) {
            check(
                hand == MaidInventory.MAIN_HAND ? completed == this.active.replacement
                    : sameNullable(completed, this.active.replacement),
                label + ": same-result completion preserves replacement through hand cleanup");
        } else {
            int remaining = amount - 1 + (mutation == 1 ? 2 : 0);
            check(
                remaining == 0 ? completed == null
                    : completed != null && completed.stackSize == remaining
                        && sameNullable(completed, food)
                        && (hand == MaidInventory.OFF_HAND || completed == food),
                label + ": event remainder survives normal hand cleanup");
            if (mutation == 1) check(
                completed.getTagCompound()
                    .getBoolean("listener_changed"),
                label + ": event NBT mutation survives normal hand cleanup");
        }
        check(
            maid.getItemInHand(MaidInventory.OFF_HAND) == null,
            label + ": every normal completion clears the unremembered offhand");
        check(
            hand == MaidInventory.MAIN_HAND ? countStorage(maid.getMaidInventory(), Items.stick) == 7
                : maid.getItemInHand(MaidInventory.MAIN_HAND) == other && other.stackSize == 7,
            label + ": unrelated hand item is conserved by the final hand cleanup");
        check(
            maid.getHideInv()
                .getStackInSlot(0) == null,
            label + ": direct completion leaves no hidden item");
        if (item == CONTAINER_FOOD) {
            check(
                count(maid.getMaidInventory(), Items.glass_bottle) == 1,
                label + ": one container is preserved by existing 1.7 completion adapter");
        }
        finishCase(maid);
    }

    private void interrupted(MaidMealType type, int hand) {
        EntityMaid maid = maid();
        ItemStack food = tagged(CONTAINER_FOOD, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(hand, food);
        String label = "interrupted/" + type + "/" + hand;
        this.active = new Probe(maid, food, hand, 2, 0, true, label);
        maid.startMeal(hand, type);
        check(maid.isUsingItem(food), label + ": starts actual timed use");
        for (int tick = 1; tick < food.getMaxItemUseDuration(); tick++) update(maid);
        check(this.active.events == 0 && food.stackSize == 3, label + ": no premature consumption or event");
        maid.stopUsingItem();
        update(maid);
        check(
            this.active.events == 0 && maid.getItemInHand(hand) == food && food.stackSize == 3,
            label + ": interruption preserves source and emits no event");
        check(
            count(maid.getMaidInventory(), Items.glass_bottle) == 0,
            label + ": interruption returns no unearned container");
        check(!maid.isPotionActive(Potion.waterBreathing), label + ": interruption applies no food effect");
        check(!maid.isPotionActive(Potion.moveSpeed), label + ": interruption applies no configured effect");
        finishCase(maid);
    }

    private void breathing(int hand, int amount) {
        EntityMaid maid = maid();
        ItemStack food = tagged(CONTAINER_FOOD, amount);
        maid.getMaidInventory()
            .setInventorySlotContents(hand, food);
        String label = "breathing/" + hand + "/" + amount;
        this.active = new Probe(maid, food, hand, amount - 1, 0, true, label);
        maid.startBreathingItem(hand);
        check(maid.isUsingItem(food), label + ": production breathing item use starts");
        finish(this.active);
        ItemStack completed = hand == MaidInventory.MAIN_HAND ? maid.getItemInHand(hand)
            : firstStorage(maid.getMaidInventory(), CONTAINER_FOOD);
        check(
            amount == 1 ? completed == null
                : completed != null && completed.stackSize == amount - 1
                    && sameNullable(completed, food)
                    && (hand == MaidInventory.OFF_HAND || completed == food),
            label + ": breathing food remainder survives normal hand cleanup");
        check(
            maid.getItemInHand(MaidInventory.OFF_HAND) == null,
            label + ": breathing completion clears unremembered offhand");
        check(maid.isPotionActive(Potion.waterBreathing), label + ": breathing food applies potion effect");
        check(
            count(maid.getMaidInventory(), Items.glass_bottle) == 1,
            label + ": breathing food returns one container");
        finishCase(maid);
    }

    private void homeHealthCases() {
        // These do not inspect payload, so the health defect has an independent old-production baseline.
        for (Item item : new Item[] { Items.bread, Items.cooked_beef, WATER_FOOD }) {
            for (boolean occupied : new boolean[] { false, true }) borrowed(item, occupied, false, true);
        }
        for (MaidMealType type : new MaidMealType[] { MaidMealType.WORK_MEAL, MaidMealType.HEAL_MEAL }) {
            EntityMaid maid = maid();
            ItemStack food = tagged(Items.bread, 3);
            maid.getMaidInventory()
                .setInventorySlotContents(0, food);
            float before = maid.getHealth();
            this.active = new Probe(maid, food, 0, 2, 0, false, "health-control/" + type);
            maid.startMeal(0, type);
            float started = maid.getHealth();
            check(
                type == MaidMealType.HEAL_MEAL ? started > before : started == before,
                this.active.label + ": only heal meal applies startup nutrition healing");
            finish(this.active);
            check(maid.getHealth() == started, this.active.label + ": completion adds no second nutrition heal");
            finishCase(maid);
        }
    }

    private void borrowed(Item item, boolean occupied, boolean inspectPayload, boolean inspectHealth) {
        EntityMaid maid = maid();
        ItemStack sword = occupied ? tagged(Items.iron_sword, 1) : null;
        ItemStack original = occupied ? tagged(Items.stick, 3) : null;
        maid.getMaidInventory()
            .setInventorySlotContents(0, sword);
        maid.getMaidInventory()
            .setInventorySlotContents(1, original);
        InventoryBasic source = new InventoryBasic("meal-event-source", false, 1);
        source.setInventorySlotContents(0, tagged(item, 3));
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        float health = maid.getHealth();
        check(meal.start(source, 0), "borrowed home meal starts via actual production borrowing helper");
        int hand = maid.getUsedItemHand();
        ItemStack borrowed = maid.getItemInHand(hand);
        String label = (inspectHealth ? "home-health/" : "borrowed-remainder/") + item.getUnlocalizedName()
            + "/"
            + (occupied ? "offhand" : "main");
        this.active = new Probe(maid, borrowed, hand, 0, 0, inspectPayload, label);
        check(
            borrowed != null && borrowed.stackSize == 1 && count(source, item) == 2,
            label + ": exactly one source portion is held");
        check(maid.getHealth() == health, label + ": home meal does not heal on start");
        finish(this.active);
        if (inspectHealth) {
            check(maid.getHealth() == health, label + ": home meal does not add nutrition healing");
            if (item == WATER_FOOD)
                check(maid.isPotionActive(Potion.waterBreathing), label + ": food potion effects remain available");
        }
        meal.reset();
        check(count(source, item) == 2, label + ": source consumes exactly one portion");
        check(
            sameNullable(maid.getItemInHand(0), sword) && sameNullable(maid.getItemInHand(1), original),
            label + ": borrowed meal restores original hands");
        check(
            maid.getHideInv()
                .getStackInSlot(0) == null,
            label + ": normal borrowed completion empties hidden memory");
        if (item == CONTAINER_FOOD) check(
            count(maid.getMaidInventory(), Items.glass_bottle) == 1,
            label + ": borrowed last portion preserves its one return container");
        finishCase(maid);
    }

    private void finish(Probe probe) {
        int duration = probe.food.getMaxItemUseDuration();
        for (int tick = 1; tick < duration; tick++) {
            update(probe.maid);
            check(probe.events == 0, probe.label + ": event waits full use duration tick=" + tick);
        }
        update(probe.maid);
        check(!probe.maid.isUsingItem() && probe.events == 1, probe.label + ": timed completion occurs once");
    }

    private void update(EntityMaid maid) {
        // The dry, stationary fixture has no earlier random draw in Entity/EntityLivingBase baseTick.
        // Reset the first draw above the unrelated 0.0025 randomRestoreHealth threshold on each manual tick.
        maid.getRNG()
            .setSeed(0L);
        maid.onUpdate();
        this.manualTicks++;
    }

    private EntityMaid maid() {
        int x = 720 + this.cases * 4;
        int z = 720;
        this.world.theChunkProviderServer.loadChunk(x >> 4, z >> 4);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            this.world.setBlock(x + dx, 79, z + dz, Blocks.stone, 0, 2);
            this.world.setBlockToAir(x + dx, 80, z + dz);
            this.world.setBlockToAir(x + dx, 81, z + dz);
        }
        EntityMaid maid = new EntityMaid(this.world);
        maid.setPosition(x + 0.5D, 80, z + 0.5D);
        maid.setNoAi(true);
        maid.setPickupEnabled(false);
        maid.getRNG()
            .setSeed(0L);
        maid.setMaidBackpackId("small_backpack");
        maid.setHealth(maid.getMaxHealth() - 10.0F);
        check(this.world.spawnEntityInWorld(maid), "fixture maid joins actual world");
        this.fixtures.add(maid);
        return maid;
    }

    private void finishCase(EntityMaid maid) {
        System.out.println(
            "MAID_MEAL_REMAINDER_CASE_PASS mode=" + this.mode
                + " case="
                + (this.cases + 1)
                + " label="
                + this.active.label);
        this.active = null;
        this.world.removeEntity(maid);
        maid.setDead();
        this.cases++;
    }

    private static ItemStack tagged(Item item, int amount) {
        ItemStack stack = new ItemStack(item, amount);
        NBTTagCompound data = new NBTTagCompound();
        data.setString("meal_payload", "original");
        stack.setTagCompound(data);
        return stack;
    }

    private static int count(IInventory inventory, Item item) {
        int result = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) result += stack.stackSize;
        }
        return result;
    }

    private static ItemStack firstStorage(IInventory inventory, Item item) {
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item && stack.stackSize > 0) return stack;
        }
        return null;
    }

    private static int countStorage(IInventory inventory, Item item) {
        int result = 0;
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) result += stack.stackSize;
        }
        return result;
    }

    private static boolean sameNullable(ItemStack current, ItemStack original) {
        return original == null ? current == null : ItemStack.areItemStacksEqual(current, original);
    }

    private void check(boolean condition, String label) {
        require(condition, label);
        this.checks++;
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }

    private static final class Probe {

        private final EntityMaid maid;
        private final ItemStack food;
        private final int hand;
        private final int remaining;
        private final int mutation;
        private final boolean inspectPayload;
        private final String label;
        private final ItemStack replacement = tagged(Items.stick, 11);
        private int events;

        private Probe(EntityMaid maid, ItemStack food, int hand, int remaining, int mutation, boolean inspectPayload,
            String label) {
            this.maid = maid;
            this.food = food;
            this.hand = hand;
            this.remaining = remaining;
            this.mutation = mutation;
            this.inspectPayload = inspectPayload;
            this.label = label;
        }
    }
}
