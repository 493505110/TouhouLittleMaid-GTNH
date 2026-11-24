package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code MaidRunAwayTask.entity(NEAREST_HOSTILE, 0.7f, false)}
 * inside {@code Activity.PANIC}, driven by {@code MaidPanicTask}.
 *
 * <p>
 * 1.7.10 has no brain memory, so {@link com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain}
 * tracks visible creepers and recent damage. This goal flees the sensed creeper
 * or attacker, with the nearest {@link IMob} as a fallback after damage.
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
        if (!canFlee()) {
            return false;
        }
        this.threat = findThreat();
        return this.threat != null;
    }

    @Override
    public boolean continueExecuting() {
        return canFlee() && this.threat != null
            && this.threat.isEntityAlive()
            && this.threat.worldObj == this.maid.worldObj
            && (this.maid.isPanicActive() || this.threat == this.maid.getBrain()
                .getNearestHostile());
    }

    private boolean canFlee() {
        return this.maid.getBrain()
            .getActivity() == MaidActivity.PANIC && !this.maid.isSitting() && this.maid.ridingEntity == null;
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
            double angle = this.maid.getRNG()
                .nextDouble() * Math.PI * 2;
            dx = Math.cos(angle);
            dz = Math.sin(angle);
            distance = 1;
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
        Entity creeper = this.maid.getBrain()
            .getNearestHostile();
        if (creeper != null) {
            return creeper;
        }
        Entity source = this.maid.getPanicSource();
        if (source != null && source != this.maid && source.isEntityAlive() && source.worldObj == this.maid.worldObj) {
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
