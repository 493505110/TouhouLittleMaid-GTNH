package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code TaskAttack} / {@code MaidMeleeAttack}. Uses 1.7.10
 * entity senses and navigation to find and pursue reachable hostiles.
 */
public class EntityAIMaidAttack extends EntityAIBase {

    private static final double MAX_CHASE_DISTANCE_SQ = 24.0D * 24.0D;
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
                .setPath(this.initialPath, EntityMaid.FOLLOW_SPEED);
        }
        this.initialPath = null;
        this.repathCooldown = REPATH_INTERVAL;
    }

    @Override
    public boolean continueExecuting() {
        return this.target != null && canFight()
            && isValidTarget(this.target)
            && (this.maid.ridingEntity == null || isWithinReach(this.target))
            && this.maid.getDistanceSqToEntity(this.target) <= MAX_CHASE_DISTANCE_SQ;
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
                this.attackCooldown = 20;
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
        return !this.maid.isSitting() && this.maid.isWithinHomeDistanceCurrentPosition() && staysNearOwner(this.maid);
    }

    private boolean staysNearOwner(EntityLivingBase entity) {
        EntityLivingBase owner = this.maid.getOwner();
        return this.maid.isHomeMode() || owner == null
            || !owner.isEntityAlive()
            || owner.dimension != this.maid.dimension
            || owner.getDistanceSqToEntity(entity) <= EntityAIMaidFollowOwner.teleportDistanceSq();
    }

    private boolean isValidTarget(EntityLivingBase candidate) {
        return this.maid.getAttackList()
            .canAttack(this.maid, candidate) && this.maid.isWithinHome(candidate) && staysNearOwner(candidate);
    }

    private boolean isWithinReach(EntityLivingBase candidate) {
        return this.maid.getDistanceSqToEntity(candidate) <= attackReachSquared() && this.maid.getEntitySenses()
            .canSee(candidate);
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
        if (path == null || !navigator.setPath(path, EntityMaid.FOLLOW_SPEED)) {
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
        return candidate.getDistanceSq(end.xCoord, end.yCoord, end.zCoord) <= attackReachSquared();
    }

    private double attackReachSquared() {
        // PORT: upstream EntityMaid#getMeleeAttackRangeSqr. Keep the 1.7.10 base reach of 2.
        double reach = switch (this.maid.getFavorabilityLevel()) {
            case 1 -> 3.0D;
            case 2 -> 5.0D;
            case 3 -> 7.0D;
            default -> 2.0D;
        };
        return reach * reach;
    }

    private boolean findTarget() {
        double searchRadius = this.maid.hasHome() ? this.maid.func_110174_bM() : GeneralConfig.maidNonHomeRange;
        AxisAlignedBB searchBounds = this.maid.boundingBox;
        if (this.maid.hasHome()) {
            ChunkCoordinates home = this.maid.getHomePosition();
            searchBounds = AxisAlignedBB
                .getBoundingBox(home.posX, home.posY, home.posZ, home.posX + 1, home.posY + 1, home.posZ + 1);
        }
        List<EntityLivingBase> candidates = this.maid.worldObj
            .getEntitiesWithinAABB(EntityLivingBase.class, searchBounds.expand(searchRadius, 4.0D, searchRadius));
        double bestDistanceSq = Double.MAX_VALUE;
        double reachSq = attackReachSquared();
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
                    continue;
                }
                path = findPathTo(candidate);
                if (path == null) {
                    continue;
                }
            }
            bestDistanceSq = distanceSq;
            this.target = candidate;
            this.initialPath = path;
        }
        return this.target != null;
    }
}
