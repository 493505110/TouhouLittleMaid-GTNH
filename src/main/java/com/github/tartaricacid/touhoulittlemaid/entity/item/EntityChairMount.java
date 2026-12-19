package com.github.tartaricacid.touhoulittlemaid.entity.item;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

// PORT: Et Futurum boats require living passengers. Keep the real chair in the vanilla Riding chain.
public final class EntityChairMount extends EntityLivingBase {

    public EntityChairMount(World world) {
        super(world);
        setSize(0.1F, 0.1F);
        noClip = true;
        setInvisible(true);
    }

    public static boolean hasEmptyChair(Entity boat) {
        return boat.riddenByEntity instanceof EntityChairMount mount
            && mount.riddenByEntity instanceof EntityChair chair
            && chair.riddenByEntity == null;
    }

    @Override
    public void onUpdate() {
        if (!worldObj.isRemote && (ridingEntity == null || ridingEntity.isDead
            || ridingEntity.riddenByEntity != this
            || !(riddenByEntity instanceof EntityChair)
            || riddenByEntity.isDead)) {
            if (ridingEntity != null && ridingEntity.riddenByEntity == this) {
                mountEntity(null);
            }
            setDead();
        }
    }

    @Override
    public double getMountedYOffset() {
        return 0;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }

    @Override
    public ItemStack getHeldItem() {
        return null;
    }

    @Override
    public ItemStack getEquipmentInSlot(int slot) {
        return null;
    }

    @Override
    public void setCurrentItemOrArmor(int slot, ItemStack stack) {}

    @Override
    public ItemStack[] getLastActiveItems() {
        return new ItemStack[5];
    }
}
