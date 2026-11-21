package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.ai.EntityAIBase;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * 1.7.10 adaptation of the upstream sitting behaviour.
 *
 * <p>
 * Vanilla {@link net.minecraft.entity.ai.EntityAISit} keeps a private
 * "commanded to sit" flag that cannot be read back and, once set, makes the
 * task both run forever and block every lower-priority movement task through
 * {@code EntityAITasks.canUse}. That made the follow task unreachable. This
 * task derives its state from the synced {@code isSitting} DataWatcher flag
 * instead, so right-clicking the maid toggles sitting deterministically.
 * </p>
 */
public class EntityAIMaidSit extends EntityAIBase {

    private final EntityMaid maid;

    public EntityAIMaidSit(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(1);
    }

    @Override
    public boolean shouldExecute() {
        return maid.isSitting();
    }

    @Override
    public boolean continueExecuting() {
        return maid.isSitting();
    }

    @Override
    public void startExecuting() {
        maid.getNavigator()
            .clearPathEntity();
    }

    @Override
    public void updateTask() {
        // A sitting maid must not drift when another system pushed a path.
        maid.getNavigator()
            .clearPathEntity();
    }
}
