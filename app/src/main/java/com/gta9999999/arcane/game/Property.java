package com.gta9999999.arcane.game;

/**
 * Purchasable 3D real estate / business across Aurelia City.
 * Owned properties generate passive income every 30 seconds AND act as Safe Zones
 * that rapidly wipe wanted stars when the player hides inside.
 */
public class Property {
    public final int id;
    public final String name;
    public final String typeLabel;
    public final float x, y, radius;
    public final int price;
    public final int incomePer30s;
    public boolean owned;

    public Property(int id, String name, String typeLabel, float x, float y,
                    float radius, int price, int incomePer30s) {
        this.id = id;
        this.name = name;
        this.typeLabel = typeLabel;
        this.x = x;
        this.y = y;
        this.radius = radius;
        this.price = price;
        this.incomePer30s = incomePer30s;
    }

    public boolean contains(float px, float py) {
        float dx = px - x;
        float dy = py - y;
        return dx * dx + dy * dy <= (radius + 20f) * (radius + 20f);
    }
}
