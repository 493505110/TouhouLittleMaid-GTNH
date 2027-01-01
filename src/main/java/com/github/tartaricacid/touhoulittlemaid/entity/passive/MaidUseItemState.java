package com.github.tartaricacid.touhoulittlemaid.entity.passive;

import java.util.List;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemSoup;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAfterEatEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.IMaidMeal;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidFoodEffects;

/** MIT. PORT: upstream entity/passive/EntityMaid.java — 1.7.10 watcher-based use state and completion. */
final class MaidUseItemState {

    private final EntityMaid maid;
    private final int watcher;
    private ItemStack itemInUse;
    private IMaidMeal mealInUse;
    private int itemUseStartDuration;
    private int itemUseSequence;
    private long actionId;
    private boolean continuousItemUse;
    private int clientTicksUsingItem;
    private int clientItemUseMarker;
    private static final int NEW_ITEM_USE = Integer.MIN_VALUE;
    private static final int MAX_ITEM_USE_DURATION = Integer.MAX_VALUE >>> 2;

    MaidUseItemState(EntityMaid maid, int watcher) {
        this.maid = maid;
        this.watcher = watcher;
    }

    long getActionId() {
        return this.actionId;
    }

    void bindNewMealAction(IMaidMeal meal, long previousActionId) {
        // A rate check of an unchanged action cannot replace its completion rule. A nested rule
        // that started the current action has already bound it and retains that ownership.
        if (isUsingItem() && this.actionId != previousActionId && this.mealInUse == null) {
            this.mealInUse = meal;
        }
    }

    public boolean isUsingItem() {
        return (maid.getDataWatcher()
            .getWatchableObjectInt(watcher) & 3) != 0;
    }

    /** Tests the exact stack backing the server-side use action. */
    public boolean isUsingItem(ItemStack stack) {
        return stack != null && this.itemInUse == stack && isUsingItem();
    }

    public int getUsedItemHand() {
        return (maid.getDataWatcher()
            .getWatchableObjectInt(watcher) & 3) - 1;
    }

    public int getTicksUsingItem() {
        if (maid.worldObj.isRemote) {
            return this.clientTicksUsingItem;
        }
        int state = maid.getDataWatcher()
            .getWatchableObjectInt(watcher);
        return (state & 3) == 0 ? 0 : this.itemUseStartDuration - remainingUseTicks(state);
    }

    int getRemainingUseTicks() {
        int state = maid.getDataWatcher()
            .getWatchableObjectInt(watcher);
        return (state & 3) == 0 ? 0 : remainingUseTicks(state);
    }

    boolean start(int hand, int minimumDuration, boolean continuous) {
        ItemStack stack = maid.getItemInHand(hand);
        if (maid.worldObj.isRemote || isUsingItem() || stack == null || stack.stackSize <= 0) {
            return false;
        }
        int duration = Math.max(stack.getMaxItemUseDuration(), minimumDuration);
        if (duration > 0) {
            ++this.actionId;
            this.mealInUse = null;
            this.itemInUse = stack;
            this.itemUseStartDuration = Math.min(duration, MAX_ITEM_USE_DURATION);
            this.continuousItemUse = continuous;
            this.itemUseSequence ^= NEW_ITEM_USE;
            maid.getDataWatcher()
                .updateObject(watcher, (this.itemUseStartDuration << 2) | this.itemUseSequence | (hand + 1));
            return true;
        }
        return false;
    }

    void stop() {
        if (!maid.worldObj.isRemote) {
            maid.getDataWatcher()
                .updateObject(watcher, 0);
        }
        this.itemInUse = null;
        this.mealInUse = null;
        this.itemUseStartDuration = 0;
        this.continuousItemUse = false;
        this.clientTicksUsingItem = 0;
        this.clientItemUseMarker = 0;
    }

    void tick() {
        int state = maid.getDataWatcher()
            .getWatchableObjectInt(watcher);
        if (maid.worldObj.isRemote) {
            int marker = state & (NEW_ITEM_USE | 3);
            this.clientTicksUsingItem = marker == 0 ? 0
                : marker == this.clientItemUseMarker ? this.clientTicksUsingItem + 1 : 1;
            this.clientItemUseMarker = marker;
            return;
        }
        int hand = (state & 3) - 1;
        if (hand < 0) {
            return;
        }
        ItemStack stack = maid.getItemInHand(hand);
        // PORT: Forge IForgeItem's default canContinueUsing accepts the same item/damage/tags,
        // even when a new stack object or count is supplied. Custom modern overrides need a port bridge.
        if (stack != this.itemInUse && stack != null
            && stack.stackSize > 0
            && this.itemInUse != null
            && this.itemInUse.stackSize > 0
            && stack.isItemEqual(this.itemInUse)
            && ItemStack.areItemStackTagsEqual(stack, this.itemInUse)) {
            this.itemInUse = stack;
        }
        if (!maid.isEntityAlive() || stack == null || stack != this.itemInUse || stack.stackSize <= 0) {
            stop();
            return;
        }
        // PORT: upstream updateUsingItem consumes the integer attribute value each server tick.
        int speed = (int) maid.getEntityAttribute(EntityMaid.MAID_USE_ITEM_SPEED)
            .getAttributeValue();
        long remaining = (long) remainingUseTicks(state) - speed;
        if (remaining > 0 || this.continuousItemUse) {
            int bounded = (int) Math.clamp(remaining, 1L, MAX_ITEM_USE_DURATION);
            maid.getDataWatcher()
                .updateObject(watcher, (bounded << 2) | (state & (NEW_ITEM_USE | 3)));
        } else {
            IMaidMeal meal = this.mealInUse;
            int before = stack.stackSize;
            boolean completed = meal != null
                && (meal.onMaidFinishEating(maid, stack, hand) || maid.getItemInHand(hand) != stack
                    || stack.stackSize < before);
            if (!completed) {
                if (stack.getItem() instanceof ItemFood food) {
                    finishFood(hand, food);
                } else
                    if (stack.getItem() instanceof ItemPotion potion && !ItemPotion.isSplash(stack.getItemDamage())) {
                        finishPotion(hand, potion);
                    }
            }
            // PORT: native completion fires eat/finish callbacks while still using, then stops use.
            // EntityMaid#completeUsingItem restores the persistent hidden item only after that phase.
            stop();
            maid.finishUsingHandItems();
        }
    }

    private static int remainingUseTicks(int state) {
        return (state >>> 2) & MAX_ITEM_USE_DURATION;
    }

    private void finishFood(int hand, ItemFood food) {
        ItemStack consumed = finishFoodStack(maid.getItemInHand(hand), food, hand);
        maid.worldObj.playSoundAtEntity(maid, "random.burp", 0.5F, 1.0F);
        returnUseContainer(consumed, food instanceof ItemSoup ? Items.bowl : null);
    }

    void finishHomeFood(ItemStack meal, ItemFood food) {
        int hand = maid.getItemInHand(MaidInventory.MAIN_HAND) == meal ? MaidInventory.MAIN_HAND
            : maid.getItemInHand(MaidInventory.OFF_HAND) == meal ? MaidInventory.OFF_HAND : -1;
        ItemStack consumed = finishFoodStack(meal, food, hand);
        maid.playSound("random.eat", 0.6F, 1.0F);
        returnUseContainer(consumed, food instanceof ItemSoup ? Items.bowl : null);
    }

    private ItemStack finishFoodStack(ItemStack stack, ItemFood food, int hand) {
        // Preserve a consumed portion only for the 1.7.10 effect/container adapters.
        // Upstream EntityMaid#eat publishes the real food stack after its native shrink.
        ItemStack consumed = stack.copy();
        consumed.stackSize = 1;
        MaidFoodEffects.apply(maid, consumed);
        --stack.stackSize;
        MinecraftForge.EVENT_BUS.post(new MaidAfterEatEvent(maid, stack));
        if (hand >= 0) {
            if (food instanceof ItemSoup) {
                // A fresh bowl is a different native result, so its hand assignment still fires Equip.
                // Keep the port's existing separate inventory return of the soup bowl below.
                maid.getMaidInventory()
                    .setInventorySlotContents(hand, null);
            } else {
                // Same-result food never assigns a hand natively. Only normalize a consumed zero stack.
                maid.getMaidInventory()
                    .clearConsumedHand(hand, stack);
            }
        }
        return consumed;
    }

    private void finishPotion(int hand, ItemPotion potion) {
        ItemStack held = maid.getItemInHand(hand);
        // A nonempty native potion result is this same stack and performs no hand assignment.
        // Preserve the existing last-item result and container adapter when a fresh bottle is returned.
        ItemStack consumed = held.stackSize > 1 ? held.splitStack(1)
            : maid.getMaidInventory()
                .decrStackSize(hand, 1);
        maid.getMaidInventory()
            .markDirty();
        applyDrinkingPotion(consumed, potion);
        maid.playSound("random.drink", 0.5F, 1.0F);
        returnUseContainer(consumed, Items.glass_bottle);
    }

    public void applyDrinkingPotion(ItemStack stack, ItemPotion potion) {
        List<PotionEffect> effects = potion.getEffects(stack);
        if (effects != null) {
            for (PotionEffect effect : effects) {
                Potion type = Potion.potionTypes[effect.getPotionID()];
                if (type != null) {
                    if (type.isInstant()) {
                        type.performEffect(maid, effect.getAmplifier());
                    } else {
                        maid.addPotionEffect(new PotionEffect(effect));
                    }
                }
            }
        }
    }

    void returnUseContainer(ItemStack consumed, Item fallback) {
        ItemStack remainder = consumed.getItem()
            .getContainerItem(consumed);
        if (remainder == null) {
            Item configuredContainer = GeneralConfig.findConfiguredEatenReturnContainer(consumed);
            if (configuredContainer != null) {
                remainder = new ItemStack(configuredContainer);
            }
        }
        if (remainder == null && fallback != null) {
            remainder = new ItemStack(fallback);
        }
        if (remainder != null) {
            ItemStack excess = maid.getMaidInventory()
                .addItemStackToInventory(remainder);
            if (excess != null) {
                maid.dropUseRemainder(excess);
            }
        }
    }

}
