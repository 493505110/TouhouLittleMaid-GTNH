package com.github.tartaricacid.touhoulittlemaid.entity.item;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/** PORT: upstream entity/item/EntityExtinguishingAgent using a tracked 1.7.10 entity. */
public final class EntityExtinguishingAgent extends Entity {

    private static final int MAX_AGE = 60;
    private static final int EFFECT_DELAY = 5;

    private List<EntityMob> fireImmuneMonsters = List.of();

    public EntityExtinguishingAgent(World world) {
        super(world);
        setSize(0.2F, 0.2F);
    }

    public EntityExtinguishingAgent(World world, double x, double y, double z) {
        this(world);
        setPosition(x, y, z);
    }

    @Override
    protected void entityInit() {}

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.ticksExisted > MAX_AGE) {
            setDead();
            return;
        }
        if (!this.worldObj.isRemote && this.ticksExisted == EFFECT_DELAY) {
            removeBlockFire();
            removeEntityFire();
        }
        if (!this.worldObj.isRemote && this.ticksExisted % 5 == 0) {
            for (EntityMob monster : this.fireImmuneMonsters) {
                if (monster.isEntityAlive()) {
                    monster.attackEntityFrom(DamageSource.magic, 2.0F);
                }
            }
        }
        if (this.worldObj.isRemote) {
            spawnCloudParticles();
        }
        playSound("step.cloth", 2.0F - 1.8F * this.ticksExisted / MAX_AGE, 0.1F);
    }

    private void removeBlockFire() {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    int x = MathHelper.floor_double(this.posX) + dx;
                    int y = MathHelper.floor_double(this.posY) + dy;
                    int z = MathHelper.floor_double(this.posZ) + dz;
                    if (this.worldObj.blockExists(x, y, z)
                        && this.worldObj.getBlock(x, y, z) == net.minecraft.init.Blocks.fire) {
                        this.worldObj.setBlockToAir(x, y, z);
                    }
                }
            }
        }
    }

    private void removeEntityFire() {
        List<EntityLivingBase> nearby = this.worldObj
            .getEntitiesWithinAABB(EntityLivingBase.class, this.boundingBox.expand(2.0D, 1.0D, 2.0D));
        this.fireImmuneMonsters = this.worldObj
            .getEntitiesWithinAABB(EntityMob.class, this.boundingBox.expand(2.0D, 1.0D, 2.0D))
            .stream()
            .filter(Entity::isImmuneToFire)
            .toList();
        for (EntityLivingBase entity : nearby) {
            entity.extinguish();
        }
    }

    private void spawnCloudParticles() {
        for (int i = 0; i < 4; i++) {
            double x = this.posX + this.rand.nextDouble() * 2.0D - 1.0D;
            double y = this.posY + this.rand.nextDouble() / 2.0D;
            double z = this.posZ + this.rand.nextDouble() * 2.0D - 1.0D;
            this.worldObj.spawnParticle("cloud", x, y, z, 0.0D, 0.1D, 0.0D);
        }
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {}

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {}
}
