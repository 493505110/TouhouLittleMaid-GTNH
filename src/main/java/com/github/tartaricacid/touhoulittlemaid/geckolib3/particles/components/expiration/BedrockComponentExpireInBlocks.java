package com.github.tartaricacid.touhoulittlemaid.geckolib3.particles.components.expiration;

import net.minecraft.block.Block;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.particles.components.IComponentParticleUpdate;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.particles.emitter.BedrockEmitter;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.particles.emitter.BedrockParticle;

public class BedrockComponentExpireInBlocks extends BedrockComponentExpireBlocks implements IComponentParticleUpdate {

    @Override
    public void update(BedrockEmitter emitter, BedrockParticle particle) {
        if (particle.dead || emitter.world == null) {
            return;
        }

        Block current = this.getBlock(emitter, particle);

        for (Block block : this.blocks) {
            if (block == current) {
                particle.dead = true;

                return;
            }
        }
    }
}
