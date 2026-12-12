package com.github.tartaricacid.touhoulittlemaid.entity.monster;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAILookIdle;
import net.minecraft.entity.ai.EntityAINearestAttackableTarget;
import net.minecraft.entity.ai.EntityAISwimming;
import net.minecraft.entity.ai.EntityAIWander;
import net.minecraft.entity.ai.EntityAIWatchClosest;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;

/**
 * PORT: upstream {@code entity/monster/EntityFairy.java}. Upstream flies with
 * a flying navigation and shoots danmaku; the 1.7.10 port flies by steering
 * toward its target and fires aimed or fan-shaped danmaku. The eighteen fairy skins,
 * random type and random baby flag are kept.
 */
public class EntityFairy extends EntityMob {

    private static final String FAIRY_TYPE_TAG = "FairyType";
    private static final int FAIRY_TYPE_COUNT = 18;
    private static final int DATA_FAIRY_TYPE = 20;
    private static final int DATA_BABY = 21;
    private static final int PLAYER_KILL_CREDIT_TICKS = 100;
    private int attackTicks;
    private EntityPlayer creditedPlayer;
    private int lastCreditedHitTick;

    public EntityFairy(World world) {
        super(world);
        setSize(0.6F, 1.5F);
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(20.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.25D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(1.5D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(35.0D);
        setHealth(20.0F);
        this.tasks.addTask(0, new EntityAISwimming(this));
        this.tasks.addTask(3, new EntityAIWander(this, 1.0D));
        this.tasks.addTask(4, new FairyWatchClosest(this, EntityPlayer.class, 8.0F));
        this.tasks.addTask(5, new FairyWatchClosest(this, EntityMaid.class, 8.0F));
        this.tasks.addTask(6, new EntityAILookIdle(this));
        this.targetTasks.addTask(1, new EntityAINearestAttackableTarget(this, EntityPlayer.class, 0, true));
        // PORT: upstream FairyNearestAttackableTargetGoal uses a server-side entity type tag.
        this.targetTasks.addTask(
            3,
            new EntityAINearestAttackableTarget(
                this,
                EntityLivingBase.class,
                5,
                true,
                false,
                entity -> GeneralConfig.isFairyAttackTarget(entity) && entity instanceof EntityLivingBase living
                    && !isOnSameTeam(living)
                    && getDistanceSqToEntity(living)
                        <= Math.pow(getEntityAttribute(SharedMonsterAttributes.followRange).getAttributeValue(), 2)));
    }

    @Override
    protected boolean isAIEnabled() {
        return true;
    }

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (worldObj.isRemote) {
            return;
        }
        EntityLivingBase target = getAttackTarget();
        if (target == null || !target.isEntityAlive()
            || target instanceof EntityPlayer player && player.capabilities.disableDamage) {
            attackTicks = 0;
            setAttackTarget(null);
            return;
        }
        // PORT: upstream FairyAttackGoal charges inside six blocks, including an already occluded target.
        if (getDistanceSqToEntity(target) < 36) {
            getNavigator().clearPathEntity();
            this.motionY = 0.0D;
            if (++attackTicks > 20) {
                float factor = 1 - (float) Math.sqrt(getDistanceSqToEntity(target)) / 6;
                float base = worldObj.difficultySetting == net.minecraft.world.EnumDifficulty.HARD ? 2
                    : worldObj.difficultySetting == net.minecraft.world.EnumDifficulty.NORMAL ? 1.5F : 1;
                int count = rand.nextFloat() <= 0.9F ? 1 : 3;
                com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityDanmaku.fire(
                    this,
                    target,
                    count,
                    Math.PI / 6,
                    0.2F * (factor + 1),
                    base + factor + (count == 1 ? 0 : 0.5F),
                    0.2F,
                    getHeldItem());
                attackTicks = 0;
            }
        } else {
            attackTicks = 0;
        }
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_FAIRY_TYPE, (byte) 0);
        this.dataWatcher.addObject(DATA_BABY, (byte) 0);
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
        return this.dataWatcher.getWatchableObjectByte(DATA_BABY) != 0;
    }

    public void setBabyFairy(boolean baby) {
        this.dataWatcher.updateObject(DATA_BABY, (byte) (baby ? 1 : 0));
    }

    // PORT: upstream onSyncedDataUpdated/getScale refresh the physical dimensions on both sides.
    @Override
    public void func_145781_i(int id) {
        super.func_145781_i(id);
        if (id == DATA_BABY) {
            double x = this.posX;
            double y = this.posY;
            double z = this.posZ;
            float scale = isBabyFairy() ? 0.75F : 1.0F;
            // Native setSize moves a grown server entity through the world. Only resize here;
            // supplying the target width first suppresses that branch while retaining its size enum update.
            this.width = 0.6F * scale;
            setSize(this.width, 1.5F * scale);
            // Native setSize anchors the old minimum corner; recenter the resized box on the entity.
            setPosition(x, y, z);
        }
    }

    @Override
    public float getEyeHeight() {
        // PORT: upstream getStandingEyeHeight subtracts 0.1 after vanilla uses the scaled dimensions.
        return super.getEyeHeight() - (isBabyFairy() ? 0.1F : 0.0F);
    }

    @Override
    public int getTotalArmorValue() {
        // PORT: upstream createFairyAttributes adds ARMOR=1; 1.7.10 uses the native armor-value hook.
        return super.getTotalArmorValue() + 1;
    }

    @Override
    public void onUpdate() {
        if (this.creditedPlayer != null && this.ticksExisted - this.lastCreditedHitTick > PLAYER_KILL_CREDIT_TICKS) {
            this.creditedPlayer = null;
        }
        super.onUpdate();
        this.fallDistance = 0.0F;
    }

    @Override
    public boolean getCanSpawnHere() {
        if (GeneralConfig.isFairySpawnDimensionBlocked(worldObj.provider) || !super.getCanSpawnHere()) {
            return false;
        }
        int range = GeneralConfig.scarecrowRange;
        return worldObj.isRemote || range <= 0
            || !ScarecrowIndex.isProtected(
                worldObj,
                MathHelper.floor_double(posX),
                MathHelper.floor_double(posY),
                MathHelper.floor_double(posZ),
                range);
    }

    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        setFairyType(this.rand.nextInt(FAIRY_TYPE_COUNT));
        setBabyFairy(this.rand.nextInt(10) == 0);
        if (this.rand.nextInt(20) == 0) {
            setCustomNameTag("rick");
        }
        return super.onSpawnWithEgg(data);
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
            if (distance < 40.0D && (getDistanceSqToEntity(target) >= 36.0D || !canEntityBeSeen(target))) {
                // PORT: upstream setBaby adds 0.2 MULTIPLY_BASE to FLYING_SPEED, absent in 1.7.10.
                // Scale the steering acceleration so the legacy flyer's terminal speed also grows by 20%.
                double acceleration = 0.06D * (isBabyFairy() ? 1.2D : 1.0D);
                this.motionX += dx / distance * acceleration;
                this.motionY += dy / distance * acceleration;
                this.motionZ += dz / distance * acceleration;
            }
            if (isCollidedHorizontally) {
                this.motionY = Math.min(0.35D, this.motionY + 0.1D);
            }
            getLookHelper().setLookPositionWithEntity(target, 30.0F, 30.0F);
        }
        this.motionX *= 0.91D;
        this.motionY *= 0.91D;
        this.motionZ *= 0.91D;
        moveEntity(this.motionX, this.motionY, this.motionZ);
    }

    @Override
    public boolean attackEntityAsMob(Entity target) {
        return target.attackEntityFrom(DamageSource.causeMobDamage(this), 1.5F);
    }

    // PORT: BaseAdvancement.generateAltar — Forge 1.20 credits recent players and owners of tamed attackers.
    @Override
    protected void damageEntity(DamageSource source, float amount) {
        super.damageEntity(source, amount);
        // As in 1.20, a hit that reached damage processing can earn credit even if health is unchanged.
        Entity attacker = source.getEntity();
        if (attacker instanceof EntityTameable tameable && tameable.isTamed()) {
            attacker = tameable.getOwner();
        } else if (!(attacker instanceof EntityPlayer)) {
            return;
        }
        this.creditedPlayer = attacker instanceof EntityPlayer player ? player : null;
        this.lastCreditedHitTick = this.ticksExisted;
    }

    @Override
    public void onDeath(DamageSource source) {
        boolean alreadyDead = this.dead;
        super.onDeath(source);
        if (!worldObj.isRemote && !alreadyDead && this.dead) {
            MaidAchievements.KILL_MAID_FAIRY.award(this.creditedPlayer);
            this.creditedPlayer = null;
        }
    }

    @Override
    protected void onDeathUpdate() {
        super.onDeathUpdate();
        if (!this.worldObj.isRemote && this.deathTime == 20
            && this.worldObj.getGameRules()
                .getGameRuleBooleanValue("doMobLoot")) {
            double reward = GeneralConfig.maidFairyPowerPoint * 100;
            int value = (int) (this.isBabyFairy() ? reward * 2 : reward);
            EntityPowerPoint.scatter(this.worldObj, this.posX, this.posY, this.posZ, value);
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
        // Power orbs scatter at the end of the death animation.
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

    /** PORT: upstream LookAtPlayerGoal applies non-combat visibility filters before nearest-target selection. */
    private static final class FairyWatchClosest extends EntityAIWatchClosest {

        private final EntityLiving watcher;
        private final Class<? extends EntityLivingBase> watchedClass;
        private final double maxDistance;

        private FairyWatchClosest(EntityLiving watcher, Class<? extends EntityLivingBase> watchedClass,
            float maxDistance) {
            super(watcher, watchedClass, maxDistance);
            this.watcher = watcher;
            this.watchedClass = watchedClass;
            this.maxDistance = maxDistance;
        }

        @Override
        public boolean shouldExecute() {
            if (this.watcher.getRNG()
                .nextFloat() >= 0.02F) {
                return false;
            }
            this.closestEntity = null;
            double nearest = Double.MAX_VALUE;
            // PORT: upstream non-player lookup inflates by (range, 3, range); the vertical radius is fixed at 3.
            List<?> candidates = this.watchedClass == EntityPlayer.class ? this.watcher.worldObj.playerEntities
                : this.watcher.worldObj.getEntitiesWithinAABB(
                    this.watchedClass,
                    this.watcher.boundingBox.expand(this.maxDistance, 3.0D, this.maxDistance));
            for (Object value : candidates) {
                EntityLivingBase candidate = (EntityLivingBase) value;
                // 1.7.10 has no spectator mode; alive is the remaining canBeSeenByAnyone condition.
                if (candidate == this.watcher || !candidate.isEntityAlive() || ridesWatcher(candidate)) {
                    continue;
                }
                // PORT: TargetingConditions uses feet-to-feet range; nearest selection uses the observer eye Y.
                double rangeDistance = candidate.getDistanceSq(this.watcher.posX, this.watcher.posY, this.watcher.posZ);
                double eyeY = this.watcher.posY + this.watcher.getEyeHeight();
                double distance = candidate.getDistanceSq(this.watcher.posX, eyeY, this.watcher.posZ);
                double range = visibilityRange(candidate);
                if (rangeDistance <= range * range && distance < nearest
                    && this.watcher.getEntitySenses()
                        .canSee(candidate)) {
                    nearest = distance;
                    this.closestEntity = candidate;
                }
            }
            return this.closestEntity != null;
        }

        private boolean ridesWatcher(EntityLivingBase candidate) {
            if (this.watchedClass != EntityPlayer.class) {
                return false;
            }
            for (Entity vehicle = candidate.ridingEntity; vehicle != null; vehicle = vehicle.ridingEntity) {
                if (vehicle == this.watcher) {
                    return true;
                }
            }
            return false;
        }

        private double visibilityRange(EntityLivingBase candidate) {
            double visibility = candidate.isSneaking() ? 0.8D : 1.0D;
            if (candidate.isInvisible()) {
                int armor = 0;
                for (int slot = 1; slot <= 4; slot++) {
                    ItemStack stack = candidate.getEquipmentInSlot(slot);
                    if (stack != null && stack.stackSize > 0) {
                        armor++;
                    }
                }
                visibility *= 0.7D * Math.max(0.1F, armor / 4.0F);
            }
            // Upstream's special head-item factors apply only to vanilla observer types, never a fairy.
            return Math.max(2.0D, this.maxDistance * visibility);
        }
    }
}
