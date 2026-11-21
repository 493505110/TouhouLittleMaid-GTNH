package com.github.tartaricacid.touhoulittlemaid.geckolib3.particles.components;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.particles.emitter.BedrockEmitter;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.particles.emitter.BedrockParticle;

public interface IComponentParticleUpdate extends IComponentBase {

    public void update(BedrockEmitter emitter, BedrockParticle particle);
}
