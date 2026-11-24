package com.github.tartaricacid.touhoulittlemaid.client.animation.legacy;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.mojang.blaze3d.vertex.PoseStack;

public interface LegacyAnimation {

    void apply(EntityMaid maid, AnimatedGeoModel model, float age);

    default void apply(EntityMaid maid, AnimatedGeoModel model, float age, float partialTicks, PoseStack transform) {
        apply(maid, model, age);
    }
}
