package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.List;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidAttack;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

/**
 * PORT: upstream {@code TaskAttack}.
 */
public class TaskAttack implements IAttackTask {

    public static final String ID = "touhou_little_maid:attack";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.diamond_sword);
    }

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public String getAmbientSound(EntityMaid maid) {
        return SoundUtil.attackSound(maid, "mode.attack", 0.5F);
    }

    @Override
    public List<Condition> getConditions(EntityMaid maid) {
        return List.of(new Condition("assault_weapon", hasAssaultWeapon(maid)));
    }

    public static boolean hasAssaultWeapon(EntityMaid maid) {
        ItemStack held = maid.getHeldItem();
        return held != null && held.stackSize > 0
            && held.getAttributeModifiers()
                .containsKey(SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName());
    }

    @Override
    public boolean canWorkWhileRiding() {
        return true;
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidAttack(maid);
    }

}
