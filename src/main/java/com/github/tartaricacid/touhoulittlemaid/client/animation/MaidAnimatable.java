package com.github.tartaricacid.touhoulittlemaid.client.animation;

import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.client.model.geo.MaidGeoModel;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.AnimatableEntity;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.PlayState;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.builder.AnimationBuilder;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.builder.ILoopType;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.controller.AnimationController;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.event.predicate.AnimationEvent;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;

/**
 * PORT: upstream {@code GeckoMaidEntity} / {@code AnimationManager}.
 *
 * <p>
 * The 1.20 wrapper owns a separate animatable for each maid; on 1.7.10 the
 * same split is kept here so {@link EntityMaid} does not depend on client
 * animation classes at runtime.
 * </p>
 */
public class MaidAnimatable extends AnimatableEntity<EntityMaid> {

    private static final float MIN_SPEED = 0.05F;

    public MaidAnimatable(EntityMaid maid) {
        super(maid, 20);
        addAnimationController(new AnimationController<>(this, "main", 4, this::predicateMain));
        addAnimationController(new AnimationController<>(this, "swing", 0, this::predicateSwing));
        addAnimationController(new AnimationController<>(this, "parallel1", 0, e -> loop(e, "parallel1")));
        addAnimationController(new AnimationController<>(this, "parallel2", 0, e -> loop(e, "parallel2")));
        addAnimationController(new AnimationController<>(this, "parallel3", 0, this::predicateMask));
        addAnimationController(new AnimationController<>(this, "pre_parallel0", 0, e -> loop(e, "pre_parallel0")));
        addAnimationController(new AnimationController<>(this, "pre_parallel1", 0, e -> loop(e, "pre_parallel1")));
    }

    @Override
    public ResourceLocation getModelLocation() {
        return MaidGeoModel.MODEL;
    }

    @Override
    public ResourceLocation getTextureLocation() {
        return MaidSkins.get(entity.getSkinId());
    }

    @Override
    public ResourceLocation getAnimationFileLocation() {
        return MaidGeoModel.ANIMATION;
    }

    private PlayState predicateMain(AnimationEvent<MaidAnimatable> event) {
        EntityMaid maid = entity;
        if (play(event, "death", false, maid.deathTime > 0 || maid.isDead)) {
            return PlayState.CONTINUE;
        }
        if (play(event, "boat", true, maid.ridingEntity instanceof net.minecraft.entity.item.EntityBoat)) {
            return PlayState.CONTINUE;
        }
        if (play(event, "chair", true, maid.ridingEntity != null)) {
            return PlayState.CONTINUE;
        }
        if (play(event, "sit", true, maid.isSitting())) {
            return PlayState.CONTINUE;
        }
        if (play(event, "swim_stand", true, maid.isInWater())) {
            return PlayState.CONTINUE;
        }
        if (play(event, "attacked", false, maid.hurtTime > 0)) {
            return PlayState.CONTINUE;
        }
        if (play(event, "jump", false, !maid.onGround && !maid.isInWater())) {
            return PlayState.CONTINUE;
        }
        if (play(event, "run", true, maid.onGround && maid.isSprinting())) {
            return PlayState.CONTINUE;
        }
        if (play(event, "walk", true, maid.onGround && maid.limbSwingAmount > MIN_SPEED)) {
            return PlayState.CONTINUE;
        }
        return play(event, "idle", true, true) ? PlayState.CONTINUE : PlayState.STOP;
    }

    private PlayState predicateSwing(AnimationEvent<MaidAnimatable> event) {
        return entity.isSwingInProgress && play(event, "swing_hand", false, true) ? PlayState.CONTINUE : PlayState.STOP;
    }

    private PlayState predicateMask(AnimationEvent<MaidAnimatable> event) {
        if (entity.getMaidInventory()
            .getStackInSlot(com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory.HEAD) != null) {
            return PlayState.STOP;
        }
        return loop(event, "parallel3");
    }

    private boolean play(AnimationEvent<MaidAnimatable> event, String name, boolean loop, boolean condition) {
        if (!condition || getAnimation(name) == null) {
            return false;
        }
        event.getController()
            .setAnimation(new AnimationBuilder().addAnimation(name, loopType(loop)));
        return true;
    }

    private PlayState loop(AnimationEvent<MaidAnimatable> event, String name) {
        return play(event, name, true, true) ? PlayState.CONTINUE : PlayState.STOP;
    }

    private static ILoopType loopType(boolean loop) {
        return loop ? ILoopType.EDefaultLoopTypes.LOOP : ILoopType.EDefaultLoopTypes.PLAY_ONCE;
    }
}
