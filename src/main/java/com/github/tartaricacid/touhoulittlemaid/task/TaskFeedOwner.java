package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemFishFood;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFeedTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFeedOwner;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidFoodEffects;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

import cpw.mods.fml.common.registry.GameRegistry;

/**
 * PORT: upstream {@code TaskFeedOwner}.
 */
public class TaskFeedOwner implements IFeedTask {

    public static final String ID = "touhou_little_maid:feed_owner";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.cooked_beef);
    }

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public String getAmbientSound(EntityMaid maid) {
        return SoundUtil.environmentSound(maid, "mode.feed", 0.3F);
    }

    @Override
    public boolean isFood(ItemStack stack, EntityPlayer owner) {
        if (stack == null || stack.stackSize <= 0) {
            return false;
        }
        if (stack.getItem() == Items.milk_bucket) {
            return canCureHarmfulEffect(stack, owner);
        }
        if (isHoneyBottle(stack)) {
            // PORT: Et Futurum's honey bottle is an Item, not ItemFood, and only cures poison.
            return owner.isPotionActive(Potion.poison.id);
        }
        if (stack.getItem() instanceof ItemFishFood
            && ItemFishFood.FishType.func_150978_a(stack) == ItemFishFood.FishType.PUFFERFISH) {
            return false;
        }
        return stack.getItem() instanceof ItemFood food && !MaidFoodEffects.hasHarmfulEffect(food);
    }

    @Override
    public Priority getPriority(ItemStack stack, EntityPlayer owner) {
        if (stack.getItem() == Items.milk_bucket) {
            return Priority.HIGH;
        }
        if (isHoneyBottle(stack)) {
            return owner.isPotionActive(Potion.poison.id) ? Priority.HIGH : Priority.NONE;
        }
        // PORT: only ordinary GOLDEN_APPLE has the upstream low-health priority override.
        if (stack.getItem() == Items.golden_apple && stack.getItemDamage() == 0) {
            return owner.getHealth() * 2.0F < owner.getMaxHealth() ? Priority.HIGH : Priority.LOWEST;
        }
        if (stack.getItem() instanceof ItemFood food) {
            if (!owner.getFoodStats()
                .needFood()) {
                return Priority.LOWEST;
            }
            int missingHunger = 20 - owner.getFoodStats()
                .getFoodLevel();
            return food.func_150905_g(stack) >= missingHunger ? Priority.HIGH : Priority.LOW;
        }
        return Priority.NONE;
    }

    @Override
    public ItemStack feed(ItemStack stack, EntityPlayer owner) {
        if (stack.getItemUseAction() == EnumAction.drink) {
            owner.worldObj.playSoundAtEntity(
                owner,
                "random.drink",
                0.5F,
                0.9F + owner.getRNG()
                    .nextFloat() * 0.1F);
        }
        return stack.getItem()
            .onEaten(stack, owner.worldObj, owner);
    }

    private static boolean canCureHarmfulEffect(ItemStack stack, EntityPlayer owner) {
        for (Object effectObject : owner.getActivePotionEffects()) {
            PotionEffect effect = (PotionEffect) effectObject;
            int id = effect.getPotionID();
            if (id < 0 || id >= Potion.potionTypes.length) {
                continue;
            }
            Potion potion = Potion.potionTypes[id];
            if (MaidFoodEffects.isHarmfulPotion(potion) && effect.getDuration() > 60 && effect.isCurativeItem(stack)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isHoneyBottle(ItemStack stack) {
        return stack.getItem() == GameRegistry.findItem("etfuturum", "honey_bottle");
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidFeedOwner(maid, this);
    }
}
