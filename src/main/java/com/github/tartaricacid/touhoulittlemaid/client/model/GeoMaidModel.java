package com.github.tartaricacid.touhoulittlemaid.client.model;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.resources.IResource;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.geo.RawGeoModel;
import com.google.gson.Gson;

/**
 * Static 1.7.10 renderer for the upstream Gecko/Bedrock maid model.
 *
 * <p>
 * Bones become {@link ModelRenderer} containers (absolute pivots) and every
 * cube gets its own renderer so per-cube UV and rotation stay correct. Animation
 * is P1.3 work; this class only produces the bind pose.
 * </p>
 */
public class GeoMaidModel extends ModelBase {

    private static final ResourceLocation MODEL_LOCATION = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "models/entity/winefox.json");

    private final List<ModelRenderer> roots = new ArrayList<>();
    private boolean loaded;
    private boolean failed;

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
        float headPitch, float scale) {
        if (!loaded) {
            load();
        }
        if (failed) {
            return;
        }
        for (ModelRenderer root : roots) {
            root.render(scale);
        }
    }

    private void load() {
        loaded = true;
        try {
            // 1.7.10 IResource has no close(); the resource pack owns the stream.
            IResource resource = Minecraft.getMinecraft()
                .getResourceManager()
                .getResource(MODEL_LOCATION);
            RawGeoModel raw = new Gson()
                .fromJson(new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8), RawGeoModel.class);
            if (raw == null || raw.geometries == null || raw.geometries.isEmpty()) {
                failed = true;
                return;
            }
            build(raw.geometries.get(0));
            TouhouLittleMaid.LOGGER.info("Loaded maid geo model {} with {} root bones", MODEL_LOCATION, roots.size());
        } catch (Exception e) {
            failed = true;
            TouhouLittleMaid.LOGGER.error("Failed to load maid geo model {}", MODEL_LOCATION, e);
        }
    }

    private void build(RawGeoModel.Geometry geometry) {
        int texWidth = Math.max(1, geometry.description.textureWidth);
        int texHeight = Math.max(1, geometry.description.textureHeight);
        this.textureWidth = texWidth;
        this.textureHeight = texHeight;

        // Bedrock is y-up; 1.7.10 ModelRenderer space is y-down. Negating y
        // also flips the sign of X/Z rotations (see applyRotation).
        // Pivots are absolute in Bedrock, but rotationPoint is relative to the
        // parent renderer's pivot, so every level is converted to an offset.
        Map<String, double[]> absolutePivots = new HashMap<>();
        for (RawGeoModel.Bone bone : geometry.bones) {
            absolutePivots.put(bone.name, bedrockPoint(bone.pivot));
        }

        Map<String, ModelRenderer> boneRenderers = new HashMap<>();
        for (RawGeoModel.Bone bone : geometry.bones) {
            ModelRenderer renderer = new ModelRenderer(this);
            renderer.setTextureSize(texWidth, texHeight);
            double[] pivot = absolutePivots.get(bone.name);
            double[] parentPivot = bone.parent != null && absolutePivots.containsKey(bone.parent)
                ? absolutePivots.get(bone.parent)
                : new double[] { 0, 0, 0 };
            renderer.setRotationPoint(
                (float) (pivot[0] - parentPivot[0]),
                (float) (pivot[1] - parentPivot[1]),
                (float) (pivot[2] - parentPivot[2]));
            applyRotation(renderer, bone.rotation);
            boneRenderers.put(bone.name, renderer);
        }

        for (RawGeoModel.Bone bone : geometry.bones) {
            ModelRenderer boneRenderer = boneRenderers.get(bone.name);
            if (bone.parent != null && boneRenderers.containsKey(bone.parent)) {
                boneRenderers.get(bone.parent)
                    .addChild(boneRenderer);
            } else {
                roots.add(boneRenderer);
            }
            if (bone.cubes == null) {
                continue;
            }
            double[] bonePivot = absolutePivots.get(bone.name);
            for (RawGeoModel.Cube cube : bone.cubes) {
                ModelRenderer cubeRenderer = new ModelRenderer(this);
                cubeRenderer.setTextureSize(texWidth, texHeight);
                double[] cubePivot = cube.pivot != null ? bedrockPoint(cube.pivot) : bonePivot;
                // Relative to the bone renderer's pivot (its parent).
                cubeRenderer.setRotationPoint(
                    (float) (cubePivot[0] - bonePivot[0]),
                    (float) (cubePivot[1] - bonePivot[1]),
                    (float) (cubePivot[2] - bonePivot[2]));
                applyRotation(cubeRenderer, cube.rotation);
                if (cube.uv != null && cube.uv.length >= 2) {
                    cubeRenderer.setTextureOffset(cube.uv[0], cube.uv[1]);
                }

                double[] origin = bedrockPoint(cube.origin);
                float inflate = (float) cube.inflate;
                int sizeX = Math.max(1, Math.round((float) cube.size[0] + inflate * 2.0F));
                int sizeY = Math.max(1, Math.round((float) cube.size[1] + inflate * 2.0F));
                int sizeZ = Math.max(1, Math.round((float) cube.size[2] + inflate * 2.0F));
                cubeRenderer.addBox(
                    (float) origin[0] - (float) cubePivot[0] - inflate,
                    // addBox extends towards +y only, but the y-mirror means the
                    // box starts at the far edge and grows back up.
                    (float) origin[1] - (float) cubePivot[1] - sizeY + inflate,
                    (float) origin[2] - (float) cubePivot[2] - inflate,
                    sizeX,
                    sizeY,
                    sizeZ);
                boneRenderer.addChild(cubeRenderer);
            }
        }
    }

    /** Bedrock point (y-up) -> 1.7.10 model space (y-down). */
    private static double[] bedrockPoint(double[] point) {
        if (point == null) {
            return new double[] { 0, 0, 0 };
        }
        return new double[] { point[0], -point[1], point[2] };
    }

    /**
     * Rotation angles are used unchanged. RenderLiving renders the model with
     * {@code glScalef(-1,-1,1)}; under that conjugation the world-space sign
     * flips of the reference Gecko renderer cancel out, so the ModelRenderer
     * angles equal the Bedrock angles.
     */
    private static void applyRotation(ModelRenderer renderer, double[] rotation) {
        if (rotation == null || rotation.length < 3) {
            return;
        }
        renderer.rotateAngleX = (float) Math.toRadians(rotation[0]);
        renderer.rotateAngleY = (float) Math.toRadians(rotation[1]);
        renderer.rotateAngleZ = (float) Math.toRadians(rotation[2]);
    }
}
