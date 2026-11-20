package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.geo.GeoModelData;

/**
 * P1.2 renderer. Uses the Gecko mesh directly via Tessellator instead of
 * ModelRenderer, matching the coordinate conventions of the validated GTNH
 * 1.7.10 Gecko port. Animation is P1.3 work.
 */
public class RenderMaid extends RendererLivingEntity {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/entity/winefox.png");
    private static final ResourceLocation MODEL = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "models/entity/winefox.json");
    /** Upstream maid_model.json: geckolib:winefox has render_entity_scale 0.65. */
    private static final float RENDER_SCALE = 0.65F;

    private GeoModelData model;

    public RenderMaid() {
        super(new ModelBase() {}, 0.35F);
    }

    @Override
    public void doRender(EntityLivingBase entity, double x, double y, double z, float entityYaw, float partialTicks) {
        if (model == null) {
            model = GeoModelData.load(
                Minecraft.getMinecraft()
                    .getResourceManager(),
                MODEL);
        }
        if (model == null) {
            return;
        }
        float bodyYaw = interpolateRotation(entity.prevRenderYawOffset, entity.renderYawOffset, partialTicks);

        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            GL11.glRotatef(180.0F - bodyYaw, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(0.0F, 0.01F, 0.0F);
            if (entity instanceof com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid
                && ((com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid) entity).isSitting()) {
                // Placeholder sit pose until the animation runtime lands.
                GL11.glTranslatef(0.0F, -0.35F, 0.0F);
            }
            GL11.glScalef(RENDER_SCALE, RENDER_SCALE, RENDER_SCALE);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            Minecraft.getMinecraft().renderEngine.bindTexture(getEntityTexture(entity));
            renderBones(model.roots);
        } finally {
            GL11.glPopMatrix();
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }

    private void renderBones(List<GeoModelData.Bone> bones) {
        for (GeoModelData.Bone bone : bones) {
            renderBone(bone);
        }
    }

    private void renderBone(GeoModelData.Bone bone) {
        if (bone.hidden) {
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(bone.pivot[0], bone.pivot[1], bone.pivot[2]);
            GL11.glRotatef((float) Math.toDegrees(bone.rotationZ), 0.0F, 0.0F, 1.0F);
            GL11.glRotatef((float) Math.toDegrees(bone.rotationY), 0.0F, 1.0F, 0.0F);
            GL11.glRotatef((float) Math.toDegrees(bone.rotationX), 1.0F, 0.0F, 0.0F);
            GL11.glTranslatef(-bone.pivot[0], -bone.pivot[1], -bone.pivot[2]);

            if (!bone.cubes.isEmpty()) {
                Tessellator tessellator = Tessellator.instance;
                tessellator.startDrawingQuads();
                for (GeoModelData.Cube cube : bone.cubes) {
                    drawCube(tessellator, cube);
                }
                tessellator.draw();
            }
            renderBones(bone.children);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void drawCube(Tessellator tessellator, GeoModelData.Cube cube) {
        float[] p = cube.p;
        float[] c100 = add(p, cube.dx);
        float[] c010 = add(p, cube.dy);
        float[] c110 = add(c100, cube.dy);
        float[] c001 = add(p, cube.dz);
        float[] c101 = add(c100, cube.dz);
        float[] c011 = add(c010, cube.dz);
        float[] c111 = add(c110, cube.dz);

        float nx = cube.mirrored ? 1.0F : -1.0F;
        // Face order: down, up, north, south, west, east.
        quad(tessellator, cube, 0, c101, c001, p, c100, 0.0F, -nx, 0.0F);
        quad(tessellator, cube, 1, c110, c010, c011, c111, 0.0F, nx, 0.0F);
        quad(tessellator, cube, 2, c100, p, c010, c110, 0.0F, 0.0F, nx);
        quad(tessellator, cube, 3, c001, c101, c111, c011, 0.0F, 0.0F, -nx);
        quad(tessellator, cube, 4, p, c001, c011, c010, nx, 0.0F, 0.0F);
        quad(tessellator, cube, 5, c101, c100, c110, c111, -nx, 0.0F, 0.0F);
    }

    private void quad(Tessellator tessellator, GeoModelData.Cube cube, int face, float[] v0, float[] v1, float[] v2,
        float[] v3, float nx, float ny, float nz) {
        tessellator.setColorRGBA_F(1.0F, 1.0F, 1.0F, 1.0F);
        tessellator.setNormal(nx, ny, nz);
        tessellator.addVertexWithUV(v0[0], v0[1], v0[2], cube.u0[face], cube.v1[face]);
        tessellator.addVertexWithUV(v1[0], v1[1], v1[2], cube.u1[face], cube.v1[face]);
        tessellator.addVertexWithUV(v2[0], v2[1], v2[2], cube.u1[face], cube.v0[face]);
        tessellator.addVertexWithUV(v3[0], v3[1], v3[2], cube.u0[face], cube.v0[face]);
    }

    private static float[] add(float[] a, float[] b) {
        return new float[] { a[0] + b[0], a[1] + b[1], a[2] + b[2] };
    }

    private static float interpolateRotation(float previous, float current, float partialTicks) {
        float delta = current - previous;
        while (delta < -180.0F) {
            delta += 360.0F;
        }
        while (delta >= 180.0F) {
            delta -= 360.0F;
        }
        return previous + partialTicks * delta;
    }
}
