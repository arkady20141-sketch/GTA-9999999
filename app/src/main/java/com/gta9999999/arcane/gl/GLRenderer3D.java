package com.gta9999999.arcane.gl;

import android.graphics.Color;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;

import com.gta9999999.arcane.game.GameEngine;
import com.gta9999999.arcane.game.GameState;
import com.gta9999999.arcane.game.Mission;
import com.gta9999999.arcane.game.Npc;
import com.gta9999999.arcane.game.Outfit;
import com.gta9999999.arcane.game.Particle;
import com.gta9999999.arcane.game.Player;
import com.gta9999999.arcane.game.Projectile;
import com.gta9999999.arcane.game.Vehicle;
import com.gta9999999.arcane.game.WorldMap;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Pure-Java OpenGL ES 2.0 real-time 3D renderer for Arcane Vice.
 * Renders the entire fantasy open-world city, vehicles, articulated characters,
 * superpowers, fog, lighting, and sky with zero heavy third-party engines.
 *
 * Coordinate mapping: world (x, y) -> GL (x, 0, y); height -> GL +Y.
 */
public class GLRenderer3D implements GLSurfaceView.Renderer {
    public interface FrameCallback {
        void onFrameUpdated();
    }

    private final GameEngine engine;
    private final FrameCallback frameCallback;

    private ShaderProgram shader;
    private Mesh boxMesh;
    private Mesh planeMesh;
    private Mesh ringMesh;
    private Mesh cylMesh;
    private Mesh coneMesh;
    private Mesh sphereMesh;

    private final float[] projMatrix = new float[16];
    private final float[] viewMatrix = new float[16];
    private final float[] viewProjMatrix = new float[16];
    private final float[] modelMatrix = new float[16];
    private final float[] mvpMatrix = new float[16];

    // Snapshot for thread-safe 3D -> 2D screen label projection in HudOverlayView
    private final float[] hudViewProj = new float[16];
    private final Object matrixLock = new Object();
    private volatile int surfaceWidth = 1280;
    private volatile int surfaceHeight = 720;

    private float camPosX, camPosY, camPosZ;
    private long prevNanos = 0L;
    private static final float CULL_DIST_SQ = 1650f * 1650f;

    public GLRenderer3D(GameEngine engine, FrameCallback frameCallback) {
        this.engine = engine;
        this.frameCallback = frameCallback;
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.06f, 0.08f, 0.17f, 1.0f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnable(GLES20.GL_CULL_FACE);
        GLES20.glCullFace(GLES20.GL_BACK);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);

        shader = new ShaderProgram();
        boxMesh = Mesh.createBox();
        planeMesh = Mesh.createPlane();
        ringMesh = Mesh.createRing(24, 0.78f);
        cylMesh = Mesh.createCylinder(12);
        coneMesh = Mesh.createCone(8);
        sphereMesh = Mesh.createSphere(8, 12);

        prevNanos = System.nanoTime();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        surfaceWidth = Math.max(1, width);
        surfaceHeight = Math.max(1, height);
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight);
        float ratio = (float) surfaceWidth / (float) surfaceHeight;
        Matrix.perspectiveM(projMatrix, 0, 56f, ratio, 4f, 2800f);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        float dt = (prevNanos == 0L) ? 0.016f : (now - prevNanos) / 1_000_000_000f;
        prevNanos = now;

        engine.update(dt);
        if (frameCallback != null) {
            frameCallback.onFrameUpdated();
        }

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        shader.use();

        setupCamera();

        // Global lighting & twilight-arcane atmospheric fog uniforms
        GLES20.glUniform3f(shader.uLightDir, 0.48f, 0.85f, 0.32f);
        GLES20.glUniform3f(shader.uCamPos, camPosX, camPosY, camPosZ);
        GLES20.glUniform3f(shader.uFogColor, 0.06f, 0.08f, 0.17f);
        GLES20.glUniform1f(shader.uFogStart, 680f);
        GLES20.glUniform1f(shader.uFogEnd, 1850f);

        // Opaque world geometry pass
        GLES20.glDisable(GLES20.GL_BLEND);
        drawSkyMoon();
        drawGroundAndRoads();
        drawFountainAndTailors();
        drawBuildings();
        drawTrees();
        drawVehicles();
        drawNpcs();
        if (engine.state != GameState.TITLE) {
            drawPlayer();
        }
        drawProjectiles();

        // Translucent glowing FX pass
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glDepthMask(false);
        drawMissionBeacons();
        drawLastSeenRing();
        drawNoiseRipple();
        drawTelekinesisBeams();
        drawParticles();
        if (engine.state != GameState.TITLE && engine.player.isInvisible() && engine.player.currentVehicle == null) {
            drawInvisiblePlayerGhost();
        }
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void setupCamera() {
        float shakeX = 0f, shakeY = 0f;
        if (engine.shakeTimer > 0f) {
            shakeX = (float) Math.sin(engine.worldTime * 68f) * engine.shakeMagnitude * 0.65f * (engine.shakeTimer / 0.35f);
            shakeY = (float) Math.cos(engine.worldTime * 57f) * engine.shakeMagnitude * 0.65f * (engine.shakeTimer / 0.35f);
        }

        float lookX, lookY, lookZ;
        if (engine.state == GameState.TITLE) {
            float a = engine.titlePanTime * 0.18f;
            lookX = 1800f;
            lookY = 38f;
            lookZ = 1800f;
            camPosX = 1800f + (float) Math.cos(a) * 440f;
            camPosY = 230f + (float) Math.sin(a * 0.7f) * 35f;
            camPosZ = 1800f + (float) Math.sin(a) * 440f;
        } else {
            float dist;
            float height;
            if (engine.cameraMode == 1) {
                // Action close 3D chase
                dist = engine.player.currentVehicle != null ? 175f : 125f;
                height = engine.player.currentVehicle != null ? 86f : 72f;
            } else if (engine.cameraMode == 2) {
                // High GTA 3D overview
                dist = 320f;
                height = 380f;
            } else {
                // Default balanced 3D chase camera
                dist = engine.player.currentVehicle != null ? 225f : 185f;
                height = engine.player.currentVehicle != null ? 118f : 112f;
            }

            float yaw = engine.camYaw;
            lookX = engine.camX + (float) Math.cos(yaw) * 42f + shakeX;
            lookY = 26f + engine.player.z * 0.35f;
            lookZ = engine.camY + (float) Math.sin(yaw) * 42f + shakeY;

            camPosX = engine.camX - (float) Math.cos(yaw) * dist + shakeX;
            camPosY = height + engine.player.z * 0.25f;
            camPosZ = engine.camY - (float) Math.sin(yaw) * dist + shakeY;
        }

        Matrix.setLookAtM(viewMatrix, 0,
                camPosX, camPosY, camPosZ,
                lookX, lookY, lookZ,
                0f, 1f, 0f);
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0);

        synchronized (matrixLock) {
            System.arraycopy(viewProjMatrix, 0, hudViewProj, 0, 16);
        }
    }

    /**
     * Thread-safe projection from simulation coordinates (wx, wy, height) to 2D screen pixels.
     * Returns true if the point is in front of the camera and visible.
     */
    public boolean projectToScreen(float wx, float wy, float height, float[] outXY) {
        float[] vp = new float[16];
        synchronized (matrixLock) {
            System.arraycopy(hudViewProj, 0, vp, 0, 16);
        }
        float clipX = vp[0] * wx + vp[4] * height + vp[8] * wy + vp[12];
        float clipY = vp[1] * wx + vp[5] * height + vp[9] * wy + vp[13];
        float clipW = vp[3] * wx + vp[7] * height + vp[11] * wy + vp[15];
        if (clipW <= 1.0f) return false;
        float ndcX = clipX / clipW;
        float ndcY = clipY / clipW;
        if (ndcX < -1.15f || ndcX > 1.15f || ndcY < -1.15f || ndcY > 1.15f) return false;
        outXY[0] = (ndcX * 0.5f + 0.5f) * surfaceWidth;
        outXY[1] = (1f - (ndcY * 0.5f + 0.5f)) * surfaceHeight;
        return true;
    }

    // =========================================================
    // Draw Helpers
    // =========================================================

    private void drawMesh(Mesh mesh, float tx, float ty, float tz,
                          float rotYDeg, float sx, float sy, float sz,
                          int argb, float alpha, float emissive) {
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, tx, ty, tz);
        if (rotYDeg != 0f) {
            Matrix.rotateM(modelMatrix, 0, rotYDeg, 0f, 1f, 0f);
        }
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz);
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0);

        GLES20.glUniformMatrix4fv(shader.uModelMatrix, 1, false, modelMatrix, 0);
        GLES20.glUniformMatrix4fv(shader.uMVPMatrix, 1, false, mvpMatrix, 0);
        GLES20.glUniform4f(shader.uColor,
                Color.red(argb) / 255f,
                Color.green(argb) / 255f,
                Color.blue(argb) / 255f,
                alpha);
        GLES20.glUniform1f(shader.uEmissive, emissive);
        mesh.draw();
    }

    private boolean inRange(float wx, float wy) {
        float dx = wx - camPosX;
        float dz = wy - camPosZ;
        return dx * dx + dz * dz <= CULL_DIST_SQ;
    }

    private void drawSkyMoon() {
        sphereMesh.bind(shader);
        // Glowing arcane moon hovering on the northern horizon
        drawMesh(sphereMesh, camPosX + 420f, 680f, camPosZ - 1150f, 0f, 140f, 140f, 140f, 0xFFBAE6FD, 1f, 1f);
        drawMesh(sphereMesh, camPosX + 420f, 680f, camPosZ - 1150f, 0f, 170f, 170f, 170f, 0xFF38BDF8, 1f, 0.7f);
    }

    private void drawGroundAndRoads() {
        planeMesh.bind(shader);
        // City base pavement
        drawMesh(planeMesh, WorldMap.WORLD_SIZE * 0.5f, 0f, WorldMap.WORLD_SIZE * 0.5f,
                0f, WorldMap.WORLD_SIZE, 1f, WorldMap.WORLD_SIZE, 0xFF1F263B, 1f, 0f);

        // Emerald Park lawns
        for (WorldMap.ParkZone pz : engine.world.parkZones) {
            drawMesh(planeMesh, pz.x + pz.w * 0.5f, 0.4f, pz.y + pz.h * 0.5f,
                    0f, pz.w, 1f, pz.h, 0xFF166534, 1f, 0f);
        }

        // Raised sidewalks
        float rw = WorldMap.ROAD_WIDTH;
        float sw = WorldMap.SIDEWALK_WIDTH;
        float corridor = rw + sw * 2f;
        for (float rc : WorldMap.ROAD_CENTERS) {
            drawMesh(planeMesh, WorldMap.WORLD_SIZE * 0.5f, 0.5f, rc, 0f, WorldMap.WORLD_SIZE, 1f, corridor, 0xFF3B435B, 1f, 0f);
            drawMesh(planeMesh, rc, 0.5f, WorldMap.WORLD_SIZE * 0.5f, 0f, corridor, 1f, WorldMap.WORLD_SIZE, 0xFF3B435B, 1f, 0f);
        }

        // Asphalt roads
        for (float rc : WorldMap.ROAD_CENTERS) {
            drawMesh(planeMesh, WorldMap.WORLD_SIZE * 0.5f, 0.8f, rc, 0f, WorldMap.WORLD_SIZE, 1f, rw, 0xFF151924, 1f, 0f);
            drawMesh(planeMesh, rc, 0.8f, WorldMap.WORLD_SIZE * 0.5f, 0f, rw, 1f, WorldMap.WORLD_SIZE, 0xFF151924, 1f, 0f);
        }

        // Gold road lane dashes near camera
        for (float rc : WorldMap.ROAD_CENTERS) {
            for (float x = 180f; x < WorldMap.WORLD_SIZE - 180f; x += 96f) {
                if (!inRange(x, rc)) continue;
                drawMesh(planeMesh, x, 1.1f, rc, 0f, 38f, 1f, 5f, 0xFFFFD166, 1f, 0.65f);
            }
            for (float z = 180f; z < WorldMap.WORLD_SIZE - 180f; z += 96f) {
                if (!inRange(rc, z)) continue;
                drawMesh(planeMesh, rc, 1.1f, z, 0f, 5f, 1f, 38f, 0xFFFFD166, 1f, 0.65f);
            }
        }

        // Glowing outer city boundary walls
        boxMesh.bind(shader);
        float b = 52f;
        float span = WorldMap.WORLD_SIZE - b * 2f;
        drawMesh(boxMesh, WorldMap.WORLD_SIZE * 0.5f, 14f, b, 0f, span, 28f, 10f, 0xFF38BDF8, 1f, 0.55f);
        drawMesh(boxMesh, WorldMap.WORLD_SIZE * 0.5f, 14f, WorldMap.WORLD_SIZE - b, 0f, span, 28f, 10f, 0xFF38BDF8, 1f, 0.55f);
        drawMesh(boxMesh, b, 14f, WorldMap.WORLD_SIZE * 0.5f, 0f, 10f, 28f, span, 0xFF38BDF8, 1f, 0.55f);
        drawMesh(boxMesh, WorldMap.WORLD_SIZE - b, 14f, WorldMap.WORLD_SIZE * 0.5f, 0f, 10f, 28f, span, 0xFF38BDF8, 1f, 0.55f);
    }

    private void drawFountainAndTailors() {
        // Central Arcane Monument at (1800, 1800)
        if (inRange(1800f, 1800f)) {
            cylMesh.bind(shader);
            drawMesh(cylMesh, 1800f, 5f, 1800f, 0f, 150f, 10f, 150f, 0xFF334155, 1f, 0f);
            drawMesh(cylMesh, 1800f, 9f, 1800f, 0f, 128f, 4f, 128f, 0xFF38BDF8, 1f, 0.65f);
            coneMesh.bind(shader);
            float hover = 54f + (float) Math.sin(engine.worldTime * 3f) * 8f;
            drawMesh(coneMesh, 1800f, hover, 1800f, engine.worldTime * 38f, 30f, 56f, 30f, 0xFF67E8F9, 1f, 0.9f);
            ringMesh.bind(shader);
            drawMesh(ringMesh, 1800f, 13f, 1800f, 0f, 118f, 1f, 118f, 0xFFFFD166, 1f, 0.85f);
        }

        // 3 Tailor Shops (Glowing magenta portals for disguise change)
        for (WorldMap.TailorShop s : engine.world.tailorShops) {
            if (!inRange(s.x, s.y)) continue;
            float p = 0.92f + 0.08f * (float) Math.sin(engine.worldTime * 4f);
            ringMesh.bind(shader);
            drawMesh(ringMesh, s.x, 3f, s.y, 0f, s.radius * p, 1f, s.radius * p, 0xFFC084FC, 1f, 0.9f);
            boxMesh.bind(shader);
            // Two portal pillars + arch
            drawMesh(boxMesh, s.x - 36f, 26f, s.y, 0f, 8f, 52f, 8f, 0xFFA855F7, 1f, 0.6f);
            drawMesh(boxMesh, s.x + 36f, 26f, s.y, 0f, 8f, 52f, 8f, 0xFFA855F7, 1f, 0.6f);
            drawMesh(boxMesh, s.x, 52f, s.y, 0f, 84f, 8f, 10f, 0xFFF5D0FE, 1f, 0.8f);
        }
    }

    private void drawBuildings() {
        for (int i = 0; i < engine.world.buildings.size(); i++) {
            WorldMap.Building b = engine.world.buildings.get(i);
            float cx = b.x + b.w * 0.5f;
            float cz = b.y + b.h * 0.5f;
            if (!inRange(cx, cz)) continue;

            // True 3D extruded skyscraper height
            float bh = b.height * 4.4f;

            boxMesh.bind(shader);
            // Main tower body
            drawMesh(boxMesh, cx, bh * 0.5f, cz, 0f, b.w, bh, b.h, b.wallColor, 1f, 0f);

            // Illuminated horizontal window strips (instant vice-city night skyline glow!)
            for (float wy = 28f; wy < bh - 20f; wy += 36f) {
                drawMesh(boxMesh, cx, wy, cz, 0f, b.w + 2.5f, 8f, b.h + 2.5f,
                        b.hasRune ? 0xFF67E8F9 : 0xFFFDE68A, 1f, 0.82f);
            }

            // Roof cap & trim cornice
            drawMesh(boxMesh, cx, bh + 5f, cz, 0f, b.w + 8f, 10f, b.h + 8f, b.roofColor, 1f, 0.08f);
            drawMesh(boxMesh, cx, bh + 11f, cz, 0f, b.w + 11f, 3f, b.h + 11f, b.trimColor, 1f, 0.65f);

            // Mage Tower pointed crystal spire
            if (b.isTower) {
                coneMesh.bind(shader);
                float spH = 88f;
                drawMesh(coneMesh, cx, bh + 12f + spH * 0.5f, cz, 0f, Math.min(b.w, b.h) * 0.56f, spH,
                        Math.min(b.w, b.h) * 0.56f, b.roofColor, 1f, 0.15f);
                sphereMesh.bind(shader);
                drawMesh(sphereMesh, cx, bh + 18f + spH, cz, 0f, 16f, 16f, 16f, b.trimColor, 1f, 0.95f);
            }
        }
    }

    private void drawTrees() {
        for (int i = 0; i < engine.world.trees.size(); i++) {
            WorldMap.Tree t = engine.world.trees.get(i);
            if (!inRange(t.x, t.y)) continue;
            cylMesh.bind(shader);
            drawMesh(cylMesh, t.x, 18f, t.y, 0f, 11f, 36f, 11f, 0xFF5C3A21, 1f, 0f);
            sphereMesh.bind(shader);
            drawMesh(sphereMesh, t.x, 44f, t.y, 0f, t.radius * 1.9f, t.radius * 1.6f, t.radius * 1.9f, t.color, 1f, 0f);
            drawMesh(sphereMesh, t.x, 60f, t.y, 0f, t.radius * 1.25f, t.radius * 1.2f, t.radius * 1.25f, 0xFF22C55E, 1f, 0.05f);
        }
    }

    private void drawVehicles() {
        for (Vehicle v : engine.vehicles) {
            if (!inRange(v.x, v.y)) continue;
            float deg = (float) -Math.toDegrees(v.angle);
            float baseY = 8f + v.zHeight;
            float len = v.type.length;
            float wid = v.type.width;
            int body = v.wrecked ? 0xFF334155 : v.bodyColor;

            // Chassis
            boxMesh.bind(shader);
            drawMesh(boxMesh, v.x, baseY + 6f, v.y, deg, len, 16f, wid, body, 1f, 0f);
            // Cabin / Roof
            float cabH = v.type == Vehicle.Type.VAN ? 20f : 14f;
            float cabL = v.type == Vehicle.Type.VAN ? len * 0.72f : len * 0.48f;
            drawMesh(boxMesh, v.x, baseY + 14f + cabH * 0.5f, v.y, deg, cabL, cabH, wid * 0.86f,
                    v.wrecked ? 0xFF1E293B : 0xFF0F172A, 1f, 0.08f);
            // Roof accent cap
            drawMesh(boxMesh, v.x, baseY + 15f + cabH, v.y, deg, cabL * 0.88f, 3f, wid * 0.78f,
                    v.wrecked ? 0xFF475569 : v.accentColor, 1f, 0.35f);

            // Headlights & Taillights
            float cos = (float) Math.cos(v.angle);
            float sin = (float) Math.sin(v.angle);
            float rx = -sin * (wid * 0.32f);
            float rz = cos * (wid * 0.32f);
            if (!v.wrecked) {
                float fx = v.x + cos * (len * 0.5f);
                float fz = v.y + sin * (len * 0.5f);
                drawMesh(boxMesh, fx + rx, baseY + 7f, fz + rz, deg, 4f, 5f, 8f, 0xFFFEF08A, 1f, 1f);
                drawMesh(boxMesh, fx - rx, baseY + 7f, fz - rz, deg, 4f, 5f, 8f, 0xFFFEF08A, 1f, 1f);

                float bx = v.x - cos * (len * 0.5f);
                float bz = v.y - sin * (len * 0.5f);
                drawMesh(boxMesh, bx + rx, baseY + 7f, bz + rz, deg, 4f, 5f, 8f, 0xFFEF4444, 1f, 0.9f);
                drawMesh(boxMesh, bx - rx, baseY + 7f, bz - rz, deg, 4f, 5f, 8f, 0xFFEF4444, 1f, 0.9f);
            }

            // Police flashing red/blue lightbar
            if (v.isPolice && !v.wrecked) {
                boolean red = Math.sin(v.sirenPhase) > 0;
                drawMesh(boxMesh, v.x + rx * 0.45f, baseY + 32f, v.y + rz * 0.45f, deg, 10f, 6f, 10f,
                        red ? 0xFFEF4444 : 0xFF38BDF8, 1f, 1f);
                drawMesh(boxMesh, v.x - rx * 0.45f, baseY + 32f, v.y - rz * 0.45f, deg, 10f, 6f, 10f,
                        red ? 0xFF38BDF8 : 0xFFEF4444, 1f, 1f);
            }

            // 4 Wheels
            cylMesh.bind(shader);
            for (int side = -1; side <= 1; side += 2) {
                for (int axle = -1; axle <= 1; axle += 2) {
                    float wx = v.x + cos * (len * 0.30f * axle) - sin * (wid * 0.50f * side);
                    float wz = v.y + sin * (len * 0.30f * axle) + cos * (wid * 0.50f * side);
                    Matrix.setIdentityM(modelMatrix, 0);
                    Matrix.translateM(modelMatrix, 0, wx, baseY - 1f, wz);
                    Matrix.rotateM(modelMatrix, 0, deg, 0f, 1f, 0f);
                    Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f);
                    Matrix.scaleM(modelMatrix, 0, 14f, 7f, 14f);
                    Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0);
                    GLES20.glUniformMatrix4fv(shader.uModelMatrix, 1, false, modelMatrix, 0);
                    GLES20.glUniformMatrix4fv(shader.uMVPMatrix, 1, false, mvpMatrix, 0);
                    GLES20.glUniform4f(shader.uColor, 0.08f, 0.09f, 0.12f, 1f);
                    GLES20.glUniform1f(shader.uEmissive, 0f);
                    cylMesh.draw();
                }
            }

            // Ground highlight ring for mission target or nearby hijackable car
            if (v.missionTarget || v == engine.nearbyVehicle) {
                ringMesh.bind(shader);
                float p = 52f + (float) Math.sin(engine.worldTime * 6f) * 5f;
                drawMesh(ringMesh, v.x, 2.2f, v.y, 0f, p, 1f, p,
                        v.missionTarget ? 0xFFFFD166 : 0xFF67E8F9, 1f, 0.9f);
            }
        }
    }

    private void drawCharacterModel(float x, float zHeight, float y, float angle,
                                    int cloakColor, int trimColor, int hairColor,
                                    float scale, boolean walking, boolean boss, boolean alphaMode, float alpha) {
        float deg = (float) -Math.toDegrees(angle);
        float bob = walking ? Math.abs((float) Math.sin(engine.worldTime * 11f)) * 3.5f : 0f;
        float stride = walking ? (float) Math.sin(engine.worldTime * 11f) * 6f : 0f;
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float rx = -sin * 6f * scale;
        float rz = cos * 6f * scale;

        boxMesh.bind(shader);
        // Legs
        drawMesh(boxMesh, x + rx + cos * stride, zHeight + 9f * scale, y + rz + sin * stride,
                deg, 7f * scale, 18f * scale, 7f * scale, 0xFF1E293B, alpha, 0f);
        drawMesh(boxMesh, x - rx - cos * stride, zHeight + 9f * scale, y - rz - sin * stride,
                deg, 7f * scale, 18f * scale, 7f * scale, 0xFF1E293B, alpha, 0f);

        // Torso / Cloak
        drawMesh(boxMesh, x, zHeight + (26f + bob) * scale, y,
                deg, 16f * scale, 22f * scale, 18f * scale, cloakColor, alpha, alphaMode ? 0.5f : 0.08f);

        // Cloak trim belt / collar
        drawMesh(boxMesh, x, zHeight + (34f + bob) * scale, y,
                deg, 17f * scale, 4f * scale, 19f * scale, trimColor, alpha, 0.5f);

        // Head
        sphereMesh.bind(shader);
        drawMesh(sphereMesh, x, zHeight + (45f + bob) * scale, y,
                deg, 15f * scale, 15f * scale, 15f * scale, 0xFFF1C27D, alpha, 0f);
        // Hair / Hood
        drawMesh(sphereMesh, x - cos * 1.8f, zHeight + (48f + bob) * scale, y - sin * 1.8f,
                deg, 15.8f * scale, 11f * scale, 15.8f * scale, hairColor, alpha, 0f);

        // Boss golden crown spire
        if (boss) {
            coneMesh.bind(shader);
            drawMesh(coneMesh, x, zHeight + (60f + bob) * scale, y,
                    engine.worldTime * 45f, 16f * scale, 18f * scale, 16f * scale, 0xFFFFD166, alpha, 0.9f);
        }
    }

    private void drawNpcs() {
        for (Npc n : engine.npcs) {
            if (!inRange(n.x, n.y)) continue;
            if (!n.alive) {
                boxMesh.bind(shader);
                drawMesh(boxMesh, n.x, 3f, n.y, (float) -Math.toDegrees(n.angle), 28f, 6f, 14f, 0xFF475569, 1f, 0f);
                continue;
            }
            if (n.state == Npc.State.SLEEPING) {
                boxMesh.bind(shader);
                drawMesh(boxMesh, n.x, 5f, n.y, (float) -Math.toDegrees(n.angle), 30f, 10f, 16f, n.outfitColor, 1f, 0f);
                continue;
            }

            boolean walking = (n.role != Npc.Role.INFORMANT && n.state != Npc.State.ALERT_CALL);
            float scale = (n.role == Npc.Role.BOSS) ? 1.38f : 1.0f;
            int trim = (n.role == Npc.Role.POLICE) ? 0xFF38BDF8
                    : (n.role == Npc.Role.BOSS ? 0xFFFFD166 : 0xFFE2E8F0);
            drawCharacterModel(n.x, 0f, n.y, n.angle, n.outfitColor, trim, n.hairColor,
                    scale, walking, n.role == Npc.Role.BOSS, false, 1f);

            if (n.state == Npc.State.MIND_CONTROLLED) {
                ringMesh.bind(shader);
                drawMesh(ringMesh, n.x, 4f, n.y, 0f, 28f, 1f, 28f, 0xFFF472B6, 1f, 0.9f);
            } else if (n.missionMarker) {
                ringMesh.bind(shader);
                drawMesh(ringMesh, n.x, 3.5f, n.y, 0f, 29f, 1f, 29f, 0xFFFFD166, 1f, 0.9f);
            }
        }
    }

    private void drawPlayer() {
        Player p = engine.player;
        if (p.currentVehicle != null || p.isInvisible()) return;

        Outfit o = p.getOutfit();
        boolean walking = (Math.abs(p.vx) + Math.abs(p.vy)) > 15f;
        int body = p.hitFlashTimer > 0f ? 0xFFFFFFFF : o.cloakColor;
        drawCharacterModel(p.x, p.z, p.y, p.angle, body, o.trimColor, o.hairColor,
                1.08f, walking, false, false, 1f);

        // Glowing arcane hand orb
        float hx = p.x + (float) Math.cos(p.angle) * 20f;
        float hz = p.y + (float) Math.sin(p.angle) * 20f;
        sphereMesh.bind(shader);
        float orbSize = p.attackAnimTimer > 0f ? 14f : 8f;
        drawMesh(sphereMesh, hx, p.z + 32f, hz, 0f, orbSize, orbSize, orbSize, o.trimColor, 1f, 1f);

        if (p.isSuperSpeed()) {
            ringMesh.bind(shader);
            drawMesh(ringMesh, p.x, p.z + 4f, p.y, engine.worldTime * 180f, 34f, 1f, 34f, 0xFFFACC15, 1f, 1f);
        }
    }

    private void drawInvisiblePlayerGhost() {
        Player p = engine.player;
        Outfit o = p.getOutfit();
        boolean walking = (Math.abs(p.vx) + Math.abs(p.vy)) > 15f;
        drawCharacterModel(p.x, p.z, p.y, p.angle, 0xFF67E8F9, o.trimColor, 0xFFBAE6FD,
                1.08f, walking, false, true, 0.34f);
    }

    private void drawProjectiles() {
        sphereMesh.bind(shader);
        for (Projectile p : engine.projectiles) {
            float y = p.kind == Projectile.Kind.METEOR
                    ? Math.max(12f, (p.life / p.maxLife) * 380f)
                    : 28f;
            float size = p.kind == Projectile.Kind.METEOR ? p.radius * 2.4f : p.radius * 1.9f;
            drawMesh(sphereMesh, p.x, y, p.y, 0f, size, size, size, p.color, 1f, 1f);
            if (p.kind == Projectile.Kind.METEOR) {
                ringMesh.bind(shader);
                float pr = 1f - (p.life / p.maxLife);
                drawMesh(ringMesh, p.targetX, 2.8f, p.targetY, 0f, 20f + pr * 95f, 1f, 20f + pr * 95f, 0xFFEF4444, 1f, 1f);
                sphereMesh.bind(shader);
            }
        }
    }

    private void drawMissionBeacons() {
        Mission.Stage s = engine.missions.getCurrentStage();
        if (s == null) return;
        float pulse = 0.7f + 0.3f * (float) Math.sin(engine.worldTime * 5f);
        ringMesh.bind(shader);
        drawMesh(ringMesh, s.targetX, 3.2f, s.targetY, 0f, 70f * pulse, 1f, 70f * pulse, 0xFFFFD166, 0.85f, 1f);
        // Tall vertical golden sky pillar visible over skyscrapers!
        cylMesh.bind(shader);
        drawMesh(cylMesh, s.targetX, 220f, s.targetY, 0f, 22f * pulse, 440f, 22f * pulse, 0xFFFFD166, 0.24f, 1f);
    }

    private void drawLastSeenRing() {
        if (engine.wanted.stars <= 0 || !engine.wanted.hasLastSeen) return;
        float p = 50f + 22f * (float) Math.sin(engine.worldTime * 6f);
        ringMesh.bind(shader);
        drawMesh(ringMesh, engine.wanted.lastSeenX, 3.0f, engine.wanted.lastSeenY, 0f, p, 1f, p, 0xFF38BDF8, 0.75f, 1f);
    }

    private void drawNoiseRipple() {
        if (engine.noiseAlpha <= 0f) return;
        ringMesh.bind(shader);
        drawMesh(ringMesh, engine.noiseX, 3.4f, engine.noiseY, 0f,
                engine.noiseRadius, 1f, engine.noiseRadius, 0xFFEF4444, engine.noiseAlpha, 1f);
    }

    private void drawTelekinesisBeams() {
        boxMesh.bind(shader);
        for (Vehicle v : engine.vehicles) {
            if (!v.telekinesisActive) continue;
            float mx = (engine.player.x + v.x) * 0.5f;
            float my = (28f + v.zHeight + 18f) * 0.5f;
            float mz = (engine.player.y + v.y) * 0.5f;
            float dx = v.x - engine.player.x;
            float dz = v.y - engine.player.y;
            float len = (float) Math.sqrt(dx * dx + dz * dz);
            float deg = (float) -Math.toDegrees(Math.atan2(dz, dx));
            drawMesh(boxMesh, mx, my, mz, deg, len, 6f, 6f, 0xFFC084FC, 0.78f, 1f);
        }
    }

    private void drawParticles() {
        for (Particle pt : engine.particles) {
            if (!pt.active || pt.text != null) continue;
            float t = Math.max(0f, pt.life / pt.maxLife);
            if (pt.ring) {
                ringMesh.bind(shader);
                float r = pt.size * (1f - t * 0.85f);
                drawMesh(ringMesh, pt.x, 4f, pt.y, 0f, r, 1f, r, pt.color, t * 0.9f, 1f);
            } else {
                sphereMesh.bind(shader);
                float s = pt.size * t * 1.9f + 2f;
                drawMesh(sphereMesh, pt.x, 22f + (1f - t) * 44f, pt.y, 0f, s, s, s, pt.color, t * 0.92f, 1f);
            }
        }
    }
}
