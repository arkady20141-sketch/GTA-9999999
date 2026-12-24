package com.gta9999999.arcane.game;

/**
 * Driveable fantasy-modern vehicle with color, license plate (used for police traits),
 * driver state, and telekinesis lift/throw support.
 */
public class Vehicle {
    public enum Type {
        SEDAN("Седан", 74f, 38f, 360f, 150f, 130f),
        COUPE("Маго-купе", 78f, 36f, 470f, 125f, 165f),
        VAN("Бронефургон", 90f, 44f, 300f, 230f, 110f),
        POLICE("Патруль Варти", 80f, 38f, 430f, 175f, 155f),
        HYPER("Гіпер-Аether", 82f, 37f, 540f, 160f, 190f);

        public final String label;
        public final float length;
        public final float width;
        public final float maxSpeed;
        public final float maxHp;
        public final float accel;

        Type(String label, float length, float width, float maxSpeed, float maxHp, float accel) {
            this.label = label;
            this.length = length;
            this.width = width;
            this.maxSpeed = maxSpeed;
            this.maxHp = maxHp;
            this.accel = accel;
        }
    }

    public final int id;
    public Type type;
    public String colorName;
    public int bodyColor;
    public int accentColor;
    public String plate;

    public float x, y;
    public float angle; // radians
    public float speed;
    public float vx, vy;
    public float hp;
    public float maxHp;

    // Driver / AI state
    public boolean playerDriven;
    public boolean hasAiDriver;
    public boolean driverSleeping;
    public float driverSleepTimer;
    public boolean isPolice;
    public boolean sirenOn;
    public float aiTurnTimer;
    public int patrolDir = 1; // 0=+x, 1=+y, 2=-x, 3=-y
    public boolean missionTarget;

    // Telekinesis state
    public boolean telekinesisActive;
    public float telekinesisTimer;
    public float zHeight;

    // Visual state
    public boolean wrecked;
    public float sirenPhase;
    public float hornRipple;

    public Vehicle(int id, Type type, String colorName, int bodyColor, int accentColor,
                   String plate, float x, float y, float angle, boolean hasAiDriver) {
        this.id = id;
        this.type = type;
        this.colorName = colorName;
        this.bodyColor = bodyColor;
        this.accentColor = accentColor;
        this.plate = plate;
        this.x = x;
        this.y = y;
        this.angle = angle;
        this.hp = type.maxHp;
        this.maxHp = type.maxHp;
        this.hasAiDriver = hasAiDriver;
        this.isPolice = (type == Type.POLICE);
    }

    public float getCollisionRadius() {
        return type.width * 0.62f;
    }

    public String getTraitSignature() {
        return colorName + " [" + plate + "]";
    }

    public void damage(float amount) {
        if (wrecked) return;
        hp -= amount;
        if (hp <= 0f) {
            hp = 0f;
            wrecked = true;
            hasAiDriver = false;
            driverSleeping = false;
            sirenOn = false;
            speed *= 0.2f;
        }
    }
}
