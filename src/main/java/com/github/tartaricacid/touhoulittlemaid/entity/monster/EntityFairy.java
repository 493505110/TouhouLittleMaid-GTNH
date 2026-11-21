package com.github.tartaricacid.touhoulittlemaid.entity.monster;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIAttackOnCollide;
import net.minecraft.entity.ai.EntityAILookIdle;
import net.minecraft.entity.ai.EntityAISwimming;
import net.minecraft.entity.ai.EntityAIWander;
import net.minecraft.entity.ai.EntityAIWatchClosest;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

/**
 * PORT: upstream {@code entity/monster/EntityFairy.java}. Upstream flies with
 * a flying navigation and shoots danmaku; the 1.7.10 port flies by steering
 * straight at its target and fights in melee. The nineteen fairy skins,
 * random type and random baby flag are kept.
 */
public class EntityFairy extends EntityMob {

    private static final String FAIRY_TYPE_TAG = "FairyType";
    private static final int FAIRY_TYPE_COUNT = 18;
    private static final int DATA_FAIRY_TYPE = 20;

    public EntityFairy(World world) {
        super(world);
        setSize(0.6F, 1.5F);
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(20.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.25D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(1.5D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(35.0D);
        setHealth(20.0F);
        this.tasks.addTask(0, new EntityAISwimming(this));
        this.tasks.addTask(1, new EntityAIAttackOnCollide(this, EntityPlayer.class, 1.2D, true));
        this.tasks.addTask(3, new EntityAIWander(this, 1.0D));
        this.tasks.addTask(4, new EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        this.tasks.addTask(5, new EntityAILookIdle(this));
        this.targetTasks
            .addTask(1, new net.minecraft.entity.ai.EntityAINearestAttackableTarget(this, EntityPlayer.class, 0, true));
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_FAIRY_TYPE, (byte) 0);
        this.dataWatcher.addObject(21, (byte) 0);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
    }

    public int getFairyType() {
        return this.dataWatcher.getWatchableObjectByte(DATA_FAIRY_TYPE) & 255;
    }

    public void setFairyType(int type) {
        this.dataWatcher.updateObject(DATA_FAIRY_TYPE, (byte) (type % FAIRY_TYPE_COUNT));
    }

    public boolean isBabyFairy() {
        return this.dataWatcher.getWatchableObjectByte(21) != 0;
    }

    public void setBabyFairy(boolean baby) {
        this.dataWatcher.updateObject(21, (byte) (baby ? 1 : 0));
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        this.fallDistance = 0.0F;
        if (!this.worldObj.isRemote && this.ticksExisted == 1) {
            setFairyType(this.rand.nextInt(FAIRY_TYPE_COUNT));
            setBabyFairy(this.rand.nextInt(10) == 0);
            if (this.rand.nextInt(20) == 0) {
                setCustomNameTag("rick");
            }
        }
    }

    /**
     * Flies straight at the attack target; the vanilla ground navigation is
     * not usable in the air.
     */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        EntityLivingBase target = getAttackTarget();
        if (target != null) {
            double dx = target.posX - this.posX;
            double dy = target.posY + target.getEyeHeight() - (this.posY + this.height * 0.5D);
            double dz = target.posZ - this.posZ;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance > 2.0D && distance < 40.0D) {
                this.motionX += dx / distance * 0.06D;
                this.motionY += dy / distance * 0.06D;
                this.motionZ += dz / distance * 0.06D;
            }
            getLookHelper().setLookPositionWithEntity(target, 30.0F, 30.0F);
        }
        this.motionX *= 0.91D;
        this.motionY *= 0.91D;
        this.motionZ *= 0.91D;
        moveEntity(this.motionX, this.motionY, this.motionZ);
    }

    @Override
    public boolean attackEntityAsMob(net.minecraft.entity.Entity target) {
        return target.attackEntityFrom(DamageSource.causeMobDamage(this), 1.5F);
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (!this.worldObj.isRemote) {
            int count = 1 + this.rand.nextInt(this.isBabyFairy() ? 4 : 3);
            for (int i = 0; i < count; i++) {
                entityDropItem(new ItemStack(ModItems.POWER_POINT), 0.0F);
            }
        }
    }

    @Override
    protected String getLivingSound() {
        return "mob.bat.loop";
    }

    @Override
    protected String getHurtSound() {
        return "mob.bat.hurt";
    }

    @Override
    protected String getDeathSound() {
        return "mob.bat.death";
    }

    @Override
    protected boolean canDespawn() {
        return true;
    }

    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        // Loot goes through onDeath so the drop count matches upstream.
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound compound) {
        super.writeEntityToNBT(compound);
        compound.setInteger(FAIRY_TYPE_TAG, getFairyType());
        compound.setBoolean("IsBaby", isBabyFairy());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound compound) {
        super.readEntityFromNBT(compound);
        setFairyType(compound.getInteger(FAIRY_TYPE_TAG));
        setBabyFairy(compound.getBoolean("IsBaby"));
    }

    @Override
    protected net.minecraft.item.Item getDropItem() {
        return Items.glowstone_dust;
    }
}
