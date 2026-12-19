package com.github.tartaricacid.touhoulittlemaid.entity.projectile;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityDragonPart;
import net.minecraft.entity.monster.EntityEnderman;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream entity/projectile/DanmakuShoot — vanilla swept entity/block collision.
public class EntityDanmaku extends EntityThrowable {

    private static final int MAX_TICKS_EXISTED = 200;
    private static final int DATA_TYPE = 16;
    private static final int DATA_COLOR = 17;

    private float damage = 2.0F;
    private int age;
    private int impeding;
    private boolean hurtEnder;

    public EntityDanmaku(World world) {
        super(world);
    }

    public static boolean fire(EntityLivingBase shooter, EntityLivingBase target, int count, double spread, float speed,
        float damage) {
        return fire(shooter, target, count, spread, speed, damage, shooter.getHeldItem());
    }

    public static boolean fire(EntityLivingBase shooter, EntityLivingBase target, int count, double spread, float speed,
        float damage, ItemStack weapon) {
        return fire(shooter, target, count, spread, speed, damage, 0.1F, weapon);
    }

    public static boolean fire(EntityLivingBase shooter, EntityLivingBase target, int count, double spread, float speed,
        float damage, float inaccuracy, ItemStack weapon) {
        double dx = target.posX - shooter.posX;
        double dz = target.posZ - shooter.posZ;
        double dy = target.posY + target.height * 0.55D - (shooter.posY + shooter.getEyeHeight() - 0.1D);
        DanmakuType type = DanmakuType.random(shooter.getRNG());
        DanmakuColor color = DanmakuColor.random(shooter.getRNG());
        boolean fired = false;
        for (int i = 0; i < count; i++) {
            double angle = count > 1 ? spread * (i / (count - 1.0D) - 0.5D) : 0.0D;
            EntityDanmaku shot = new EntityDanmaku(shooter.worldObj, shooter, damage, weapon);
            shot.setAppearance(type, color);
            shot.setThrowableHeading(
                dx * Math.cos(angle) - dz * Math.sin(angle),
                dy,
                dx * Math.sin(angle) + dz * Math.cos(angle),
                speed,
                inaccuracy);
            fired |= shooter.worldObj.spawnEntityInWorld(shot);
        }
        return fired;
    }

    private EntityDanmaku(World world, EntityLivingBase shooter, float damage, ItemStack weapon) {
        super(world, shooter);
        this.damage = damage;
        impeding = com.github.tartaricacid.touhoulittlemaid.item.enchantment.ModEnchantments
            .level(weapon, com.github.tartaricacid.touhoulittlemaid.item.enchantment.ModEnchantments.IMPEDING);
        hurtEnder = com.github.tartaricacid.touhoulittlemaid.item.enchantment.ModEnchantments
            .level(weapon, com.github.tartaricacid.touhoulittlemaid.item.enchantment.ModEnchantments.ENDERS_ENDER) > 0;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(DATA_TYPE, (byte) DanmakuType.PELLET.ordinal());
        dataWatcher.addObject(DATA_COLOR, (byte) DanmakuColor.RED.ordinal());
    }

    private void setAppearance(DanmakuType type, DanmakuColor color) {
        dataWatcher.updateObject(DATA_TYPE, (byte) type.ordinal());
        dataWatcher.updateObject(DATA_COLOR, (byte) color.ordinal());
    }

    public DanmakuType getDanmakuType() {
        return DanmakuType.getType(dataWatcher.getWatchableObjectByte(DATA_TYPE));
    }

    public DanmakuColor getColor() {
        return DanmakuColor.getColor(dataWatcher.getWatchableObjectByte(DATA_COLOR));
    }

    @Override
    protected float getGravityVelocity() {
        return 0.0F;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (++age > MAX_TICKS_EXISTED && !worldObj.isRemote) {
            setDead();
        }
    }

    @Override
    protected void onImpact(MovingObjectPosition hit) {
        if (worldObj.isRemote) {
            return;
        }
        if (hit.typeOfHit == MovingObjectType.BLOCK && worldObj.getBlock(hit.blockX, hit.blockY, hit.blockZ)
            .getCollisionBoundingBoxFromPool(worldObj, hit.blockX, hit.blockY, hit.blockZ) == null) {
            hit = sweepPastPassableBlock();
            if (hit == null) {
                return;
            }
        }
        if (hit.typeOfHit == MovingObjectType.BLOCK) {
            setDead();
            return;
        }
        EntityLivingBase shooter = getThrower();
        Entity target = hit.entityHit;
        Entity victim = target instanceof EntityDragonPart part && part.entityDragonObj instanceof Entity dragon
            ? dragon
            : target;
        if (shooter == null || victim == null || victim == shooter) {
            return;
        }
        if (!(shooter instanceof EntityTameable tameable) || !ignoresImpact(tameable, victim)) {
            target.attackEntityFrom(getDamageSource(shooter, victim), damage);
            if (impeding > 0 && victim instanceof EntityLivingBase living) {
                living.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, (20 + impeding * 10) * 20, impeding));
            }
        }
        setDead();
    }

    // EntityThrowable clipped its entity ray at the passable block. Sweep again to the first solid collision.
    private MovingObjectPosition sweepPastPassableBlock() {
        Vec3 end = Vec3.createVectorHelper(posX + motionX, posY + motionY, posZ + motionZ);
        MovingObjectPosition nearestHit = worldObj
            .func_147447_a(Vec3.createVectorHelper(posX, posY, posZ), end, false, true, false);
        Vec3 start = Vec3.createVectorHelper(posX, posY, posZ);
        Vec3 limit = nearestHit == null ? end : nearestHit.hitVec;
        EntityLivingBase shooter = getThrower();
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (Entity entity : worldObj.getEntitiesWithinAABBExcludingEntity(
            this,
            boundingBox.addCoord(motionX, motionY, motionZ)
                .expand(1.0D, 1.0D, 1.0D))) {
            if (!entity.canBeCollidedWith() || (entity == shooter && age < 4)) {
                continue;
            }
            MovingObjectPosition intercept = entity.boundingBox.expand(0.3F, 0.3F, 0.3F)
                .calculateIntercept(start, limit);
            if (intercept != null) {
                double distance = start.squareDistanceTo(intercept.hitVec);
                if (distance < nearestDistance) {
                    nearestDistance = distance;
                    nearestHit = new MovingObjectPosition(entity);
                }
            }
        }
        return nearestHit;
    }

    private boolean ignoresImpact(EntityTameable shooter, Entity victim) {
        if (shooter instanceof EntityMaid && victim instanceof EntityPlayer) {
            return true;
        }
        String owner = shooter.func_152113_b();
        if (victim instanceof EntityTameable pet && owner != null
            && !owner.isEmpty()
            && owner.equals(pet.func_152113_b())) {
            return true;
        }
        return (victim instanceof EntityLivingBase living && shooter.isOnSameTeam(living))
            || GeneralConfig.ignoresMaidRangedHit(victim);
    }

    private DamageSource getDamageSource(EntityLivingBase shooter, Entity victim) {
        if (hurtEnder && victim instanceof EntityEnderman) {
            return DamageSource.causeMobDamage(shooter);
        }
        if (hurtEnder && victim instanceof EntityDragon
            && shooter instanceof EntityMaid maid
            && maid.getOwner() instanceof EntityPlayer owner) {
            // Vanilla dragon parts only accept player damage or explosions. Retain the bullet for kill credit.
            return new EntityDamageSourceIndirect("player", this, owner);
        }
        return DamageSource.causeThrownDamage(this, shooter);
    }

    @Override
    public boolean writeToNBTOptional(NBTTagCompound tag) {
        // PORT: EntityDanmaku.TYPE.noSave(). Keep reading existing chunks and explicit NBT snapshots.
        return false;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setFloat("DanmakuDamage", damage);
        tag.setInteger("DanmakuAge", age);
        tag.setInteger("Impeding", impeding);
        tag.setBoolean("HurtEnder", hurtEnder);
        tag.setByte("DanmakuType", (byte) getDanmakuType().ordinal());
        tag.setByte("DanmakuColor", (byte) getColor().ordinal());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        damage = tag.getFloat("DanmakuDamage");
        age = tag.getInteger("DanmakuAge");
        impeding = Math.max(0, Math.min(4, tag.getInteger("Impeding")));
        hurtEnder = tag.getBoolean("HurtEnder");
        setAppearance(
            DanmakuType.getType(tag.getByte("DanmakuType")),
            DanmakuColor.getColor(tag.getByte("DanmakuColor")));
    }
}
