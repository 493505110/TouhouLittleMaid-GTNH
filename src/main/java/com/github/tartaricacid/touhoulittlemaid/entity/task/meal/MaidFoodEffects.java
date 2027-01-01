package com.github.tartaricacid.touhoulittlemaid.entity.task.meal;

import net.minecraft.init.Items;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidFoodRules;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.ObfuscationReflectionHelper;

public final class MaidFoodEffects {

    private MaidFoodEffects() {}

    public static boolean hasEffect(ItemFood food, int potionId) {
        // PORT: MaidBreathAirTask selects an effect by type even when its application chance is zero.
        return effectId(food) == potionId;
    }

    public static boolean hasHarmfulEffect(ItemFood food) {
        return isHarmfulPotion(getPotion(effectId(food)));
    }

    public static boolean isHarmfulPotion(Potion potion) {
        // PORT: Potion#isBadEffect is client-only in 1.7.10; the constructor flag exists on both sides.
        return potion != null && ObfuscationReflectionHelper
            .<Boolean, Potion>getPrivateValue(Potion.class, potion, "isBadEffect", "field_76418_K");
    }

    public static void apply(EntityMaid maid, ItemStack stack) {
        if (stack.getItem() == Items.golden_apple) {
            // PORT: 1.20 Foods.GOLDEN_APPLE and ENCHANTED_GOLDEN_APPLE, distinguished by metadata on 1.7.10.
            boolean enchanted = stack.getItemDamage() > 0;
            maid.addPotionEffect(new PotionEffect(Potion.regeneration.id, enchanted ? 400 : 100, 1));
            int absorptionLevel = enchanted ? 3 : 0;
            maid.addPotionEffect(new PotionEffect(Potion.field_76444_x.id, 2400, absorptionLevel));
            PotionEffect activeAbsorption = maid.getActivePotionEffect(Potion.field_76444_x);
            if (activeAbsorption != null && activeAbsorption.getAmplifier() == absorptionLevel) {
                // Vanilla 1.7.10 uses the merged amplifier for both removal and application.
                maid.setAbsorptionAmount(Math.max(maid.getAbsorptionAmount(), 4.0F * (absorptionLevel + 1)));
            }
            if (enchanted) {
                maid.addPotionEffect(new PotionEffect(Potion.resistance.id, 6000, 0));
                maid.addPotionEffect(new PotionEffect(Potion.fireResistance.id, 6000, 0));
            }
        } else if (stack.getItem() instanceof ItemFood food) {
            apply(maid, food);
        }
        MaidFoodRules.apply(maid, stack);
    }

    public static void apply(EntityMaid maid, ItemFood food) {
        int potionId = effectId(food);
        float probability = effectProbability(food);
        if (potionId <= 0 || potionId >= Potion.potionTypes.length || maid.worldObj.rand.nextFloat() >= probability) {
            return;
        }
        Potion potion = getPotion(potionId);
        if (potion != null) {
            int duration = effectDuration(food);
            int amplifier = effectAmplifier(food);
            maid.addPotionEffect(new PotionEffect(potionId, duration * 20, amplifier));
        }
    }

    private static Potion getPotion(int id) {
        return id > 0 && id < Potion.potionTypes.length ? Potion.potionTypes[id] : null;
    }

    private static int effectId(ItemFood food) {
        return ObfuscationReflectionHelper.getPrivateValue(ItemFood.class, food, "potionId", "field_77851_ca");
    }

    private static int effectDuration(ItemFood food) {
        return ObfuscationReflectionHelper.getPrivateValue(ItemFood.class, food, "potionDuration", "field_77850_cb");
    }

    private static int effectAmplifier(ItemFood food) {
        return ObfuscationReflectionHelper.getPrivateValue(ItemFood.class, food, "potionAmplifier", "field_77857_cc");
    }

    private static float effectProbability(ItemFood food) {
        return ObfuscationReflectionHelper
            .getPrivateValue(ItemFood.class, food, "potionEffectProbability", "field_77858_cd");
    }
}
