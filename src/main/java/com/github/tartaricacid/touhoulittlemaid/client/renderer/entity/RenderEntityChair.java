package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import java.nio.FloatBuffer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.mojang.blaze3d.vertex.PoseStack;

/**
 * PORT: upstream {@code GeckoEntityChairRenderer}. Renders the chair model
 * named by {@code EntityChair#getModelId} from the installed chair packs; falls
 * back to the textured box if the model cannot be loaded.
 */
public class RenderEntityChair extends Render {

    private static final ResourceLocation FALLBACK_TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/items/chair_show.png");

    private final PoseStack legacyTransform = new PoseStack();
    private final FloatBuffer legacyMatrix = BufferUtils.createFloatBuffer(16);

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (!(entity instanceof EntityChair)) {
            return;
        }
        EntityChair chair = (EntityChair) entity;
        net.minecraft.entity.player.EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player != null && player.getHeldItem() != null
            && player.getHeldItem()
                .getItem() == com.github.tartaricacid.touhoulittlemaid.item.ModItems.CHAIR_SHOW) {
            renderSeatMarker(chair, x, y, z);
        }
        renderModel(chair, x, y, z, yaw, partialTicks);
    }

    public void renderPreview(EntityChair chair, float partialTicks) {
        renderModel(chair, 0, 0, 0, 0, partialTicks);
    }

    private void renderModel(EntityChair chair, double x, double y, double z, float yaw, float partialTicks) {
        GeoModel model = ChairModelLoader.getModel(chair.getModelId());
        if (model != null) {
            ChairModelLoader.Info info = ChairModelLoader.getInfo(chair.getModelId());
            Matrix4f transform = this.legacyTransform.last()
                .pose()
                .identity();
            AnimatedGeoModel pose = info.poseFor(chair, model, partialTicks, this.legacyTransform);
            GL11.glPushMatrix();
            GL11.glTranslated(x, y, z);
            GL11.glRotatef(180.0F - yaw, 0.0F, 1.0F, 0.0F);
            float scale = info.getRenderScale();
            GL11.glScalef(scale, scale, scale);
            if ((transform.properties() & Matrix4f.PROPERTY_IDENTITY) == 0) {
                // Conjugate the legacy ModelPart transform by the Bedrock-to-Gecko origin and axes.
                GL11.glTranslatef(0.0F, 1.5F, 0.0F);
                GL11.glScalef(-1.0F, -1.0F, 1.0F);
                GL11.glMultMatrix(transform.get(this.legacyMatrix));
                GL11.glTranslatef(0.0F, 1.5F, 0.0F);
                GL11.glScalef(-1.0F, -1.0F, 1.0F);
            }
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_CULL_FACE);
            if (pose == null) {
                StaticGeoModelRenderer.render(model, info.getTexture());
            } else {
                StaticGeoModelRenderer.renderAnimated(model, info.getTexture(), pose);
            }
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_LIGHTING);
            GL11.glPopMatrix();
            return;
        }
        renderPlaceholder(chair, x, y, z);
    }

    private static void renderSeatMarker(EntityChair chair, double x, double y, double z) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glLineWidth(2);
            Tessellator tessellator = Tessellator.instance;
            double height = chair.getMountedHeight() + 0.25D;
            tessellator.startDrawing(GL11.GL_LINES);
            tessellator.setColorRGBA_F(0.2F, 1.0F, 0.4F, 1.0F);
            double[][] corners = { { -0.35D, -0.35D }, { -0.35D, 0.35D }, { 0.35D, 0.35D }, { 0.35D, -0.35D } };
            for (int i = 0; i < 4; i++) {
                double[] from = corners[i];
                double[] to = corners[(i + 1) % 4];
                tessellator.addVertex(from[0], height, from[1]);
                tessellator.addVertex(to[0], height, to[1]);
            }
            tessellator.addVertex(0, height - 0.2D, 0);
            tessellator.addVertex(0, height + 0.3D, 0);
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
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
