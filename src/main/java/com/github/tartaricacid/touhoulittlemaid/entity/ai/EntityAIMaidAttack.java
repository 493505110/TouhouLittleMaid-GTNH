package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;

/**
 * PORT: upstream {@code TaskAttack} / {@code MaidMeleeAttack}. Uses 1.7.10
 * entity senses and navigation to find and pursue reachable hostiles.
 */
public class EntityAIMaidAttack extends EntityAIBase {

    private static final int REPATH_INTERVAL = 10;

    private final EntityMaid maid;
    private EntityLivingBase target;
    private PathEntity initialPath;
    private int scanCooldown;
    private int attackCooldown;
    private int repathCooldown;

    public EntityAIMaidAttack(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (!canFight() || --this.scanCooldown > 0) {
            return false;
        }
        this.scanCooldown = 4;
        return findTarget();
    }

    @Override
    public void startExecuting() {
        this.maid.setAttackTarget(this.target);
        if (this.initialPath != null) {
            this.maid.getNavigator()
                .setPath(this.initialPath, EntityMaid.TASK_SPEED);
        }
        this.initialPath = null;
        this.repathCooldown = REPATH_INTERVAL;
    }

    @Override
    public boolean continueExecuting() {
        return this.target != null && canFight()
            && isValidTarget(this.target)
            && (this.maid.ridingEntity == null || isWithinRidingCombatRange(this.target));
    }

    @Override
    public void updateTask() {
        this.maid.getLookHelper()
            .setLookPositionWithEntity(this.target, 10.0F, this.maid.getVerticalFaceSpeed());
        if (this.attackCooldown > 0) {
            --this.attackCooldown;
        }
        if (isWithinReach(this.target)) {
            this.maid.getNavigator()
                .clearPathEntity();
            this.repathCooldown = 0;
            if (this.attackCooldown == 0) {
                this.maid.attackEntityAsMob(this.target);
                this.attackCooldown = this.maid.getMeleeAttackCooldownTicks();
            }
        } else if (this.maid.ridingEntity == null && --this.repathCooldown <= 0) {
            this.repathCooldown = REPATH_INTERVAL;
            refreshPath();
        }
    }

    @Override
    public void resetTask() {
        this.target = null;
        this.initialPath = null;
        this.maid.setAttackTarget(null);
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private boolean canFight() {
        boolean armed = this.maid.getTask() instanceof IAttackTask attackTask
            ? attackTask.isWeapon(this.maid, this.maid.getHeldItem())
            : TaskAttack.hasAssaultWeapon(this.maid);
        return armed && !this.maid.isSitting()
            && this.maid.isWithinHomeDistanceCurrentPosition()
            && staysNearOwner(this.maid);
    }

    private boolean staysNearOwner(EntityLivingBase entity) {
        EntityLivingBase owner = this.maid.getOwner();
        return this.maid.isHomeMode() || owner == null
            || !owner.isEntityAlive()
            || owner.dimension != this.maid.dimension
            || owner.getDistanceSqToEntity(entity) <= EntityAIMaidFollowOwner.teleportDistanceSq();
    }

    private boolean isValidTarget(EntityLivingBase candidate) {
        return this.maid.canAttackTarget(candidate) && this.maid.isWithinHome(candidate)
            && isWithinTaskAttackRange(candidate);
    }

    // PORT: upstream TaskAttack#farAway uses the owner outside home mode, otherwise the maid.
    private boolean isWithinTaskAttackRange(EntityLivingBase candidate) {
        EntityLivingBase owner = this.maid.getOwner();
        EntityLivingBase center = !this.maid.isHomeMode() && owner != null ? owner : this.maid;
        float radius = this.maid.getTask()
            .searchRadius(this.maid);
        return center.getDistanceSqToEntity(candidate) <= (double) radius * radius;
    }

    private boolean isWithinReach(EntityLivingBase candidate) {
        return this.maid.getDistanceSqToEntity(candidate) <= this.maid.getMeleeAttackReachSquared()
            && this.maid.getEntitySenses()
                .canSee(candidate);
    }

    private boolean isWithinRidingCombatRange(EntityLivingBase candidate) {
        return isWithinReach(candidate) || this.maid.getShield()
            .canGuardAgainst(candidate);
    }

    private PathEntity findPathTo(EntityLivingBase candidate) {
        PathEntity path = this.maid.getNavigator()
            .getPathToEntityLiving(candidate);
        return pathEndsWithinReach(path, candidate) ? path : null;
    }

    private void refreshPath() {
        PathNavigate navigator = this.maid.getNavigator();
        if (!navigator.noPath() && pathEndsWithinReach(navigator.getPath(), this.target)) {
            return;
        }
        PathEntity path = this.maid.getEntitySenses()
            .canSee(this.target) ? findPathTo(this.target) : null;
        if (path == null || !navigator.setPath(path, EntityMaid.TASK_SPEED)) {
            this.target = null;
        }
    }

    private boolean pathEndsWithinReach(PathEntity path, EntityLivingBase candidate) {
        if (path == null || path.getFinalPathPoint() == null) {
            return false;
        }
        // PathNavigate also returns partial paths. The last step has to bring
        // the maid within striking distance, including the vertical distance.
        Vec3 end = path.getVectorFromIndex(this.maid, path.getCurrentPathLength() - 1);
        return candidate.getDistanceSq(end.xCoord, end.yCoord, end.zCoord) <= this.maid.getMeleeAttackReachSquared();
    }

    private boolean findTarget() {
        List<EntityLivingBase> candidates = this.maid.getBrain()
            .getMemory(MaidBrain.NEARBY_LIVING)
            .orElse(List.of());
        double bestDistanceSq = Double.MAX_VALUE;
        double reachSq = this.maid.getMeleeAttackReachSquared();
        for (EntityLivingBase candidate : candidates) {
            double distanceSq = this.maid.getDistanceSqToEntity(candidate);
            if (distanceSq > bestDistanceSq || !isValidTarget(candidate)
                || !this.maid.getEntitySenses()
                    .canSee(candidate)) {
                continue;
            }
            PathEntity path = null;
            if (distanceSq > reachSq) {
                if (this.maid.ridingEntity != null) {
                    if (!this.maid.getShield()
                        .canGuardAgainst(candidate)) {
                        continue;
                    }
                } else {
                    path = findPathTo(candidate);
                    if (path == null) {
                        continue;
                    }
                }
            }
            bestDistanceSq = distanceSq;
            this.target = candidate;
            this.initialPath = path;
        }
        return this.target != null;
    }
}
