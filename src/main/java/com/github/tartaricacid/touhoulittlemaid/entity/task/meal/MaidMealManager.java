package com.github.tartaricacid.touhoulittlemaid.entity.task.meal;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.meal.IMaidMeal;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream entity/task/meal/MaidMealManager — addons register directly during mod initialization. */
public final class MaidMealManager {

    public static final MaidMealManager INSTANCE = new MaidMealManager();

    private static final Map<MaidMealType, List<IMaidMeal>> MEALS = new EnumMap<>(MaidMealType.class);

    static {
        for (MaidMealType type : MaidMealType.values()) {
            MEALS.put(type, List.of(new DefaultMeal(type)));
        }
    }

    private MaidMealManager() {}

    public void addMaidMeal(MaidMealType type, IMaidMeal meal) {
        register(type, meal);
    }

    public static synchronized void register(MaidMealType type, IMaidMeal meal) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(meal, "meal");
        List<IMaidMeal> rules = new ArrayList<>(MEALS.get(type));
        rules.add(meal);
        MEALS.put(type, List.copyOf(rules));
    }

    public static synchronized List<IMaidMeal> getMaidMeals(MaidMealType type) {
        return MEALS.getOrDefault(type, List.of());
    }

    public static IMaidMeal findMeal(MaidMealType type, EntityMaid maid, ItemStack stack, int hand) {
        if (stack == null || stack.stackSize <= 0) {
            return null;
        }
        for (IMaidMeal meal : getMaidMeals(type)) {
            if (meal.canMaidEat(maid, stack, hand)) {
                return meal;
            }
        }
        return null;
    }

    /** Default-only probe used by upstream meal tasks before their registered-rule backpack scan. */
    public static boolean isDefaultMeal(MaidMealType type, ItemStack stack) {
        return stack != null && stack.stackSize > 0 && new DefaultMeal(type).canMaidEat(null, stack, IMaidMeal.NO_HAND);
    }

    private record DefaultMeal(MaidMealType type) implements IMaidMeal {

        @Override
        public boolean canMaidEat(EntityMaid maid, ItemStack stack, int hand) {
            // PORT: upstream default meals test isEdible plus blacklists, without nutrition/duration thresholds.
            return stack.getItem() instanceof ItemFood && switch (this.type) {
                case WORK_MEAL -> !GeneralConfig.matchesMealBlacklist(
                    stack,
                    GeneralConfig.maidWorkMealsBlockList,
                    GeneralConfig.maidWorkMealsBlockListRegex);
                case HEAL_MEAL -> !GeneralConfig.matchesMealBlacklist(
                    stack,
                    GeneralConfig.maidHealMealsBlockList,
                    GeneralConfig.maidHealMealsBlockListRegex);
                case HOME_MEAL -> !GeneralConfig.matchesMealBlacklist(
                    stack,
                    GeneralConfig.maidHomeMealsBlockList,
                    GeneralConfig.maidHomeMealsBlockListRegex);
            };
        }

        @Override
        public void onMaidEat(EntityMaid maid, ItemStack stack, int hand) {
            maid.startDefaultMeal(stack, hand, this.type);
        }

        @Override
        public boolean onMaidFinishEating(EntityMaid maid, ItemStack stack, int hand) {
            // A bauble may have started a different raw use action before the default rule's start.
            // Keep non-food actions on their normal completion path, including potion consumption.
            if (this.type != MaidMealType.HOME_MEAL || !(stack.getItem() instanceof ItemFood food)) {
                return false;
            }
            maid.consumeDefaultHomeMeal(stack, food);
            return true;
        }
    }
}
