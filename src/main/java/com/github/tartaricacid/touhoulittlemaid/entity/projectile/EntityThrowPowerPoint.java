package com.github.tartaricacid.touhoulittlemaid.entity.projectile;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;

/**
 * PORT: upstream {@code entity/projectile/EntityThrowPowerPoint}. On impact it
 * scatters 30-89 power points in the same value buckets as upstream.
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
    protected void onImpact(MovingObjectPosition result) {
        if (this.worldObj.isRemote) {
            return;
        }
        this.worldObj
            .playSoundEffect(this.posX, this.posY, this.posZ, "random.pop", 0.5F, 1.0F + this.rand.nextFloat() * 0.4F);
        int count = 30 + this.rand.nextInt(30) + this.rand.nextInt(30);
        while (count > 0) {
            int value = EntityPowerPoint.getPowerValue(count);
            count -= value;
            this.worldObj
                .spawnEntityInWorld(new EntityPowerPoint(this.worldObj, this.posX, this.posY, this.posZ, value));
        }
        setDead();
    }
}
