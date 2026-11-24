package com.github.tartaricacid.touhoulittlemaid.entity.ai.brain;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: 1.7.10 stand-in for 1.20's {@code Brain}/{@code Schedule}.
 *
 * <p>
 * Upstream keeps a full memory/sensor/behaviour runtime. The port only needs
 * the part the existing {@code EntityAIBase} tasks can honour: pick the
 * activity from the maid's schedule (day shift / night shift / all day), let
 * PANIC pre-empt it after damage, and select the riding variants when seated.
 * Home activities (meals, beds, entertainment and schedule routing) use the
 * port's EntityAIMaidHome; remaining behaviours are listed in {@code PORTING_TODO.md}.
 * </p>
 */
public final class MaidBrain {

    /** Matches upstream {@code MaidRunAwayTask} panic window. */
    private static final int PANIC_TICKS = 100;

    private final EntityMaid maid;
    private MaidActivity activity;

    public MaidBrain(EntityMaid maid) {
        this.maid = maid;
    }

    public MaidActivity getActivity() {
        return this.activity;
    }

    /** Base day phase used by seat lifecycles, with panic preserved. */
    public MaidActivity getBaseActivity() {
        return this.activity == null ? scheduledActivity() : this.activity.unmountedVariant();
    }

    /** Server-side only; called once per living tick. */
    public void tick() {
        if (this.maid.worldObj.isRemote) {
            return;
        }
        tickPanic();
        MaidActivity next = computeActivity();
        if (next != this.activity) {
            if (next != next.unmountedVariant()) {
                this.maid.getNavigator()
                    .clearPathEntity();
            }
            this.activity = next;
            this.maid.onActivityChanged(next);
        }
    }

    private void tickPanic() {
        if (!this.maid.isPanicActive()) {
            return;
        }
        this.maid.setPanicTicks(this.maid.getPanicTicks() - 1);
        if (!this.maid.isPanicActive()) {
            this.maid.setPanicSource(null);
        }
    }

    private MaidActivity computeActivity() {
        if (this.maid.isPanicActive() && this.maid.getTask()
            .enablePanic(this.maid)) {
            return MaidActivity.PANIC;
        }
        MaidActivity scheduled = scheduledActivity();
        // PORT: entity/ai/brain/task/MaidUpdateActivityFromSchedule. Work-point
        // seats are released outside work; beds and other activity seats own their lifecycle.
        if (scheduled != MaidActivity.WORK && this.maid.ridingEntity != null
            && !(this.maid.ridingEntity instanceof EntitySit)
            && this.maid.getTask()
                .workPointTask(this.maid)) {
            this.maid.mountEntity(null);
        }
        return this.maid.isSitting() || this.maid.ridingEntity != null ? scheduled.rideVariant() : scheduled;
    }

    private MaidActivity scheduledActivity() {
        return this.maid.getSchedule()
            .getActivityAt(this.maid.worldObj.getWorldTime());
    }

    /** Used by {@code attackEntityFrom} to start the panic window. */
    public void startPanic(net.minecraft.entity.Entity source) {
        this.maid.setPanicSource(source);
        this.maid.setPanicTicks(PANIC_TICKS);
    }
}
