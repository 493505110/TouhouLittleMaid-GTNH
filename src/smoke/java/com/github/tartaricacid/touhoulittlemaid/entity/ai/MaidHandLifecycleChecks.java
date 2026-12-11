package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAfterEatEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidDeathEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidEquipEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTombstoneEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. Real production updates and borrowing helpers; no copied hand-movement implementation. */
public final class MaidHandLifecycleChecks {

    private static final int DURATION = 8;
    private static final String TOKEN = "hand_lifecycle_token";
    private static final ItemFood FOOD = new ItemFood(6, 0.6F, false) {

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return DURATION;
        }
    };
    private static final ItemFood WATER_FOOD = new ItemFood(6, 0.6F, false) {

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return DURATION;
        }
    }.setPotionEffect(Potion.waterBreathing.id, 60, 0, 1.0F);
    private static final ItemFood LONG_FOOD = new ItemFood(1, 0.0F, false) {

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return 240;
        }
    };
    private static final String[] MODES = { "normal", "cancel", "nbt", "death", "rejected", "reentrant", "all",
        "protected-all", "aud113-long-heal", "aud114-equal-stack", "aud115-noai", "aud111-direct", "aud111-borrow",
        "aud111-home", "rejected-indexed", "rejected-read", "rejected-read-legacy", "rejected-read-death" };

    private final List<Entity> fixtures = new ArrayList<>();
    private final List<EntityItem> drops = new ArrayList<>();
    private WorldServer world;
    private Probe active;
    private EntityTombstone grave;
    private boolean rejectDrops;
    private boolean cancelDeath;
    private boolean indexBeforeReject;
    private boolean indexingDrop;
    private boolean reenterOnDrop;
    private int reloadOnDrop;
    private int reloadDropReads;
    private boolean killOnEquip;
    private int reentries;
    private int rejectedJoins;
    private int graveEvents;
    private int cases;
    private int checks;
    private int manualTicks;
    private String token;
    private String mode;

    public static void registerItems() {
        GameRegistry.registerItem(FOOD, "hand_lifecycle_food");
        GameRegistry.registerItem(WATER_FOOD, "hand_lifecycle_water_food");
        GameRegistry.registerItem(LONG_FOOD, "hand_lifecycle_long_food");
    }

    public int getCompletedCases() {
        return cases;
    }

    public void run(WorldServer world, String mode) {
        boolean known = false;
        for (String allowed : MODES) known |= allowed.equals(mode);
        require(known, "known lifecycle mode");
        this.world = world;
        this.mode = mode;
        MinecraftForge.EVENT_BUS.register(this);
        try {
            if (selected(mode, "normal")) normalCases();
            if (selected(mode, "cancel")) cancelCases();
            if (selected(mode, "nbt")) nbtCases();
            if (selected(mode, "death")) deathCases();
            if (selected(mode, "rejected")) rejectedCases();
            if (selected(mode, "reentrant")) reentrantCases();
            if ("aud113-long-heal".equals(mode)) longHealCases();
            if ("aud114-equal-stack".equals(mode)) equalStackCases();
            if ("aud115-noai".equals(mode)) noAiAlignedCases();
            if ("aud111-direct".equals(mode)) direct(MaidMealType.WORK_MEAL, 1, 3, 0);
            if ("aud111-borrow".equals(mode)) borrow(0, 2);
            if ("aud111-home".equals(mode)) home(2);
            if ("rejected-indexed".equals(mode)) indexedThenRejected();
            if ("rejected-read".equals(mode)) reloadDuringDrop(1);
            if ("rejected-read-legacy".equals(mode)) reloadDuringDrop(2);
            if ("rejected-read-death".equals(mode)) reloadDuringDrop(3);
            int expected = switch (mode) {
                case "normal" -> 27;
                case "cancel" -> 9;
                case "nbt" -> 5;
                case "death" -> 5;
                case "rejected" -> 12;
                case "reentrant" -> 2;
                case "protected-all" -> 60;
                case "aud113-long-heal" -> 1;
                case "aud114-equal-stack" -> 4;
                case "aud115-noai" -> 2;
                case "aud111-direct", "aud111-borrow", "aud111-home", "rejected-indexed", "rejected-read", "rejected-read-legacy", "rejected-read-death" -> 1;
                default -> 58;
            };
            check(cases == expected, "exact designed lifecycle case count mode=" + mode);
            System.out.println(
                "MAID_HAND_LIFECYCLE_PASS mode=" + mode
                    + " cases="
                    + cases
                    + " expected="
                    + expected
                    + " checks="
                    + checks
                    + " manualEntityTicks="
                    + manualTicks
                    + " schedulerDriven=false actualSocket=false hiddenNbt=true productionBorrowHelpers=true");
        } finally {
            active = null;
            rejectDrops = false;
            cancelDeath = false;
            reloadOnDrop = 0;
            MinecraftForge.EVENT_BUS.unregister(this);
            for (Entity entity : fixtures) {
                world.removeEntity(entity);
                entity.setDead();
            }
        }
    }

    private static boolean selected(String mode, String group) {
        return "protected-all".equals(mode) || ("all".equals(mode) && !"reentrant".equals(group)) || group.equals(mode);
    }

    private void longHealCases() {
        EntityMaid maid = maid();
        maid.setTamed(true);
        ItemStack food = tagged(LONG_FOOD, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(1, food);
        EntityAIMaidHealSelf goal = new EntityAIMaidHealSelf(maid);
        maid.getRNG()
            .setSeed(0L);
        check(goal.shouldExecute(), "AUD113 directly constructed production goal first selects long self-heal food");
        goal.startExecuting();
        check(maid.isUsingItem(food), "AUD113 real use is active after first goal start");
        active = new Probe(maid, food, 1, "AUD113/long-heal");
        boolean heldGoal = goal.continueExecuting();
        goal.resetTask();
        int repeatedStarts = 0;
        for (int evaluation = 0; evaluation < 100; evaluation++) {
            update(maid);
            if (goal.shouldExecute()) {
                float before = maid.getHealth();
                int elapsed = maid.getTicksUsingItem();
                maid.getRNG()
                    .setSeed(0L);
                goal.startExecuting();
                repeatedStarts++;
                check(
                    maid.getHealth() > before && maid.getTicksUsingItem() == elapsed,
                    "AUD113 repeated start applies nutrition healing without restarting the existing timer");
                goal.resetTask();
            }
        }
        check(
            maid.getMaxHealth() - maid.getHealth() >= 2.0F && food.stackSize == 3 && active.events == 0,
            "AUD113 fixture remains eligible and unconsumed before later check");
        check(repeatedStarts > 0, "AUD113 HEAL rate check remains eligible during active long food");
        check(!heldGoal, "AUD113 single-start behavior does not hold an entire use period");
        maid.stopUsingItem();
        goal.resetTask();
        done(maid);
    }

    private void equalStackCases() {
        for (int change = 0; change < 4; change++) {
            EntityMaid maid = maid();
            ItemStack original = tagged(FOOD, 3);
            maid.getMaidInventory()
                .setInventorySlotContents(1, original);
            maid.startMeal(1, MaidMealType.WORK_MEAL);
            advance(maid, 2);
            ItemStack replacement = change == 3 ? tagged(Items.diamond, 3) : original.copy();
            if (change == 1) replacement.stackSize = 7;
            if (change == 2) replacement.getTagCompound()
                .setBoolean("changed_tag", true);
            maid.getMaidInventory()
                .setInventorySlotContents(1, replacement);
            active = new Probe(maid, replacement, 1, "AUD114/equal-stack/" + change);
            update(maid);
            if (change < 2) {
                check(
                    maid.isUsingItem(replacement) && maid.getTicksUsingItem() == 3,
                    "AUD114 equivalent replacement continues original item timer");
                completeRemaining(active, 3);
                check(
                    countOwned(maid, FOOD) == (change == 1 ? 6 : 2) && original.stackSize == 3,
                    active.label + ": only current equivalent stack is consumed and collected");
            } else {
                advance(maid, DURATION);
                check(
                    !maid.isUsingItem() && active.events == 0 && maid.getItemInHand(1) == replacement,
                    active.label + ": different item or tags stops without completion or collection");
            }
            done(maid);
        }
    }

    private void noAiAlignedCases() {
        for (boolean borrowed : new boolean[] { false, true }) {
            EntityMaid maid = maid();
            maid.setNoAi(false);
            if (borrowed) {
                prepareHands(maid, 2);
                maid.getMaidInventory()
                    .setInventorySlotContents(6, tagged(FOOD, 3));
                new MaidItemUse(maid).start(6, hand -> maid.startMeal(hand, MaidMealType.WORK_MEAL));
            } else {
                maid.getMaidInventory()
                    .setInventorySlotContents(1, tagged(FOOD, 3));
                maid.startMeal(1, MaidMealType.WORK_MEAL);
            }
            active = new Probe(maid, maid.getItemInHand(1), 1, "AUD115/noai/" + borrowed);
            // No native AI tick is run while enabled; changing only the real setter isolates its semantics.
            maid.setNoAi(true);
            check(maid.isNoAi() && maid.isUsingItem(active.food), "AUD115 NoAI setter preserves an existing use");
            complete(active);
            check(
                countOwned(maid, FOOD) == 2
                    && (borrowed ? matches(maid.getItemInHand(1), Items.stick, 5) : maid.getItemInHand(1) == null),
                active.label + ": ordinary item timer completes while AI remains disabled");
            done(maid);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void ate(MaidAfterEatEvent event) {
        Probe probe = active;
        if (probe == null || event.getMaid() != probe.maid) return;
        probe.events++;
        probe.eventUsing = probe.maid.isUsingItem();
        probe.eventHand = probe.maid.getUsedItemHand();
        check(event.getFoodAfterEat() == probe.food, probe.label + ": event receives original food reference");
        check(probe.food.stackSize == probe.initialCount - 1, probe.label + ": event sees actual remainder");
        if (probe.mutation == 1) {
            probe.food.stackSize += 2;
            probe.food.getTagCompound()
                .setBoolean("event_mutated", true);
        } else if (probe.mutation == 2) {
            probe.maid.getMaidInventory()
                .setInventorySlotContents(probe.hand, tagged(Items.stick, 11));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void joining(EntityJoinWorldEvent event) {
        if (event.world != world) return;
        if (event.entity instanceof EntityItem drop && hasToken(drop.getEntityItem())) {
            fixtures.add(drop);
            if (rejectDrops) {
                if (indexBeforeReject && !indexingDrop) {
                    indexingDrop = true;
                    try {
                        check(world.spawnEntityInWorld(drop), "earlier listener really indexes same rejected entity");
                    } finally {
                        indexingDrop = false;
                    }
                }
                if (indexingDrop) return;
                rejectedJoins++;
                event.setCanceled(true);
            } else {
                drops.add(drop);
            }
            if (reenterOnDrop && drop.getEntityItem()
                .getItem() == Items.stick) {
                reenterOnDrop = false;
                reentries++;
                // Reenter actual borrowing while the outer memory operation is inside a spawn callback.
                new MaidItemUse(active.maid).start(7, hand -> active.maid.startMeal(hand, MaidMealType.WORK_MEAL));
            }
            if (reloadOnDrop != 0 && drop.getEntityItem()
                .getItem() == Items.stick) {
                int operation = reloadOnDrop;
                reloadOnDrop = 0;
                EntityMaid maid = active.maid;
                NBTTagCompound snapshot = save(maid);
                if (operation == 2) snapshot.removeTag("MaidRejectedHandDrops");
                maid.readEntityFromNBT(snapshot);
                reloadDropReads++;
                if (operation == 3) {
                    maid.setHealth(0.0F);
                    maid.onDeath(DamageSource.outOfWorld);
                }
            }
        } else if (event.entity instanceof EntityTombstone tombstone && active != null
            && tombstone.getDistanceSqToEntity(active.maid) < 4.0D) {
                grave = tombstone;
                fixtures.add(tombstone);
            }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void tombstone(MaidTombstoneEvent event) {
        if (active == null || event.getMaid() != active.maid) return;
        graveEvents++;
        grave = event.getTombstone();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void death(MaidDeathEvent event) {
        if (cancelDeath && active != null && event.getMaid() == active.maid) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void equip(MaidEquipEvent event) {
        if (killOnEquip && active != null && event.getMaid() == active.maid) {
            killOnEquip = false;
            active.maid.setHealth(0.0F);
            active.maid.onDeath(DamageSource.outOfWorld);
        }
    }

    private void normalCases() {
        for (MaidMealType type : new MaidMealType[] { MaidMealType.WORK_MEAL, MaidMealType.HEAL_MEAL }) {
            for (int hand : new int[] { 1, 0 }) for (int count : new int[] { 3, 1 }) direct(type, hand, count, 0);
        }
        for (int hand = 0; hand < 2; hand++) directBreath(hand);
        for (int entry = 0; entry < 3; entry++) for (int layout = 0; layout < 3; layout++) borrow(entry, layout);
        for (int layout = 0; layout < 3; layout++) home(layout);
        homeCapacity(false);
        homeCapacity(true);
        direct(MaidMealType.WORK_MEAL, 1, 3, 1);
        direct(MaidMealType.WORK_MEAL, 1, 3, 2);
        fullBackpackDrop();
    }

    private void direct(MaidMealType type, int hand, int count, int mutation) {
        EntityMaid maid = maid();
        ItemStack food = tagged(FOOD, count);
        maid.getMaidInventory()
            .setInventorySlotContents(hand, food);
        maid.getMaidInventory()
            .setInventorySlotContents(1 - hand, tagged(Items.iron_sword, 1));
        active = new Probe(maid, food, hand, "direct/" + type + "/" + hand + "/" + count + "/" + mutation);
        active.mutation = mutation;
        maid.startMeal(hand, type);
        complete(active);
        // Keep this as the first baseline failure: AUD-109 fixes event identity but leaves offhand populated.
        check(maid.getItemInHand(1) == null, active.label + ": completed offhand is empty after hand-back");
        check(active.eventUsing && active.eventHand == hand, active.label + ": callback precedes native stop");
        check(
            countOwned(maid, FOOD) == (mutation == 2 ? 0 : count - 1 + (mutation == 1 ? 2 : 0)),
            active.label + ": exact final food remainder");
        if (hand == 0)
            check(countInStorage(maid, Items.iron_sword) == 1, active.label + ": unrelated offhand is also collected");
        else check(count(maid.getMaidInventory(), Items.iron_sword) == 1, active.label + ": mainhand tool retained");
        if (mutation == 1) check(
            findOwned(maid, FOOD).getTagCompound()
                .getBoolean("event_mutated"),
            active.label + ": event NBT survives collection");
        if (mutation == 2) check(
            countInStorage(maid, Items.stick) == 11,
            active.label + ": callback replacement is collected from current offhand");
        done(maid);
    }

    private void overflowDeath() {
        EntityMaid maid = maid();
        fillStorage(maid);
        rejectDrops = true;
        int portions = 270;
        for (int variant = 0; variant < portions; variant++) {
            ItemStack food = tagged(FOOD, 3);
            food.getTagCompound()
                .setInteger("unmergeable_variant", variant);
            maid.getMaidInventory()
                .setInventorySlotContents(1, food);
            active = new Probe(maid, food, 1, "overflow/variant-" + variant);
            maid.startMeal(1, MaidMealType.WORK_MEAL);
            complete(active);
        }
        check(rejectedCount(maid, FOOD) == portions * 2, "all distinct rejected outputs remain owned before death");
        rejectDrops = false;
        maid.setTamed(true);
        maid.func_152115_b(new UUID(0L, 113L).toString());
        maid.setHealth(0.0F);
        maid.onDeath(DamageSource.outOfWorld);
        List<ItemStack> loot = deathLoot(true);
        check(
            count(loot, FOOD) == portions * 2 && grave.getItems().length > 256,
            "grave grows only when needed and keeps more than 256 unmergeable outputs plus film");
        NBTTagCompound saved = new NBTTagCompound();
        grave.writeToNBT(saved);
        EntityTombstone restored = new EntityTombstone(world);
        restored.readFromNBT(saved);
        List<ItemStack> restoredItems = new ArrayList<>();
        for (ItemStack stack : restored.getItems()) if (stack != null) restoredItems.add(stack);
        check(
            count(restoredItems, FOOD) == portions * 2 && count(restoredItems, ModItems.FILM) == 1,
            "grown grave integer Slot NBT preserves every distinct stack and the film");
        check(rejectedCount(maid, FOOD) == 0, "overflow death drains old persistent owner");
        done(maid);
    }

    private void reentrantCases() {
        EntityMaid dying = maid();
        prepareHands(dying, 2);
        dying.setTamed(true);
        dying.func_152115_b(new UUID(0L, 114L).toString());
        dying.getMaidInventory()
            .setInventorySlotContents(6, tagged(FOOD, 3));
        active = new Probe(
            dying,
            dying.getMaidInventory()
                .getStackInSlot(6),
            1,
            "reentrant/death-during-equip");
        killOnEquip = true;
        new MaidItemUse(dying).start(6, hand -> dying.startMeal(hand, MaidMealType.WORK_MEAL));
        List<ItemStack> loot = deathLoot(true);
        check(
            count(loot, Items.stick) == 5 && count(loot, FOOD) == 3 && count(loot, Items.iron_sword) == 1,
            active.label + ": synchronous equipment death finds all source and remembered items");
        check(
            hiddenCount(dying, Items.stick) == 0 && !dying.isUsingItem(),
            active.label + ": outer borrow cannot stash items into the already-dead entity");
        done(dying);

        EntityMaid reentered = maid();
        prepareHands(reentered, 2);
        reentered.getMaidInventory()
            .setInventorySlotContents(6, tagged(FOOD, 3));
        new MaidItemUse(reentered).start(6, hand -> reentered.startMeal(hand, MaidMealType.WORK_MEAL));
        reentered.stopUsingItem();
        reentered.getMaidInventory()
            .setInventorySlotContents(1, tagged(Items.diamond, 2));
        reentered.getMaidInventory()
            .setInventorySlotContents(6, tagged(FOOD, 3));
        reentered.getMaidInventory()
            .setInventorySlotContents(7, tagged(FOOD, 3));
        active = new Probe(
            reentered,
            reentered.getMaidInventory()
                .getStackInSlot(6),
            1,
            "reentrant/remember");
        reentries = 0;
        reenterOnDrop = true;
        new MaidItemUse(reentered).start(6, hand -> reentered.startMeal(hand, MaidMealType.WORK_MEAL));
        reenterOnDrop = false;
        check(
            reentries == 1 && countOwned(reentered, Items.stick) == 5 && countOwned(reentered, Items.diamond) == 2,
            active.label + ": reentrant memory never overwrites a newer persistent owner");
        check(countOwned(reentered, FOOD) == 6, active.label + ": losing outer borrow leaves its food source owned");
        done(reentered);
    }

    private void directBreath(int hand) {
        EntityMaid maid = maid();
        ItemStack food = tagged(WATER_FOOD, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(hand, food);
        maid.getMaidInventory()
            .setInventorySlotContents(1 - hand, tagged(Items.iron_sword, 1));
        active = new Probe(maid, food, hand, "breath/direct/" + hand);
        maid.startBreathingItem(hand);
        complete(active);
        check(
            maid.getItemInHand(1) == null && countOwned(maid, WATER_FOOD) == 2,
            active.label + ": normal breathing completion collects offhand");
        check(maid.isPotionActive(Potion.waterBreathing), active.label + ": actual breathing food effect");
        done(maid);
    }

    private void borrow(int entry, int layout) {
        EntityMaid maid = maid();
        prepareHands(maid, layout);
        Item item = entry == 2 ? WATER_FOOD : FOOD;
        int source = MaidInventory.EQUIPMENT_SLOTS + 2;
        maid.getMaidInventory()
            .setInventorySlotContents(source, tagged(item, 3));
        MaidItemUse use = new MaidItemUse(maid);
        use.start(source, hand -> {
            if (entry == 2) maid.startBreathingItem(hand);
            else maid.startMeal(hand, entry == 0 ? MaidMealType.WORK_MEAL : MaidMealType.HEAL_MEAL);
        });
        int hand = maid.getUsedItemHand();
        active = new Probe(maid, maid.getItemInHand(hand), hand, "borrow/" + entry + "/" + layout);
        check(
            maid.getMaidInventory()
                .getStackInSlot(source) == null,
            active.label + ": source is emptied instead of storing the displaced hand");
        check(hiddenCount(maid, Items.stick) == (layout == 2 ? 5 : 0), active.label + ": original offhand only hidden");
        complete(active);
        use.reset();
        check(
            countOwned(maid, item) == 2 && hiddenCount(maid, Items.stick) == 0,
            active.label + ": one food consumed and hidden extracted exactly once");
        if (layout == 0) {
            check(
                maid.getItemInHand(0) != null && maid.getItemInHand(0)
                    .getItem() == item && maid.getItemInHand(0).stackSize == 2,
                active.label + ": empty-main borrowing leaves remainder in main");
            check(
                maid.getItemInHand(1) == null && countInStorage(maid, Items.stick) == 5,
                active.label + ": preexisting offhand collected after main use");
        } else {
            check(countInStorage(maid, item) == 2, active.label + ": offhand remainder enters storage");
            check(
                layout == 1 ? maid.getItemInHand(1) == null : matches(maid.getItemInHand(1), Items.stick, 5),
                active.label + ": remembered offhand restored");
        }
        check(
            count(maid.getMaidInventory(), Items.iron_sword) == (layout == 0 ? 0 : 1),
            active.label + ": main conserved");
        done(maid);
    }

    private void home(int layout) {
        EntityMaid maid = maid();
        prepareHands(maid, layout);
        InventoryBasic source = source(3);
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        check(meal.start(source, 0), "HOME starts through actual production helper");
        active = new Probe(maid, maid.getItemInHand(maid.getUsedItemHand()), maid.getUsedItemHand(), "home/" + layout);
        check(count(source, FOOD) == 2, active.label + ": exactly one source portion borrowed");
        check(
            countInStorage(maid, Items.stick) == 0 && hiddenCount(maid, Items.stick) == (layout == 2 ? 5 : 0),
            active.label + ": capacity check does not actually park the original in storage");
        complete(active);
        meal.reset();
        check(count(source, FOOD) == 2 && countOwned(maid, FOOD) == 0, active.label + ": single portion consumed once");
        check(
            layout == 2 ? matches(maid.getItemInHand(1), Items.stick, 5) : maid.getItemInHand(1) == null,
            active.label + ": HOME final offhand follows common hand-back");
        if (layout == 0) check(countInStorage(maid, Items.stick) == 5, active.label + ": unrelated offhand collected");
        done(maid);
    }

    private void homeCapacity(boolean splitSpace) {
        EntityMaid maid = maid();
        prepareHands(maid, 2);
        fillStorage(maid);
        if (splitSpace) {
            maid.getMaidInventory()
                .setInventorySlotContents(6, tagged(Items.stick, 62));
            maid.getMaidInventory()
                .setInventorySlotContents(7, tagged(Items.stick, 61));
        }
        InventoryBasic source = source(3);
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        check(meal.start(source, 0) == splitSpace, "HOME capacity result matches full/split-space simulation");
        if (splitSpace) {
            active = new Probe(maid, maid.getItemInHand(1), 1, "HOME/split-capacity");
            check(
                countInStorage(maid, Items.stick) == 123 && hiddenCount(maid, Items.stick) == 5,
                active.label + ": simulated partial stacks remain untouched");
            complete(active);
            check(
                matches(maid.getItemInHand(1), Items.stick, 5) && countInStorage(maid, Items.stick) == 123,
                active.label + ": exact original restores without reclaiming merged portions");
        } else {
            check(
                !maid.isUsingItem() && count(source, FOOD) == 3
                    && matches(maid.getItemInHand(1), Items.stick, 5)
                    && hiddenCount(maid, Items.stick) == 0,
                "HOME capacity rejection mutates no owner");
        }
        meal.reset();
        done(maid);
    }

    private void fullBackpackDrop() {
        EntityMaid maid = maid();
        fillStorage(maid);
        ItemStack food = tagged(FOOD, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(1, food);
        active = new Probe(maid, food, 1, "normal/full-backpack");
        maid.startMeal(1, MaidMealType.WORK_MEAL);
        complete(active);
        check(
            maid.getItemInHand(1) == null && countDrops(FOOD) == 2 && drops.size() == 1,
            active.label + ": actual unique remainder EntityItem accepted when storage full");
        done(maid);
    }

    private void cancelCases() {
        for (boolean home : new boolean[] { false, true }) for (int reason = 0; reason < 3; reason++) {
            EntityMaid maid = maid();
            prepareHands(maid, 2);
            MaidHomeMeal meal = new MaidHomeMeal(maid);
            MaidItemUse use = new MaidItemUse(maid);
            InventoryBasic source = source(3);
            if (home) check(meal.start(source, 0), "cancel HOME borrowed");
            else {
                maid.getMaidInventory()
                    .setInventorySlotContents(6, tagged(FOOD, 3));
                use.start(6, hand -> maid.startMeal(hand, MaidMealType.WORK_MEAL));
            }
            active = new Probe(maid, maid.getItemInHand(1), 1, "cancel/" + home + "/" + reason);
            advance(maid, 2);
            if (reason == 0) {
                if (home) meal.reset();
                else use.reset();
                check(maid.isUsingItem(), active.label + ": goal reset leaves use active");
                completeRemaining(active, 2);
                check(
                    matches(maid.getItemInHand(1), Items.stick, 5),
                    active.label + ": independent use completes normally");
            } else {
                ItemStack used = active.food;
                if (reason == 1) maid.stopUsingItem();
                else maid.getMaidInventory()
                    .setInventorySlotContents(1, tagged(Items.diamond, 2));
                advance(maid, DURATION + 1);
                check(
                    !maid.isUsingItem() && active.events == 0 && used.stackSize == active.initialCount,
                    active.label + ": explicit stop or replaced hand does not complete old use");
                check(hiddenCount(maid, Items.stick) == 5, active.label + ": cancellation keeps original hidden");
                if (home) meal.reset();
                else use.reset();
                check(
                    hiddenCount(maid, Items.stick) == 5,
                    active.label + ": reset cannot refund or restore cancelled use");
                if (reason == 1)
                    check(maid.getItemInHand(1) == used, active.label + ": uneaten food remains actual hand");
                else check(
                    matches(maid.getItemInHand(1), Items.diamond, 2),
                    active.label + ": changed hand remains intact");
            }
            done(maid);
        }
        // After AUD115, NoAI gates future AI starts while the independent existing item timer continues.
        EntityMaid noAi = maid();
        noAi.setNoAi(false);
        ItemStack noAiFood = tagged(FOOD, 3);
        noAi.getMaidInventory()
            .setInventorySlotContents(1, noAiFood);
        active = new Probe(noAi, noAiFood, 1, "cancel/NoAI-policy");
        noAi.startMeal(1, MaidMealType.WORK_MEAL);
        noAi.setNoAi(true);
        advance(noAi, DURATION + 1);
        check(
            !noAi.isUsingItem() && active.events == 1
                && noAiFood.stackSize == 2
                && noAi.getItemInHand(1) == null
                && countOwned(noAi, FOOD) == 2,
            active.label + ": NoAI preserves the existing timer through one completion and ordinary hand-back");
        done(noAi);
        // Starting an unrelated main-hand use after cancellation must still restore old hidden state.
        EntityMaid later = maid();
        prepareHands(later, 2);
        later.getMaidInventory()
            .setInventorySlotContents(6, tagged(FOOD, 3));
        MaidItemUse old = new MaidItemUse(later);
        old.start(6, hand -> later.startMeal(hand, MaidMealType.WORK_MEAL));
        later.stopUsingItem();
        old.reset();
        later.getMaidInventory()
            .setInventorySlotContents(0, tagged(FOOD, 1));
        active = new Probe(later, later.getItemInHand(0), 0, "cancel/later-unrelated-completion");
        later.startMeal(0, MaidMealType.WORK_MEAL);
        complete(active);
        check(
            matches(later.getItemInHand(1), Items.stick, 5) && hiddenCount(later, Items.stick) == 0,
            active.label + ": later main completion restores stale hidden into offhand");
        done(later);
        // Merely losing helper observation while asleep does not roll back the native completion.
        EntityMaid resetTwice = maid();
        prepareHands(resetTwice, 2);
        resetTwice.getMaidInventory()
            .setInventorySlotContents(6, tagged(FOOD, 3));
        MaidItemUse observer = new MaidItemUse(resetTwice);
        observer.start(6, hand -> resetTwice.startMeal(hand, MaidMealType.WORK_MEAL));
        active = new Probe(resetTwice, resetTwice.getItemInHand(1), 1, "cancel/idempotent-observer-reset");
        observer.reset();
        observer.reset();
        complete(active);
        observer.reset();
        check(
            countOwned(resetTwice, FOOD) == 2 && matches(resetTwice.getItemInHand(1), Items.stick, 5),
            active.label + ": repeated reset does not duplicate or move completed remainder");
        done(resetTwice);
    }

    private void nbtCases() {
        for (boolean home : new boolean[] { false, true }) for (boolean sameEntity : new boolean[] { false, true }) {
            EntityMaid original = maid();
            prepareHands(original, 2);
            if (home) check(new MaidHomeMeal(original).start(source(3), 0), "NBT HOME starts");
            else {
                original.getMaidInventory()
                    .setInventorySlotContents(6, tagged(FOOD, 3));
                new MaidItemUse(original).start(6, hand -> original.startMeal(hand, MaidMealType.WORK_MEAL));
            }
            advance(original, 2);
            NBTTagCompound saved = save(original);
            check(hiddenCount(saved, Items.stick) == 5, "NBT stores displaced original outside real backpack");
            EntityMaid restored = sameEntity ? original : maid();
            restored.readEntityFromNBT(saved);
            check(
                !restored.isUsingItem() && restored.getTicksUsingItem() == 0,
                "NBT discards only transient use timer");
            check(
                hiddenCount(restored, Items.stick) == 5 && matches(restored.getItemInHand(1), FOOD, home ? 1 : 3),
                "NBT preserves uneaten food hand and hidden original");
            advance(restored, DURATION + 1);
            check(
                hiddenCount(restored, Items.stick) == 5 && matches(restored.getItemInHand(1), FOOD, home ? 1 : 3),
                "idle after NBT neither completes nor automatically restores hidden");
            active = new Probe(restored, restored.getItemInHand(1), 1, "nbt/restart/" + home + "/" + sameEntity);
            restored.startMeal(1, MaidMealType.WORK_MEAL);
            complete(active);
            check(
                matches(restored.getItemInHand(1), Items.stick, 5) && hiddenCount(restored, Items.stick) == 0,
                active.label + ": new normal completion drains restored hidden once");
            done(restored);
            if (!sameEntity) remove(original);
        }
        EntityMaid legacy = maid();
        legacy.getMaidInventory()
            .setInventorySlotContents(0, tagged(Items.stick, 6));
        NBTTagCompound oldSave = save(legacy);
        oldSave.removeTag("MaidHideInventory");
        oldSave.removeTag("MaidRejectedHandDrops");
        legacy.readEntityFromNBT(oldSave);
        check(
            hiddenCount(legacy, Items.stick) == 0 && matches(legacy.getItemInHand(0), Items.stick, 6),
            "legacy NBT does not guess hidden identity from real inventory");
        done(legacy);
    }

    private void deathCases() {
        for (boolean owned : new boolean[] { false, true }) for (boolean home : new boolean[] { false, true }) {
            EntityMaid maid = maid();
            prepareHands(maid, 2);
            if (owned) {
                maid.setTamed(true);
                maid.func_152115_b(new UUID(0L, 111L).toString());
            }
            if (home) check(new MaidHomeMeal(maid).start(source(3), 0), "death HOME starts");
            else {
                maid.getMaidInventory()
                    .setInventorySlotContents(6, tagged(FOOD, 3));
                new MaidItemUse(maid).start(6, hand -> maid.startMeal(hand, MaidMealType.WORK_MEAL));
            }
            active = new Probe(maid, maid.getItemInHand(1), 1, "death/" + owned + "/" + home);
            advance(maid, 2);
            check(hiddenCount(maid, Items.stick) == 5, active.label + ": original is hidden at death");
            maid.setHealth(0.0F);
            maid.onDeath(DamageSource.outOfWorld);
            check(!maid.isEntityAlive() && active.events == 0, active.label + ": real unfinished death cannot consume");
            check(graveEvents == (owned ? 1 : 0), active.label + ": actual grave event route");
            check(
                hiddenCount(maid, Items.stick) == 0 && rejectedCount(maid, Items.stick) == 0,
                active.label + ": dead maid no longer owns hidden or rejected outputs");
            List<ItemStack> loot = deathLoot(owned);
            check(
                count(loot, Items.stick) == 5 && count(loot, FOOD) == (home ? 1 : 3)
                    && count(loot, Items.iron_sword) == 1,
                active.label + ": hidden and both hands collected once");
            maid.onDeath(DamageSource.outOfWorld);
            advance(maid, 1);
            check(
                count(deathLoot(owned), Items.stick) == 5 && active.events == 0,
                active.label + ": repeated death/update cannot duplicate hidden or finish meal");
            done(maid);
        }
        EntityMaid survivor = maid();
        prepareHands(survivor, 2);
        survivor.getMaidInventory()
            .setInventorySlotContents(6, tagged(FOOD, 3));
        new MaidItemUse(survivor).start(6, hand -> survivor.startMeal(hand, MaidMealType.WORK_MEAL));
        active = new Probe(survivor, survivor.getItemInHand(1), 1, "death/cancelled");
        cancelDeath = true;
        survivor.setHealth(0.0F);
        survivor.onDeath(DamageSource.outOfWorld);
        cancelDeath = false;
        check(
            survivor.isEntityAlive() && hiddenCount(survivor, Items.stick) == 5 && graveEvents == 0,
            active.label + ": cancelled real MaidDeathEvent transfers no hidden inventory");
        complete(active);
        check(
            matches(survivor.getItemInHand(1), Items.stick, 5),
            active.label + ": later completion still restores once");
        done(survivor);
    }

    private void rejectedCases() {
        for (boolean partial : new boolean[] { false, true }) for (boolean nbt : new boolean[] { false, true }) {
            EntityMaid maid = maid();
            fillStorage(maid);
            if (partial) maid.getMaidInventory()
                .setInventorySlotContents(6, tagged(FOOD, 63));
            ItemStack food = tagged(FOOD, 3);
            maid.getMaidInventory()
                .setInventorySlotContents(1, food);
            active = new Probe(maid, food, 1, "rejected/" + partial + "/" + nbt);
            rejectDrops = true;
            maid.startMeal(1, MaidMealType.WORK_MEAL);
            complete(active);
            int expected = partial ? 1 : 2;
            check(
                maid.getItemInHand(1) == null && rejectedCount(maid, FOOD) == expected
                    && countDrops(FOOD) == 0
                    && rejectedJoins == 1,
                active.label + ": rejected true remainder remains persistent");
            check(
                countInStorage(maid, FOOD) == (partial ? 64 : 0),
                active.label + ": already inserted part is not queued again");
            if (nbt) {
                maid.readEntityFromNBT(save(maid));
                check(
                    rejectedCount(maid, FOOD) == expected,
                    active.label + ": rejection ownership survives same-entity NBT");
            }
            rejectDrops = false;
            ItemStack trigger = tagged(FOOD, 1);
            maid.getMaidInventory()
                .setInventorySlotContents(0, trigger);
            active = new Probe(maid, trigger, 0, active.label + "/retry");
            maid.startMeal(0, MaidMealType.WORK_MEAL);
            complete(active);
            check(
                rejectedCount(maid, FOOD) == 0 && countDrops(FOOD) == expected,
                active.label + ": later completion releases each rejected remainder exactly once");
            check(
                countInStorage(maid, FOOD) == (partial ? 64 : 0),
                active.label + ": retry never duplicates inserted portion");
            done(maid);
        }
        // Stale hidden dropping on memory() must use the same ownership protection, then collect on real death.
        EntityMaid maid = maid();
        prepareHands(maid, 2);
        maid.getMaidInventory()
            .setInventorySlotContents(6, tagged(FOOD, 3));
        new MaidItemUse(maid).start(6, hand -> maid.startMeal(hand, MaidMealType.WORK_MEAL));
        maid.stopUsingItem();
        fillStorage(maid);
        // Use public NBT to make an actual stale-hidden state without requiring new APIs in the baseline fixture.
        NBTTagCompound state = save(maid);
        NBTTagCompound hidden = state.getCompoundTag("MaidHideInventory");
        check(
            hidden.getTagList("Items", 10)
                .tagCount() == 1,
            "stale-hidden state came from production borrowing");
        maid.getMaidInventory()
            .setInventorySlotContents(6, tagged(FOOD, 3));
        maid.getMaidInventory()
            .setInventorySlotContents(1, tagged(Items.diamond, 2));
        rejectDrops = true;
        new MaidItemUse(maid).start(6, hand -> maid.startMeal(hand, MaidMealType.WORK_MEAL));
        active = new Probe(maid, maid.getItemInHand(1), 1, "rejected/stale-hidden-death");
        check(
            rejectedCount(maid, Items.stick) == 5 && hiddenCount(maid, Items.diamond) == 2,
            active.label + ": rejected old hidden and current hidden remain separate owners");
        rejectDrops = false;
        maid.setTamed(true);
        maid.func_152115_b(new UUID(0L, 112L).toString());
        maid.setHealth(0.0F);
        maid.onDeath(DamageSource.outOfWorld);
        List<ItemStack> loot = deathLoot(true);
        check(
            count(loot, Items.stick) == 5 && count(loot, Items.diamond) == 2 && count(loot, FOOD) == 3,
            active.label + ": actual grave collects rejected output, hidden and borrowed food once");
        check(
            rejectedCount(maid, Items.stick) == 0 && hiddenCount(maid, Items.diamond) == 0,
            active.label + ": grave transfer clears producer before film creation");
        done(maid);
        overflowDeath();
        indexedThenRejected();
        for (int operation = 1; operation <= 3; operation++) reloadDuringDrop(operation);
        legacyTombstoneSlots();
    }

    private void indexedThenRejected() {
        EntityMaid maid = maid();
        fillStorage(maid);
        ItemStack food = tagged(FOOD, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(1, food);
        active = new Probe(maid, food, 1, "rejected/index-before-reject");
        rejectDrops = true;
        indexBeforeReject = true;
        maid.startMeal(1, MaidMealType.WORK_MEAL);
        complete(active);
        indexBeforeReject = false;
        check(
            rejectedCount(maid, FOOD) == 2 && countWorldToken(FOOD) == 0,
            active.label + ": rejected already-indexed entity is removed before queue owns its remainder");
        rejectDrops = false;
        done(maid);
    }

    private void reloadDuringDrop(int operation) {
        EntityMaid maid = maid();
        prepareHands(maid, 2);
        maid.getMaidInventory()
            .setInventorySlotContents(6, tagged(FOOD, 3));
        new MaidItemUse(maid).start(6, hand -> maid.startMeal(hand, MaidMealType.WORK_MEAL));
        maid.stopUsingItem();
        fillStorage(maid);
        maid.getMaidInventory()
            .setInventorySlotContents(1, tagged(Items.diamond, 2));
        ItemStack food = tagged(FOOD, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(6, food);
        if (operation == 3) {
            maid.setTamed(true);
            maid.func_152115_b(new UUID(0L, 115L).toString());
        }
        active = new Probe(maid, food, 1, "rejected/inflight-read/" + operation);
        reloadDropReads = 0;
        reloadOnDrop = operation;
        new MaidItemUse(maid).start(6, hand -> maid.startMeal(hand, MaidMealType.WORK_MEAL));
        check(
            reloadDropReads == 1 && countWorldToken(Items.stick) == 0,
            active.label + ": authoritative NBT read revokes the old in-flight world output");
        if (operation == 3) {
            List<ItemStack> loot = deathLoot(true);
            check(
                count(loot, Items.stick) == 5 && rejectedCount(maid, Items.stick) == 0,
                active.label + ": read then death transfers the replacement queue exactly once");
        } else {
            int expected = operation == 2 ? 0 : 5;
            check(
                rejectedCount(maid, Items.stick) == expected,
                active.label + ": only the new snapshot owns the replacement queue");
            // Borrowing emptied its source slot. Fill that slot too, so this case exercises a world
            // retry rather than the valid inventory-insertion path for the replacement snapshot.
            fillStorage(maid);
            // The read also rebuilds the actual hand stack; observe that authoritative current object.
            active = new Probe(maid, maid.getItemInHand(1), 1, active.label + "/retry");
            complete(active);
            check(
                rejectedCount(maid, Items.stick) == 0 && countWorldToken(Items.stick) == expected,
                active.label + ": retry releases the replacement snapshot at most once");
        }
        done(maid);
    }

    private void legacyTombstoneSlots() {
        for (int slot : new int[] { 128, 255 }) {
            EntityMaid maid = maid();
            EntityTombstone source = new EntityTombstone(world);
            NBTTagCompound saved = new NBTTagCompound();
            source.writeToNBT(saved);
            saved.removeTag("TombstoneSize");
            NBTTagList legacy = new NBTTagList();
            NBTTagCompound item = new NBTTagCompound();
            item.setByte("Slot", (byte) slot);
            tagged(Items.stick, 5).writeToNBT(item);
            legacy.appendTag(item);
            saved.setTag("TombstoneItems", legacy);
            EntityTombstone restored = new EntityTombstone(world);
            restored.readFromNBT(saved);
            check(
                restored.getItems().length == 256 && matches(restored.getItems()[slot], Items.stick, 5),
                "legacy grave byte Slot preserves unsigned index " + slot);
            NBTTagCompound rewritten = new NBTTagCompound();
            restored.writeToNBT(rewritten);
            NBTTagList rewrittenItems = rewritten.getTagList("TombstoneItems", 10);
            check(
                rewrittenItems.tagCount() == 1 && rewrittenItems.getCompoundTagAt(0)
                    .hasKey("Slot", 3)
                    && rewrittenItems.getCompoundTagAt(0)
                        .getInteger("Slot") == slot,
                "legacy grave byte Slot rewrites as an exact integer index " + slot);
            done(maid);
        }
    }

    private List<ItemStack> deathLoot(boolean owned) {
        List<ItemStack> loot = new ArrayList<>();
        if (owned) {
            check(
                grave != null && world.loadedEntityList.contains(grave) && !grave.isDead,
                "actual accepted grave exists");
            for (ItemStack stack : grave.getItems()) if (stack != null) loot.add(stack);
        } else {
            for (EntityItem drop : drops) {
                check(
                    world.loadedEntityList.contains(drop) && !drop.isDead,
                    "accepted loose item still owned by world");
                loot.add(drop.getEntityItem());
            }
        }
        // Film snapshots are untagged fixture outputs; inspect the actual grave or nearby accepted world entity.
        for (Object object : new ArrayList<>(world.loadedEntityList)) {
            if (object instanceof EntityItem drop && active != null
                && drop.getDistanceSqToEntity(active.maid) < 4.0D
                && drop.getEntityItem()
                    .getItem() == ModItems.FILM) {
                fixtures.add(drop);
                if (!owned) loot.add(drop.getEntityItem());
            }
        }
        int films = 0;
        for (ItemStack stack : loot) if (stack.getItem() == ModItems.FILM) {
            films += stack.stackSize;
            NBTTagCompound reborn = ItemFilm.getRebornData(stack);
            check(
                hiddenCount(reborn, Items.stick) == 0 && hiddenCount(reborn, Items.diamond) == 0
                    && rejectedCount(reborn, Items.stick) == 0,
                "actual death film cannot duplicate transferred hidden inventory");
        }
        check(films == 1, "exactly one real death film");
        return loot;
    }

    private void complete(Probe probe) {
        completeRemaining(probe, 0);
    }

    private void completeRemaining(Probe probe, int elapsed) {
        check(probe.maid.isUsingItem(probe.food), probe.label + ": actual timer uses original hand");
        for (int tick = elapsed + 1; tick < DURATION; tick++) {
            update(probe.maid);
            check(
                probe.events == 0 && probe.food.stackSize == probe.initialCount,
                probe.label + ": consumption waits real duration tick=" + tick);
        }
        update(probe.maid);
        check(!probe.maid.isUsingItem() && probe.events == 1, probe.label + ": real timed completion occurs once");
    }

    private void advance(EntityMaid maid, int ticks) {
        for (int tick = 0; tick < ticks; tick++) update(maid);
    }

    private void update(EntityMaid maid) {
        maid.getRNG()
            .setSeed(0L);
        maid.onUpdate();
        manualTicks++;
    }

    private EntityMaid maid() {
        int x = 960 + cases * 4;
        int z = 960;
        token = "case-" + cases;
        active = null;
        drops.clear();
        grave = null;
        graveEvents = 0;
        rejectedJoins = 0;
        world.theChunkProviderServer.loadChunk(x >> 4, z >> 4);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            world.setBlock(x + dx, 79, z + dz, Blocks.stone, 0, 2);
            world.setBlockToAir(x + dx, 80, z + dz);
            world.setBlockToAir(x + dx, 81, z + dz);
        }
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(x + 0.5D, 80.0D, z + 0.5D);
        maid.setNoAi(true);
        maid.setPickupEnabled(false);
        maid.setMaidBackpackId("small_backpack");
        maid.setHealth(maid.getMaxHealth() - 10.0F);
        check(world.spawnEntityInWorld(maid), "fixture maid joins actual WorldServer");
        fixtures.add(maid);
        return maid;
    }

    private void prepareHands(EntityMaid maid, int layout) {
        maid.getMaidInventory()
            .setInventorySlotContents(0, layout == 0 ? null : tagged(Items.iron_sword, 1));
        maid.getMaidInventory()
            .setInventorySlotContents(1, layout == 1 ? null : tagged(Items.stick, 5));
    }

    private InventoryBasic source(int amount) {
        InventoryBasic source = new InventoryBasic("hand lifecycle source", false, 1);
        source.setInventorySlotContents(0, tagged(FOOD, amount));
        return source;
    }

    private void fillStorage(EntityMaid maid) {
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < maid.getMaidInventory()
            .getAvailableMaxIndex(); slot++) {
            maid.getMaidInventory()
                .setInventorySlotContents(slot, new ItemStack(Blocks.cobblestone, 64));
        }
    }

    private ItemStack tagged(Item item, int amount) {
        ItemStack stack = new ItemStack(item, amount);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString(TOKEN, token);
        stack.setTagCompound(tag);
        return stack;
    }

    private boolean hasToken(ItemStack stack) {
        return stack != null && stack.hasTagCompound()
            && token != null
            && token.equals(
                stack.getTagCompound()
                    .getString(TOKEN));
    }

    private static NBTTagCompound save(EntityMaid maid) {
        NBTTagCompound saved = new NBTTagCompound();
        maid.writeEntityToNBT(saved);
        return saved;
    }

    private static int hiddenCount(EntityMaid maid, Item item) {
        return hiddenCount(save(maid), item);
    }

    private static int hiddenCount(NBTTagCompound tag, Item item) {
        return countNbt(
            tag.getCompoundTag("MaidHideInventory")
                .getTagList("Items", 10),
            item);
    }

    private static int rejectedCount(EntityMaid maid, Item item) {
        return rejectedCount(save(maid), item);
    }

    private static int rejectedCount(NBTTagCompound tag, Item item) {
        return countNbt(tag.getTagList("MaidRejectedHandDrops", 10), item);
    }

    private static int countNbt(NBTTagList list, Item item) {
        int count = 0;
        for (int index = 0; index < list.tagCount(); index++) {
            ItemStack stack = ItemStack.loadItemStackFromNBT(list.getCompoundTagAt(index));
            if (stack != null && stack.getItem() == item) count += stack.stackSize;
        }
        return count;
    }

    private static int count(IInventory inventory, Item item) {
        int count = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) count += stack.stackSize;
        }
        return count;
    }

    private static int count(List<ItemStack> stacks, Item item) {
        int count = 0;
        for (ItemStack stack : stacks) if (stack != null && stack.getItem() == item) count += stack.stackSize;
        return count;
    }

    private static int countInStorage(EntityMaid maid, Item item) {
        int count = 0;
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < maid.getMaidInventory()
            .getAvailableMaxIndex(); slot++) {
            ItemStack stack = maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) count += stack.stackSize;
        }
        return count;
    }

    private int countDrops(Item item) {
        int count = 0;
        for (EntityItem drop : drops) if (!drop.isDead && world.loadedEntityList.contains(drop)
            && drop.getEntityItem()
                .getItem() == item)
            count += drop.getEntityItem().stackSize;
        return count;
    }

    private int countWorldToken(Item item) {
        int count = 0;
        for (Object entity : world.loadedEntityList) if (entity instanceof EntityItem drop && !drop.isDead
            && hasToken(drop.getEntityItem())
            && drop.getEntityItem()
                .getItem() == item)
            count += drop.getEntityItem().stackSize;
        return count;
    }

    private int countOwned(EntityMaid maid, Item item) {
        return count(maid.getMaidInventory(), item) + hiddenCount(maid, item)
            + rejectedCount(maid, item)
            + countDrops(item);
    }

    private ItemStack findOwned(EntityMaid maid, Item item) {
        for (int slot = 0; slot < maid.getMaidInventory()
            .getSizeInventory(); slot++) {
            ItemStack stack = maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) return stack;
        }
        for (EntityItem drop : drops) if (drop.getEntityItem()
            .getItem() == item) return drop.getEntityItem();
        throw new AssertionError("missing owned item " + item);
    }

    private static boolean matches(ItemStack stack, Item item, int amount) {
        return stack != null && stack.getItem() == item && stack.stackSize == amount;
    }

    private void done(EntityMaid maid) {
        System.out.println("MAID_HAND_LIFECYCLE_CASE_PASS mode=" + this.mode + " case=" + (this.cases + 1));
        active = null;
        rejectDrops = false;
        cancelDeath = false;
        indexBeforeReject = false;
        reenterOnDrop = false;
        reloadOnDrop = 0;
        killOnEquip = false;
        remove(maid);
        for (EntityItem drop : drops) remove(drop);
        if (grave != null) remove(grave);
        cases++;
    }

    private void remove(Entity entity) {
        world.removeEntity(entity);
        entity.setDead();
    }

    private void check(boolean condition, String message) {
        require(condition, message);
        checks++;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class Probe {

        private final EntityMaid maid;
        private final ItemStack food;
        private final int hand;
        private final int initialCount;
        private final String label;
        private int mutation;
        private int events;
        private boolean eventUsing;
        private int eventHand = -1;

        private Probe(EntityMaid maid, ItemStack food, int hand, String label) {
            this.maid = maid;
            this.food = food;
            this.hand = hand;
            this.initialCount = food.stackSize;
            this.label = label;
        }
    }
}
