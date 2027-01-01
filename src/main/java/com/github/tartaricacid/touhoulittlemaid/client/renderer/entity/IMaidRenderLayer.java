package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** A client render pass executed in maid model space after the model bones. */
public interface IMaidRenderLayer {

    void render(EntityMaid maid, float partialTicks);
}
