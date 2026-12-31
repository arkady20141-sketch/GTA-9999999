package com.gta9999999.arcane.game;

/**
 * Destructible 3D city props: crates, fences, glass storefronts, hydrants, lamps, and explosive barrels.
 * Shatter into pooled 3D debris chunks and can drop cash, ammo, or medkits.
 */
public class DestructibleProp {
    public enum Kind {
        CRATE("Ящик", 26f, 26f, 26f, 35f, 0xFFB45309, 0xFFD97706, false),
        FENCE("Паркан", 72f, 26f, 10f, 30f, 0xFF64748B, 0xFF94A3B8, false),
        GLASS("Вітрина", 56f, 44f, 8f, 18f, 0xFF67E8F9, 0xFFBAE6FD, false),
        HYDRANT("Гідрант", 14f, 24f, 14f, 28f, 0xFFEF4444, 0xFF38BDF8, false),
        LAMP("Ліхтар", 10f, 78f, 10f, 32f, 0xFF334155, 0xFFFDE047, false),
        BARREL("Вибухова бочка", 22f, 32f, 22f, 24f, 0xFFDC2626, 0xFFFF6B35, true);

        public final String label;
        public final float w, h, d;
        public final float maxHp;
        public final int color;
        public final int debrisColor;
        public final boolean explosive;

        Kind(String label, float w, float h, float d, float maxHp,
             int color, int debrisColor, boolean explosive) {
            this.label = label;
            this.w = w;
            this.h = h;
            this.d = d;
            this.maxHp = maxHp;
            this.color = color;
            this.debrisColor = debrisColor;
            this.explosive = explosive;
        }
    }

    public final int id;
    public final Kind kind;
    public final float x, y;
    public final float rotDeg;
    public float hp;
    public boolean intact = true;
    public float hitFlashTimer;
    public float respawnTimer;
    public String companyTicker; // optional stock market tie-in

    public DestructibleProp(int id, Kind kind, float x, float y, float rotDeg, String companyTicker) {
        this.id = id;
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.rotDeg = rotDeg;
        this.hp = kind.maxHp;
        this.companyTicker = companyTicker;
    }

    public float getCollisionRadius() {
        return Math.max(kind.w, kind.d) * 0.45f;
    }

    /** Returns true if the prop just broke! */
    public boolean applyDamage(float amount) {
        if (!intact) return false;
        hp -= amount;
        hitFlashTimer = 0.14f;
        if (hp <= 0f) {
            hp = 0f;
            intact = false;
            respawnTimer = 45f; // city rebuilds broken props after 45s
            return true;
        }
        return false;
    }

    public void update(float dt) {
        if (hitFlashTimer > 0f) hitFlashTimer -= dt;
        if (!intact) {
            respawnTimer -= dt;
            if (respawnTimer <= 0f) {
                intact = true;
                hp = kind.maxHp;
            }
        }
    }
}
