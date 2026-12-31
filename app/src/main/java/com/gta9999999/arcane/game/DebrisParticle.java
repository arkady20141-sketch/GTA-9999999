package com.gta9999999.arcane.game;

/**
 * Pooled 3D physics debris chunk spawned when props, glass, barrels, or vehicles shatter.
 * Bounces off the ground plane (z = 0), spins, and disappears cleanly after a few seconds.
 */
public class DebrisParticle {
    public boolean active;
    public float x, y, z;
    public float vx, vy, vz;
    public float rotDeg;
    public float spinSpeed;
    public float sx, sy, sz;
    public float life, maxLife;
    public int color;
    public boolean emissive;

    public void reset(float x, float y, float z,
                      float vx, float vy, float vz,
                      float spinSpeed, float sx, float sy, float sz,
                      float life, int color, boolean emissive) {
        this.active = true;
        this.x = x;
        this.y = y;
        this.z = z;
        this.vx = vx;
        this.vy = vy;
        this.vz = vz;
        this.rotDeg = 0f;
        this.spinSpeed = spinSpeed;
        this.sx = sx;
        this.sy = sy;
        this.sz = sz;
        this.life = life;
        this.maxLife = life;
        this.color = color;
        this.emissive = emissive;
    }

    public void update(float dt) {
        if (!active) return;
        x += vx * dt;
        y += vy * dt;
        z += vz * dt;
        vz -= 520f * dt; // gravity
        rotDeg += spinSpeed * dt;

        if (z < sy * 0.5f) {
            z = sy * 0.5f;
            if (Math.abs(vz) > 35f) {
                vz = -vz * 0.42f;
                vx *= 0.65f;
                vy *= 0.65f;
                spinSpeed *= 0.7f;
            } else {
                vz = 0f;
                vx *= 0.85f;
                vy *= 0.85f;
                spinSpeed *= 0.85f;
            }
        }

        life -= dt;
        if (life <= 0f) {
            active = false;
        }
    }
}
