package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.compat.tconstruct.TConstructMeleeCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidAttack;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityExtinguishingAgent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.item.ToolDurability;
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
        return List.of(
            new Condition("assault_weapon", isWeapon(maid, maid.getHeldItem())),
            new Condition("extinguisher", hasExtinguisher(maid.getItemInHand(MaidInventory.OFF_HAND))));
    }

    public static boolean hasAssaultWeapon(EntityMaid maid) {
        return isAssaultWeapon(maid.getHeldItem());
    }

    @Override
    public boolean isWeapon(EntityMaid maid, ItemStack stack) {
        return isAssaultWeapon(stack);
    }

    private static boolean isAssaultWeapon(ItemStack stack) {
        if (TConstructMeleeCompat.isWeapon(stack)) {
            return TConstructMeleeCompat.isUsable(stack);
        }
        return stack != null && stack.stackSize > 0
            && stack.getAttributeModifiers()
                .containsKey(SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName());
    }

    private static boolean hasExtinguisher(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() == ModItems.EXTINGUISHER;
    }

    @Override
    public boolean hasExtraAttack(EntityMaid maid, Entity target) {
        return target.isImmuneToFire() && hasExtinguisher(maid.getItemInHand(MaidInventory.OFF_HAND));
    }

    @Override
    public boolean doExtraAttack(EntityMaid maid, Entity target) {
        ItemStack offhand = maid.getItemInHand(MaidInventory.OFF_HAND);
        if (maid.worldObj.isRemote || !target.isImmuneToFire() || !hasExtinguisher(offhand)) {
            return false;
        }
        for (EntityExtinguishingAgent existing : maid.worldObj
            .getEntitiesWithinAABB(EntityExtinguishingAgent.class, target.boundingBox.expand(1.5D, 1.0D, 1.5D))) {
            if (existing.isEntityAlive()) {
                return false;
            }
        }
        EntityExtinguishingAgent agent = new EntityExtinguishingAgent(
            maid.worldObj,
            target.posX,
            target.posY,
            target.posZ);
        // PORT: upstream TaskAttack#doExtraAttack reads the current offhand after entity joining callbacks.
        maid.worldObj.spawnEntityInWorld(agent);
        offhand = maid.getItemInHand(MaidInventory.OFF_HAND);
        if (offhand != null && offhand.stackSize > 0) {
            ToolDurability.hurtAndBreak(offhand, 1, maid);
            if (offhand.stackSize <= 0 && maid.getItemInHand(MaidInventory.OFF_HAND) == offhand) {
                maid.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.OFF_HAND, null);
            }
        }
        return true;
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
