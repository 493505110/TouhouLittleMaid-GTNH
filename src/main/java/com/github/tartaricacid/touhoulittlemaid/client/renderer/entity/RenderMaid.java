package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import java.util.Collections;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.animation.MaidAnimatable;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.event.predicate.AnimationEvent;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.AnimationContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoMesh;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.model.provider.data.EntityModelData;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;

/**
 * 1.7.10 renderer for the vendored Geckolib 4 runtime. The 1.20 renderer
 * uses PoseStack/VertexConsumer; here the animated bone tree is drawn with
 * GL11 and the Tessellator.
 */
public class RenderMaid extends RendererLivingEntity {

    private static final float RENDER_SCALE = 0.65F;

    public RenderMaid() {
        super(new ModelBase() {}, 0.35F);
    }

    @Override
    protected ResourceLocation getEntityTexture(net.minecraft.entity.Entity entity) {
        return entity instanceof EntityMaid ? MaidSkins.get(((EntityMaid) entity).getSkinId())
            : MaidSkins.get(MaidSkins.DEFAULT);
    }

    @Override
    public void doRender(EntityLivingBase entity, double x, double y, double z, float yaw, float partialTicks) {
        if (!(entity instanceof EntityMaid)) {
            return;
        }
        EntityMaid maid = (EntityMaid) entity;
        MaidAnimatable animatable = maid.getAnimatable();

        EntityModelData data = new EntityModelData();
        data.isSitting = maid.isSitting();
        data.isChild = maid.isChild();
        data.netHeadYaw = maid.rotationYawHead - maid.renderYawOffset;
        data.headPitch = maid.rotationPitch;

        AnimationEvent<MaidAnimatable> event = new AnimationEvent<>(
            animatable,
            maid.limbSwing,
            maid.limbSwingAmount,
            partialTicks,
            maid.limbSwingAmount > 0.05F,
            Collections.emptyList());
        animatable.setCustomAnimations(new AnimationContext<>(maid, animatable, event, data), event);

        AnimatedGeoModel model = animatable.getCurrentModel();
        if (model == null) {
            return;
        }

        float bodyYaw = interpolateRotation(maid.prevRenderYawOffset, maid.renderYawOffset, partialTicks);
        // GeckoLib 4 in 1.20 shades the model with the packed light map only;
        // its render types never apply directional lighting. 1.7.10 leaves the
        // standard item lighting (enabled for entities by RenderGlobal) on, and
        // since RenderMaid feeds a single +Y normal for every quad, GL treats
        // the quads whose winding faces away from the camera as lit from
        // behind and darkens them (the white fox tail tip came out grey).
        boolean lightingEnabled = GL11.glIsEnabled(GL11.GL_LIGHTING);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            GL11.glRotatef(180.0F - bodyYaw, 0.0F, 1.0F, 0.0F);
            GL11.glScalef(RENDER_SCALE, RENDER_SCALE, RENDER_SCALE);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            bindTexture(MaidSkins.get(maid.getSkinId()));
            for (AnimatedGeoBone bone : model.topLevelBones()) {
                renderBone(bone);
            }
        } finally {
            if (lightingEnabled) {
                GL11.glEnable(GL11.GL_LIGHTING);
            }
            GL11.glPopMatrix();
        }
    }

    private void renderBone(AnimatedGeoBone bone) {
        if (bone.isHidden()) {
            return;
        }
        GeoBone geo = bone.geoBone();
        Vector3f pivot = geo.pivot();
        // The 4.x GeoBone pivot and animation position are still in Bedrock
        // pixels; GeoMesh vertices are already in blocks.
        float px = pivot.x * 0.0625F;
        float py = pivot.y * 0.0625F;
        float pz = pivot.z * 0.0625F;
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(
                px + bone.getPositionX() * 0.0625F,
                py + bone.getPositionY() * 0.0625F,
                pz + bone.getPositionZ() * 0.0625F);
            GL11.glScalef(bone.getScaleX(), bone.getScaleY(), bone.getScaleZ());
            GL11.glRotatef((float) Math.toDegrees(bone.getRotationZ()), 0.0F, 0.0F, 1.0F);
            GL11.glRotatef((float) Math.toDegrees(bone.getRotationY()), 0.0F, 1.0F, 0.0F);
            GL11.glRotatef((float) Math.toDegrees(bone.getRotationX()), 1.0F, 0.0F, 0.0F);
            GL11.glTranslatef(-px, -py, -pz);
            renderMesh(geo.cubes());
            for (AnimatedGeoBone child : bone.children()) {
                renderBone(child);
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void renderMesh(GeoMesh mesh) {
        if (mesh == null || mesh.cubeCount() == 0) {
            return;
        }
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        try {
            for (int i = 0; i < mesh.cubeCount(); i++) {
                Vector3f p = mesh.position(i);
                Vector3f dx = mesh.dx(i);
                Vector3f dy = mesh.dy(i);
                Vector3f dz = mesh.dz(i);
                Vector3f c100 = add(p, dx);
                Vector3f c010 = add(p, dy);
                Vector3f c110 = add(c100, dy);
                Vector3f c001 = add(p, dz);
                Vector3f c101 = add(c100, dz);
                Vector3f c011 = add(c010, dz);
                Vector3f c111 = add(c110, dz);
                int faces = mesh.faces(i);
                if ((faces & 1) != 0) {
                    quad(tessellator, mesh, i, 0, c101, c001, p, c100);
                }
                if ((faces & 2) != 0) {
                    quad(tessellator, mesh, i, 1, c110, c010, c011, c111);
                }
                if ((faces & 4) != 0) {
                    quad(tessellator, mesh, i, 2, c100, p, c010, c110);
                }
                if ((faces & 8) != 0) {
                    quad(tessellator, mesh, i, 3, c001, c101, c111, c011);
                }
                if ((faces & 16) != 0) {
                    quad(tessellator, mesh, i, 4, p, c001, c011, c010);
                }
                if ((faces & 32) != 0) {
                    quad(tessellator, mesh, i, 5, c101, c100, c110, c111);
                }
            }
        } finally {
            tessellator.draw();
        }
    }

    private void quad(Tessellator tessellator, GeoMesh mesh, int cube, int face, Vector3f v0, Vector3f v1, Vector3f v2,
        Vector3f v3) {
        tessellator.setColorRGBA_F(1.0F, 1.0F, 1.0F, 1.0F);
        tessellator.setNormal(0.0F, 1.0F, 0.0F);
        tessellator.addVertexWithUV(v0.x, v0.y, v0.z, mesh.u0(cube, face), mesh.v1(cube, face));
        tessellator.addVertexWithUV(v1.x, v1.y, v1.z, mesh.u1(cube, face), mesh.v1(cube, face));
        tessellator.addVertexWithUV(v2.x, v2.y, v2.z, mesh.u1(cube, face), mesh.v0(cube, face));
        tessellator.addVertexWithUV(v3.x, v3.y, v3.z, mesh.u0(cube, face), mesh.v0(cube, face));
    }

    private static Vector3f add(Vector3f a, Vector3f b) {
        return new Vector3f(a.x + b.x, a.y + b.y, a.z + b.z);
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
