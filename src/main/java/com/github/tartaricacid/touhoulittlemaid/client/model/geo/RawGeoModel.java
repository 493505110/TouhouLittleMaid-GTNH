package com.github.tartaricacid.touhoulittlemaid.client.model.geo;

import java.util.List;

import com.google.gson.annotations.SerializedName;

/**
 * Minimal POJO for Bedrock/Gecko geometry files (format_version 1.12.0).
 *
 * <p>
 * Only the fields needed by the 1.7.10 static renderer are mapped. Animation,
 * locators, per-face UVs and polygon meshes are intentionally ignored for now.
 * </p>
 */
public final class RawGeoModel {

    @SerializedName("minecraft:geometry")
    public List<Geometry> geometries;

    public static final class Geometry {

        public Description description;
        public List<Bone> bones;
    }

    public static final class Description {

        @SerializedName("texture_width")
        public int textureWidth = 64;

        @SerializedName("texture_height")
        public int textureHeight = 32;
    }

    public static final class Bone {

        public String name;
        public String parent;
        public double[] pivot;
        public double[] rotation;
        public List<Cube> cubes;
    }

    public static final class Cube {

        public double[] origin;
        public double[] size;
        public double[] pivot;
        public double[] rotation;
        public int[] uv;
        public double inflate;
        public Boolean mirror;
    }
}
