package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.sensor.MaidPickupEntitiesSensor;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code entity/ai/brain/task/MaidPickupEntitiesTask}. Walks to nearby
 * dropped items and merges them into the maid backpack.
 */
public class EntityAIMaidPickupItems extends EntityAIBase {

    private static final int ROUTE_CHECK_INTERVAL = 10;
    private static final double PICKUP_DISTANCE_SQ = 2.25D;

    private final EntityMaid maid;
    private Entity target;
    private PathEntity initialRoute;
    private int nextRouteCheck;

    public EntityAIMaidPickupItems(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (!canMove() || this.maid.ticksExisted - this.nextRouteCheck < 0) {
            return false;
        }
        this.nextRouteCheck = this.maid.ticksExisted + ROUTE_CHECK_INTERVAL;
        for (Entity candidate : this.maid.getBrain()
            .getMemory(MaidPickupEntitiesSensor.VISIBLE_PICKUP_ENTITIES)
            .orElse(List.of())) {
            if (!MaidPickupEntitiesSensor.canTarget(this.maid, candidate) || !this.maid.canEntityBeSeen(candidate)) {
                continue;
            }
            if (this.maid.getDistanceSqToEntity(candidate) <= PICKUP_DISTANCE_SQ) {
                this.target = candidate;
                return true;
            }
            PathEntity route = this.maid.getNavigator()
                .getPathToEntityLiving(candidate);
            if (reachesPickupRange(route, candidate)) {
                this.target = candidate;
                this.initialRoute = route;
                return true;
            }
        }
        return false;
    }

    @Override
    public void startExecuting() {
        if (this.initialRoute != null) {
            this.maid.getNavigator()
                .setPath(this.initialRoute, EntityMaid.FOLLOW_SPEED);
            this.initialRoute = null;
        }
    }

    @Override
    public boolean continueExecuting() {
        return canMove() && MaidPickupEntitiesSensor.canTarget(this.maid, this.target);
    }

    private boolean canMove() {
        return this.maid.isTamed() && !this.maid.isSitting()
            && this.maid.ridingEntity == null
            && !this.maid.isPanicActive()
            && this.maid.getBrain()
                .getActivity() != MaidActivity.PANIC
            && this.maid.isPickupEnabled();
    }

    @Override
    public void updateTask() {
        if (this.target == null) {
            return;
        }
        if (this.maid.getDistanceSqToEntity(this.target) > PICKUP_DISTANCE_SQ) {
            updateRoute();
            return;
        }
        if (this.maid.canEntityBeSeen(this.target)) {
            switch (this.target) {
                case EntityItem item -> this.maid.pickupItem(item);
                case EntityPowerPoint point -> this.maid.pickupPowerPoint(point);
                case EntityXPOrb orb -> this.maid.pickupExperience(orb);
                case EntityArrow arrow -> this.maid.pickupArrow(arrow);
                default -> {}
            }
        }
        this.target = null;
    }

    @Override
    public void resetTask() {
        this.target = null;
        this.initialRoute = null;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private void updateRoute() {
        if (this.maid.ticksExisted - this.nextRouteCheck < 0) {
            return;
        }
        this.nextRouteCheck = this.maid.ticksExisted + ROUTE_CHECK_INTERVAL;
        var navigator = this.maid.getNavigator();
        if (!navigator.noPath() && reachesPickupRange(navigator.getPath(), this.target)) {
            return;
        }
        PathEntity route = navigator.getPathToEntityLiving(this.target);
        if (!reachesPickupRange(route, this.target) || !navigator.setPath(route, EntityMaid.FOLLOW_SPEED)) {
            this.target = null;
        }
    }

    private boolean reachesPickupRange(PathEntity route, Entity candidate) {
        if (route == null || route.isFinished()) {
            return false;
        }
        Vec3 end = route.getVectorFromIndex(this.maid, route.getCurrentPathLength() - 1);
        return candidate.getDistanceSq(end.xCoord, end.yCoord, end.zCoord) <= PICKUP_DISTANCE_SQ;
    }
}
