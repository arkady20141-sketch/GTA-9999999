package com.gta9999999.arcane.game;

/**
 * Non-player character: civilians, police guards, mission targets, boss, informants, and cashiers.
 * Supports zonal body hitboxes (Headshot/Helmet, Arm disarm weapon drop, Leg kneel/limp, Torso knockback).
 */
public class Npc {
    public enum Role {
        CIVILIAN,
        POLICE,
        TARGET,
        BOSS,
        INFORMANT,
        CASHIER
    }

    public enum State {
        WANDER,
        FLEE,
        ALERT_CALL,
        SLEEPING,
        MIND_CONTROLLED,
        CHASE_PLAYER,
        SEARCHING,
        DOWNED
    }

    public final int id;
    public Role role;
    public State state = State.WANDER;

    public float x, y;
    public float vx, vy;
    public float angle;
    public float radius = 15f;
    public float hp;
    public float maxHp;
    public float speed;

    public int outfitColor;
    public int hairColor;
    public String name;

    // Weapon & Helmet & Zonal injuries
    public WeaponType equippedWeapon = WeaponType.FISTS;
    public boolean disarmed = false;
    public boolean hasHelmet = false;
    public float helmetHp = 0f;
    public boolean limping = false;
    public float limpTimer = 0f;
    public float kneelTimer = 0f;
    public float hitFlashTimer = 0f;
    public HitZone lastHitZone = null;
    public float lastHitZoneTimer = 0f;
    public String lastZoneLabel = null;

    public float stateTimer;
    public float wanderTimer;
    public float attackCooldown;
    public float alertProgress;
    public float sleepTimer;
    public float mindControlTimer;
    public float downedTimer;
    public boolean missionMarker;
    public boolean alive = true;

    public float searchX, searchY;

    public Npc(int id, Role role, float x, float y, int outfitColor, int hairColor, String name) {
        this.id = id;
        this.role = role;
        this.x = x;
        this.y = y;
        this.outfitColor = outfitColor;
        this.hairColor = hairColor;
        this.name = name;

        switch (role) {
            case POLICE:
                this.maxHp = 85f;
                this.speed = 135f;
                this.equippedWeapon = WeaponType.PISTOL;
                this.hasHelmet = true;
                this.helmetHp = 45f;
                break;
            case TARGET:
                this.maxHp = 110f;
                this.speed = 128f;
                this.equippedWeapon = WeaponType.ASSAULT;
                this.hasHelmet = false;
                break;
            case BOSS:
                this.maxHp = 300f;
                this.speed = 142f;
                this.radius = 20f;
                this.equippedWeapon = WeaponType.LAUNCHER;
                this.hasHelmet = true;
                this.helmetHp = 110f;
                break;
            case INFORMANT:
            case CASHIER:
                this.maxHp = 90f;
                this.speed = 0f;
                break;
            default:
                this.maxHp = 48f;
                this.speed = 82f;
                break;
        }
        this.hp = this.maxHp;
    }

    public boolean isIncapacitated() {
        return !alive || state == State.SLEEPING || state == State.DOWNED;
    }

    public float getSpeedMultiplier() {
        if (kneelTimer > 0f) return 0f;
        if (limping || limpTimer > 0f) return 0.35f; // 65% speed reduction when shot in leg!
        return 1.0f;
    }

    public void updateInjuryTimers(float dt) {
        if (kneelTimer > 0f) kneelTimer = Math.max(0f, kneelTimer - dt);
        if (limpTimer > 0f) {
            limpTimer = Math.max(0f, limpTimer - dt);
            if (limpTimer == 0f) limping = false;
        }
        if (hitFlashTimer > 0f) hitFlashTimer = Math.max(0f, hitFlashTimer - dt);
        if (lastHitZoneTimer > 0f) lastHitZoneTimer = Math.max(0f, lastHitZoneTimer - dt);
    }

    public void applyDamage(float amount) {
        applyZonalDamage(amount, HitZone.TORSO);
    }

    /**
     * Applies damage to a specific body zone on this NPC.
     * Returns the WeaponType dropped if an ARM hit disarmed them, otherwise null.
     */
    public WeaponType applyZonalDamage(float amount, HitZone zone) {
        if (!alive || role == Role.INFORMANT) return null;

        if (state == State.SLEEPING) {
            state = (role == Role.CIVILIAN) ? State.FLEE : State.CHASE_PLAYER;
            sleepTimer = 0f;
        }

        lastHitZone = zone;
        lastHitZoneTimer = 1.0f;
        hitFlashTimer = 0.18f;
        WeaponType dropped = null;

        switch (zone) {
            case HEAD:
                if (hasHelmet && helmetHp > 0f) {
                    helmetHp -= amount;
                    if (helmetHp <= 0f) {
                        hasHelmet = false;
                        helmetHp = 0f;
                        lastZoneLabel = "ШОЛОМ РОЗБИТО!";
                    } else {
                        lastZoneLabel = "ШОЛОМ!";
                    }
                    amount *= 0.45f;
                } else {
                    // Instant lethal headshot without helmet!
                    amount = Math.max(amount * 3.5f, hp);
                    lastZoneLabel = "ГОЛОВА! КРИТ";
                }
                break;

            case ARM:
                if (equippedWeapon != WeaponType.FISTS && !disarmed) {
                    dropped = equippedWeapon;
                    equippedWeapon = WeaponType.FISTS;
                    disarmed = true;
                    lastZoneLabel = "РУКА! ЗБРОЮ ВИБИТО";
                    if (role == Role.CIVILIAN) {
                        state = State.FLEE;
                        stateTimer = 8f;
                    }
                } else {
                    lastZoneLabel = "РУКА!";
                }
                amount *= 0.72f;
                break;

            case LEG:
                limping = true;
                limpTimer = 12f;
                kneelTimer = 1.6f; // Drops to one knee on leg hit!
                lastZoneLabel = "НОГА! -65% ШВИД.";
                amount *= 0.68f;
                break;

            case TORSO:
            default:
                lastZoneLabel = "ТУЛУБ -" + (int) amount;
                break;
        }

        hp -= amount;
        if (hp <= 0f) {
            hp = 0f;
            alive = false;
            state = State.DOWNED;
            downedTimer = 18f;
        }
        return dropped;
    }

    /** Forces instant disarm (used by cheat "disarm"). */
    public WeaponType forceDisarm() {
        if (!alive || disarmed || equippedWeapon == WeaponType.FISTS) return null;
        WeaponType dropped = equippedWeapon;
        equippedWeapon = WeaponType.FISTS;
        disarmed = true;
        lastHitZone = HitZone.ARM;
        lastHitZoneTimer = 1.2f;
        lastZoneLabel = "РОЗЗБРОЄНО!";
        return dropped;
    }
}
