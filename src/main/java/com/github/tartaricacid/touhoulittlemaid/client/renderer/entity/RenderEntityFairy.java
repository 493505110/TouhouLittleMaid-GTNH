package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

/**
 * PORT: upstream {@code EntityFairyRenderer}. Draws the static bedrock fairy
 * model; upstream animates wings and arms through GeckoLib, which is not
 * hooked up for this entity yet.
 */
public class RenderEntityFairy extends Render {

    private static final ResourceLocation MODEL = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "models/bedrock/entity/maid_fairy.json");
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[18];

    static {
        for (int i = 0; i < TEXTURES.length; i++) {
            TEXTURES[i] = new ResourceLocation(
                TouhouLittleMaid.MOD_ID,
                "textures/bedrock/entity/maid_fairy/maid_fairy_" + i + ".png");
        }
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (!(entity instanceof EntityFairy)) {
            return;
        }
        EntityFairy fairy = (EntityFairy) entity;
        GeoModel model = StaticGeoModelLoader.get(MODEL);
        if (model == null) {
            return;
        }
        ResourceLocation texture = TEXTURES[fairy.getFairyType() % TEXTURES.length];
        float scale = (fairy.isBabyFairy() ? 0.75F : 1.0F) * 0.65F;

        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            GL11.glRotatef(180.0F - fairy.renderYawOffset, 0.0F, 1.0F, 0.0F);
            GL11.glScalef(scale, scale, scale);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            StaticGeoModelRenderer.render(model, texture);
        } finally {
            if (lighting) {
                GL11.glEnable(GL11.GL_LIGHTING);
            }
            GL11.glPopMatrix();
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        if (entity instanceof EntityFairy) {
            return TEXTURES[((EntityFairy) entity).getFairyType() % TEXTURES.length];
        }
        return TEXTURES[0];
    }
}
