package com.github.tartaricacid.touhoulittlemaid.entity.ai.brain;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

import com.github.tartaricacid.touhoulittlemaid.api.entity.ai.IExtraMaidBrain;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidBrainSetupEvent;

/** PORT: upstream entity/ai/brain/ExtraMaidBrainManager — configure each loaded maid before the public setup event. */
public final class ExtraMaidBrainManager {

    public static final ExtraMaidBrainManager INSTANCE = new ExtraMaidBrainManager();
    private static final List<IExtraMaidBrain> BRAINS = new CopyOnWriteArrayList<>();

    private ExtraMaidBrainManager() {}

    public void addExtraMaidBrain(IExtraMaidBrain brain) {
        BRAINS.add(Objects.requireNonNull(brain, "brain"));
    }

    public static void setup(MaidBrainSetupEvent event) {
        for (IExtraMaidBrain brain : BRAINS) {
            brain.setup(event);
        }
    }
}
