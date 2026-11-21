package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

/**
 * PORT: upstream {@code GeckoEntityChairRenderer}. Renders the chair model
 * named by {@code EntityChair#getModelId} from the bundled chair pack; falls
 * back to the textured box if the model cannot be loaded.
 */
public class RenderEntityChair extends Render {

    private static final ResourceLocation FALLBACK_TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/items/chair_show.png");

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (!(entity instanceof EntityChair)) {
            return;
        }
        EntityChair chair = (EntityChair) entity;
        GeoModel model = ChairModelLoader.getModel(chair.getModelId());
        if (model != null) {
            ChairModelLoader.Info info = ChairModelLoader.getInfo(chair.getModelId());
            GL11.glPushMatrix();
            GL11.glTranslated(x, y, z);
            GL11.glRotatef(180.0F - yaw, 0.0F, 1.0F, 0.0F);
            float scale = info.getRenderScale();
            GL11.glScalef(scale, scale, scale);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_CULL_FACE);
            StaticGeoModelRenderer.render(model, info.getTexture());
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_LIGHTING);
            GL11.glPopMatrix();
            return;
        }
        renderPlaceholder(entity, x, y, z);
    }

    private void renderPlaceholder(Entity entity, double x, double y, double z) {
        bindEntityTexture(entity);
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

        float half = 0.4375F;
        float height = 0.5F;
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setNormal(0.0F, 1.0F, 0.0F);
        tessellator.addVertexWithUV(-half, height, -half, 0.0D, 0.0D);
        tessellator.addVertexWithUV(-half, height, half, 0.0D, 1.0D);
        tessellator.addVertexWithUV(half, height, half, 1.0D, 1.0D);
        tessellator.addVertexWithUV(half, height, -half, 1.0D, 0.0D);
        tessellator.setNormal(0.0F, 0.0F, -1.0F);
        tessellator.addVertexWithUV(half, height, -half, 0.0D, 0.0D);
        tessellator.addVertexWithUV(-half, height, -half, 1.0D, 0.0D);
        tessellator.addVertexWithUV(-half, 0.0D, -half, 1.0D, 1.0D);
        tessellator.addVertexWithUV(half, 0.0D, -half, 0.0D, 1.0D);
        tessellator.setNormal(0.0F, 0.0F, 1.0F);
        tessellator.addVertexWithUV(-half, height, half, 0.0D, 0.0D);
        tessellator.addVertexWithUV(half, height, half, 1.0D, 0.0D);
        tessellator.addVertexWithUV(half, 0.0D, half, 1.0D, 1.0D);
        tessellator.addVertexWithUV(-half, 0.0D, half, 0.0D, 1.0D);
        tessellator.setNormal(-1.0F, 0.0F, 0.0F);
        tessellator.addVertexWithUV(-half, height, -half, 0.0D, 0.0D);
        tessellator.addVertexWithUV(-half, height, half, 1.0D, 0.0D);
        tessellator.addVertexWithUV(-half, 0.0D, half, 1.0D, 1.0D);
        tessellator.addVertexWithUV(-half, 0.0D, -half, 0.0D, 1.0D);
        tessellator.setNormal(1.0F, 0.0F, 0.0F);
        tessellator.addVertexWithUV(half, height, half, 0.0D, 0.0D);
        tessellator.addVertexWithUV(half, height, -half, 1.0D, 0.0D);
        tessellator.addVertexWithUV(half, 0.0D, -half, 1.0D, 1.0D);
        tessellator.addVertexWithUV(half, 0.0D, half, 0.0D, 1.0D);
        tessellator.draw();

        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glPopMatrix();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return FALLBACK_TEXTURE;
    }
}
