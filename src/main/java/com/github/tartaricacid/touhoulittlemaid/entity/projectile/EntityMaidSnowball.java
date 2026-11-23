package com.github.tartaricacid.touhoulittlemaid.entity.projectile;

import net.minecraft.entity.projectile.EntitySnowball;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** A snowball thrown during play. 1.7.10's zero-damage hits still trigger hit reactions. */
public final class EntityMaidSnowball extends EntitySnowball {

    public EntityMaidSnowball(World world) {
        super(world);
    }

    public EntityMaidSnowball(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    @Override
    protected void onImpact(MovingObjectPosition impact) {
        if (!this.worldObj.isRemote) {
            this.worldObj.setEntityState(this, (byte) 3);
            setDead();
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void handleHealthUpdate(byte state) {
        if (state == 3) {
            for (int i = 0; i < 8; i++) {
                this.worldObj.spawnParticle("snowballpoof", this.posX, this.posY, this.posZ, 0, 0, 0);
            }
        } else {
            super.handleHealthUpdate(state);
        }
    }
}
