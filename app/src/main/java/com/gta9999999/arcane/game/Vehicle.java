package com.gta9999999.arcane.game;

/**
 * Driveable vehicle with GTA: San Andreas feel: animated driver door, spinning/steering wheels,
 * brake lights, color/plate traits, telekinesis lift/throw, and stock market company ticker.
 */
public class Vehicle {
    public enum Type {
        SEDAN("GREENWOOD", 76f, 38f, 370f, 155f, 140f),
        COUPE("INFERNUS", 80f, 38f, 485f, 130f, 175f),
        VAN("ENFORCER", 94f, 46f, 310f, 240f, 118f),
        POLICE("LSPD CRUISER", 82f, 40f, 440f, 180f, 160f),
        HYPER("CHEETAH GT", 84f, 39f, 560f, 165f, 200f);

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
    public String companyTicker;

    public float x, y;
    public float angle;
    public float speed;
    public float vx, vy;
    public float hp;
    public float maxHp;

    public boolean playerDriven;
    public boolean hasAiDriver;
    public boolean driverSleeping;
    public float driverSleepTimer;
    public boolean isPolice;
    public boolean sirenOn;
    public float aiTurnTimer;
    public int patrolDir = 1;
    public boolean missionTarget;

    // San Andreas animation & feel states
    public float doorOpenAngle = 0f;     // 0 (closed) .. 1.18 rad (~68 deg)
    public float targetDoorAngle = 0f;
    public float wheelSpinDeg = 0f;
    public float steerAngle = 0f;        // radians (-0.45..0.45)
    public boolean braking = false;
    public float exhaustTimer = 0f;

    public boolean telekinesisActive;
    public float telekinesisTimer;
    public float zHeight;

    public boolean wrecked;
    public boolean wreckageReported;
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

    /**
     * Computes world (x, y) right outside the left (driver's) door for hijack approach & exit.
     */
    public void getDriverDoorWorldPos(float extraOffset, float[] outXY) {
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float sideDist = type.width * 0.5f + extraOffset;
        // Left side relative to car forward vector (cos, sin) is (sin, -cos) in screen-Y-down coords
        outXY[0] = x + sin * sideDist + cos * (type.length * 0.06f);
        outXY[1] = y - cos * sideDist + sin * (type.length * 0.06f);
    }

    public void updateAnimation(float dt) {
        float diff = targetDoorAngle - doorOpenAngle;
        doorOpenAngle += diff * Math.min(1f, dt * 11f);
        if (Math.abs(targetDoorAngle - doorOpenAngle) < 0.01f) {
            doorOpenAngle = targetDoorAngle;
        }
        wheelSpinDeg = (wheelSpinDeg + speed * dt * 2.8f) % 360f;
        if (exhaustTimer > 0f) exhaustTimer -= dt;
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
            targetDoorAngle = 0.55f; // Wrecked car door hangs slightly ajar
        }
    }
}
