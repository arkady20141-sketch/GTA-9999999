package com.gta9999999.arcane.game;

/**
 * Interactive robbery spot (shop cash register or bank safe).
 * Robbing yields big cash loot and immediately triggers witness police calls.
 */
public class RobberySpot {
    public final int id;
    public final String name;
    public final boolean isBank;
    public final float x, y, radius;
    public final int minLoot;
    public final int maxLoot;
    public final String affectedTicker; // Stock market company hurt by this robbery
    public float cooldownTimer;
    public static final float RESPAWN_COOLDOWN = 65f;

    public RobberySpot(int id, String name, boolean isBank, float x, float y,
                       float radius, int minLoot, int maxLoot, String affectedTicker) {
        this.id = id;
        this.name = name;
        this.isBank = isBank;
        this.x = x;
        this.y = y;
        this.radius = radius;
        this.minLoot = minLoot;
        this.maxLoot = maxLoot;
        this.affectedTicker = affectedTicker;
    }

    public boolean isAvailable() {
        return cooldownTimer <= 0f;
    }

    public boolean contains(float px, float py) {
        float dx = px - x;
        float dy = py - y;
        return dx * dx + dy * dy <= (radius + 36f) * (radius + 36f);
    }

    public void update(float dt) {
        if (cooldownTimer > 0f) {
            cooldownTimer = Math.max(0f, cooldownTimer - dt);
        }
    }
}
