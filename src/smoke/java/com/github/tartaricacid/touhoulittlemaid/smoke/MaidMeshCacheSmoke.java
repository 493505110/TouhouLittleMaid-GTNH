// MIT. Compare the cached path against the original renderer using actual Tessellator buffers.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.client.renderer.Tessellator;

import org.joml.Vector3f;

import com.github.tartaricacid.touhoulittlemaid.client.model.geo.MaidMeshVertices;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.Converter;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.tree.RawGeometryTree;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.GeoBuilder;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoMesh;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

public final class MaidMeshCacheSmoke {

    private static final Field RAW = field("rawBuffer");
    private static final Field RAW_SIZE = field("rawBufferIndex");
    private static final Field DRAWING = field("isDrawing");
    private static final Field VERTEX_COUNT = field("vertexCount");
    private static volatile long blackhole;
    private static int checks;

    private MaidMeshCacheSmoke() {}

    public static void main(String[] args) throws Exception {
        List<GeoMesh> winefox = null;
        int meshCount = 0;
        long cubes = 0;
        long vertices = 0;
        for (String model : List.of("winefox", "winefox_matured", "winefox_jk", "winefox_hanfu")) {
            List<GeoMesh> meshes = load(model);
            if (winefox == null) winefox = meshes;
            for (GeoMesh mesh : meshes) {
                meshCount++;
                Tessellator reference = new Tessellator();
                reference.startDrawingQuads();
                legacy(reference, mesh);
                int[] expected = Arrays.copyOf((int[]) RAW.get(reference), RAW_SIZE.getInt(reference));
                Tessellator cached = new Tessellator();
                cached.startDrawingQuads();
                MaidMeshVertices.get(mesh)
                    .appendTo(cached);
                int[] actual = Arrays.copyOf((int[]) RAW.get(cached), RAW_SIZE.getInt(cached));
                check(Arrays.equals(actual, expected), model + " complete buffer parity");
                check(MaidMeshVertices.get(mesh) == MaidMeshVertices.get(mesh), "shared immutable cache");
                check(VERTEX_COUNT.getInt(cached) == VERTEX_COUNT.getInt(reference), "same vertex count");
                cubes += mesh.cubeCount();
                vertices += VERTEX_COUNT.getInt(cached);
            }
        }
        check(winefox != null && !winefox.isEmpty(), "real geometry loaded");
        Tessellator buffer = new Tessellator();
        measure(buffer, winefox, false, 100);
        measure(buffer, winefox, true, 100);
        for (int round = 0; round < 3; round++) {
            Metrics legacy = measure(buffer, winefox, false, 400);
            Metrics cached = measure(buffer, winefox, true, 400);
            check(cached.allocated <= legacy.allocated, "cached submission does not add allocations");
            System.out.println(
                "MAID_MESH_BENCH round=" + round
                    + " renders=400 legacyMs="
                    + legacy.nanos / 1e6
                    + " cachedMs="
                    + cached.nanos / 1e6
                    + " legacyBytes="
                    + legacy.allocated
                    + " cachedBytes="
                    + cached.allocated);
        }
        System.out.println(
            "MAID_MESH_CACHE_PASS models=4 meshesChecked=" + meshCount
                + " cubes="
                + cubes
                + " vertices="
                + vertices
                + " checks="
                + checks
                + " sink="
                + blackhole);
    }

    private static Metrics measure(Tessellator buffer, List<GeoMesh> meshes, boolean cached, int renders)
        throws Exception {
        var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        check(bean.isThreadAllocatedMemorySupported(), "allocation counter supported");
        if (!bean.isThreadAllocatedMemoryEnabled()) bean.setThreadAllocatedMemoryEnabled(true);
        long id = Thread.currentThread()
            .threadId();
        long bytes = bean.getThreadAllocatedBytes(id);
        long start = System.nanoTime();
        long sink = 0;
        for (int render = 0; render < renders; render++) {
            for (GeoMesh mesh : meshes) {
                buffer.startDrawingQuads();
                if (cached) MaidMeshVertices.get(mesh)
                    .appendTo(buffer);
                else legacy(buffer, mesh);
                sink += VERTEX_COUNT.getInt(buffer);
                // No GL draw: isolate actual CPU vertex submission from driver/context costs.
                DRAWING.setBoolean(buffer, false);
            }
        }
        long nanos = System.nanoTime() - start;
        long allocated = bean.getThreadAllocatedBytes(id) - bytes;
        blackhole = sink;
        return new Metrics(nanos, allocated);
    }

    private static List<GeoMesh> load(String name) throws Exception {
        Path path = Path.of("src/main/resources/assets/touhou_little_maid/geo/entity/" + name + ".json");
        try (InputStream stream = Files.newInputStream(path)) {
            GeoModel model = GeoBuilder.getGeoBuilder()
                .constructGeoModel(RawGeometryTree.parseHierarchy(Converter.fromInputStream(stream)));
            List<GeoMesh> meshes = new ArrayList<>();
            for (GeoBone bone : model.topLevelBones()) collect(bone, meshes);
            return meshes;
        }
    }

    private static void collect(GeoBone bone, List<GeoMesh> meshes) {
        if (bone.cubes()
            .cubeCount() > 0) meshes.add(bone.cubes());
        for (GeoBone child : bone.children()) collect(child, meshes);
    }

    // Original RenderMaid mesh path, kept only as an independent parity/performance reference.
    private static void legacy(Tessellator tessellator, GeoMesh mesh) {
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
            if ((faces & 1) != 0) quad(tessellator, mesh, i, 0, c101, c001, p, c100);
            if ((faces & 2) != 0) quad(tessellator, mesh, i, 1, c110, c010, c011, c111);
            if ((faces & 4) != 0) quad(tessellator, mesh, i, 2, c100, p, c010, c110);
            if ((faces & 8) != 0) quad(tessellator, mesh, i, 3, c001, c101, c111, c011);
            if ((faces & 16) != 0) quad(tessellator, mesh, i, 4, p, c001, c011, c010);
            if ((faces & 32) != 0) quad(tessellator, mesh, i, 5, c101, c100, c110, c111);
        }
    }

    private static void quad(Tessellator tessellator, GeoMesh mesh, int cube, int face, Vector3f v0, Vector3f v1,
        Vector3f v2, Vector3f v3) {
        tessellator.setColorRGBA_F(1, 1, 1, 1);
        tessellator.setNormal(0, 1, 0);
        tessellator.addVertexWithUV(v0.x, v0.y, v0.z, mesh.u0(cube, face), mesh.v1(cube, face));
        tessellator.addVertexWithUV(v1.x, v1.y, v1.z, mesh.u1(cube, face), mesh.v1(cube, face));
        tessellator.addVertexWithUV(v2.x, v2.y, v2.z, mesh.u1(cube, face), mesh.v0(cube, face));
        tessellator.addVertexWithUV(v3.x, v3.y, v3.z, mesh.u0(cube, face), mesh.v0(cube, face));
    }

    private static Vector3f add(Vector3f a, Vector3f b) {
        return new Vector3f(a.x + b.x, a.y + b.y, a.z + b.z);
    }

    private static Field field(String name) {
        try {
            Field field = Tessellator.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        checks++;
    }

    private record Metrics(long nanos, long allocated) {}
}
