package com.gta9999999.arcane.game;

/**
 * Physical 3D pickup lying on the ground: dropped weapon (from arm hit!), cash, ammo, or medkit.
 */
public class WorldPickup {
    public enum Kind {
        WEAPON,
        CASH,
        AMMO,
        MEDKIT
    }

    public final Kind kind;
    public float x, y, z;
    public float vz;
    public WeaponType weapon;
    public int value;
    public float life;
    public float bobPhase;
    public boolean active = true;

    public WorldPickup(Kind kind, float x, float y, WeaponType weapon, int value, float life) {
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.z = 24f;
        this.vz = 140f;
        this.weapon = weapon;
        this.value = value;
        this.life = life;
    }

    public void update(float dt) {
        if (!active) return;
        bobPhase += dt * 4f;
        if (z > 4f || vz > 0f) {
            z += vz * dt;
            vz -= 460f * dt;
            if (z <= 4f) {
                z = 4f;
                vz = 0f;
            }
        }
        life -= dt;
        if (life <= 0f) active = false;
    }

    public int getColor() {
        switch (kind) {
            case WEAPON: return weapon != null ? weapon.color : 0xFFE2E8F0;
            case CASH: return 0xFF22C55E;
            case AMMO: return 0xFFFACC15;
            case MEDKIT: return 0xFFEF4444;
            default: return 0xFFFFFFFF;
        }
    }
}
