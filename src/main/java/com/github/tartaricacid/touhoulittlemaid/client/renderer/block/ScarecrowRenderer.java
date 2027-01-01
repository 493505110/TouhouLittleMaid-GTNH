package com.github.tartaricacid.touhoulittlemaid.client.renderer.block;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.IBlockAccess;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.block.BlockScarecrow;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;

/** Renders the upstream Blockbench model and its per-face UVs in the chunk mesh. */
public class ScarecrowRenderer implements ISimpleBlockRenderingHandler {

    // Match the block model's corner order for UV indices (0,0), (0,1), (1,1), (1,0).
    private static final double[][][] FACE_CORNERS = { { { 1, 1, 0 }, { 1, 0, 0 }, { 0, 0, 0 }, { 0, 1, 0 } }, // north
        { { 0, 1, 1 }, { 0, 0, 1 }, { 1, 0, 1 }, { 1, 1, 1 } }, // south
        { { 0, 1, 0 }, { 0, 0, 0 }, { 0, 0, 1 }, { 0, 1, 1 } }, // west
        { { 1, 1, 1 }, { 1, 0, 1 }, { 1, 0, 0 }, { 1, 1, 0 } }, // east
        { { 0, 1, 0 }, { 0, 1, 1 }, { 1, 1, 1 }, { 1, 1, 0 } }, // up
        { { 0, 0, 1 }, { 0, 0, 0 }, { 1, 0, 0 }, { 1, 0, 1 } } // down
    };
    private static final double[][] FACE_NORMALS = { { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 }, { 1, 0, 0 }, { 0, 1, 0 },
        { 0, -1, 0 } };

    private static Model lowerModel;
    private static Model upperModel;

    @Override
    public void renderInventoryBlock(Block block, int meta, int modelId, RenderBlocks renderer) {}

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        if (!(block instanceof BlockScarecrow)) {
            return false;
        }
        int meta = world.getBlockMetadata(x, y, z);
        boolean upper = (meta & 8) != 0;
        Model model = getModel(upper);
        IIcon icon = ((BlockScarecrow) block).getModelIcon(upper);
        if (model == null || icon == null) {
            return false;
        }

        Tessellator tessellator = Tessellator.instance;
        int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
        for (Quad quad : model.quads) {
            double[][] vertices = quad.vertices;
            double[] normal = quad.normal;
            float shade = shade(normal, quad.rotation, quad.rotationAxis, meta & 3);
            tessellator.setBrightness(brightness);
            tessellator.setColorOpaque_F(shade, shade, shade);
            for (int i = 0; i < 4; i++) {
                double[] point = rotate(vertices[i], quad.rotation, quad.rotationAxis, quad.rotationOrigin);
                rotateFacing(point, meta & 3, 16);
                float u = icon.getMinU() + (float) (quad.uv[i][0] / 16.0D) * (icon.getMaxU() - icon.getMinU());
                float v = icon.getMinV() + (float) (quad.uv[i][1] / 16.0D) * (icon.getMaxV() - icon.getMinV());
                tessellator.addVertexWithUV(x + point[0] / 16.0D, y + point[1] / 16.0D, z + point[2] / 16.0D, u, v);
            }
        }
        renderer.setRenderBounds(0, 0, 0, 1, 1, 1);
        return true;
    }

    private static float shade(double[] sourceNormal, double rotation, int rotationAxis, int facing) {
        double[] normal = rotateVector(sourceNormal, rotation, rotationAxis);
        rotateFacing(normal, facing, 0);
        if (normal[1] > 0.5D) {
            return 1.0F;
        }
        if (normal[1] < -0.5D) {
            return 0.5F;
        }
        return Math.abs(normal[0]) > Math.abs(normal[2]) ? 0.6F : 0.8F;
    }

    private static Model getModel(boolean upper) {
        if (upper) {
            if (upperModel == null) {
                upperModel = loadModel("scarecrow_upper");
            }
            return upperModel;
        }
        if (lowerModel == null) {
            lowerModel = loadModel("scarecrow_lower");
        }
        return lowerModel;
    }

    private static Model loadModel(String name) {
        ResourceLocation location = new ResourceLocation(TouhouLittleMaid.MOD_ID, "models/block/" + name + ".json");
        try (InputStreamReader reader = new InputStreamReader(
            net.minecraft.client.Minecraft.getMinecraft()
                .getResourceManager()
                .getResource(location)
                .getInputStream(),
            StandardCharsets.UTF_8)) {
            JsonObject root = new JsonParser().parse(reader)
                .getAsJsonObject();
            JsonArray elements = root.getAsJsonArray("elements");
            List<Quad> quads = new ArrayList<>();
            for (JsonElement element : elements) {
                readElement(element.getAsJsonObject(), quads);
            }
            return new Model(quads);
        } catch (IOException | RuntimeException e) {
            TouhouLittleMaid.LOGGER.error("Failed to load scarecrow model {}", location, e);
            return null;
        }
    }

    private static void readElement(JsonObject element, List<Quad> quads) {
        double[] from = vector(element.getAsJsonArray("from"));
        double[] to = vector(element.getAsJsonArray("to"));
        JsonObject rotation = element.has("rotation") ? element.getAsJsonObject("rotation") : null;
        int axis = rotation == null ? 0
            : axisIndex(
                rotation.get("axis")
                    .getAsString());
        double angle = rotation == null ? 0
            : rotation.get("angle")
                .getAsDouble();
        double[] origin = rotation == null ? new double[] { 8, 8, 8 } : vector(rotation.getAsJsonArray("origin"));
        // The upper model uses reversed bounds for inward-facing shell elements.
        double dx = to[0] - from[0];
        double dy = to[1] - from[1];
        double dz = to[2] - from[2];
        double xSign = Math.signum(dx);
        double ySign = Math.signum(dy);
        double zSign = Math.signum(dz);
        JsonObject faces = element.getAsJsonObject("faces");
        String[] directions = { "north", "south", "west", "east", "up", "down" };
        for (int face = 0; face < directions.length; face++) {
            if (!faces.has(directions[face])) {
                continue;
            }
            JsonObject faceData = faces.getAsJsonObject(directions[face]);
            JsonArray uvRect = faceData.getAsJsonArray("uv");
            double u0 = uvRect.get(0)
                .getAsDouble();
            double v0 = uvRect.get(1)
                .getAsDouble();
            double u1 = uvRect.get(2)
                .getAsDouble();
            double v1 = uvRect.get(3)
                .getAsDouble();
            double[][] corners = new double[4][3];
            double[][] uv = { { u0, v0 }, { u0, v1 }, { u1, v1 }, { u1, v0 } };
            for (int i = 0; i < 4; i++) {
                double[] corner = FACE_CORNERS[face][i];
                corners[i] = new double[] { from[0] + dx * corner[0], from[1] + dy * corner[1],
                    from[2] + dz * corner[2] };
            }
            double[] nominalNormal = FACE_NORMALS[face];
            double[] normal = { nominalNormal[0] * ySign * zSign, nominalNormal[1] * xSign * zSign,
                nominalNormal[2] * xSign * ySign };
            quads.add(new Quad(corners, uv, normal, angle, axis, origin));
        }
    }

    private static double[] vector(JsonArray array) {
        return new double[] { array.get(0)
            .getAsDouble(),
            array.get(1)
                .getAsDouble(),
            array.get(2)
                .getAsDouble() };
    }

    private static int axisIndex(String axis) {
        return switch (axis) {
            case "x" -> 0;
            case "y" -> 1;
            default -> 2;
        };
    }

    private static double[] rotate(double[] point, double degrees, int axis, double[] origin) {
        double[] relative = { point[0] - origin[0], point[1] - origin[1], point[2] - origin[2] };
        double[] rotated = rotateVector(relative, degrees, axis);
        return new double[] { rotated[0] + origin[0], rotated[1] + origin[1], rotated[2] + origin[2] };
    }

    private static double[] rotateVector(double[] vector, double degrees, int axis) {
        if (degrees == 0) {
            return vector.clone();
        }
        double angle = Math.toRadians(degrees);
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double x = vector[0];
        double y = vector[1];
        double z = vector[2];
        return switch (axis) {
            case 0 -> new double[] { x, y * cos - z * sin, y * sin + z * cos };
            case 1 -> new double[] { x * cos + z * sin, y, -x * sin + z * cos };
            default -> new double[] { x * cos - y * sin, x * sin + y * cos, z };
        };
    }

    // PORT: upstream blockstates/scarecrow.json uses SOUTH as its unrotated model.
    // Positions rotate around the block center; directions rotate around zero.
    private static void rotateFacing(double[] point, int facing, double extent) {
        double x = point[0];
        double z = point[2];
        switch (facing) {
            case 0 -> {
                point[0] = extent - x;
                point[2] = extent - z;
            }
            case 2 -> {
                point[0] = extent - z;
                point[2] = x;
            }
            case 3 -> {
                point[0] = z;
                point[2] = extent - x;
            }
            default -> {}
        }
    }

    @Override
    public boolean shouldRender3DInInventory(int modelId) {
        return false;
    }

    @Override
    public int getRenderId() {
        return BlockScarecrow.renderId;
    }

    private static final class Model {

        private final List<Quad> quads;

        private Model(List<Quad> quads) {
            this.quads = quads;
        }
    }

    private static final class Quad {

        private final double[][] vertices;
        private final double[][] uv;
        private final double[] normal;
        private final double rotation;
        private final int rotationAxis;
        private final double[] rotationOrigin;

        private Quad(double[][] vertices, double[][] uv, double[] normal, double rotation, int rotationAxis,
            double[] rotationOrigin) {
            this.vertices = vertices;
            this.uv = uv;
            this.normal = normal;
            this.rotation = rotation;
            this.rotationAxis = rotationAxis;
            this.rotationOrigin = rotationOrigin;
        }
    }
}
