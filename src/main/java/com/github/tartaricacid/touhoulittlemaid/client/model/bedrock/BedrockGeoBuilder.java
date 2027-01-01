package com.github.tartaricacid.touhoulittlemaid.client.model.bedrock;

import org.joml.Vector3f;

import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.Cube;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.ModelProperties;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.tree.RawBoneGroup;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.GeoBuilder;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoMesh;

// PORT: simplebedrockmodel BedrockCubeBox permits signed inflated sizes; Gecko clamps these to 0.001.
final class BedrockGeoBuilder extends GeoBuilder {

    @Override
    public GeoBone constructBone(RawBoneGroup group, ModelProperties properties, int depth) {
        GeoBone bone = super.constructBone(group, properties, depth);
        Cube[] cubes = group.selfBone.getCubes();
        if (cubes == null) {
            return bone;
        }
        GeoMesh mesh = bone.cubes();
        for (int i = 0; i < cubes.length; i++) {
            Cube cube = cubes[i];
            double inflate = cube.getInflate() == null
                ? group.selfBone.getInflate() == null ? 0 : group.selfBone.getInflate()
                : cube.getInflate();
            double[] size = cube.getSize();
            boolean mirror = cube.getMirror() == null ? Boolean.TRUE.equals(group.selfBone.getMirror())
                : cube.getMirror();
            float width = (float) (size[0] + 2 * inflate) / 16;
            if (mirror && width < 0.001F) {
                // Gecko moved the mirrored origin by its clamped width before applying the cube rotation.
                mesh.position(i)
                    .add(new Vector3f(mesh.dx(i)).mul(-(width - 0.001F) / 0.001F));
            }
            restoreSize(mesh.dx(i), width);
            restoreSize(mesh.dy(i), (float) (size[1] + 2 * inflate) / 16);
            restoreSize(mesh.dz(i), (float) (size[2] + 2 * inflate) / 16);
        }
        return bone;
    }

    private static void restoreSize(Vector3f axis, float size) {
        if (size < 0.001F) {
            axis.mul(size / 0.001F);
        }
    }
}
