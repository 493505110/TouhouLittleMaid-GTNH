package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

/**
 * PORT: upstream {@code EntityFairyRenderer}. Draws the static bedrock fairy
 * model with wing and arm rotations applied during the bone walk.
 */
public class RenderEntityFairy extends Render {

    private static final Set<String> HIDDEN_BLINK = Set.of("blink");

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (!(entity instanceof EntityFairy fairy)) {
            return;
        }
        Appearance appearance = Appearance.forFairy(fairy);
        GeoModel model = StaticGeoModelLoader.get(appearance.model);
        if (model == null && appearance != Appearance.LEGACY) {
            appearance = Appearance.LEGACY;
            model = StaticGeoModelLoader.get(appearance.model);
        }
        if (model == null) {
            return;
        }
        ResourceLocation texture = appearance.texture(fairy);
        float scale = fairy.isBabyFairy() && appearance == Appearance.LEGACY ? 0.4875F : 0.65F;
        float age = fairy.ticksExisted + partialTicks;
        float phase = age * 0.8F;
        float blinkPhase = age % 60;
        boolean blink = blinkPhase > 55 && blinkPhase < 60;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            GL11.glRotatef(180.0F - fairy.renderYawOffset, 0.0F, 1.0F, 0.0F);
            if (!fairy.onGround) {
                GL11.glRotatef(-8.0F, 1.0F, 0.0F, 0.0F);
            }
            GL11.glScalef(scale, scale, scale);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(texture);
            StaticGeoModelRenderer.renderBound(model, blink ? Set.of() : HIDDEN_BLINK, bone -> {
                switch (bone.name()) {
                    case "wingLeft" -> GL11.glRotatef((float) Math.sin(phase) * 30, 0, 1, 0);
                    case "wingRight" -> GL11.glRotatef((float) Math.sin(phase) * -30, 0, 1, 0);
                    case "armLeft", "armRight", "left_arm", "right_arm" -> GL11
                        .glRotatef((float) Math.sin(phase * 0.25F) * 8, 1, 0, 0);
                    default -> {}
                }
            });
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        if (entity instanceof EntityFairy fairy) {
            return Appearance.forFairy(fairy)
                .texture(fairy);
        }
        return Appearance.LEGACY.textures[0];
    }

    private enum Appearance {

        LEGACY("maid_fairy"),
        ADULT("new_maid_fairy"),
        BABY("baby_maid_fairy");

        private final ResourceLocation model;
        private final ResourceLocation[] textures = new ResourceLocation[18];
        private final ResourceLocation rick;

        Appearance(String name) {
            this.model = new ResourceLocation(TouhouLittleMaid.MOD_ID, "models/bedrock/entity/" + name + ".json");
            String root = "textures/bedrock/entity/" + name + "/";
            for (int index = 0; index < this.textures.length; index++) {
                this.textures[index] = new ResourceLocation(
                    TouhouLittleMaid.MOD_ID,
                    root + "maid_fairy_" + index + ".png");
            }
            this.rick = new ResourceLocation(TouhouLittleMaid.MOD_ID, root + "maid_fairy_rick.png");
        }

        private static Appearance forFairy(EntityFairy fairy) {
            return GeneralConfig.useNewMaidFairyModel ? fairy.isBabyFairy() ? BABY : ADULT : LEGACY;
        }

        private ResourceLocation texture(EntityFairy fairy) {
            if (this != LEGACY && "rick".equalsIgnoreCase(fairy.getCustomNameTag())) {
                return this.rick;
            }
            return this.textures[fairy.getFairyType() % this.textures.length];
        }
    }
}
