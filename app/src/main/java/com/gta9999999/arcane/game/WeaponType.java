package com.gta9999999.arcane.game;

/**
 * Full weapon arsenal purchasable at Weapon Shops or unlocked via cheat "guns".
 */
public enum WeaponType {
    FISTS("Кулаки", "КУЛ", 0, 26f, 0.34f, 66f, 0f, 0f, 0f, 0, false, true, 0xFFFFD166),
    BAT("Бейзбольна біта", "БІТА", 450, 42f, 0.42f, 82f, 0f, 0.02f, 0f, 0, false, true, 0xFFD97706),
    PISTOL("Пістолет", "ПІСТ", 1200, 32f, 0.32f, 520f, 820f, 0.03f, 0.03f, 48, false, false, 0xFFE2E8F0),
    ASSAULT("Штурмова гвинтівка", "АВТ", 3800, 26f, 0.13f, 600f, 940f, 0.045f, 0.06f, 90, false, false, 0xFF38BDF8),
    SNIPER("Снайперська гвинтівка", "СНАЙП", 6500, 92f, 0.92f, 980f, 1450f, 0.09f, 0.005f, 20, false, false, 0xFF67E8F9),
    LAUNCHER("Гранатомет", "ГРАН", 11000, 145f, 1.35f, 700f, 540f, 0.12f, 0.02f, 8, true, false, 0xFFEF4444);

    public final String displayName;
    public final String shortLabel;
    public final int price;
    public final float damage;
    public final float fireCooldown;
    public final float range;
    public final float projectileSpeed;
    public final float recoilKick;
    public final float spread;
    public final int ammoPack;
    public final boolean explosive;
    public final boolean melee;
    public final int color;

    WeaponType(String displayName, String shortLabel, int price, float damage, float fireCooldown,
               float range, float projectileSpeed, float recoilKick, float spread,
               int ammoPack, boolean explosive, boolean melee, int color) {
        this.displayName = displayName;
        this.shortLabel = shortLabel;
        this.price = price;
        this.damage = damage;
        this.fireCooldown = fireCooldown;
        this.range = range;
        this.projectileSpeed = projectileSpeed;
        this.recoilKick = recoilKick;
        this.spread = spread;
        this.ammoPack = ammoPack;
        this.explosive = explosive;
        this.melee = melee;
        this.color = color;
    }

    public int getAmmoPrice() {
        if (melee) return 0;
        return Math.max(150, price / 8);
    }
}
