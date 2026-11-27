package com.github.tartaricacid.touhoulittlemaid.api.entity.ai;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidBrainSetupEvent;

/**
 * PORT: upstream api/entity/ai/IExtraMaidBrain — 1.7.10 goals and sensors belong to an individual maid.
 * Register fresh EntityAIBase instances, sensors and typed memories through the setup event.
 */
@FunctionalInterface
public interface IExtraMaidBrain {

    void setup(MaidBrainSetupEvent event);
}
