package com.gta9999999.arcane.game;

/**
 * Zonal body hitboxes for Player, NPCs, bandits, and police.
 * Model reference height (at scale = 1.0):
 *  - LEG:   0..18
 *  - TORSO: 18..38 (center)
 *  - ARM:   18..38 (lateral)
 *  - HEAD:  38..56
 */
public enum HitZone {
    HEAD("ГОЛОВА", "ГОЛ", 46f, 0xFFEF4444),
    TORSO("ТУЛУБ", "ТУЛ", 28f, 0xFFF59E0B),
    ARM("РУКА", "РУК", 29f, 0xFFC084FC),
    LEG("НОГА", "НІГ", 10f, 0xFF38BDF8);

    public final String displayName;
    public final String shortLabel;
    public final float centerHeight; // GL height at scale = 1.0
    public final int fxColor;

    HitZone(String displayName, String shortLabel, float centerHeight, int fxColor) {
        this.displayName = displayName;
        this.shortLabel = shortLabel;
        this.centerHeight = centerHeight;
        this.fxColor = fxColor;
    }

    /**
     * Resolves a 3D hit point height (relative to character ground feet) and lateral offset
     * into a specific body hit zone.
     */
    public static HitZone resolve(float localHeight, float lateralOffset, float scale) {
        float h = localHeight / Math.max(0.5f, scale);
        float lat = Math.abs(lateralOffset) / Math.max(0.5f, scale);
        if (h >= 38f) {
            return HEAD;
        }
        if (h < 18f) {
            return LEG;
        }
        if (lat >= 7.5f) {
            return ARM;
        }
        return TORSO;
    }
}
