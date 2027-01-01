package com.github.tartaricacid.touhoulittlemaid.client.animation;

import java.util.List;

import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.AnimatableEntity;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.PlayState;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.builder.AnimationBuilder;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.builder.ILoopType;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.controller.AnimationController;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.event.predicate.AnimationEvent;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.AnimationContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.model.provider.data.EntityModelData;

// PORT: upstream client/entity/GeckoChairEntity — run the eight parallel Gecko clips per chair.
public final class ChairAnimatable extends AnimatableEntity<EntityChair> {

    private final ResourceLocation id;
    private long resourceRevision = -1L;

    public ChairAnimatable(EntityChair chair, ResourceLocation id) {
        super(chair, 30);
        this.id = id;
        for (int i = 0; i < 8; i++) {
            String name = "parallel" + i;
            addAnimationController(new AnimationController<>(this, name, 0, event -> play(event, name)));
        }
    }

    private PlayState play(AnimationEvent<ChairAnimatable> event, String name) {
        if (getAnimation(name) == null) {
            return PlayState.STOP;
        }
        event.getController()
            .setAnimation(new AnimationBuilder().addAnimation(name, ILoopType.EDefaultLoopTypes.LOOP));
        return PlayState.CONTINUE;
    }

    @Override
    public boolean updateModel() {
        if (!super.updateModel()) return false;
        long revision = MaidModelPacks.revision();
        if (revision != this.resourceRevision) {
            this.resourceRevision = revision;
            getAnimationProcessor().reloadAnimations = true;
        }
        return true;
    }

    public AnimatedGeoModel pose(float partialTicks) {
        AnimationEvent<ChairAnimatable> event = new AnimationEvent<>(this, 0, 0, partialTicks, false, List.of());
        EntityModelData data = new EntityModelData();
        data.isSitting = this.entity.riddenByEntity != null;
        setCustomAnimations(new AnimationContext<>(this.entity, this, event, data), event);
        return getCurrentModel();
    }

    @Override
    public ResourceLocation getModelLocation() {
        return this.id;
    }

    @Override
    public ResourceLocation getAnimationFileLocation() {
        return this.id;
    }

    @Override
    public ResourceLocation getTextureLocation() {
        return this.id;
    }
}
