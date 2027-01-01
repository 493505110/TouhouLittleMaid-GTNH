package com.github.tartaricacid.touhoulittlemaid.client.model.bedrock;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;

import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.BoneMatrixStack;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoMesh;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

/**
 * PORT: draws a static {@code GeoModel} with GL11/Tessellator, mirroring the
 * bone walk in {@code RenderMaid}. Bedrock pivots are in pixels (0.0625
 * blocks), mesh vertices are already in block units.
 */
public final class StaticGeoModelRenderer {

    private static final float PIXEL = 0.0625F;

    private StaticGeoModelRenderer() {}

    public static void render(GeoModel model, ResourceLocation texture) {
        render(model, texture, Collections.emptySet());
    }

    /**
     * Renders the model while skipping the named bones (and their children).
     * Upstream toggles {@code model.getPart(name).visible}; the vendored
     * {@link GeoBone} has an immutable visibility flag, so the renderer takes
     * a skip set instead.
     */
    public static void render(GeoModel model, ResourceLocation texture, Set<String> hiddenBones) {
        if (model == null) {
            return;
        }
        bind(texture);
        renderBound(model, hiddenBones);
    }

    public static void renderAnimated(GeoModel model, ResourceLocation texture, AnimatedGeoModel pose) {
        bind(texture);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        renderBound(model, Collections.emptySet(), bone -> {}, pose.bones());
    }

    /**
     * Adapts Gecko's Y-up geometry to the legacy ModelPart origin used by upstream block render poses.
     * Callers retain their translate(0, 1.5, 0)/180-degree Z rotation; entity previews use renderBound.
     */
    public static void renderBedrock(GeoModel model, ResourceLocation texture) {
        renderBedrock(model, texture, Collections.emptySet());
    }

    public static void renderBedrock(GeoModel model, ResourceLocation texture, Set<String> hiddenBones) {
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(0, 1.5F, 0);
            GL11.glScalef(-1, -1, 1);
            render(model, texture, hiddenBones);
        } finally {
            GL11.glPopMatrix();
        }
    }

    public static void renderBound(GeoModel model, Set<String> hiddenBones) {
        renderBound(model, hiddenBones, bone -> {});
    }

    public static void renderBound(GeoModel model, Set<String> hiddenBones, Consumer<GeoBone> transform) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        renderBound(model, hiddenBones, transform, Collections.emptyMap());
    }

    public static void renderBoundWithCurrentColor(GeoModel model) {
        renderBoundWithCurrentColor(model, Collections.emptySet(), bone -> {});
    }

    public static void renderBoundWithCurrentColor(GeoModel model, Set<String> hiddenBones,
        Consumer<GeoBone> transform) {
        renderBound(model, hiddenBones, transform, Collections.emptyMap());
    }

    private static void renderBound(GeoModel model, Set<String> hiddenBones, Consumer<GeoBone> transform,
        Map<String, AnimatedGeoBone> pose) {
        BoneMatrixStack matrices = new BoneMatrixStack();
        for (GeoBone bone : model.topLevelBones()) {
            renderBone(bone, hiddenBones, transform, pose, matrices);
        }
    }

    /** Renders one top-level bone (and its children), e.g. a single chess piece. */
    public static void renderBone(GeoModel model, String boneName, ResourceLocation texture) {
        if (model == null || boneName == null) {
            return;
        }
        for (GeoBone bone : model.topLevelBones()) {
            if (boneName.equals(bone.name())) {
                bind(texture);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                renderBone(bone, Collections.emptySet(), part -> {}, Collections.emptyMap(), new BoneMatrixStack());
                return;
            }
        }
    }

    private static void renderBone(GeoBone bone, Set<String> hiddenBones, Consumer<GeoBone> transform,
        Map<String, AnimatedGeoBone> pose, BoneMatrixStack matrices) {
        if (Boolean.TRUE.equals(bone.dontRender()) || hiddenBones.contains(bone.name())) {
            return;
        }
        AnimatedGeoBone animated = pose.get(bone.name());
        if (animated != null && animated.geoBone() != bone) {
            animated = null;
        }
        if (animated != null && animated.isHidden()) {
            return;
        }
        Vector3f pivot = bone.pivot();
        Vector3f rotation = bone.rotation();
        float px = pivot.x * PIXEL;
        float py = pivot.y * PIXEL;
        float pz = pivot.z * PIXEL;
        matrices.push();
        try {
            GL11.glTranslatef(px, py, pz);
            // GeoBuilder stores bone rotations in radians; GL11 takes degrees.
            if (animated != null) {
                GL11.glTranslatef(
                    animated.getPositionX() * PIXEL,
                    animated.getPositionY() * PIXEL,
                    animated.getPositionZ() * PIXEL);
                GL11.glScalef(animated.getScaleX(), animated.getScaleY(), animated.getScaleZ());
                rotate(animated.getRotationX(), animated.getRotationY(), animated.getRotationZ());
            } else {
                rotate(rotation.x, rotation.y, rotation.z);
            }
            transform.accept(bone);
            GL11.glTranslatef(-px, -py, -pz);
            renderMesh(bone.cubes());
            for (GeoBone child : bone.children()) {
                renderBone(child, hiddenBones, transform, pose, matrices);
            }
        } finally {
            matrices.pop();
        }
    }

    private static void rotate(float x, float y, float z) {
        GL11.glRotatef((float) Math.toDegrees(z), 0.0F, 0.0F, 1.0F);
        GL11.glRotatef((float) Math.toDegrees(y), 0.0F, 1.0F, 0.0F);
        GL11.glRotatef((float) Math.toDegrees(x), 1.0F, 0.0F, 0.0F);
    }

    private static void renderMesh(GeoMesh mesh) {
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

    private static void quad(Tessellator tessellator, GeoMesh mesh, int cube, int face, Vector3f v0, Vector3f v1,
        Vector3f v2, Vector3f v3) {
        tessellator.setNormal(0.0F, 1.0F, 0.0F);
        int rotation = mesh.uvQuarterTurns(cube, face);
        addTexturedVertex(tessellator, mesh, cube, face, v0, rotation);
        addTexturedVertex(tessellator, mesh, cube, face, v1, (rotation + 1) & 3);
        addTexturedVertex(tessellator, mesh, cube, face, v2, (rotation + 2) & 3);
        addTexturedVertex(tessellator, mesh, cube, face, v3, (rotation + 3) & 3);
    }

    private static void addTexturedVertex(Tessellator tessellator, GeoMesh mesh, int cube, int face, Vector3f vertex,
        int corner) {
        // Bedrock UV rotation advances through bottom-left, bottom-right, top-right, top-left.
        float u = corner == 1 || corner == 2 ? mesh.u1(cube, face) : mesh.u0(cube, face);
        float v = corner < 2 ? mesh.v1(cube, face) : mesh.v0(cube, face);
        tessellator.addVertexWithUV(vertex.x, vertex.y, vertex.z, u, v);
    }

    private static Vector3f add(Vector3f a, Vector3f b) {
        return new Vector3f(a.x + b.x, a.y + b.y, a.z + b.z);
    }

    private static void bind(ResourceLocation texture) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(texture);
    }
}
