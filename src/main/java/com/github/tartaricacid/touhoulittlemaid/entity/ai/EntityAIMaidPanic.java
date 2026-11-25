package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.RandomPositionGenerator;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code MaidRunAwayTask.entity(NEAREST_HOSTILE, 0.7f, false)}
 * inside {@code Activity.PANIC}, driven by {@code MaidPanicTask}.
 *
 * <p>
 * 1.7.10 has no brain memory, so {@link com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain}
 * tracks visible creepers and recent damage. This goal flees the sensed creeper
 * creeper stored in the equivalent of {@code NEAREST_HOSTILE}.
 * </p>
 */
public class EntityAIMaidPanic extends EntityAIBase {

    private static final int REPATH_INTERVAL = 10;
    private static final double PANIC_SPEED = 1.4D;
    private static final int FLEE_VERTICAL_RANGE = 7;

    private final EntityMaid maid;
    private EntityCreeper threat;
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
            && this.threat == this.maid.getBrain()
                .getNearestHostile()
            && this.maid.getDistanceSqToEntity(this.threat) < (double) fleeRadius() * fleeRadius();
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
        Vec3 awayTarget = RandomPositionGenerator.findRandomTargetBlockAwayFrom(
            this.maid,
            fleeRadius(),
            FLEE_VERTICAL_RANGE,
            Vec3.createVectorHelper(this.threat.posX, this.threat.posY, this.threat.posZ));
        if (awayTarget == null) {
            this.maid.getNavigator()
                .clearPathEntity();
            return;
        }
        this.maid.getNavigator()
            .tryMoveToXYZ(awayTarget.xCoord, awayTarget.yCoord, awayTarget.zCoord, PANIC_SPEED);
    }

    @Override
    public void resetTask() {
        this.threat = null;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private EntityCreeper findThreat() {
        EntityCreeper creeper = this.maid.getBrain()
            .getNearestHostile();
        if (creeper == null || this.maid.getDistanceSqToEntity(creeper) >= (double) fleeRadius() * fleeRadius()) {
            return null;
        }
        return creeper;
    }

    private int fleeRadius() {
        return this.maid.hasHome() ? (int) this.maid.func_110174_bM() : GeneralConfig.maidNonHomeRange;
    }
}
