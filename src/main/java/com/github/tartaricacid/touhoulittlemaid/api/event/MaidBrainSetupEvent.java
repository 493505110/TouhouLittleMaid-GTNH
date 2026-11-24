package com.github.tartaricacid.touhoulittlemaid.api.event;

import java.util.function.Consumer;

import net.minecraft.entity.ai.EntityAIBase;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Event;

/**
 * PORT: upstream ExtraMaidBrainManager. Posted on the Forge event bus on a
 * maid's first server AI tick, after its saved state has been loaded.
 */
public final class MaidBrainSetupEvent extends Event {

    private final EntityMaid maid;
    private final BehaviorRegistration registration;

    public MaidBrainSetupEvent(EntityMaid maid, BehaviorRegistration registration) {
        this.maid = maid;
        this.registration = registration;
    }

    public EntityMaid getMaid() {
        return this.maid;
    }

    /** Register a fresh goal for this maid and activity. CORE goals stay registered. */
    public void addBehavior(MaidActivity activity, int priority, EntityAIBase behavior) {
        this.registration.add(activity, priority, behavior);
    }

    /** Register a sensor that publishes to this maid's Brain before goals run. */
    public void addSensor(int interval, Consumer<EntityMaid> sensor) {
        this.maid.getBrain()
            .addSensor(interval, sensor);
    }

    @FunctionalInterface
    public interface BehaviorRegistration {

        void add(MaidActivity activity, int priority, EntityAIBase behavior);
    }
}
