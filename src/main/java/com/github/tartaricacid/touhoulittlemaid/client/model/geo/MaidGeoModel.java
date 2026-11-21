package com.github.tartaricacid.touhoulittlemaid.client.model.geo;

import net.minecraft.util.ResourceLocation;

import com.eliotlash.molang.MolangParser;
import com.github.tartaricacid.touhoulittlemaid.client.animation.molang.MaidMolangBindings;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModels;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.IAnimatable;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.builder.Animation;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.model.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.molang.MolangRegistrar;

/**
 * PORT: upstream {@code client/model/MaidModelProvider} and
 * {@code GeckoEntityMaidRenderer}'s model pair.
 *
 * <p>
 * The model id stored on the maid is looked up in {@link MaidModels}: built-in
 * winefox skins resolve through Geckolib's resource cache, custom packs through
 * Geckolib's file loaders.
 * </p>
 */
public class MaidGeoModel extends AnimatedGeoModel<EntityMaid> {

    @Override
    public ResourceLocation getModelLocation(EntityMaid entity) {
        return MaidModels.get(entity.getSkinId()).model;
    }

    @Override
    public ResourceLocation getTextureLocation(EntityMaid entity) {
        return MaidModels.get(entity.getSkinId()).texture;
    }

    @Override
    public ResourceLocation getAnimationFileLocation(EntityMaid entity) {
        return MaidModels.get(entity.getSkinId()).animation;
    }

    @Override
    public GeoModel getModel(ResourceLocation location) {
        GeoModel custom = MaidModels.loadModel(location);
        return custom == null ? super.getModel(location) : custom;
    }

    @Override
    public Animation getAnimation(String name, IAnimatable animatable) {
        if (animatable instanceof EntityMaid) {
            Animation animation = MaidModels.getAnimation(((EntityMaid) animatable).getSkinId(), name);
            if (animation != null) {
                return withLength(animation);
            }
        }
        return withLength(super.getAnimation(name, animatable));
    }

    /**
     * Winefox's sit/chair/gomoku clips consist only of constant channels and
     * omit {@code animation_length}. Geckolib 3 treats a null length as an
     * already-finished clip, which made walk and sit alternate every frame.
     * A constant pose can loop at any length, so give it one second.
     */
    private static Animation withLength(Animation animation) {
        if (animation != null && animation.animationLength == null) {
            animation.animationLength = 1.0D;
        }
        return animation;
    }

    @Override
    public void setMolangQueries(IAnimatable animatable, double animTime) {
        super.setMolangQueries(animatable, animTime);
        if (animatable instanceof EntityMaid) {
            MolangParser parser = MolangRegistrar.getParser();
            MaidMolangBindings.update(parser, (EntityMaid) animatable, animTime);
        }
    }
}
