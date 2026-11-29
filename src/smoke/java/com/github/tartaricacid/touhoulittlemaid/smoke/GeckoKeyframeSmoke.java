package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.AnimatableEntity;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.PlayState;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.builder.Animation;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.builder.AnimationBuilder;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.controller.AnimationController;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.event.predicate.AnimationEvent;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.MolangParser;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.AnimationContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.model.provider.data.EntityModelData;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.util.json.JsonAnimationUtils;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

/** MIT. Runs the real JSON parser, controller and bone processor in a native client. */
final class GeckoKeyframeSmoke {

    private GeckoKeyframeSmoke() {}

    static void run(EntityMaid maid) {
        Probe probe = new Probe(maid);
        List<String> sounds = new ArrayList<>();
        List<String> particles = new ArrayList<>();
        probe.controller.registerSoundListener(event -> sounds.add(event.sound));
        probe.controller.registerParticleListener(event -> {
            require("Head".equals(event.locator), "particle locator survives JSON and dispatch");
            require("variable.test = 1;".equals(event.script), "particle script survives dispatch");
            particles.add(event.effect);
        });
        for (int tick = 0; tick <= 6; tick++) {
            probe.tick(tick);
            probe.tick(tick); // Duplicate rendering at the same animation time must not replay effects.
        }
        require(
            sounds.size() == 2 && sounds.get(0)
                .equals("random.orb")
                && sounds.get(1)
                    .equals("random.pop"),
            "sorted sound keyframes exactly once: " + sounds);
        require(particles.equals(Collections.singletonList("heart")), "particle keyframe exactly once: " + particles);
        for (int tick = 7; tick <= 22; tick++) probe.tick(tick);
        require(
            sounds.size() == 6 && particles.size() == 3,
            "loop re-arms keyframes sounds=" + sounds + " particles=" + particles);
        require(
            Math.abs(
                probe.model.bones()
                    .get("Head")
                    .getRotationX())
                > 0.1,
            "animation rotates head");
        probe.play = false;
        probe.tick(100);
        float reset = probe.model.bones()
            .get("Head")
            .getRotationX();
        float initial = probe.model.bones()
            .get("Head")
            .getInitialSnapshot().rotationValueX;
        require(Math.abs(reset - initial) < 0.0001, "zero reset anchor returns to bind pose at late seek time");
        int soundCount = sounds.size();
        probe.tick(101);
        require(sounds.size() == soundCount, "stopped animation emits no keyframes");
        probe.play = true;
        probe.controller.markNeedsReload();
        for (int tick = 102; tick <= 108; tick++) probe.tick(tick);
        require(sounds.size() == soundCount + 2 && particles.size() == 4, "restart re-arms keyframes");
        System.out.println(
            "MAID_GECKO_KEYFRAME_PASS sounds=" + sounds
                .size() + " particles=" + particles.size() + " reset=" + reset + " initial=" + initial);
    }

    private static void require(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }

    private static final class Probe extends AnimatableEntity<EntityMaid> {

        private final Animation animation;
        private final AnimatedGeoModel model;
        private final AnimationController<Probe> controller;
        private boolean play = true;

        private Probe(EntityMaid maid) {
            super(maid, 20);
            require(
                maid.getAnimatable()
                    .updateModel(),
                "client model loaded");
            model = new AnimatedGeoModel(
                maid.getAnimatable()
                    .getCurrentModel()
                    .geoModel());
            require(
                model.bones()
                    .containsKey("Head"),
                "test model head bone");
            String json = "{\"animation_length\":0.4,\"loop\":true," + "\"bones\":{\"Head\":{\"rotation\":[30,0,0]}},"
                + "\"sound_effects\":{\"0.2\":{\"effect\":\"random.pop\"},\"0.1\":{\"effect\":\"random.orb\"}},"
                + "\"particle_effects\":{\"0.15\":{\"effect\":\"heart\",\"locator\":\"Head\","
                + "\"pre_effect_script\":\"variable.test = 1;\"}}}";
            animation = JsonAnimationUtils.deserializeJsonToAnimation(
                new AbstractMap.SimpleEntry<String, JsonElement>("probe", new JsonParser().parse(json)),
                new MolangParser(Collections.emptyMap()));
            controller = new AnimationController<>(this, "probe", 0, event -> {
                if (!play) return PlayState.STOP;
                event.getController()
                    .setAnimation(new AnimationBuilder().loop("probe"));
                return PlayState.CONTINUE;
            });
            addAnimationController(controller);
            getAnimationProcessor().registerModelRenderer(model.bones());
        }

        private void tick(int time) {
            AnimationEvent<Probe> event = new AnimationEvent<>(this, 0, 0, 0, false, Collections.emptyList());
            getAnimationProcessor()
                .tickAnimation(time, event, new AnimationContext<>(entity, this, event, new EntityModelData()));
        }

        @Override
        public Animation getAnimation(String name) {
            return animation;
        }

        @Override
        public ResourceLocation getModelLocation() {
            return entity.getAnimatable()
                .getModelLocation();
        }

        @Override
        public ResourceLocation getTextureLocation() {
            return entity.getAnimatable()
                .getTextureLocation();
        }

        @Override
        public ResourceLocation getAnimationFileLocation() {
            return entity.getAnimatable()
                .getAnimationFileLocation();
        }
    }
}
