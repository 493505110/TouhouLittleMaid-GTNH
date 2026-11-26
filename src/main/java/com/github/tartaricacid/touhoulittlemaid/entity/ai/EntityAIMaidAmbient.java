package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.RandomPositionGenerator;
import net.minecraft.entity.passive.EntityOcelot;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream entity/ai/brain/task/MaidRunOne and MaidBrain#getLookAndRandomWalk.
public final class EntityAIMaidAmbient extends EntityAIBase {

    private static final int LOOK_RANGE = 5;
    private static final int LOOK_TYPES = 5;
    private static final int WAIT_WEIGHT = 2;

    private final EntityMaid maid;
    private final boolean mounted;
    private EntityLivingBase lookTarget;
    private PathEntity walkPath;
    private int remaining;

    public EntityAIMaidAmbient(EntityMaid maid, boolean mounted) {
        this.maid = maid;
        this.mounted = mounted;
        setMutexBits(mounted ? 2 : 3);
    }

    @Override
    public boolean shouldExecute() {
        if (!isActive()) {
            return false;
        }
        EntityLivingBase[] nearby = findLookTargets();
        List<Integer> choices = new ArrayList<>();
        for (int type = 0; type < LOOK_TYPES; type++) {
            choices.add(type);
        }
        if (!mounted) {
            choices.add(LOOK_TYPES);
        }
        for (int weight = 0; weight < WAIT_WEIGHT; weight++) {
            choices.add(LOOK_TYPES + 1);
        }
        lookTarget = null;
        walkPath = null;
        while (!choices.isEmpty()) {
            int index = maid.getRNG()
                .nextInt(choices.size());
            int choice = choices.remove(index);
            if (choice < LOOK_TYPES) {
                if (nearby[choice] != null) {
                    lookTarget = nearby[choice];
                    remaining = 45 + maid.getRNG()
                        .nextInt(46);
                    return true;
                }
            } else if (choice == LOOK_TYPES) {
                Vec3 destination = RandomPositionGenerator.findRandomTarget(maid, 5, 3);
                if (destination != null) {
                    walkPath = maid.getNavigator()
                        .getPathToXYZ(destination.xCoord, destination.yCoord, destination.zCoord);
                    if (walkPath != null) {
                        remaining = 30 + maid.getRNG()
                            .nextInt(31);
                        return true;
                    }
                }
            } else {
                remaining = 30 + maid.getRNG()
                    .nextInt(31);
                return true;
            }
        }
        return false;
    }

    @Override
    public void startExecuting() {
        if (walkPath != null) {
            maid.getNavigator()
                .setPath(walkPath, 0.6D);
        }
    }

    @Override
    public boolean continueExecuting() {
        return isActive() && --remaining > 0
            && (walkPath == null || !maid.getNavigator()
                .noPath())
            && (lookTarget == null || canLookAt(lookTarget));
    }

    @Override
    public void updateTask() {
        if (lookTarget != null) {
            maid.getLookHelper()
                .setLookPositionWithEntity(lookTarget, 10.0F, maid.getVerticalFaceSpeed());
        }
    }

    @Override
    public void resetTask() {
        if (walkPath != null) {
            maid.getNavigator()
                .clearPathEntity();
        }
        walkPath = null;
        lookTarget = null;
    }

    private boolean isActive() {
        if (maid.isBegging() || maid.isSleeping() || maid.ridingEntity instanceof EntitySit) {
            return false;
        }
        MaidActivity activity = maid.getBrain()
            .getActivity();
        if (mounted) {
            return activity == MaidActivity.RIDE_IDLE || activity == MaidActivity.RIDE_WORK && maid.getTask()
                .enableLookAndRandomWalk(maid);
        }
        if ((activity == MaidActivity.IDLE || activity == MaidActivity.WORK) && maid.getBrain()
            .getMemory(MaidBrain.GOING_TO_BREATH)
            .orElse(false)) {
            return false;
        }
        return activity == MaidActivity.IDLE || activity == MaidActivity.REST
            || activity == MaidActivity.WORK && maid.getTask()
                .enableLookAndRandomWalk(maid);
    }

    private EntityLivingBase[] findLookTargets() {
        EntityLivingBase[] targets = new EntityLivingBase[LOOK_TYPES];
        for (EntityLivingBase other : maid.getBrain()
            .getMemory(MaidBrain.NEARBY_LIVING)
            .orElse(List.of())) {
            int index = lookType(other);
            if (index >= 0 && canLookAt(other)
                && (targets[index] == null
                    || maid.getDistanceSqToEntity(other) < maid.getDistanceSqToEntity(targets[index]))) {
                targets[index] = other;
            }
        }
        return targets;
    }

    private boolean canLookAt(EntityLivingBase other) {
        return other != maid && other.isEntityAlive()
            && other.worldObj == maid.worldObj
            && maid.getDistanceSqToEntity(other) < LOOK_RANGE * LOOK_RANGE
            && maid.getEntitySenses()
                .canSee(other);
    }

    private static int lookType(EntityLivingBase other) {
        if (other instanceof EntityPlayer) {
            return 0;
        }
        if (other instanceof EntityMaid) {
            return 1;
        }
        if (other instanceof EntityWolf) {
            return 2;
        }
        if (other instanceof EntityOcelot) {
            return 3;
        }
        return isParrotEntityName(EntityList.getEntityString(other)) ? 4 : -1;
    }

    private static boolean isParrotEntityName(String registeredName) {
        if (registeredName == null) {
            return false;
        }
        int separator = Math.max(registeredName.lastIndexOf(':'), registeredName.lastIndexOf('.'));
        String entityName = registeredName.substring(separator + 1);
        return "parrot".equalsIgnoreCase(entityName) || "entityparrot".equalsIgnoreCase(entityName);
    }
}
