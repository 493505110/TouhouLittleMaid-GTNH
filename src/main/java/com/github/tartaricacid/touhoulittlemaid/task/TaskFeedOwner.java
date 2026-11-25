package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFeedTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFeedOwner;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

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
            return hasHarmfulEffect(owner);
        }
        if (stack.getItem() == Items.golden_apple) {
            return owner.getHealth() * 2.0F < owner.getMaxHealth();
        }
        return stack.getItem() instanceof ItemFood && stack.getItem() != Items.rotten_flesh
            && stack.getItem() != Items.poisonous_potato
            && stack.getItem() != Items.spider_eye;
    }

    @Override
    public Priority getPriority(ItemStack stack, EntityPlayer owner) {
        if (stack.getItem() == Items.milk_bucket
            || stack.getItem() == Items.golden_apple && owner.getHealth() * 2.0F < owner.getMaxHealth()) {
            return Priority.HIGH;
        }
        if (stack.getItem() == Items.golden_apple || !owner.getFoodStats()
            .needFood()) {
            return Priority.LOWEST;
        }
        return Priority.LOW;
    }

    @Override
    public ItemStack feed(ItemStack stack, EntityPlayer owner) {
        return stack.getItem()
            .onEaten(stack, owner.worldObj, owner);
    }

    private static boolean hasHarmfulEffect(EntityPlayer owner) {
        for (Object effectObject : owner.getActivePotionEffects()) {
            PotionEffect effect = (PotionEffect) effectObject;
            Potion potion = Potion.potionTypes[effect.getPotionID()];
            if (potion != null && potion.isBadEffect()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidFeedOwner(maid, this);
    }
}
