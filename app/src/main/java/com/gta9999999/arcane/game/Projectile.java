package com.gta9999999.arcane.game;

/**
 * Projectiles fired by weapons, player superpowers, police, or meteors.
 */
public class Projectile {
    public enum Kind {
        FIREBALL,
        POLICE_BOLT,
        ALLY_BOLT,
        METEOR,
        BULLET,
        ROCKET
    }

    public Kind kind;
    public float x, y;
    public float vx, vy;
    public float height = 28f; // GL Y height for zonal hitbox accuracy
    public float targetX, targetY;
    public float radius;
    public float damage;
    public float life;
    public float maxLife;
    public boolean fromPlayer;
    public boolean alive = true;
    public int color;
    public HitZone preferredZone = HitZone.TORSO;
    public boolean explosive;

    public Projectile(Kind kind, float x, float y, float vx, float vy,
                      float radius, float damage, float life, boolean fromPlayer, int color) {
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.vx = vx;
        this.vy = vy;
        this.radius = radius;
        this.damage = damage;
        this.life = life;
        this.maxLife = life;
        this.fromPlayer = fromPlayer;
        this.color = color;
        this.explosive = (kind == Kind.FIREBALL || kind == Kind.ROCKET || kind == Kind.METEOR);
    }
}
