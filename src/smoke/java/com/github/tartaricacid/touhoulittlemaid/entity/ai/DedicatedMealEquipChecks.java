package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAfterEatEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidEquipEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** MIT. Actual timed completion; distinguishes native assignments from the later hidden-hand cleanup. */
public final class DedicatedMealEquipChecks {

    private final List<Entity> fixtures = new ArrayList<>();
    private WorldServer world;
    private Probe active;
    private int cases;
    private int checks;
    private int manualTicks;
    private String mode;
    private boolean started;

    public static void registerItems() {
        // Uses only registered vanilla items, so independent/formal adapters share an empty setup hook.
    }

    public int getCompletedCases() {
        return this.cases;
    }

    public void run(WorldServer world, String mode) {
        require("all".equals(mode) || "food-negative".equals(mode), "known meal equip mode");
        require(!this.started, "meal equip checks run once");
        this.started = true;
        this.mode = mode;
        this.world = world;
        MinecraftForge.EVENT_BUS.register(this);
        try {
            food(MaidMealType.WORK_MEAL, MaidInventory.MAIN_HAND, 3, 0, false);
            if ("all".equals(mode)) {
                for (MaidMealType type : new MaidMealType[] { MaidMealType.WORK_MEAL, MaidMealType.HEAL_MEAL,
                    MaidMealType.HOME_MEAL }) {
                    for (int hand = 0; hand < 2; hand++) for (int amount : new int[] { 3, 1 }) {
                        if (type != MaidMealType.WORK_MEAL || hand != MaidInventory.MAIN_HAND || amount != 3) {
                            food(type, hand, amount, 0, false);
                        }
                    }
                }
                for (int hand = 0; hand < 2; hand++) {
                    food(MaidMealType.WORK_MEAL, hand, 1, 1, false);
                    food(MaidMealType.WORK_MEAL, hand, 1, 2, false);
                    food(MaidMealType.WORK_MEAL, hand, 1, 0, true);
                    food(MaidMealType.WORK_MEAL, hand, 1, 2, true);
                    potion(hand, 3);
                    potion(hand, 1);
                }
            }
            check(this.cases == ("all".equals(mode) ? 24 : 1), "complete meal equip case count");
            System.out.println(
                "MAID_MEAL_EQUIP_PASS mode=" + mode
                    + " cases="
                    + this.cases
                    + " checks="
                    + this.checks
                    + " manualEntityTicks="
                    + this.manualTicks
                    + " sameResultEquipAbsent=true explicitAssignmentsPreserved="
                    + "all".equals(mode)
                    + " handCleanup=true actualSocket=false");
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
    public void equipped(MaidEquipEvent event) {
        Probe probe = this.active;
        if (probe == null || event.getMaid() != probe.maid) return;
        int hand = event.getSlot();
        check(
            hand == MaidInventory.MAIN_HAND || hand == MaidInventory.OFF_HAND,
            probe.label + ": only hand assignments");
        check(event.getStack() == probe.maid.getItemInHand(hand), probe.label + ": equip reports actual assigned hand");
        if (probe.maid.isUsingItem()) {
            if (hand == MaidInventory.MAIN_HAND) probe.mainDuring++;
            else probe.offDuring++;
        } else {
            if (hand == MaidInventory.MAIN_HAND) probe.mainAfter++;
            else probe.offAfter++;
            check(hand == MaidInventory.OFF_HAND, probe.label + ": normal cleanup assigns only offhand");
            check(
                probe.maid.getHideInv()
                    .getStackInSlot(0) == null,
                probe.label + ": cleanup extracts hidden before assignment");
            check(same(event.getStack(), probe.remembered), probe.label + ": cleanup event sees remembered result");
        }
        probe.lastEquipStack = event.getStack();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void ate(MaidAfterEatEvent event) {
        Probe probe = this.active;
        if (probe == null || event.getMaid() != probe.maid) return;
        probe.eatEvents++;
        check(!probe.potion && probe.eatEvents == 1, probe.label + ": food emits exactly one eat event");
        check(probe.maid.isUsingItem(), probe.label + ": eat event precedes native stop and hand cleanup");
        ItemStack food = event.getFoodAfterEat();
        check(
            food == probe.source && food.stackSize == probe.amount - 1,
            probe.label + ": eat sees real original remainder");
        check(
            probe.maid.getItemInHand(probe.hand) == food,
            probe.label + ": used hand still contains real remainder during eat");
        check(probe.mainDuring == 0 && probe.offDuring == 0, probe.label + ": food did not assign a hand before eat");
        check(probe.mainAfter == 0 && probe.offAfter == 0, probe.label + ": no premature hidden-hand cleanup");
        if (probe.mutation == 1) {
            food.stackSize += 2;
            food.getTagCompound()
                .setBoolean("listener_changed", true);
        } else if (probe.mutation == 2) {
            int before = probe.mainDuring + probe.offDuring;
            probe.maid.getMaidInventory()
                .setInventorySlotContents(probe.hand, probe.replacement);
            check(
                probe.mainDuring + probe.offDuring == before + 1 && probe.lastEquipStack == probe.replacement,
                probe.label + ": explicit listener assignment still emits equip immediately");
        }
    }

    private void food(MaidMealType type, int hand, int amount, int mutation, boolean soup) {
        EntityMaid maid = maid();
        Item item = soup ? Items.mushroom_stew : Items.bread;
        ItemStack source = tagged(item, amount);
        ItemStack other = tagged(Items.iron_sword, 1);
        ItemStack remembered = amount == 1 ? tagged(Items.iron_pickaxe, 1) : null;
        maid.getMaidInventory()
            .setInventorySlotContents(hand, source);
        maid.getMaidInventory()
            .setInventorySlotContents(1 - hand, other);
        maid.memoryHandItemStack(remembered);
        String label = (soup ? "different-result/" : "same-result/") + type
            + "/"
            + handName(hand)
            + "/"
            + amount
            + (mutation == 0 ? "" : "/mutation=" + mutation);
        this.active = new Probe(maid, hand, amount, source, remembered, mutation, false, label);
        maid.startMeal(hand, type);
        check(maid.isUsingItem(source), label + ": actual production meal starts");
        finish(this.active);
        int expectedAssignments = (mutation == 2 ? 1 : 0) + (soup ? 1 : 0);
        checkNativeEvents(this.active, expectedAssignments, soup);
        check(this.active.eatEvents == 1, label + ": one completed eat event");
        ItemStack completed = hand == MaidInventory.MAIN_HAND ? maid.getItemInHand(hand)
            : firstStorage(maid.getMaidInventory(), mutation == 2 && !soup ? Items.arrow : item);
        if (soup) {
            check(
                hand != MaidInventory.MAIN_HAND || completed == null,
                label + ": soup native result replaces original hand");
            check(
                countStorage(maid.getMaidInventory(), Items.mushroom_stew) == 0,
                label + ": soup leaves no food remainder");
            check(
                countStorage(maid.getMaidInventory(), Items.bowl) == 1,
                label + ": existing soup adapter preserves one bowl");
            check(
                countStorage(maid.getMaidInventory(), Items.arrow) == 0,
                label + ": soup result overwrites listener replacement");
        } else if (mutation == 2) {
            check(
                same(completed, this.active.replacement),
                label + ": same-result completion preserves listener replacement");
            if (hand == MaidInventory.MAIN_HAND)
                check(completed == this.active.replacement, label + ": main replacement retains identity");
        } else {
            int remaining = amount - 1 + (mutation == 1 ? 2 : 0);
            check(
                remaining == 0 ? completed == null : completed != null && completed.stackSize == remaining,
                label + ": completed actual remainder survives cleanup");
            if (remaining > 0 && hand == MaidInventory.MAIN_HAND)
                check(completed == source, label + ": main remainder retains identity");
            if (mutation == 1) check(
                completed.getTagCompound()
                    .getBoolean("listener_changed"),
                label + ": listener NBT survives cleanup");
        }
        checkOtherAndCleanup(this.active, other);
        done(maid);
    }

    private void potion(int hand, int amount) {
        EntityMaid maid = maid();
        ItemStack source = tagged(Items.potionitem, amount);
        NBTTagList effects = new NBTTagList();
        effects.appendTag(
            new PotionEffect(Potion.waterBreathing.id, 1200).writeCustomPotionEffectToNBT(new NBTTagCompound()));
        source.getTagCompound()
            .setTag("CustomPotionEffects", effects);
        ItemStack other = tagged(Items.iron_sword, 1);
        ItemStack remembered = amount == 1 ? tagged(Items.iron_pickaxe, 1) : null;
        maid.getMaidInventory()
            .setInventorySlotContents(hand, source);
        maid.getMaidInventory()
            .setInventorySlotContents(1 - hand, other);
        maid.memoryHandItemStack(remembered);
        String label = "potion/" + handName(hand) + "/" + amount;
        this.active = new Probe(maid, hand, amount, source, remembered, 0, true, label);
        check(maid.startUsingItem(hand, 0), label + ": actual generic potion use starts");
        finish(this.active);
        checkNativeEvents(this.active, amount == 1 ? 1 : 0, amount == 1);
        check(this.active.eatEvents == 0, label + ": drinking does not emit a food eat event");
        check(maid.isPotionActive(Potion.waterBreathing), label + ": existing potion effects remain available");
        ItemStack completed = hand == MaidInventory.MAIN_HAND ? maid.getItemInHand(hand)
            : firstStorage(maid.getMaidInventory(), Items.potionitem);
        check(
            hand == MaidInventory.MAIN_HAND
                ? amount == 1 ? completed == null : completed != null && completed.stackSize == amount - 1
                : countStorage(maid.getMaidInventory(), Items.potionitem) == amount - 1,
            label + ": existing potion completion consumes exactly one");
        if (hand == MaidInventory.OFF_HAND) {
            // Native 1.7.10 potions stack to one; hand cleanup distributes the remainder across slots.
            for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < maid.getMaidInventory()
                .getSizeInventory(); slot++) {
                ItemStack stored = maid.getMaidInventory()
                    .getStackInSlot(slot);
                if (stored != null && stored.getItem() == Items.potionitem) {
                    check(
                        stored.stackSize == 1 && ItemStack.areItemStackTagsEqual(stored, source),
                        label + ": restored potion slots preserve native limit and payload");
                }
            }
        }
        if (amount > 1 && hand == MaidInventory.MAIN_HAND)
            check(completed == source, label + ": potion remainder retains identity");
        check(
            countStorage(maid.getMaidInventory(), Items.glass_bottle) == 1,
            label + ": existing container adapter still returns exactly one bottle");
        checkOtherAndCleanup(this.active, other);
        done(maid);
    }

    private void checkNativeEvents(Probe probe, int expected, boolean differentResult) {
        String eventLabel = probe.label + (differentResult ? ": different-result completion keeps its native assignment"
            : expected > 0 ? ": same-result completion adds no assignment beyond the explicit listener"
                : ": native food completion emits no " + handName(probe.hand) + "-hand equip event");
        check((probe.hand == MaidInventory.MAIN_HAND ? probe.mainDuring : probe.offDuring) == expected, eventLabel);
        check(
            (probe.hand == MaidInventory.MAIN_HAND ? probe.offDuring : probe.mainDuring) == 0,
            probe.label + ": native completion does not assign the other hand");
        check(
            probe.mainAfter == 0 && probe.offAfter == 1,
            probe.label + ": final offhand cleanup emits exactly one assignment");
    }

    private void checkOtherAndCleanup(Probe probe, ItemStack other) {
        check(
            same(probe.maid.getItemInHand(MaidInventory.OFF_HAND), probe.remembered),
            probe.label + ": hidden hand is restored or normalized empty");
        check(
            probe.maid.getHideInv()
                .getStackInSlot(0) == null,
            probe.label + ": normal completion empties hidden inventory");
        check(
            probe.hand == MaidInventory.MAIN_HAND ? countStorage(probe.maid.getMaidInventory(), Items.iron_sword) == 1
                : probe.maid.getItemInHand(MaidInventory.MAIN_HAND) == other,
            probe.label + ": unrelated hand item remains conserved");
    }

    private void finish(Probe probe) {
        int duration = probe.source.getMaxItemUseDuration();
        for (int tick = 1; tick < duration; tick++) {
            update(probe.maid);
            check(probe.maid.isUsingItem() && probe.eatEvents == 0, probe.label + ": no premature timed completion");
            check(
                probe.mainDuring + probe.offDuring + probe.mainAfter + probe.offAfter == 0,
                probe.label + ": no premature hand assignment");
        }
        update(probe.maid);
        check(!probe.maid.isUsingItem(), probe.label + ": native timer reaches normal completion");
    }

    private void update(EntityMaid maid) {
        maid.getRNG()
            .setSeed(0L);
        maid.onUpdate();
        this.manualTicks++;
    }

    private EntityMaid maid() {
        int x = 1100 + this.cases * 4;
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
        maid.setMaidBackpackId("small_backpack");
        maid.setHealth(maid.getMaxHealth() - 10.0F);
        check(this.world.spawnEntityInWorld(maid), "fixture maid joins actual world");
        this.fixtures.add(maid);
        return maid;
    }

    private void done(EntityMaid maid) {
        System.out.println(
            "MAID_MEAL_EQUIP_CASE_PASS mode=" + this.mode
                + " case="
                + (this.cases + 1)
                + " label="
                + this.active.label);
        this.active = null;
        this.world.removeEntity(maid);
        maid.setDead();
        this.cases++;
    }

    private static String handName(int hand) {
        return hand == MaidInventory.MAIN_HAND ? "main" : "off";
    }

    private static ItemStack tagged(Item item, int amount) {
        ItemStack stack = new ItemStack(item, amount);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("meal_equip_payload", "original");
        stack.setTagCompound(tag);
        return stack;
    }

    private static ItemStack firstStorage(IInventory inventory, Item item) {
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0 && stack.getItem() == item) return stack;
        }
        return null;
    }

    private static int countStorage(IInventory inventory, Item item) {
        int count = 0;
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0 && stack.getItem() == item) count += stack.stackSize;
        }
        return count;
    }

    private static boolean same(ItemStack first, ItemStack second) {
        return first == null ? second == null : second != null && ItemStack.areItemStacksEqual(first, second);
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
        private final int hand;
        private final int amount;
        private final ItemStack source;
        private final ItemStack remembered;
        private final int mutation;
        private final boolean potion;
        private final String label;
        private final ItemStack replacement = tagged(Items.arrow, 7);
        private int eatEvents;
        private int mainDuring;
        private int offDuring;
        private int mainAfter;
        private int offAfter;
        private ItemStack lastEquipStack;

        private Probe(EntityMaid maid, int hand, int amount, ItemStack source, ItemStack remembered, int mutation,
            boolean potion, String label) {
            this.maid = maid;
            this.hand = hand;
            this.amount = amount;
            this.source = source;
            this.remembered = remembered;
            this.mutation = mutation;
            this.potion = potion;
            this.label = label;
        }
    }
}
