package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code MaidRunAwayTask.entity(NEAREST_HOSTILE, 0.7f, false)}
 * inside {@code Activity.PANIC}, driven by {@code MaidPanicTask}.
 *
 * <p>
 * 1.7.10 has no brain memory, so {@link com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain}
 * raises a short panic window on damage and this behaviour walks away from the
 * attacker (or the nearest {@link IMob} when the attacker is gone).
 * </p>
 */
public class EntityAIMaidPanic extends EntityAIBase {

    private static final double SEARCH_RADIUS = 8.0D;
    private static final double FLEE_DISTANCE = 8.0D;
    private static final int REPATH_INTERVAL = 10;
    private static final double PANIC_SPEED = 0.7D;

    private final EntityMaid maid;
    private Entity threat;
    private int repathCooldown;

    public EntityAIMaidPanic(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (!this.maid.isPanicActive() || this.maid.isSitting() || this.maid.ridingEntity != null) {
            return false;
        }
        this.threat = findThreat();
        return this.threat != null;
    }

    @Override
    public boolean continueExecuting() {
        return this.maid.isPanicActive() && !this.maid.isSitting()
            && this.maid.ridingEntity == null
            && this.threat != null
            && this.threat.isEntityAlive();
    }

    @Override
    public void startExecuting() {
        this.repathCooldown = 0;
    }

    @Override
    public void updateTask() {
        if (this.threat == null) {
            return;
        }
        if (--this.repathCooldown > 0 && !this.maid.getNavigator()
            .noPath()) {
            return;
        }
        this.repathCooldown = REPATH_INTERVAL;
        double dx = this.maid.posX - this.threat.posX;
        double dz = this.maid.posZ - this.threat.posZ;
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 0.1D) {
            dx = this.maid.worldObj.rand.nextDouble() - 0.5D;
            dz = this.maid.worldObj.rand.nextDouble() - 0.5D;
            distance = Math.sqrt(dx * dx + dz * dz);
        }
        double targetX = this.maid.posX + dx / distance * FLEE_DISTANCE;
        double targetZ = this.maid.posZ + dz / distance * FLEE_DISTANCE;
        this.maid.getNavigator()
            .tryMoveToXYZ(targetX, MathHelper.floor_double(this.maid.posY), targetZ, PANIC_SPEED);
    }

    @Override
    public void resetTask() {
        this.threat = null;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private Entity findThreat() {
        Entity source = this.maid.getPanicSource();
        if (source != null && source != this.maid && source.isEntityAlive()) {
            return source;
        }
        List<Entity> entities = this.maid.worldObj.getEntitiesWithinAABBExcludingEntity(
            this.maid,
            this.maid.boundingBox.expand(SEARCH_RADIUS, 4.0D, SEARCH_RADIUS));
        Entity nearest = null;
        double nearestSq = Double.MAX_VALUE;
        for (Entity entity : entities) {
            if (!(entity instanceof IMob) || !entity.isEntityAlive()) {
                continue;
            }
            double distanceSq = this.maid.getDistanceSqToEntity(entity);
            if (distanceSq < nearestSq) {
                nearestSq = distanceSq;
                nearest = entity;
            }
        }
        return nearest;
    }
}
