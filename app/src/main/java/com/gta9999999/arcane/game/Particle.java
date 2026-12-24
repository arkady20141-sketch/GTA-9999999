package com.gta9999999.arcane.game;

/**
 * Lightweight pooled particle for explosions, magic mist, footsteps, sirens, and sleep Zzz.
 */
public class Particle {
    public boolean active;
    public float x, y;
    public float vx, vy;
    public float life, maxLife;
    public float size;
    public int color;
    public String text; // Optional floating glyph such as "Zzz" or "!"
    public boolean ring; // If true, draws expanding circle outline

    public void reset(float x, float y, float vx, float vy, float maxLife, float size, int color, String text, boolean ring) {
        this.active = true;
        this.x = x;
        this.y = y;
        this.vx = vx;
        this.vy = vy;
        this.life = maxLife;
        this.maxLife = maxLife;
        this.size = size;
        this.color = color;
        this.text = text;
        this.ring = ring;
    }

    public void update(float dt) {
        if (!active) return;
        x += vx * dt;
        y += vy * dt;
        if (!ring) {
            vx *= 0.94f;
            vy *= 0.94f;
        }
        life -= dt;
        if (life <= 0f) {
            active = false;
        }
    }
}
