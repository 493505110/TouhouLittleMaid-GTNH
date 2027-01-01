package com.github.tartaricacid.touhoulittlemaid.entity.projectile;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;

/**
 * PORT: upstream {@code entity/projectile/EntityThrowPowerPoint}. On impact it
 * scatters 30-88 power points in the same value buckets as upstream.
 */
public class EntityThrowPowerPoint extends EntityThrowable {

    public EntityThrowPowerPoint(World world) {
        super(world);
        setSize(0.25F, 0.25F);
    }

    public EntityThrowPowerPoint(World world, EntityLivingBase thrower) {
        super(world, thrower);
        setSize(0.25F, 0.25F);
    }

    @Override
    protected float getGravityVelocity() {
        return 0.07F;
    }

    @Override
    protected float func_70182_d() {
        return 0.7F;
    }

    @Override
    protected float func_70183_g() {
        return -20.0F;
    }

    @Override
    protected void onImpact(MovingObjectPosition result) {
        if (this.worldObj.isRemote) {
            return;
        }
        this.worldObj.playAuxSFX(
            2002,
            MathHelper.floor_double(this.posX),
            MathHelper.floor_double(this.posY),
            MathHelper.floor_double(this.posZ),
            16389);
        int count = 30 + this.worldObj.rand.nextInt(30) + this.worldObj.rand.nextInt(30);
        EntityPowerPoint.scatter(this.worldObj, this.posX, this.posY, this.posZ, count);
        setDead();
    }
}
