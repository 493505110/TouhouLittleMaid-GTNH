package com.github.tartaricacid.touhoulittlemaid.client.model.geo;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.google.gson.Gson;

/**
 * Runtime geometry for the 1.7.10 Gecko adapter.
 *
 * <p>
 * Coordinates follow the validated GTNH 1.7.10 Gecko port: model space is
 * mirrored on X, y is up, and pivot/rotation conventions match
 * {@code LegacyGeckoMaidRenderer}. Cubes are pre-transformed into world units
 * so rendering only applies bone pivots.
 * </p>
 */
public final class GeoModelData {

    public final int textureWidth;
    public final int textureHeight;
    public final List<Bone> roots = new ArrayList<>();

    private GeoModelData(int textureWidth, int textureHeight) {
        this.textureWidth = textureWidth;
        this.textureHeight = textureHeight;
    }

    public static final class Bone {

        public String name;
        public float[] pivot;
        public float rotationX;
        public float rotationY;
        public float rotationZ;
        /**
         * Winefox contains a second, complete fox-form skeleton under
         * {@code FOX}; animations hide it for the humanoid form. Until the
         * animation runtime lands (P1.3), skip it so the bind pose shows only
         * the maid.
         */
        public boolean hidden;
        public final List<Bone> children = new ArrayList<>();
        public final List<Cube> cubes = new ArrayList<>();
    }

    public static final class Cube {

        public float[] p;
        public float[] dx;
        public float[] dy;
        public float[] dz;
        /** Per face: u0, v0, u1, v1 for down, up, north, south, west, east. */
        public final float[] u0 = new float[6];
        public final float[] v0 = new float[6];
        public final float[] u1 = new float[6];
        public final float[] v1 = new float[6];
        public boolean mirrored;
    }

    public static GeoModelData load(IResourceManager resources, ResourceLocation location) {
        try {
            RawGeoModel raw = new Gson().fromJson(
                new InputStreamReader(
                    resources.getResource(location)
                        .getInputStream(),
                    StandardCharsets.UTF_8),
                RawGeoModel.class);
            if (raw == null || raw.geometries == null || raw.geometries.isEmpty()) {
                return null;
            }
            GeoModelData data = build(raw.geometries.get(0));
            TouhouLittleMaid.LOGGER.info(
                "Loaded maid geo model {} ({} root bones, {}x{})",
                location,
                data.roots.size(),
                data.textureWidth,
                data.textureHeight);
            return data;
        } catch (Exception e) {
            TouhouLittleMaid.LOGGER.error("Failed to load maid geo model {}", location, e);
            return null;
        }
    }

    private static GeoModelData build(RawGeoModel.Geometry geometry) {
        int texWidth = Math.max(1, geometry.description.textureWidth);
        int texHeight = Math.max(1, geometry.description.textureHeight);
        GeoModelData data = new GeoModelData(texWidth, texHeight);

        Map<String, Bone> byName = new HashMap<>();
        Map<String, RawGeoModel.Bone> rawByName = new HashMap<>();
        for (RawGeoModel.Bone rawBone : geometry.bones) {
            Bone bone = new Bone();
            bone.name = rawBone.name;
            bone.pivot = toWorldPoint(rawBone.pivot);
            bone.hidden = "FOX".equals(rawBone.name);
            float[] rotation = toWorldRotation(rawBone.rotation);
            bone.rotationX = rotation[0];
            bone.rotationY = rotation[1];
            bone.rotationZ = rotation[2];
            byName.put(bone.name, bone);
            rawByName.put(bone.name, rawBone);
        }

        for (RawGeoModel.Bone rawBone : geometry.bones) {
            Bone bone = byName.get(rawBone.name);
            if (rawBone.parent != null && byName.containsKey(rawBone.parent)) {
                byName.get(rawBone.parent).children.add(bone);
            } else {
                data.roots.add(bone);
            }
            if (rawBone.cubes != null) {
                for (RawGeoModel.Cube rawCube : rawBone.cubes) {
                    bone.cubes.add(buildCube(rawCube, rawBone, texWidth, texHeight));
                }
            }
        }
        return data;
    }

    private static Cube buildCube(RawGeoModel.Cube raw, RawGeoModel.Bone bone, int texWidth, int texHeight) {
        float scale = 0.0625F;
        double[] size = raw.size == null ? new double[] { 1, 1, 1 } : raw.size;
        double[] rawOrigin = raw.origin == null ? new double[] { 0, 0, 0 } : raw.origin;
        float sourceInflate = (float) raw.inflate / 16.0F;

        float sx = (float) size[0] * scale;
        float sy = (float) size[1] * scale;
        float sz = (float) size[2] * scale;
        float ox = (float) rawOrigin[0] * scale;
        float oy = (float) rawOrigin[1] * scale;
        float oz = (float) rawOrigin[2] * scale;

        float diffX = Math.max(0.001F, sx + sourceInflate * 2.0F);
        float px = -(ox + sx) - sourceInflate;
        boolean mirrored = raw.mirror != null && raw.mirror;
        if (mirrored) {
            px += diffX;
            diffX = -diffX;
        }
        float py = oy - sourceInflate;
        float pz = oz - sourceInflate;

        float[] bonePivot = toWorldPoint(bone.pivot);
        float[] pivot = raw.pivot != null ? toWorldPoint(raw.pivot) : bonePivot;
        float[] rot = toWorldRotation(raw.rotation);
        float[] r = rotationZYX(rot[0], rot[1], rot[2]);

        Cube cube = new Cube();
        cube.mirrored = mirrored;
        cube.p = add(mul(r, new float[] { px - pivot[0], py - pivot[1], pz - pivot[2] }), pivot);
        cube.dx = mul(r, new float[] { diffX, 0, 0 });
        cube.dy = mul(r, new float[] { 0, sy + sourceInflate * 2.0F, 0 });
        cube.dz = mul(r, new float[] { 0, 0, sz + sourceInflate * 2.0F });

        writeBoxUv(cube, raw.uv, size, texWidth, texHeight);
        return cube;
    }

    private static void writeBoxUv(Cube cube, int[] uv, double[] size, int texWidth, int texHeight) {
        int ux = uv != null && uv.length >= 2 ? uv[0] : 0;
        int uy = uv != null && uv.length >= 2 ? uv[1] : 0;
        float su = (float) Math.floor(size[0]);
        float sv = (float) Math.floor(size[1]);
        float sw = (float) Math.floor(size[2]);

        // Order: down, up, north, south, west, east.
        setFace(cube, 0, ux + sw + su, uy + sw, su, -sw, texWidth, texHeight);
        setFace(cube, 1, ux + sw, uy, su, sw, texWidth, texHeight);
        setFace(cube, 2, ux + sw, uy + sw, su, sv, texWidth, texHeight);
        setFace(cube, 3, ux + sw + su + sw, uy + sw, su, sv, texWidth, texHeight);
        setFace(cube, 4, ux + sw + su, uy + sw, sw, sv, texWidth, texHeight);
        setFace(cube, 5, ux, uy + sw, sw, sv, texWidth, texHeight);
    }

    private static void setFace(Cube cube, int face, float u, float v, float du, float dv, int texWidth,
        int texHeight) {
        cube.u0[face] = u / texWidth;
        cube.v0[face] = v / texHeight;
        cube.u1[face] = (u + du) / texWidth;
        cube.v1[face] = (v + dv) / texHeight;
    }

    private static float[] toWorldPoint(double[] p) {
        if (p == null || p.length < 3) {
            return new float[] { 0, 0, 0 };
        }
        return new float[] { (float) -p[0] * 0.0625F, (float) p[1] * 0.0625F, (float) p[2] * 0.0625F };
    }

    private static float[] toWorldRotation(double[] rotation) {
        if (rotation == null || rotation.length < 3) {
            return new float[] { 0, 0, 0 };
        }
        return new float[] { (float) Math.toRadians(-rotation[0]), (float) Math.toRadians(-rotation[1]),
            (float) Math.toRadians(rotation[2]) };
    }

    /** R = Rz * Ry * Rx, matching JOML rotateZYX and the 1.7.10 rotate order. */
    private static float[] rotationZYX(float rx, float ry, float rz) {
        float cx = (float) Math.cos(rx);
        float sx = (float) Math.sin(rx);
        float cy = (float) Math.cos(ry);
        float sy = (float) Math.sin(ry);
        float cz = (float) Math.cos(rz);
        float sz = (float) Math.sin(rz);
        return new float[] { cy * cz, cz * sx * sy - cx * sz, cx * cz * sy + sx * sz, cy * sz, cx * cz + sx * sy * sz,
            -cz * sx + cx * sy * sz, -sy, cy * sx, cx * cy };
    }

    private static float[] mul(float[] m, float[] v) {
        return new float[] { m[0] * v[0] + m[1] * v[1] + m[2] * v[2], m[3] * v[0] + m[4] * v[1] + m[5] * v[2],
            m[6] * v[0] + m[7] * v[1] + m[8] * v[2] };
    }

    private static float[] add(float[] a, float[] b) {
        return new float[] { a[0] + b[0], a[1] + b[1], a[2] + b[2] };
    }
}
