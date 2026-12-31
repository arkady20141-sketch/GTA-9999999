package com.gta9999999.arcane.gl;

import android.graphics.Color;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;

import com.gta9999999.arcane.game.DebrisParticle;
import com.gta9999999.arcane.game.DestructibleProp;
import com.gta9999999.arcane.game.GameEngine;
import com.gta9999999.arcane.game.GameState;
import com.gta9999999.arcane.game.Mission;
import com.gta9999999.arcane.game.Npc;
import com.gta9999999.arcane.game.Outfit;
import com.gta9999999.arcane.game.Particle;
import com.gta9999999.arcane.game.Player;
import com.gta9999999.arcane.game.Projectile;
import com.gta9999999.arcane.game.Property;
import com.gta9999999.arcane.game.RobberySpot;
import com.gta9999999.arcane.game.Vehicle;
import com.gta9999999.arcane.game.WeaponType;
import com.gta9999999.arcane.game.WorldMap;
import com.gta9999999.arcane.game.WorldPickup;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Pure-Java OpenGL ES 2.0 real-time 3D renderer for Arcane Vice 3D (v3.0.0).
 * Renders city skyline, destructible props, pooled 3D debris physics, ground weapon/cash pickups,
 * Weapon/Clothing Shops, Real Estate, Bank Vaults, articulated 3D characters with helmets/weapons/
 * kneeling/limping postures, and smooth over-the-shoulder Zoom/Aim camera.
 */
public class GLRenderer3D implements GLSurfaceView.Renderer {
    public interface FrameCallback {
        void onFrameUpdated();
    }

    private final GameEngine engine;
    private final FrameCallback frameCallback;

    private ShaderProgram shader;
    private Mesh boxMesh, planeMesh, ringMesh, cylMesh, coneMesh, sphereMesh;

    private final float[] projMatrix = new float[16];
    private final float[] viewMatrix = new float[16];
    private final float[] viewProjMatrix = new float[16];
    private final float[] modelMatrix = new float[16];
    private final float[] mvpMatrix = new float[16];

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
        // GTA: San Andreas golden-hour California sunset sky
        GLES20.glClearColor(0.86f, 0.56f, 0.34f, 1.0f);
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
        if (frameCallback != null) frameCallback.onFrameUpdated();

        // Dynamically tighten FOV when aiming for precision shots on arms/legs/heads!
        float ratio = (float) surfaceWidth / (float) surfaceHeight;
        float fov = engine.player.aiming ? 38f : (engine.hijackAnimTimer > 0f ? 50f : 56f);
        Matrix.perspectiveM(projMatrix, 0, fov, ratio, 4f, 2800f);

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        shader.use();

        setupCamera();

        // Low golden-hour Los Santos sun & warm heat-haze horizon fog
        GLES20.glUniform3f(shader.uLightDir, 0.62f, 0.56f, -0.55f);
        GLES20.glUniform3f(shader.uCamPos, camPosX, camPosY, camPosZ);
        GLES20.glUniform3f(shader.uFogColor, 0.86f, 0.56f, 0.34f);
        GLES20.glUniform1f(shader.uFogStart, 720f);
        GLES20.glUniform1f(shader.uFogEnd, 1950f);
        GLES20.glUniform1f(shader.uSpecular, 0.0f);

        // Opaque world pass
        GLES20.glDisable(GLES20.GL_BLEND);
        drawSkyMoon();
        drawGroundAndRoads();
        drawShopsPropertiesAndRobbery();
        drawBuildings();
        drawTrees();
        drawDestructibleProps();
        drawPickups();
        drawDebris();
        drawVehicles();
        drawNpcs();
        if (engine.state != GameState.TITLE) drawPlayer();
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
            lookX = 1800f; lookY = 38f; lookZ = 1800f;
            camPosX = 1800f + (float) Math.cos(a) * 440f;
            camPosY = 230f + (float) Math.sin(a * 0.7f) * 35f;
            camPosZ = 1800f + (float) Math.sin(a) * 440f;
        } else if (engine.player.aiming && engine.player.currentVehicle == null) {
            // Precision over-the-shoulder Aim / Zoom camera!
            float yaw = engine.camYaw;
            float cos = (float) Math.cos(yaw), sin = (float) Math.sin(yaw);
            float rightX = -sin, rightZ = cos;
            float recoil = engine.player.recoilKick * 34f;
            float zoneY = engine.player.aimZone.centerHeight;

            camPosX = engine.player.x - cos * 78f + rightX * 26f + shakeX;
            camPosY = 58f + engine.player.z * 0.3f + recoil;
            camPosZ = engine.player.y - sin * 78f + rightZ * 26f + shakeY;

            lookX = engine.player.x + cos * 220f + rightX * 14f;
            lookY = zoneY + engine.player.z * 0.3f + recoil * 1.4f;
            lookZ = engine.player.y + sin * 220f + rightZ * 14f;
        } else {
            float dist, height;
            if (engine.cameraMode == 1) {
                dist = engine.player.currentVehicle != null ? 175f : 125f;
                height = engine.player.currentVehicle != null ? 86f : 72f;
            } else if (engine.cameraMode == 2) {
                dist = 320f; height = 380f;
            } else {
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

        Matrix.setLookAtM(viewMatrix, 0, camPosX, camPosY, camPosZ, lookX, lookY, lookZ, 0f, 1f, 0f);
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0);
        synchronized (matrixLock) {
            System.arraycopy(viewProjMatrix, 0, hudViewProj, 0, 16);
        }
    }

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

    private void drawMesh(Mesh mesh, float tx, float ty, float tz,
                          float rotYDeg, float sx, float sy, float sz,
                          int argb, float alpha, float emissive) {
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, tx, ty, tz);
        if (rotYDeg != 0f) Matrix.rotateM(modelMatrix, 0, rotYDeg, 0f, 1f, 0f);
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz);
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0);

        GLES20.glUniformMatrix4fv(shader.uModelMatrix, 1, false, modelMatrix, 0);
        GLES20.glUniformMatrix4fv(shader.uMVPMatrix, 1, false, mvpMatrix, 0);
        GLES20.glUniform4f(shader.uColor, Color.red(argb) / 255f, Color.green(argb) / 255f, Color.blue(argb) / 255f, alpha);
        GLES20.glUniform1f(shader.uEmissive, emissive);
        mesh.draw();
    }

    private boolean inRange(float wx, float wy) {
        float dx = wx - camPosX, dz = wy - camPosZ;
        return dx * dx + dz * dz <= CULL_DIST_SQ;
    }

    private void drawSkyMoon() {
        sphereMesh.bind(shader);
        // Low golden California sunset sun with warm orange corona
        drawMesh(sphereMesh, camPosX + 680f, 340f, camPosZ - 1150f, 0f, 165f, 165f, 165f, 0xFFFFF3B0, 1f, 1f);
        drawMesh(sphereMesh, camPosX + 680f, 340f, camPosZ - 1150f, 0f, 220f, 220f, 220f, 0xFFFF9F1C, 1f, 0.85f);
    }

    private void drawGroundAndRoads() {
        planeMesh.bind(shader);
        // Warm sandy Los Santos city ground
        drawMesh(planeMesh, WorldMap.WORLD_SIZE * 0.5f, 0f, WorldMap.WORLD_SIZE * 0.5f,
                0f, WorldMap.WORLD_SIZE, 1f, WorldMap.WORLD_SIZE, 0xFF8C7A63, 1f, 0f);

        // Lush California grass parks
        for (WorldMap.ParkZone pz : engine.world.parkZones) {
            drawMesh(planeMesh, pz.x + pz.w * 0.5f, 0.4f, pz.y + pz.h * 0.5f, 0f, pz.w, 1f, pz.h, 0xFF3E7B34, 1f, 0f);
        }

        // Warm sunlit concrete sidewalks & curbs
        float rw = WorldMap.ROAD_WIDTH, sw = WorldMap.SIDEWALK_WIDTH, corridor = rw + sw * 2f;
        for (float rc : WorldMap.ROAD_CENTERS) {
            drawMesh(planeMesh, WorldMap.WORLD_SIZE * 0.5f, 0.5f, rc, 0f, WorldMap.WORLD_SIZE, 1f, corridor, 0xFFB8AA95, 1f, 0f);
            drawMesh(planeMesh, rc, 0.5f, WorldMap.WORLD_SIZE * 0.5f, 0f, corridor, 1f, WorldMap.WORLD_SIZE, 0xFFB8AA95, 1f, 0f);
        }
        // Sun-bleached charcoal asphalt
        for (float rc : WorldMap.ROAD_CENTERS) {
            drawMesh(planeMesh, WorldMap.WORLD_SIZE * 0.5f, 0.8f, rc, 0f, WorldMap.WORLD_SIZE, 1f, rw, 0xFF323438, 1f, 0f);
            drawMesh(planeMesh, rc, 0.8f, WorldMap.WORLD_SIZE * 0.5f, 0f, rw, 1f, WorldMap.WORLD_SIZE, 0xFF323438, 1f, 0f);
        }
        // Classic SA double yellow center lines + white crosswalk zebra stripes near intersections
        for (float rc : WorldMap.ROAD_CENTERS) {
            for (float x = 180f; x < WorldMap.WORLD_SIZE - 180f; x += 96f) {
                if (!inRange(x, rc)) continue;
                drawMesh(planeMesh, x, 1.1f, rc - 4f, 0f, 46f, 1f, 3.2f, 0xFFF4C430, 1f, 0.25f);
                drawMesh(planeMesh, x, 1.1f, rc + 4f, 0f, 46f, 1f, 3.2f, 0xFFF4C430, 1f, 0.25f);
            }
            for (float z = 180f; z < WorldMap.WORLD_SIZE - 180f; z += 96f) {
                if (!inRange(rc, z)) continue;
                drawMesh(planeMesh, rc - 4f, 1.1f, z, 0f, 3.2f, 1f, 46f, 0xFFF4C430, 1f, 0.25f);
                drawMesh(planeMesh, rc + 4f, 1.1f, z, 0f, 3.2f, 1f, 46f, 0xFFF4C430, 1f, 0.25f);
            }
        }
        for (float ix : WorldMap.ROAD_CENTERS) {
            for (float iz : WorldMap.ROAD_CENTERS) {
                if (!inRange(ix, iz)) continue;
                for (int s = -2; s <= 2; s++) {
                    drawMesh(planeMesh, ix + s * 22f, 1.15f, iz - rw * 0.5f - 10f, 0f, 10f, 1f, 22f, 0xFFEFECE6, 1f, 0.12f);
                    drawMesh(planeMesh, ix + s * 22f, 1.15f, iz + rw * 0.5f + 10f, 0f, 10f, 1f, 22f, 0xFFEFECE6, 1f, 0.12f);
                    drawMesh(planeMesh, ix - rw * 0.5f - 10f, 1.15f, iz + s * 22f, 0f, 22f, 1f, 10f, 0xFFEFECE6, 1f, 0.12f);
                    drawMesh(planeMesh, ix + rw * 0.5f + 10f, 1.15f, iz + s * 22f, 0f, 22f, 1f, 10f, 0xFFEFECE6, 1f, 0.12f);
                }
            }
        }
        // Low terracotta perimeter city walls
        boxMesh.bind(shader);
        float b = 52f, span = WorldMap.WORLD_SIZE - b * 2f;
        drawMesh(boxMesh, WorldMap.WORLD_SIZE * 0.5f, 14f, b, 0f, span, 28f, 10f, 0xFFB06D46, 1f, 0f);
        drawMesh(boxMesh, WorldMap.WORLD_SIZE * 0.5f, 14f, WorldMap.WORLD_SIZE - b, 0f, span, 28f, 10f, 0xFFB06D46, 1f, 0f);
        drawMesh(boxMesh, b, 14f, WorldMap.WORLD_SIZE * 0.5f, 0f, 10f, 28f, span, 0xFFB06D46, 1f, 0f);
        drawMesh(boxMesh, WorldMap.WORLD_SIZE - b, 14f, WorldMap.WORLD_SIZE * 0.5f, 0f, 10f, 28f, span, 0xFFB06D46, 1f, 0f);
    }

    private void drawShopsPropertiesAndRobbery() {
        // Central Arcane Fountain Monument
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

        // Clothing Shops (magenta portal arches)
        for (WorldMap.TailorShop s : engine.world.tailorShops) {
            if (!inRange(s.x, s.y)) continue;
            float p = 0.92f + 0.08f * (float) Math.sin(engine.worldTime * 4f);
            ringMesh.bind(shader);
            drawMesh(ringMesh, s.x, 3f, s.y, 0f, s.radius * p, 1f, s.radius * p, 0xFFC084FC, 1f, 0.9f);
            boxMesh.bind(shader);
            drawMesh(boxMesh, s.x - 36f, 26f, s.y, 0f, 8f, 52f, 8f, 0xFFA855F7, 1f, 0.6f);
            drawMesh(boxMesh, s.x + 36f, 26f, s.y, 0f, 8f, 52f, 8f, 0xFFA855F7, 1f, 0.6f);
            drawMesh(boxMesh, s.x, 52f, s.y, 0f, 84f, 8f, 10f, 0xFFF5D0FE, 1f, 0.85f);
        }

        // Weapon Shops (gold/amber portal arches)
        for (WorldMap.WeaponShop ws : engine.world.weaponShops) {
            if (!inRange(ws.x, ws.y)) continue;
            float p = 0.92f + 0.08f * (float) Math.sin(engine.worldTime * 4.5f);
            ringMesh.bind(shader);
            drawMesh(ringMesh, ws.x, 3f, ws.y, 0f, ws.radius * p, 1f, ws.radius * p, 0xFFF59E0B, 1f, 0.9f);
            boxMesh.bind(shader);
            drawMesh(boxMesh, ws.x - 34f, 26f, ws.y, 0f, 8f, 52f, 8f, 0xFFEA580C, 1f, 0.6f);
            drawMesh(boxMesh, ws.x + 34f, 26f, ws.y, 0f, 8f, 52f, 8f, 0xFFEA580C, 1f, 0.6f);
            drawMesh(boxMesh, ws.x, 52f, ws.y, 0f, 80f, 8f, 10f, 0xFFFEF08A, 1f, 0.85f);
        }

        // Purchasable Real Estate Properties (green if owned Safe Zone, cyan/gold if for sale)
        for (Property pr : engine.properties) {
            if (!inRange(pr.x, pr.y)) continue;
            int col = pr.owned ? 0xFF22C55E : 0xFFFFD166;
            ringMesh.bind(shader);
            drawMesh(ringMesh, pr.x, 2.8f, pr.y, 0f, pr.radius, 1f, pr.radius, col, 1f, 0.9f);
            boxMesh.bind(shader);
            drawMesh(boxMesh, pr.x, 32f, pr.y - 34f, 0f, 48f, 22f, 10f, pr.owned ? 0xFF15803D : 0xFFB45309, 1f, 0.4f);
            sphereMesh.bind(shader);
            drawMesh(sphereMesh, pr.x, 58f + (float) Math.sin(engine.worldTime * 3.5f) * 4f, pr.y - 34f,
                    0f, 14f, 14f, 14f, col, 1f, 1f);
        }

        // Robbery Spots (Bank Vaults & Cash Registers)
        for (RobberySpot rs : engine.robberySpots) {
            if (!inRange(rs.x, rs.y)) continue;
            int col = rs.isAvailable() ? 0xFFEF4444 : 0xFF475569;
            ringMesh.bind(shader);
            drawMesh(ringMesh, rs.x, 2.5f, rs.y, 0f, rs.radius, 1f, rs.radius, col, 1f, 0.85f);
            boxMesh.bind(shader);
            float hgt = rs.isBank ? 36f : 18f;
            float wid = rs.isBank ? 30f : 20f;
            drawMesh(boxMesh, rs.x - 22f, hgt * 0.5f, rs.y, 0f, wid, hgt, wid,
                    rs.isAvailable() ? 0xFFD97706 : 0xFF334155, 1f, rs.isAvailable() ? 0.45f : 0f);
        }
    }

    private void drawDestructibleProps() {
        for (int i = 0; i < engine.props.size(); i++) {
            DestructibleProp dp = engine.props.get(i);
            if (!dp.intact || !inRange(dp.x, dp.y)) continue;
            int col = dp.hitFlashTimer > 0f ? 0xFFFFFFFF : dp.kind.color;

            switch (dp.kind) {
                case BARREL:
                    cylMesh.bind(shader);
                    drawMesh(cylMesh, dp.x, dp.kind.h * 0.5f, dp.y, 0f, dp.kind.w, dp.kind.h, dp.kind.d, col, 1f, 0.12f);
                    drawMesh(cylMesh, dp.x, dp.kind.h * 0.5f, dp.y, 0f, dp.kind.w + 2f, 5f, dp.kind.d + 2f, 0xFFFACC15, 1f, 0.7f);
                    break;
                case HYDRANT:
                    cylMesh.bind(shader);
                    drawMesh(cylMesh, dp.x, dp.kind.h * 0.5f, dp.y, 0f, dp.kind.w, dp.kind.h, dp.kind.d, col, 1f, 0.1f);
                    sphereMesh.bind(shader);
                    drawMesh(sphereMesh, dp.x, dp.kind.h + 3f, dp.y, 0f, 12f, 10f, 12f, 0xFFFCA5A5, 1f, 0.1f);
                    break;
                case LAMP:
                    cylMesh.bind(shader);
                    drawMesh(cylMesh, dp.x, dp.kind.h * 0.5f, dp.y, 0f, 7f, dp.kind.h, 7f, 0xFF334155, 1f, 0f);
                    sphereMesh.bind(shader);
                    drawMesh(sphereMesh, dp.x, dp.kind.h + 4f, dp.y, 0f, 16f, 16f, 16f, 0xFFFEF08A, 1f, 1f);
                    break;
                case GLASS:
                    boxMesh.bind(shader);
                    drawMesh(boxMesh, dp.x, dp.kind.h * 0.5f, dp.y, dp.rotDeg, dp.kind.w, dp.kind.h, dp.kind.d, col, 1f, 0.55f);
                    break;
                default:
                    boxMesh.bind(shader);
                    drawMesh(boxMesh, dp.x, dp.kind.h * 0.5f, dp.y, dp.rotDeg, dp.kind.w, dp.kind.h, dp.kind.d, col, 1f, 0f);
                    break;
            }
        }
    }

    private void drawPickups() {
        for (WorldPickup pk : engine.pickups) {
            if (!pk.active || !inRange(pk.x, pk.y)) continue;
            float bob = (float) Math.sin(pk.bobPhase) * 4f;
            float py = pk.z + 8f + bob;
            ringMesh.bind(shader);
            drawMesh(ringMesh, pk.x, 2.5f, pk.y, engine.worldTime * 80f, 20f, 1f, 20f, pk.getColor(), 1f, 0.9f);
            boxMesh.bind(shader);
            if (pk.kind == WorldPickup.Kind.WEAPON) {
                drawMesh(boxMesh, pk.x, py, pk.y, engine.worldTime * 110f, 26f, 7f, 9f, pk.getColor(), 1f, 0.7f);
            } else if (pk.kind == WorldPickup.Kind.CASH) {
                drawMesh(boxMesh, pk.x, py, pk.y, engine.worldTime * 90f, 18f, 8f, 12f, 0xFF22C55E, 1f, 0.75f);
            } else if (pk.kind == WorldPickup.Kind.MEDKIT) {
                drawMesh(boxMesh, pk.x, py, pk.y, engine.worldTime * 90f, 18f, 14f, 14f, 0xFFFFFFFF, 1f, 0.45f);
                drawMesh(boxMesh, pk.x, py, pk.y, engine.worldTime * 90f, 20f, 5f, 16f, 0xFFEF4444, 1f, 0.8f);
            } else {
                drawMesh(boxMesh, pk.x, py, pk.y, engine.worldTime * 90f, 16f, 12f, 12f, 0xFFFACC15, 1f, 0.65f);
            }
        }
    }

    private void drawDebris() {
        boxMesh.bind(shader);
        for (DebrisParticle d : engine.debrisPool) {
            if (!d.active || !inRange(d.x, d.y)) continue;
            float fade = Math.min(1f, d.life / 0.8f);
            drawMesh(boxMesh, d.x, d.z, d.y, d.rotDeg, d.sx * fade, d.sy * fade, d.sz * fade,
                    d.color, 1f, d.emissive ? 0.75f : 0f);
        }
    }

    private static final int[] SA_WALL_PALETTE = {
            0xFFD9C3A3, // Warm cream stucco
            0xFFC99E7A, // Sandstone adobe
            0xFFB88467, // Terracotta
            0xFF9EA8B3, // Concrete tower
            0xFF8AA4B8, // Sunlit glass blue-grey
            0xFFD2B48C  // Tan Los Santos plaster
    };

    private void drawBuildings() {
        for (int i = 0; i < engine.world.buildings.size(); i++) {
            WorldMap.Building b = engine.world.buildings.get(i);
            float cx = b.x + b.w * 0.5f, cz = b.y + b.h * 0.5f;
            if (!inRange(cx, cz)) continue;
            float bh = b.height * 4.4f;
            int wallCol = SA_WALL_PALETTE[i % SA_WALL_PALETTE.length];
            boolean glassTower = (i % 5 == 3 || i % 5 == 4);

            // Ground ambient contact shadow band
            planeMesh.bind(shader);
            drawMesh(planeMesh, cx + 10f, 0.95f, cz + 12f, 0f, b.w + 18f, 1f, b.h + 18f, 0xFF2B221C, 1f, 0f);

            boxMesh.bind(shader);
            GLES20.glUniform1f(shader.uSpecular, glassTower ? 0.65f : 0.08f);
            drawMesh(boxMesh, cx, bh * 0.5f, cz, 0f, b.w, bh, b.h, wallCol, 1f, 0f);

            // Recessed sunlit / sunset window bands
            for (float wy = 28f; wy < bh - 20f; wy += 36f) {
                int winCol = glassTower ? 0xFF5F819B : 0xFF3E352D;
                drawMesh(boxMesh, cx, wy, cz, 0f, b.w + 2.2f, 9f, b.h + 2.2f, winCol, 1f, glassTower ? 0.16f : 0f);
                // Sunset window reflections
                if ((int) (wy / 36f) % 2 == 0) {
                    drawMesh(boxMesh, cx, wy + 2f, cz, 0f, b.w + 2.8f, 3f, b.h + 2.8f, 0xFFF4B168, 1f, 0.52f);
                }
            }

            GLES20.glUniform1f(shader.uSpecular, 0.0f);
            // Roof parapet & terracotta trim
            int roofCol = glassTower ? 0xFF586573 : 0xFF9C6D4E;
            drawMesh(boxMesh, cx, bh + 5f, cz, 0f, b.w + 8f, 10f, b.h + 8f, roofCol, 1f, 0f);
            drawMesh(boxMesh, cx, bh + 11f, cz, 0f, b.w + 11f, 3f, b.h + 11f, 0xFFE6C8A4, 1f, 0.15f);
            // Rooftop AC unit detail
            drawMesh(boxMesh, cx - b.w * 0.22f, bh + 18f, cz + b.h * 0.16f, 0f, 24f, 12f, 18f, 0xFF6B7280, 1f, 0f);

            if (b.isTower) {
                coneMesh.bind(shader);
                float spH = 88f;
                drawMesh(coneMesh, cx, bh + 12f + spH * 0.5f, cz, 0f,
                        Math.min(b.w, b.h) * 0.50f, spH, Math.min(b.w, b.h) * 0.50f, 0xFF6B7A8C, 1f, 0.12f);
                sphereMesh.bind(shader);
                drawMesh(sphereMesh, cx, bh + 18f + spH, cz, 0f, 14f, 14f, 14f, 0xFFEF4444, 1f, 0.95f);
            }
        }
    }

    private void drawTrees() {
        // Iconic Los Santos Palm Trees!
        for (int i = 0; i < engine.world.trees.size(); i++) {
            WorldMap.Tree t = engine.world.trees.get(i);
            if (!inRange(t.x, t.y)) continue;
            float trunkH = 74f + (i % 3) * 14f;
            float lean = ((i % 2 == 0) ? 1f : -1f) * 3.5f;

            // Segmented curved palm trunk
            cylMesh.bind(shader);
            drawMesh(cylMesh, t.x, trunkH * 0.25f, t.y, 0f, 9f, trunkH * 0.52f, 9f, 0xFF7C5A3B, 1f, 0f);
            drawMesh(cylMesh, t.x + lean, trunkH * 0.72f, t.y + lean * 0.6f, 0f, 6.8f, trunkH * 0.55f, 6.8f, 0xFF8C6745, 1f, 0f);

            // Radiating lush palm frond crown
            float topX = t.x + lean * 1.4f;
            float topZ = t.y + lean * 0.9f;
            boxMesh.bind(shader);
            for (int f = 0; f < 6; f++) {
                float fDeg = f * 60f + (i * 19f);
                float rad = (float) Math.toRadians(fDeg);
                float fx = topX + (float) Math.cos(rad) * 18f;
                float fz = topZ + (float) Math.sin(rad) * 18f;
                int frondCol = (f % 2 == 0) ? 0xFF3E8E3A : 0xFF2F6F2C;
                drawMesh(boxMesh, fx, trunkH + 1f - (f % 2) * 3f, fz, -fDeg, 36f, 4f, 10f, frondCol, 1f, 0f);
            }
            sphereMesh.bind(shader);
            drawMesh(sphereMesh, topX, trunkH + 3f, topZ, 0f, 14f, 10f, 14f, 0xFF4F7935, 1f, 0f);
        }
    }

    private void drawVehicles() {
        for (Vehicle v : engine.vehicles) {
            if (!inRange(v.x, v.y)) continue;
            float deg = (float) -Math.toDegrees(v.angle);
            float baseY = 8f + v.zHeight;
            float len = v.type.length, wid = v.type.width;
            int body = v.wrecked ? 0xFF3F3D3B : v.bodyColor;
            float cos = (float) Math.cos(v.angle), sin = (float) Math.sin(v.angle);
            float rx = -sin * (wid * 0.34f), rz = cos * (wid * 0.34f);

            // Crisp San Andreas ground contact shadow under vehicle
            planeMesh.bind(shader);
            drawMesh(planeMesh, v.x + 4f, 1.35f, v.y + 4f, deg, len * 1.06f, 1f, wid * 1.12f, 0xFF1F1915, 1f, 0f);

            // Glossy car paint specular highlight!
            GLES20.glUniform1f(shader.uSpecular, v.wrecked ? 0.05f : 0.90f);

            boxMesh.bind(shader);
            // Lower chassis body
            drawMesh(boxMesh, v.x, baseY + 6f, v.y, deg, len, 15f, wid, body, 1f, 0f);
            // Front & rear chrome/dark bumpers
            float fx = v.x + cos * (len * 0.50f), fz = v.y + sin * (len * 0.50f);
            float bx = v.x - cos * (len * 0.50f), bz = v.y - sin * (len * 0.50f);
            drawMesh(boxMesh, fx, baseY + 2f, fz, deg, 5f, 5f, wid * 1.02f, 0xFFD4D4D8, 1f, 0.1f);
            drawMesh(boxMesh, bx, baseY + 2f, bz, deg, 5f, 5f, wid * 1.02f, 0xFFD4D4D8, 1f, 0.1f);

            // Cabin / Tinted Glass Greenhouse
            float cabH = v.type == Vehicle.Type.VAN ? 21f : 14f;
            float cabL = v.type == Vehicle.Type.VAN ? len * 0.72f : len * 0.48f;
            drawMesh(boxMesh, v.x - cos * (v.type == Vehicle.Type.VAN ? 2f : 4f), baseY + 13.5f + cabH * 0.5f,
                    v.y - sin * (v.type == Vehicle.Type.VAN ? 2f : 4f), deg, cabL, cabH, wid * 0.84f,
                    v.wrecked ? 0xFF27272A : 0xFF1B2430, 1f, 0.12f);
            // Painted roof panel
            drawMesh(boxMesh, v.x - cos * (v.type == Vehicle.Type.VAN ? 2f : 4f), baseY + 14.5f + cabH,
                    v.y - sin * (v.type == Vehicle.Type.VAN ? 2f : 4f), deg, cabL * 0.88f, 3.2f, wid * 0.80f,
                    v.wrecked ? 0xFF475569 : (v.isPolice ? 0xFFF8FAFC : body), 1f, 0f);

            // Racing spoiler on Coupe / Hyper (Infernus / Cheetah vibe!)
            if (v.type == Vehicle.Type.COUPE || v.type == Vehicle.Type.HYPER) {
                float sx = v.x - cos * (len * 0.44f), sz = v.y - sin * (len * 0.44f);
                drawMesh(boxMesh, sx, baseY + 20f, sz, deg, 9f, 3f, wid * 0.96f, v.accentColor, 1f, 0.15f);
                drawMesh(boxMesh, sx + rx * 0.7f, baseY + 15.5f, sz + rz * 0.7f, deg, 5f, 8f, 3f, body, 1f, 0f);
                drawMesh(boxMesh, sx - rx * 0.7f, baseY + 15.5f, sz - rz * 0.7f, deg, 5f, 8f, 3f, body, 1f, 0f);
            }

            // Animated Swinging Driver's Door (GTA San Andreas hijack/exit!)
            if (v.doorOpenAngle > 0.04f) {
                float hingeX = v.x + sin * (wid * 0.50f) + cos * (len * 0.18f);
                float hingeZ = v.y - cos * (wid * 0.50f) + sin * (len * 0.18f);
                float doorLen = len * 0.30f;
                float doorWorldAngle = v.angle - v.doorOpenAngle;
                float doorDeg = (float) -Math.toDegrees(doorWorldAngle);
                float dcx = hingeX - (float) Math.cos(doorWorldAngle) * (doorLen * 0.5f);
                float dcz = hingeZ - (float) Math.sin(doorWorldAngle) * (doorLen * 0.5f);
                drawMesh(boxMesh, dcx, baseY + 7f, dcz, doorDeg, doorLen, 13f, 3.5f, body, 1f, 0f);
                drawMesh(boxMesh, dcx, baseY + 16f, dcz, doorDeg, doorLen * 0.85f, 7f, 2.5f, 0xFF1E293B, 1f, 0.1f);
            }

            GLES20.glUniform1f(shader.uSpecular, 0.0f);

            // Headlights & bright red brake lights
            if (!v.wrecked) {
                drawMesh(boxMesh, fx + rx, baseY + 7.5f, fz + rz, deg, 4f, 5f, 9f, 0xFFFFF7CC, 1f, 1f);
                drawMesh(boxMesh, fx - rx, baseY + 7.5f, fz - rz, deg, 4f, 5f, 9f, 0xFFFFF7CC, 1f, 1f);
                int tailCol = v.braking ? 0xFFFF2222 : 0xFFDC2626;
                float tailGlow = v.braking ? 1.0f : 0.72f;
                drawMesh(boxMesh, bx + rx, baseY + 7.5f, bz + rz, deg, 4f, 5f, 9f, tailCol, 1f, tailGlow);
                drawMesh(boxMesh, bx - rx, baseY + 7.5f, bz - rz, deg, 4f, 5f, 9f, tailCol, 1f, tailGlow);
            }

            // Police flashing red/blue LSPD lightbar
            if (v.isPolice && !v.wrecked) {
                boolean red = Math.sin(v.sirenPhase) > 0;
                drawMesh(boxMesh, v.x + rx * 0.45f, baseY + 32f, v.y + rz * 0.45f, deg, 10f, 6f, 10f,
                        red ? 0xFFEF4444 : 0xFF38BDF8, 1f, 1f);
                drawMesh(boxMesh, v.x - rx * 0.45f, baseY + 32f, v.y - rz * 0.45f, deg, 10f, 6f, 10f,
                        red ? 0xFF38BDF8 : 0xFFEF4444, 1f, 1f);
            }

            // 4 Wheels with steering angle on front axle & spinning rims
            cylMesh.bind(shader);
            for (int side = -1; side <= 1; side += 2) {
                for (int axle = -1; axle <= 1; axle += 2) {
                    float wx = v.x + cos * (len * 0.30f * axle) - sin * (wid * 0.50f * side);
                    float wz = v.y + sin * (len * 0.30f * axle) + cos * (wid * 0.50f * side);
                    float wheelDeg = deg + (axle > 0 ? (float) -Math.toDegrees(v.steerAngle) : 0f);
                    Matrix.setIdentityM(modelMatrix, 0);
                    Matrix.translateM(modelMatrix, 0, wx, baseY - 1f, wz);
                    Matrix.rotateM(modelMatrix, 0, wheelDeg, 0f, 1f, 0f);
                    Matrix.rotateM(modelMatrix, 0, v.wheelSpinDeg, 0f, 0f, 1f);
                    Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f);
                    Matrix.scaleM(modelMatrix, 0, 15f, 7.5f, 15f);
                    Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0);
                    GLES20.glUniformMatrix4fv(shader.uModelMatrix, 1, false, modelMatrix, 0);
                    GLES20.glUniformMatrix4fv(shader.uMVPMatrix, 1, false, mvpMatrix, 0);
                    GLES20.glUniform4f(shader.uColor, 0.08f, 0.09f, 0.11f, 1f);
                    GLES20.glUniform1f(shader.uEmissive, 0f);
                    cylMesh.draw();

                    // Chrome hubcap rim
                    Matrix.scaleM(modelMatrix, 0, 0.55f, 1.15f, 0.55f);
                    Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0);
                    GLES20.glUniformMatrix4fv(shader.uMVPMatrix, 1, false, mvpMatrix, 0);
                    GLES20.glUniform4f(shader.uColor, 0.80f, 0.82f, 0.86f, 1f);
                    cylMesh.draw();
                }
            }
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
                                    float scale, boolean walking, boolean boss, boolean alphaMode, float alpha,
                                    boolean hasHelmet, WeaponType weapon, boolean kneeling, boolean limping) {
        float deg = (float) -Math.toDegrees(angle);
        float drop = kneeling ? 10f * scale : 0f;
        float bob = walking ? Math.abs((float) Math.sin(engine.worldTime * (limping ? 6f : 11f))) * (limping ? 6f : 3.5f) : 0f;
        float stride = walking ? (float) Math.sin(engine.worldTime * (limping ? 6f : 11f)) * (limping ? 3.5f : 6f) : 0f;
        float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
        float rx = -sin * 6.5f * scale, rz = cos * 6.5f * scale;

        boxMesh.bind(shader);
        // Legs (left & right hitboxes)
        drawMesh(boxMesh, x + rx + cos * stride, zHeight + (kneeling ? 5f : 9f) * scale, y + rz + sin * stride,
                deg, 7f * scale, (kneeling ? 10f : 18f) * scale, 7f * scale, 0xFF1E293B, alpha, 0f);
        drawMesh(boxMesh, x - rx - cos * stride, zHeight + (kneeling ? 7f : 9f) * scale, y - rz - sin * stride,
                deg, 7f * scale, (kneeling ? 14f : 18f) * scale, 7f * scale, 0xFF1E293B, alpha, 0f);

        // Torso
        drawMesh(boxMesh, x, zHeight + (26f + bob) * scale - drop, y,
                deg, 16f * scale, 22f * scale, 18f * scale, cloakColor, alpha, alphaMode ? 0.5f : 0.08f);
        drawMesh(boxMesh, x, zHeight + (34f + bob) * scale - drop, y,
                deg, 17f * scale, 4f * scale, 19f * scale, trimColor, alpha, 0.45f);

        // Arms (distinct hitbox silhouettes!)
        float armY = zHeight + (29f + bob) * scale - drop;
        drawMesh(boxMesh, x + rx * 1.65f, armY, y + rz * 1.65f,
                deg, 6f * scale, 15f * scale, 6f * scale, cloakColor, alpha, 0f);
        drawMesh(boxMesh, x - rx * 1.65f, armY, y - rz * 1.65f,
                deg, 6f * scale, 15f * scale, 6f * scale, cloakColor, alpha, 0f);

        // Equipped 3D Weapon in right hand (disappears when disarmed!)
        if (weapon != null && weapon != WeaponType.FISTS) {
            float wx = x + rx * 1.6f + cos * 14f * scale;
            float wz = y + rz * 1.6f + sin * 14f * scale;
            float wlen = weapon == WeaponType.SNIPER ? 34f : (weapon == WeaponType.ASSAULT ? 24f : (weapon == WeaponType.LAUNCHER ? 28f : (weapon == WeaponType.BAT ? 26f : 14f)));
            drawMesh(boxMesh, wx, armY + 2f * scale, wz, deg, wlen * scale, 5f * scale, 5f * scale, weapon.color, alpha, 0.45f);
        }

        // Head
        sphereMesh.bind(shader);
        float headY = zHeight + (45f + bob) * scale - drop;
        drawMesh(sphereMesh, x, headY, y, deg, 15f * scale, 15f * scale, 15f * scale, 0xFFF1C27D, alpha, 0f);
        drawMesh(sphereMesh, x - cos * 1.8f, headY + 3f * scale, y - sin * 1.8f, deg, 15.8f * scale, 11f * scale, 15.8f * scale, hairColor, alpha, 0f);

        // Protective 3D Helmet dome (absorbs headshots!)
        if (hasHelmet) {
            drawMesh(sphereMesh, x, headY + 4.5f * scale, y, deg, 17.5f * scale, 12.5f * scale, 17.5f * scale, 0xFF94A3B8, alpha, 0.25f);
        }

        // Boss golden crown
        if (boss) {
            coneMesh.bind(shader);
            drawMesh(coneMesh, x, headY + 15f * scale, y, engine.worldTime * 45f, 16f * scale, 18f * scale, 16f * scale, 0xFFFFD166, alpha, 0.9f);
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

            boolean walking = (n.role != Npc.Role.INFORMANT && n.role != Npc.Role.CASHIER && n.state != Npc.State.ALERT_CALL && n.kneelTimer <= 0f);
            float scale = (n.role == Npc.Role.BOSS) ? 1.38f : 1.0f;
            int body = n.hitFlashTimer > 0f ? 0xFFFFFFFF : n.outfitColor;
            int trim = (n.role == Npc.Role.POLICE) ? 0xFF38BDF8
                    : (n.role == Npc.Role.BOSS ? 0xFFFFD166 : (n.role == Npc.Role.CASHIER ? 0xFF34D399 : 0xFFE2E8F0));

            drawCharacterModel(n.x, 0f, n.y, n.angle, body, trim, n.hairColor, scale, walking,
                    n.role == Npc.Role.BOSS, false, 1f, n.hasHelmet, n.equippedWeapon,
                    n.kneelTimer > 0f, n.limping);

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
                1.08f, walking, false, false, 1f, p.hasHelmet, p.equippedWeapon,
                false, p.isLimping());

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
                1.08f, walking, false, true, 0.34f, p.hasHelmet, p.equippedWeapon, false, p.isLimping());
    }

    private void drawProjectiles() {
        sphereMesh.bind(shader);
        for (Projectile p : engine.projectiles) {
            float y = p.kind == Projectile.Kind.METEOR ? Math.max(12f, (p.life / p.maxLife) * 380f) : p.height;
            float size = p.kind == Projectile.Kind.METEOR ? p.radius * 2.4f
                    : (p.kind == Projectile.Kind.ROCKET ? 16f : (p.kind == Projectile.Kind.BULLET ? 9f : p.radius * 1.9f));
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
            float dx = v.x - engine.player.x, dz = v.y - engine.player.y;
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
