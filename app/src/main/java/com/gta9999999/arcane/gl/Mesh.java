package com.gta9999999.arcane.gl;

import android.opengl.GLES20;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Procedural 3D mesh geometry (interleaved x,y,z,nx,ny,nz) with zero external asset files.
 */
public class Mesh {
    private static final int STRIDE_BYTES = 6 * 4;
    private final FloatBuffer vertexBuffer;
    private final int vertexCount;

    public Mesh(float[] data) {
        this.vertexCount = data.length / 6;
        ByteBuffer bb = ByteBuffer.allocateDirect(data.length * 4);
        bb.order(ByteOrder.nativeOrder());
        vertexBuffer = bb.asFloatBuffer();
        vertexBuffer.put(data);
        vertexBuffer.position(0);
    }

    public void bind(ShaderProgram shader) {
        vertexBuffer.position(0);
        GLES20.glEnableVertexAttribArray(shader.aPosition);
        GLES20.glVertexAttribPointer(shader.aPosition, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, vertexBuffer);

        vertexBuffer.position(3);
        GLES20.glEnableVertexAttribArray(shader.aNormal);
        GLES20.glVertexAttribPointer(shader.aNormal, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, vertexBuffer);
    }

    public void draw() {
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount);
    }

    private static void addTri(List<Float> out,
                               float x1, float y1, float z1, float nx1, float ny1, float nz1,
                               float x2, float y2, float z2, float nx2, float ny2, float nz2,
                               float x3, float y3, float z3, float nx3, float ny3, float nz3) {
        out.add(x1); out.add(y1); out.add(z1); out.add(nx1); out.add(ny1); out.add(nz1);
        out.add(x2); out.add(y2); out.add(z2); out.add(nx2); out.add(ny2); out.add(nz2);
        out.add(x3); out.add(y3); out.add(z3); out.add(nx3); out.add(ny3); out.add(nz3);
    }

    private static void addQuad(List<Float> out,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float x3, float y3, float z3,
                                float x4, float y4, float z4,
                                float nx, float ny, float nz) {
        addTri(out, x1, y1, z1, nx, ny, nz, x2, y2, z2, nx, ny, nz, x3, y3, z3, nx, ny, nz);
        addTri(out, x1, y1, z1, nx, ny, nz, x3, y3, z3, nx, ny, nz, x4, y4, z4, nx, ny, nz);
    }

    private static float[] toArray(List<Float> list) {
        float[] arr = new float[list.size()];
        for (int i = 0; i < list.size(); i++) arr[i] = list.get(i);
        return arr;
    }

    /** Unit cube centered at origin (-0.5..+0.5 on each axis). */
    public static Mesh createBox() {
        List<Float> v = new ArrayList<>();
        float s = 0.5f;
        // Front (+Z)
        addQuad(v, -s, -s, s, s, -s, s, s, s, s, -s, s, s, 0, 0, 1);
        // Back (-Z)
        addQuad(v, s, -s, -s, -s, -s, -s, -s, s, -s, s, s, -s, 0, 0, -1);
        // Left (-X)
        addQuad(v, -s, -s, -s, -s, -s, s, -s, s, s, -s, s, -s, -1, 0, 0);
        // Right (+X)
        addQuad(v, s, -s, s, s, -s, -s, s, s, -s, s, s, s, 1, 0, 0);
        // Top (+Y)
        addQuad(v, -s, s, s, s, s, s, s, s, -s, -s, s, -s, 0, 1, 0);
        // Bottom (-Y)
        addQuad(v, -s, -s, -s, s, -s, -s, s, -s, s, -s, -s, s, 0, -1, 0);
        return new Mesh(toArray(v));
    }

    /** Flat XZ unit plane centered at origin facing +Y. */
    public static Mesh createPlane() {
        List<Float> v = new ArrayList<>();
        float s = 0.5f;
        addQuad(v, -s, 0, s, s, 0, s, s, 0, -s, -s, 0, -s, 0, 1, 0);
        return new Mesh(toArray(v));
    }

    /** Flat XZ ring (annulus) centered at origin facing +Y, outer radius 1. */
    public static Mesh createRing(int segments, float innerRatio) {
        List<Float> v = new ArrayList<>();
        for (int i = 0; i < segments; i++) {
            double a0 = (i * Math.PI * 2.0) / segments;
            double a1 = ((i + 1) * Math.PI * 2.0) / segments;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            addQuad(v,
                    c0 * innerRatio, 0, s0 * innerRatio,
                    c0, 0, s0,
                    c1, 0, s1,
                    c1 * innerRatio, 0, s1 * innerRatio,
                    0, 1, 0);
        }
        return new Mesh(toArray(v));
    }

    /** Cylinder standing along Y (-0.5..+0.5) with radius 0.5. */
    public static Mesh createCylinder(int segments) {
        List<Float> v = new ArrayList<>();
        float r = 0.5f, h = 0.5f;
        for (int i = 0; i < segments; i++) {
            double a0 = (i * Math.PI * 2.0) / segments;
            double a1 = ((i + 1) * Math.PI * 2.0) / segments;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);

            // Side quad
            addTri(v, c0 * r, -h, s0 * r, c0, 0, s0,
                    c1 * r, -h, s1 * r, c1, 0, s1,
                    c1 * r, h, s1 * r, c1, 0, s1);
            addTri(v, c0 * r, -h, s0 * r, c0, 0, s0,
                    c1 * r, h, s1 * r, c1, 0, s1,
                    c0 * r, h, s0 * r, c0, 0, s0);

            // Top cap
            addTri(v, 0, h, 0, 0, 1, 0,
                    c1 * r, h, s1 * r, 0, 1, 0,
                    c0 * r, h, s0 * r, 0, 1, 0);
            // Bottom cap
            addTri(v, 0, -h, 0, 0, -1, 0,
                    c0 * r, -h, s0 * r, 0, -1, 0,
                    c1 * r, -h, s1 * r, 0, -1, 0);
        }
        return new Mesh(toArray(v));
    }

    /** Pyramid / Cone standing along Y (-0.5..+0.5) with base radius 0.5. */
    public static Mesh createCone(int segments) {
        List<Float> v = new ArrayList<>();
        float r = 0.5f, h = 0.5f;
        for (int i = 0; i < segments; i++) {
            double a0 = (i * Math.PI * 2.0) / segments;
            double a1 = ((i + 1) * Math.PI * 2.0) / segments;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float midC = (float) Math.cos((a0 + a1) * 0.5);
            float midS = (float) Math.sin((a0 + a1) * 0.5);
            float inv = 1f / (float) Math.sqrt(1.25);
            addTri(v,
                    c0 * r, -h, s0 * r, c0 * inv, 0.5f * inv, s0 * inv,
                    c1 * r, -h, s1 * r, c1 * inv, 0.5f * inv, s1 * inv,
                    0, h, 0, midC * inv, 0.5f * inv, midS * inv);
            addTri(v, 0, -h, 0, 0, -1, 0,
                    c0 * r, -h, s0 * r, 0, -1, 0,
                    c1 * r, -h, s1 * r, 0, -1, 0);
        }
        return new Mesh(toArray(v));
    }

    /** Low-poly smooth sphere with radius 0.5 centered at origin. */
    public static Mesh createSphere(int rings, int sectors) {
        List<Float> v = new ArrayList<>();
        float r = 0.5f;
        for (int i = 0; i < rings; i++) {
            double lat0 = Math.PI * (-0.5 + (double) i / rings);
            double lat1 = Math.PI * (-0.5 + (double) (i + 1) / rings);
            float y0 = (float) Math.sin(lat0), r0 = (float) Math.cos(lat0);
            float y1 = (float) Math.sin(lat1), r1 = (float) Math.cos(lat1);

            for (int j = 0; j < sectors; j++) {
                double lon0 = 2.0 * Math.PI * j / sectors;
                double lon1 = 2.0 * Math.PI * (j + 1) / sectors;
                float x00 = (float) (Math.cos(lon0) * r0), z00 = (float) (Math.sin(lon0) * r0);
                float x01 = (float) (Math.cos(lon1) * r0), z01 = (float) (Math.sin(lon1) * r0);
                float x10 = (float) (Math.cos(lon0) * r1), z10 = (float) (Math.sin(lon0) * r1);
                float x11 = (float) (Math.cos(lon1) * r1), z11 = (float) (Math.sin(lon1) * r1);

                addTri(v,
                        x00 * r, y0 * r, z00 * r, x00, y0, z00,
                        x11 * r, y1 * r, z11 * r, x11, y1, z11,
                        x10 * r, y1 * r, z10 * r, x10, y1, z10);
                addTri(v,
                        x00 * r, y0 * r, z00 * r, x00, y0, z00,
                        x01 * r, y0 * r, z01 * r, x01, y0, z01,
                        x11 * r, y1 * r, z11 * r, x11, y1, z11);
            }
        }
        return new Mesh(toArray(v));
    }
}
