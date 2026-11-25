package com.github.tartaricacid.touhoulittlemaid.entity.projectile;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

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
        EntityLivingBase shooter = getThrower();
        Entity target = hit.entityHit;
        Entity living = target instanceof net.minecraft.entity.boss.EntityDragonPart part
            && part.entityDragonObj instanceof Entity dragon ? dragon : target;
        if (shooter != null && living instanceof EntityLivingBase victim
            && living != shooter
            && (!(shooter instanceof EntityMaid maid) || maid.getAttackList()
                .canAttack(maid, victim))) {
            DamageSource source = DamageSource.causeThrownDamage(this, shooter);
            if (hurtEnder) {
                if (living instanceof net.minecraft.entity.monster.EntityEnderman) {
                    source = DamageSource.causeMobDamage(shooter);
                } else
                    if (living instanceof net.minecraft.entity.boss.EntityDragon && shooter instanceof EntityMaid maid
                        && maid.getOwner() instanceof net.minecraft.entity.player.EntityPlayer owner) {
                            source = DamageSource.causePlayerDamage(owner);
                        }
            }
            boolean hurt = target.attackEntityFrom(source, damage);
            if (hurt && impeding > 0) {
                victim.addPotionEffect(
                    new net.minecraft.potion.PotionEffect(
                        net.minecraft.potion.Potion.moveSlowdown.id,
                        (20 + impeding * 10) * 20,
                        impeding));
            }
        }
        setDead();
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
