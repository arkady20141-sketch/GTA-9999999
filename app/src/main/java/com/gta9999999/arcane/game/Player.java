package com.gta9999999.arcane.game;

import java.util.EnumMap;
import java.util.EnumSet;

/**
 * The protagonist — an arcane outlaw with zero-mana superpowers and customizable disguise traits.
 */
public class Player {
    public float x, y;
    public float vx, vy;
    public float angle; // facing direction (radians)
    public float radius = 16f;

    public float hp = 100f;
    public float maxHp = 100f;

    // Vertical height for High Jump
    public float z;
    public float vz;
    public boolean airborne;

    // Appearance traits (memorized by witnesses & police!)
    public int outfitId = 0;

    // Driving state
    public Vehicle currentVehicle;

    // Power progression & cooldowns (zero mana cost!)
    private final EnumSet<PowerType> unlockedPowers = EnumSet.noneOf(PowerType.class);
    private final EnumMap<PowerType, Float> cooldowns = new EnumMap<>(PowerType.class);
    private final EnumMap<PowerType, Float> activeTimers = new EnumMap<>(PowerType.class);

    public float attackCooldown;
    public float attackAnimTimer;
    public float hitFlashTimer;
    public float speedTrailTimer;
    public float respawnInvulnTimer;

    public Player(float startX, float startY) {
        this.x = startX;
        this.y = startY;
        resetPowersToDefault();
    }

    public void resetPowersToDefault() {
        unlockedPowers.clear();
        cooldowns.clear();
        activeTimers.clear();
        for (PowerType p : PowerType.values()) {
            cooldowns.put(p, 0f);
            activeTimers.put(p, 0f);
            if (p.starter) {
                unlockedPowers.add(p);
            }
        }
    }

    public Outfit getOutfit() {
        return Outfit.byId(outfitId);
    }

    public void cycleOutfit() {
        outfitId = Outfit.next(outfitId).id;
    }

    public boolean isUnlocked(PowerType type) {
        return unlockedPowers.contains(type);
    }

    public void unlockPower(PowerType type) {
        unlockedPowers.add(type);
    }

    public void unlockAllPowers() {
        for (PowerType p : PowerType.values()) {
            unlockedPowers.add(p);
        }
    }

    public int getUnlockedCount() {
        return unlockedPowers.size();
    }

    public float getCooldownRemaining(PowerType type) {
        Float v = cooldowns.get(type);
        return v == null ? 0f : v;
    }

    public float getCooldownRatio(PowerType type) {
        if (type.cooldownSeconds <= 0f) return 0f;
        return Math.min(1f, Math.max(0f, getCooldownRemaining(type) / type.cooldownSeconds));
    }

    public float getActiveRemaining(PowerType type) {
        Float v = activeTimers.get(type);
        return v == null ? 0f : v;
    }

    public boolean isPowerActive(PowerType type) {
        return getActiveRemaining(type) > 0f;
    }

    public boolean isInvisible() {
        return isPowerActive(PowerType.INVISIBILITY);
    }

    public boolean isSuperSpeed() {
        return isPowerActive(PowerType.SUPERSPEED);
    }

    public boolean canCast(PowerType type) {
        // Zero mana/energy check — only unlock status and brief cooldown matter.
        return isUnlocked(type) && getCooldownRemaining(type) <= 0f;
    }

    public void markCast(PowerType type) {
        cooldowns.put(type, type.cooldownSeconds);
        if (type.durationSeconds > 0f) {
            activeTimers.put(type, type.durationSeconds);
        }
    }

    public void updateTimers(float dt) {
        for (PowerType p : PowerType.values()) {
            float cd = getCooldownRemaining(p);
            if (cd > 0f) cooldowns.put(p, Math.max(0f, cd - dt));

            float act = getActiveRemaining(p);
            if (act > 0f) activeTimers.put(p, Math.max(0f, act - dt));
        }

        if (attackCooldown > 0f) attackCooldown -= dt;
        if (attackAnimTimer > 0f) attackAnimTimer -= dt;
        if (hitFlashTimer > 0f) hitFlashTimer -= dt;
        if (speedTrailTimer > 0f) speedTrailTimer -= dt;
        if (respawnInvulnTimer > 0f) respawnInvulnTimer -= dt;

        if (airborne) {
            z += vz * dt;
            vz -= 980f * dt;
            if (z <= 0f) {
                z = 0f;
                vz = 0f;
                airborne = false;
            }
        }
    }

    public void applyDamage(float amount) {
        if (respawnInvulnTimer > 0f || airborne) return;
        hp = Math.max(0f, hp - amount);
        hitFlashTimer = 0.22f;
    }

    public void healFull() {
        hp = maxHp;
    }

    public boolean isAlive() {
        return hp > 0f;
    }
}
