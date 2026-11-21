package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.animation.MaidAnimationController;
import com.github.tartaricacid.touhoulittlemaid.client.animation.MaidAnimationStates;
import com.github.tartaricacid.touhoulittlemaid.client.model.geo.GeoAnimationData;
import com.github.tartaricacid.touhoulittlemaid.client.model.geo.GeoModelData;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;

/**
 * P1.2 renderer. Uses the Gecko mesh directly via Tessellator instead of
 * ModelRenderer, matching the coordinate conventions of the validated GTNH
 * 1.7.10 Gecko port.
 *
 * <p>
 * P1.3 adds the animation state machine: {@link MaidAnimationController}
 * picks a clip per maid and {@link MaidAnimationStates} ports the upstream
 * {@code AnimationRegister} predicates. Rotation is applied relative to the
 * bind pose, position as a pivot offset, and scale as a replacement, matching
 * GeckoLib's snapshots.
 * </p>
 */
public class RenderMaid extends RendererLivingEntity {

    private static final ResourceLocation MODEL = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "models/entity/winefox.json");
    private static final ResourceLocation ANIMATION = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "animation/winefox.animation.json");
    /** Upstream maid_model.json: geckolib:winefox has render_entity_scale 0.65. */
    private static final float RENDER_SCALE = 0.65F;
    private static final float[] ZERO = { 0.0F, 0.0F, 0.0F };
    private static final float[] ONE = { 1.0F, 1.0F, 1.0F };

    private GeoModelData model;
    private GeoAnimationData animations;
    private boolean loaded;
    /** Per-entity state machines; weak keys so unloaded maids can be collected. */
    private final Map<EntityMaid, MaidAnimationController> controllers = new WeakHashMap<>();

    public RenderMaid() {
        super(new ModelBase() {}, 0.35F);
    }

    @Override
    public void doRender(EntityLivingBase entity, double x, double y, double z, float entityYaw, float partialTicks) {
        if (!loaded) {
            loaded = true;
            model = GeoModelData.load(
                Minecraft.getMinecraft()
                    .getResourceManager(),
                MODEL);
            animations = GeoAnimationData.load(
                Minecraft.getMinecraft()
                    .getResourceManager(),
                ANIMATION);
        }
        if (model == null) {
            return;
        }
        MaidAnimationController controller = null;
        if (entity instanceof EntityMaid) {
            EntityMaid maid = (EntityMaid) entity;
            controller = controllers.get(maid);
            if (controller == null) {
                controller = new MaidAnimationController();
                controller.setAnimations(animations);
                MaidAnimationStates.register(controller);
                controllers.put(maid, controller);
            }
            controller.update(maid, partialTicks);
        }
        float bodyYaw = interpolateRotation(entity.prevRenderYawOffset, entity.renderYawOffset, partialTicks);

        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            GL11.glRotatef(180.0F - bodyYaw, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(0.0F, 0.01F, 0.0F);
            GL11.glScalef(RENDER_SCALE, RENDER_SCALE, RENDER_SCALE);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            Minecraft.getMinecraft().renderEngine.bindTexture(getEntityTexture(entity));
            renderBones(model.roots, controller);
        } finally {
            GL11.glPopMatrix();
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        if (entity instanceof EntityMaid) {
            return MaidSkins.get(((EntityMaid) entity).getSkinId());
        }
        return MaidSkins.get(MaidSkins.DEFAULT);
    }

    private void renderBones(List<GeoModelData.Bone> bones, MaidAnimationController controller) {
        for (GeoModelData.Bone bone : bones) {
            renderBone(bone, controller);
        }
    }

    private void renderBone(GeoModelData.Bone bone, MaidAnimationController controller) {
        if (bone.hidden) {
            return;
        }
        float[] position = ZERO;
        float[] rotation = { bone.rotationX, bone.rotationY, bone.rotationZ };
        float[] scale = ONE;
        if (controller != null) {
            // GeckoLib applies keyframe rotations on top of the bind rotation
            // (AnimationProcessor: scale + initialSnapshot), position as an
            // offset, and scale as a replacement.
            float[] animationRotation = controller.rotation(bone.name);
            if (animationRotation != null) {
                rotation = add(rotation, toWorldRotation(animationRotation));
            }
            float[] animationPosition = controller.position(bone.name);
            if (animationPosition != null) {
                position = toWorldPosition(animationPosition);
            }
            float[] animationScale = controller.scale(bone.name);
            if (animationScale != null) {
                scale = toWorldScale(animationScale);
            }
        }

        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(bone.pivot[0] + position[0], bone.pivot[1] + position[1], bone.pivot[2] + position[2]);
            GL11.glScalef(scale[0], scale[1], scale[2]);
            GL11.glRotatef((float) Math.toDegrees(rotation[2]), 0.0F, 0.0F, 1.0F);
            GL11.glRotatef((float) Math.toDegrees(rotation[1]), 0.0F, 1.0F, 0.0F);
            GL11.glRotatef((float) Math.toDegrees(rotation[0]), 1.0F, 0.0F, 0.0F);
            GL11.glTranslatef(-bone.pivot[0], -bone.pivot[1], -bone.pivot[2]);

            if (!bone.cubes.isEmpty()) {
                Tessellator tessellator = Tessellator.instance;
                tessellator.startDrawingQuads();
                for (GeoModelData.Cube cube : bone.cubes) {
                    drawCube(tessellator, cube);
                }
                tessellator.draw();
            }
            renderBones(bone.children, controller);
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

    /** Same convention as {@link GeoModelData}: mirror X/Y, keep Z. */
    private static float[] toWorldRotation(float[] degrees) {
        return new float[] { (float) Math.toRadians(-degrees[0]), (float) Math.toRadians(-degrees[1]),
            (float) Math.toRadians(degrees[2]) };
    }

    /** Bedrock animation positions are in 1/16 block units. */
    private static float[] toWorldPosition(float[] pixels) {
        return new float[] { -pixels[0] * 0.0625F, pixels[1] * 0.0625F, pixels[2] * 0.0625F };
    }

    private static float[] toWorldScale(float[] value) {
        return value;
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
