package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Vector3f;

import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoMesh;

/** PORT: upstream GeckoLayerMaidBipedHead — fit legacy skulls to each model's head mesh. */
public record HeadwearPlacement(float x, float y, float z, float size, float top) {

    private static final Map<GeoBone, HeadwearPlacement> CACHE = new WeakHashMap<>();
    private static final HeadwearPlacement FALLBACK = new HeadwearPlacement(0, 0.25F, 0, 0.5F, 0.5F);

    public static HeadwearPlacement of(GeoBone head) {
        return CACHE.computeIfAbsent(head, HeadwearPlacement::measure);
    }

    private static HeadwearPlacement measure(GeoBone head) {
        GeoMesh mesh = head.cubes();
        if (mesh == null || mesh.cubeCount() == 0) {
            return FALLBACK;
        }
        // Hair, ears and hats live in child bones. Use the largest solid head cube,
        // excluding thin face details, rather than fitting all decorative geometry.
        int main = -1;
        float volume = 0;
        for (int cube = 0; cube < mesh.cubeCount(); cube++) {
            float candidate = Math.abs(
                mesh.dx(cube)
                    .dot(new Vector3f(mesh.dy(cube)).cross(mesh.dz(cube))));
            if (candidate > volume) {
                main = cube;
                volume = candidate;
            }
        }
        if (main < 0) {
            return FALLBACK;
        }
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        for (int corner = 0; corner < 8; corner++) {
            Vector3f point = new Vector3f(mesh.position(main));
            if ((corner & 1) != 0) point.add(mesh.dx(main));
            if ((corner & 2) != 0) point.add(mesh.dy(main));
            if ((corner & 4) != 0) point.add(mesh.dz(main));
            min.min(point);
            max.max(point);
        }
        Vector3f pivot = new Vector3f(head.pivot()).mul(0.0625F);
        float size = Math.max(max.x - min.x, Math.max(max.y - min.y, max.z - min.z));
        return new HeadwearPlacement(
            (min.x + max.x) / 2 - pivot.x,
            (min.y + max.y) / 2 - pivot.y,
            (min.z + max.z) / 2 - pivot.z,
            size,
            max.y - pivot.y);
    }
}
