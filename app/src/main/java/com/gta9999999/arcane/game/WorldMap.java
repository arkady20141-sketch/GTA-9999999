package com.gta9999999.arcane.game;

import java.util.ArrayList;
import java.util.List;

/**
 * Open-world city map ("Аурелія-Сіті"): 3600x3600 fantasy-modern metropolis
 * with 4 districts, road grid, parks, fountain square, buildings with fake 3D depth,
 * and Tailor Shops ("Крамниці образів") for changing appearance to evade police traits.
 */
public class WorldMap {
    public static final float WORLD_SIZE = 3600f;
    public static final float ROAD_WIDTH = 156f;
    public static final float SIDEWALK_WIDTH = 28f;
    public static final float[] ROAD_CENTERS = new float[]{360f, 1080f, 1800f, 2520f, 3240f};

    public static class Building {
        public final float x, y, w, h;
        public final float height; // fake 3D extrusion height
        public final int wallColor;
        public final int roofColor;
        public final int trimColor;
        public final boolean isTower;
        public final boolean hasRune;

        public Building(float x, float y, float w, float h, float height,
                        int wallColor, int roofColor, int trimColor,
                        boolean isTower, boolean hasRune) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.height = height;
            this.wallColor = wallColor;
            this.roofColor = roofColor;
            this.trimColor = trimColor;
            this.isTower = isTower;
            this.hasRune = hasRune;
        }
    }

    public static class Tree {
        public final float x, y, radius;
        public final int color;

        public Tree(float x, float y, float radius, int color) {
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.color = color;
        }
    }

    public static class TailorShop {
        public final float x, y, radius;
        public final String label;

        public TailorShop(float x, float y, float radius, String label) {
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.label = label;
        }
    }

    public static class WeaponShop {
        public final float x, y, radius;
        public final String label;

        public WeaponShop(float x, float y, float radius, String label) {
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.label = label;
        }
    }

    public static class ParkZone {
        public final float x, y, w, h;

        public ParkZone(float x, float y, float w, float h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    public final List<Building> buildings = new ArrayList<>();
    public final List<Tree> trees = new ArrayList<>();
    public final List<TailorShop> tailorShops = new ArrayList<>();
    public final List<WeaponShop> weaponShops = new ArrayList<>();
    public final List<ParkZone> parkZones = new ArrayList<>();

    public WorldMap() {
        buildCity();
    }

    private void buildCity() {
        // 3 Clothing Shops (wardrobe / armor / helmet / disguise change zones)
        tailorShops.add(new TailorShop(1560f, 1290f, 52f, "ОДЯГ"));
        tailorShops.add(new TailorShop(840f, 2290f, 52f, "ОДЯГ"));
        tailorShops.add(new TailorShop(2760f, 1560f, 52f, "ОДЯГ"));

        // 3 Weapon Shops (arsenal / ammo zones)
        weaponShops.add(new WeaponShop(1980f, 1980f, 48f, "ЗБРОЯ"));
        weaponShops.add(new WeaponShop(1080f, 1620f, 48f, "ЗБРОЯ"));
        weaponShops.add(new WeaponShop(2520f, 2140f, 48f, "ЗБРОЯ"));

        // Green park zones (northeast & southwest blocks)
        parkZones.add(new ParkZone(1920f, 480f, 480f, 480f));
        parkZones.add(new ParkZone(2640f, 480f, 480f, 480f));
        parkZones.add(new ParkZone(480f, 2640f, 480f, 480f));

        // Populate city blocks inside road grid
        // Blocks lie between adjacent road centers:
        // [0]=466..974, [1]=1186..1694, [2]=1906..2414, [3]=2626..3134
        float[] starts = new float[]{478f, 1198f, 1918f, 2638f};
        float blockSpan = 484f;

        for (int bx = 0; bx < 4; bx++) {
            for (int by = 0; by < 4; by++) {
                float sx = starts[bx];
                float sy = starts[by];

                // Skip park blocks — fill with lush trees instead
                if ((bx == 2 && by == 0) || (bx == 3 && by == 0) || (bx == 0 && by == 3)) {
                    populateParkTrees(sx, sy, blockSpan);
                    continue;
                }

                // Mage Quarter (top-left 2x2)
                if (bx <= 1 && by <= 1) {
                    if (bx == 1 && by == 1) {
                        // Central plaza corner with Crystal Tower & space for Tailor Shop
                        buildings.add(new Building(sx + 20, sy + 18, 200, 180, 42,
                                0xFF1E293B, 0xFF1D4ED8, 0xFF38BDF8, true, true));
                        buildings.add(new Building(sx + 260, sy + 240, 190, 175, 34,
                                0xFF1E293B, 0xFF4338CA, 0xFF818CF8, false, true));
                    } else {
                        buildings.add(new Building(sx + 22, sy + 22, 195, 190, 38,
                                0xFF1E1B4B, 0xFF3730A3, 0xFF67E8F9, true, true));
                        buildings.add(new Building(sx + 258, sy + 22, 195, 170, 30,
                                0xFF1E293B, 0xFF0F766E, 0xFF5EEAD4, false, false));
                        buildings.add(new Building(sx + 22, sy + 258, 430, 190, 34,
                                0xFF1E293B, 0xFF312E81, 0xFFC084FC, false, true));
                    }
                }
                // Market Square & Downtown (right-center)
                else if (bx >= 2 && by <= 2) {
                    if (bx == 2 && by == 1) {
                        // Open Market Plaza block
                        buildings.add(new Building(sx + 20, sy + 20, 160, 140, 26,
                                0xFF3F2B1D, 0xFFB45309, 0xFFFFD166, false, false));
                        buildings.add(new Building(sx + 300, sy + 20, 160, 140, 28,
                                0xFF3F2B1D, 0xFF9A3412, 0xFFFDBA74, false, false));
                        trees.add(new Tree(sx + 240, sy + 320, 26, 0xFF15803D));
                    } else if (bx == 3 && by == 1) {
                        // Leave bottom-left corner clear for Tailor Shop at (2760, 1560)
                        buildings.add(new Building(sx + 210, sy + 20, 240, 200, 36,
                                0xFF3B1F2B, 0xFF9D174D, 0xFFF9A8D4, true, false));
                        buildings.add(new Building(sx + 200, sy + 260, 250, 195, 30,
                                0xFF27272A, 0xFF475569, 0xFFFFD166, false, false));
                    } else {
                        buildings.add(new Building(sx + 18, sy + 18, 205, 195, 32,
                                0xFF332924, 0xFF7C2D12, 0xFFFBBF24, false, false));
                        buildings.add(new Building(sx + 258, sy + 24, 200, 190, 40,
                                0xFF1F2937, 0xFF991B1B, 0xFFFCA5A5, true, false));
                        buildings.add(new Building(sx + 22, sy + 260, 205, 190, 28,
                                0xFF2E1E19, 0xFF92400E, 0xFFFDE68A, false, false));
                        buildings.add(new Building(sx + 258, sy + 260, 195, 190, 30,
                                0xFF1E293B, 0xFF0E7490, 0xFF67E8F9, false, false));
                    }
                }
                // Harbor & Industrial Docks (south & mid-west)
                else {
                    if (bx == 0 && by == 2) {
                        // Leave bottom-right corner clear for Tailor Shop at (840, 2290)
                        buildings.add(new Building(sx + 20, sy + 20, 210, 185, 28,
                                0xFF1F2937, 0xFF334155, 0xFF94A3B8, false, false));
                        buildings.add(new Building(sx + 260, sy + 20, 195, 180, 26,
                                0xFF27272A, 0xFF3F3F46, 0xFFF59E0B, false, false));
                        buildings.add(new Building(sx + 20, sy + 255, 205, 190, 30,
                                0xFF1E293B, 0xFF1E3A5F, 0xFF38BDF8, false, false));
                    } else {
                        buildings.add(new Building(sx + 24, sy + 24, 425, 175, 26,
                                0xFF1E293B, 0xFF334155, 0xFF94A3B8, false, false));
                        buildings.add(new Building(sx + 24, sy + 265, 200, 185, 34,
                                0xFF292524, 0xFF57534E, 0xFFF59E0B, false, false));
                        buildings.add(new Building(sx + 260, sy + 265, 190, 185, 32,
                                0xFF1F2937, 0xFF115E59, 0xFF5EEAD4, false, true));
                    }
                }
            }
        }
    }

    private void populateParkTrees(float sx, float sy, float span) {
        float[] ox = {60, 175, 300, 415};
        float[] oy = {70, 180, 315, 410};
        for (int i = 0; i < ox.length; i++) {
            for (int j = 0; j < oy.length; j++) {
                // Leave central pavilion open
                if ((i == 1 || i == 2) && (j == 1 || j == 2)) continue;
                int c = ((i + j) % 2 == 0) ? 0xFF16A34A : 0xFF15803D;
                trees.add(new Tree(sx + ox[i], sy + oy[j], 28f + ((i * 7 + j * 5) % 9), c));
            }
        }
    }

    public String getDistrictName(float x, float y) {
        if (x < 1800f && y < 1800f) return "Кристальний квартал";
        if (x >= 1800f && y < 1080f) return "Смарагдовий парк";
        if (x >= 1800f && y < 2520f) return "Ринок Сонця";
        return "Порт Тіней";
    }

    public boolean isOnRoad(float x, float y) {
        float half = ROAD_WIDTH * 0.5f;
        for (float rc : ROAD_CENTERS) {
            if (Math.abs(x - rc) <= half || Math.abs(y - rc) <= half) {
                return true;
            }
        }
        return false;
    }

    public TailorShop getNearbyTailorShop(float x, float y) {
        for (TailorShop shop : tailorShops) {
            float dx = x - shop.x;
            float dy = y - shop.y;
            if (dx * dx + dy * dy <= (shop.radius + 26f) * (shop.radius + 26f)) {
                return shop;
            }
        }
        return null;
    }

    public WeaponShop getNearbyWeaponShop(float x, float y) {
        for (WeaponShop shop : weaponShops) {
            float dx = x - shop.x;
            float dy = y - shop.y;
            if (dx * dx + dy * dy <= (shop.radius + 26f) * (shop.radius + 26f)) {
                return shop;
            }
        }
        return null;
    }

    /**
     * Resolves circle vs world-border & buildings collision by pushing the circle out.
     * Returns true if any collision occurred.
     */
    public boolean resolveCircleCollision(float[] pos, float radius) {
        boolean hit = false;
        float min = 60f + radius;
        float max = WORLD_SIZE - 60f - radius;
        if (pos[0] < min) { pos[0] = min; hit = true; }
        if (pos[0] > max) { pos[0] = max; hit = true; }
        if (pos[1] < min) { pos[1] = min; hit = true; }
        if (pos[1] > max) { pos[1] = max; hit = true; }

        for (int i = 0; i < buildings.size(); i++) {
            Building b = buildings.get(i);
            float closestX = clamp(pos[0], b.x, b.x + b.w);
            float closestY = clamp(pos[1], b.y, b.y + b.h);
            float dx = pos[0] - closestX;
            float dy = pos[1] - closestY;
            float distSq = dx * dx + dy * dy;
            if (distSq < radius * radius) {
                hit = true;
                if (distSq > 0.0001f) {
                    float dist = (float) Math.sqrt(distSq);
                    float push = radius - dist;
                    pos[0] += (dx / dist) * push;
                    pos[1] += (dy / dist) * push;
                } else {
                    // Inside rect: push toward nearest edge
                    float left = Math.abs(pos[0] - b.x);
                    float right = Math.abs((b.x + b.w) - pos[0]);
                    float top = Math.abs(pos[1] - b.y);
                    float bottom = Math.abs((b.y + b.h) - pos[1]);
                    float m = Math.min(Math.min(left, right), Math.min(top, bottom));
                    if (m == left) pos[0] = b.x - radius;
                    else if (m == right) pos[0] = b.x + b.w + radius;
                    else if (m == top) pos[1] = b.y - radius;
                    else pos[1] = b.y + b.h + radius;
                }
            }
        }
        return hit;
    }

    public boolean pointInBuilding(float x, float y) {
        for (int i = 0; i < buildings.size(); i++) {
            Building b = buildings.get(i);
            if (x >= b.x && x <= b.x + b.w && y >= b.y && y <= b.y + b.h) {
                return true;
            }
        }
        return false;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
