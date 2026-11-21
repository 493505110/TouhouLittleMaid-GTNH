package com.github.tartaricacid.touhoulittlemaid.geckolib3.particles.components.appearance;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.particles.components.BedrockComponentBase;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.particles.components.IComponentEmitterInitialize;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.particles.emitter.BedrockEmitter;

public class BedrockComponentAppearanceLighting extends BedrockComponentBase implements IComponentEmitterInitialize {

    @Override
    public void apply(BedrockEmitter emitter) {
        emitter.lit = false;
    }

    @Override
    public boolean canBeEmpty() {
        return true;
    }
}
