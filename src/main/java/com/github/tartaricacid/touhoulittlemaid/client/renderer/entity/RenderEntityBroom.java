package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

/**
 * PORT: upstream {@code EntityBroomRender}. The 1.20 renderer is a
 * {@code LivingEntityRenderer} with {@code BroomModel.setupAnim} pitching the
 * {@code all} bone by {@code headPitch / 10}. The vendored static renderer has
 * no animation hooks, so the whole model is pitched by the same amount here.
 */
public class RenderEntityBroom extends Render {

    private static final ResourceLocation MODEL = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "models/bedrock/entity/broom.json");
    private static final ResourceLocation TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/bedrock/entity/broom.png");

    public RenderEntityBroom() {
        shadowSize = 0.5F;
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (!(entity instanceof EntityBroom broom)) {
            return;
        }
        GeoModel model = StaticGeoModelLoader.get(MODEL);
        if (model == null) {
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            GL11.glRotatef(180.0F - broom.getVisualYaw(partialTicks), 0.0F, 1.0F, 0.0F);
            if (broom.riddenByEntity != null) {
                GL11.glRotatef(broom.getVisualPitch(partialTicks) / 10.0F, 1.0F, 0.0F, 0.0F);
            }
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_CULL_FACE);
            StaticGeoModelRenderer.render(model, TEXTURE);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_LIGHTING);
        } finally {
            GL11.glPopMatrix();
        }
        // PORT: upstream EntityBroomRender.shouldShowName; vanilla pointedEntity excludes non-living vehicles.
        Minecraft mc = Minecraft.getMinecraft();
        if (Minecraft.isGuiEnabled() && !broom.isInvisibleToPlayer(mc.thePlayer)
            && broom.riddenByEntity == null
            && broom.getMaidPassenger() == null
            && !broom.getCustomName()
                .isEmpty()
            && mc.objectMouseOver != null
            && mc.objectMouseOver.entityHit == broom) {
            func_147906_a(broom, broom.getCustomName(), x, y, z, 64);
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }
}
