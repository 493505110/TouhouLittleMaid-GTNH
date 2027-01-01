package com.github.tartaricacid.touhoulittlemaid.client.model.geo;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.renderer.Tessellator;

import org.joml.Vector3f;

import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoMesh;

/** Baked maid vertices shared by entities; bone transforms and GL state remain live in the renderer. */
public final class MaidMeshVertices {

    // GeoMesh is baked once. Weak keys allow replaced model geometry to be reclaimed without a GL lifecycle.
    private static final Map<GeoMesh, MaidMeshVertices> CACHE = new WeakHashMap<>();

    private final float[] vertices;

    private MaidMeshVertices(GeoMesh mesh) {
        int faces = 0;
        for (int cube = 0; cube < mesh.cubeCount(); cube++) {
            faces += Integer.bitCount(mesh.faces(cube) & 63);
        }
        this.vertices = new float[faces * 4 * 5];
        int offset = 0;
        for (int cube = 0; cube < mesh.cubeCount(); cube++) {
            Vector3f p = mesh.position(cube);
            Vector3f dx = mesh.dx(cube);
            Vector3f dy = mesh.dy(cube);
            Vector3f dz = mesh.dz(cube);
            // Keep the old float addition order, including c110/c111, for bit-identical positions.
            Vector3f c100 = add(p, dx);
            Vector3f c010 = add(p, dy);
            Vector3f c110 = add(c100, dy);
            Vector3f c001 = add(p, dz);
            Vector3f c101 = add(c100, dz);
            Vector3f c011 = add(c010, dz);
            Vector3f c111 = add(c110, dz);
            int visible = mesh.faces(cube);
            if ((visible & 1) != 0) offset = quad(offset, mesh, cube, 0, c101, c001, p, c100);
            if ((visible & 2) != 0) offset = quad(offset, mesh, cube, 1, c110, c010, c011, c111);
            if ((visible & 4) != 0) offset = quad(offset, mesh, cube, 2, c100, p, c010, c110);
            if ((visible & 8) != 0) offset = quad(offset, mesh, cube, 3, c001, c101, c111, c011);
            if ((visible & 16) != 0) offset = quad(offset, mesh, cube, 4, p, c001, c011, c010);
            if ((visible & 32) != 0) offset = quad(offset, mesh, cube, 5, c101, c100, c110, c111);
        }
    }

    /** Called from the client render thread; no entity or animated bone state is cached. */
    public static MaidMeshVertices get(GeoMesh mesh) {
        MaidMeshVertices cached = CACHE.get(mesh);
        if (cached == null) {
            cached = new MaidMeshVertices(mesh);
            CACHE.put(mesh, cached);
        }
        return cached;
    }

    public void appendTo(Tessellator tessellator) {
        appendTo(tessellator, 1.0F);
    }

    public void appendTo(Tessellator tessellator, float alpha) {
        if (this.vertices.length == 0) {
            return;
        }
        tessellator.setColorRGBA_F(1.0F, 1.0F, 1.0F, alpha);
        tessellator.setNormal(0.0F, 1.0F, 0.0F);
        for (int offset = 0; offset < this.vertices.length; offset += 5) {
            tessellator.addVertexWithUV(
                this.vertices[offset],
                this.vertices[offset + 1],
                this.vertices[offset + 2],
                this.vertices[offset + 3],
                this.vertices[offset + 4]);
        }
    }

    private int quad(int offset, GeoMesh mesh, int cube, int face, Vector3f v0, Vector3f v1, Vector3f v2, Vector3f v3) {
        offset = vertex(offset, v0, mesh.u0(cube, face), mesh.v1(cube, face));
        offset = vertex(offset, v1, mesh.u1(cube, face), mesh.v1(cube, face));
        offset = vertex(offset, v2, mesh.u1(cube, face), mesh.v0(cube, face));
        return vertex(offset, v3, mesh.u0(cube, face), mesh.v0(cube, face));
    }

    private int vertex(int offset, Vector3f point, float u, float v) {
        this.vertices[offset] = point.x;
        this.vertices[offset + 1] = point.y;
        this.vertices[offset + 2] = point.z;
        this.vertices[offset + 3] = u;
        this.vertices[offset + 4] = v;
        return offset + 5;
    }

    private static Vector3f add(Vector3f a, Vector3f b) {
        return new Vector3f(a.x + b.x, a.y + b.y, a.z + b.z);
    }
}
