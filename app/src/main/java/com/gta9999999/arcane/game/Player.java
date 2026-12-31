package com.gta9999999.arcane.game;

import java.util.EnumMap;
import java.util.EnumSet;

/**
 * The protagonist — arcane outlaw with zero-mana superpowers, full weapon arsenal,
 * zonal body injuries (disarm/limp/headshot protection), armor/helmet, money, and disguises.
 */
public class Player {
    public float x, y;
    public float vx, vy;
    public float angle;
    public float radius = 16f;

    public float hp = 100f;
    public float maxHp = 100f;
    public float armor = 0f;
    public float maxArmor = 100f;
    public boolean hasHelmet = false;
    public float helmetHp = 0f;

    // Economy
    public int money = 2500;

    // Vertical height for High Jump
    public float z;
    public float vz;
    public boolean airborne;

    // Disguise traits & unlocked wardrobe
    public int outfitId = 0;
    public final boolean[] unlockedOutfits = new boolean[Outfit.CATALOG.length];

    // Weapon Arsenal & Zoom/Aim
    private final EnumSet<WeaponType> ownedWeapons = EnumSet.noneOf(WeaponType.class);
    private final EnumMap<WeaponType, Integer> weaponAmmo = new EnumMap<>(WeaponType.class);
    public WeaponType equippedWeapon = WeaponType.PISTOL;
    public boolean infiniteAmmo = false;
    public boolean aiming = false;
    public HitZone aimZone = HitZone.TORSO;
    public float recoilKick = 0f;

    // Zonal injury timers
    public float limpTimer = 0f;
    public float disarmTimer = 0f;
    public HitZone lastHitZone = null;
    public float lastHitZoneTimer = 0f;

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

    public static final int ARMOR_PRICE = 750;
    public static final int HELMET_PRICE = 600;

    public Player(float startX, float startY) {
        this.x = startX;
        this.y = startY;
        resetAll();
    }

    public void resetAll() {
        hp = maxHp;
        armor = 25f;
        hasHelmet = false;
        helmetHp = 0f;
        money = 2500;
        outfitId = 0;
        for (int i = 0; i < unlockedOutfits.length; i++) unlockedOutfits[i] = (i == 0);
        infiniteAmmo = false;
        aiming = false;
        aimZone = HitZone.TORSO;
        recoilKick = 0f;
        limpTimer = 0f;
        disarmTimer = 0f;
        lastHitZone = null;
        lastHitZoneTimer = 0f;
        resetWeaponsToDefault();
        resetPowersToDefault();
    }

    public void resetWeaponsToDefault() {
        ownedWeapons.clear();
        weaponAmmo.clear();
        ownedWeapons.add(WeaponType.FISTS);
        ownedWeapons.add(WeaponType.PISTOL);
        for (WeaponType w : WeaponType.values()) {
            weaponAmmo.put(w, w == WeaponType.PISTOL ? 48 : 0);
        }
        equippedWeapon = WeaponType.PISTOL;
    }

    public void resetPowersToDefault() {
        unlockedPowers.clear();
        cooldowns.clear();
        activeTimers.clear();
        for (PowerType p : PowerType.values()) {
            cooldowns.put(p, 0f);
            activeTimers.put(p, 0f);
            if (p.starter) unlockedPowers.add(p);
        }
    }

    public boolean ownsWeapon(WeaponType w) {
        return ownedWeapons.contains(w);
    }

    public void grantWeapon(WeaponType w, int ammoToAdd) {
        ownedWeapons.add(w);
        if (!w.melee && ammoToAdd > 0) {
            weaponAmmo.put(w, getAmmo(w) + ammoToAdd);
        }
    }

    public void unlockAllWeaponsInfinite() {
        infiniteAmmo = true;
        for (WeaponType w : WeaponType.values()) {
            ownedWeapons.add(w);
            if (!w.melee) weaponAmmo.put(w, 999);
        }
        if (equippedWeapon == WeaponType.FISTS) {
            equippedWeapon = WeaponType.ASSAULT;
        }
    }

    public int getAmmo(WeaponType w) {
        Integer v = weaponAmmo.get(w);
        return v == null ? 0 : v;
    }

    public boolean canFireEquipped() {
        if (equippedWeapon.melee) return true;
        return infiniteAmmo || getAmmo(equippedWeapon) > 0;
    }

    public void consumeAmmo(WeaponType w) {
        if (w.melee || infiniteAmmo) return;
        int cur = getAmmo(w);
        weaponAmmo.put(w, Math.max(0, cur - 1));
    }

    public void cycleWeapon(int dir) {
        WeaponType[] vals = WeaponType.values();
        int curIdx = equippedWeapon.ordinal();
        for (int step = 1; step <= vals.length; step++) {
            int nextIdx = Math.floorMod(curIdx + dir * step, vals.length);
            if (ownedWeapons.contains(vals[nextIdx])) {
                equippedWeapon = vals[nextIdx];
                return;
            }
        }
    }

    public void cycleAimZone() {
        HitZone[] z = HitZone.values();
        aimZone = z[(aimZone.ordinal() + 1) % z.length];
    }

    public boolean isLimping() {
        return limpTimer > 0f;
    }

    public float getSpeedMultiplier() {
        float m = isSuperSpeed() ? 2.25f : 1.0f;
        if (aiming) m *= 0.62f;
        if (isLimping()) m *= 0.40f; // 60% slow on leg hit!
        return m;
    }

    public Outfit getOutfit() {
        return Outfit.byId(outfitId);
    }

    public void cycleOutfit() {
        outfitId = Outfit.next(outfitId).id;
        unlockedOutfits[outfitId] = true;
    }

    public boolean isUnlocked(PowerType type) {
        return unlockedPowers.contains(type);
    }

    public void unlockPower(PowerType type) {
        unlockedPowers.add(type);
    }

    public void unlockAllPowers() {
        for (PowerType p : PowerType.values()) unlockedPowers.add(p);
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
        return isUnlocked(type) && getCooldownRemaining(type) <= 0f;
    }

    public void markCast(PowerType type) {
        cooldowns.put(type, type.cooldownSeconds);
        if (type.durationSeconds > 0f) activeTimers.put(type, type.durationSeconds);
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
        if (recoilKick > 0f) recoilKick = Math.max(0f, recoilKick - dt * 0.45f);
        if (limpTimer > 0f) limpTimer = Math.max(0f, limpTimer - dt);
        if (disarmTimer > 0f) disarmTimer = Math.max(0f, disarmTimer - dt);
        if (lastHitZoneTimer > 0f) lastHitZoneTimer = Math.max(0f, lastHitZoneTimer - dt);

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
        applyZonalDamage(amount, HitZone.TORSO);
    }

    /**
     * Applies damage to a specific body zone on the player (armor & helmet aware!).
     * Returns true if the hit disarmed the player's current weapon.
     */
    public boolean applyZonalDamage(float amount, HitZone zone) {
        if (respawnInvulnTimer > 0f || airborne) return false;
        lastHitZone = zone;
        lastHitZoneTimer = 0.7f;
        hitFlashTimer = 0.22f;

        if (zone == HitZone.HEAD) {
            if (hasHelmet && helmetHp > 0f) {
                helmetHp -= amount * 0.9f;
                if (helmetHp <= 0f) {
                    helmetHp = 0f;
                    hasHelmet = false;
                }
                amount *= 0.22f;
            } else {
                amount *= 1.85f;
            }
        } else if (zone == HitZone.LEG) {
            limpTimer = 6.0f;
            amount *= 0.75f;
        } else if (zone == HitZone.ARM) {
            amount *= 0.7f;
            if (equippedWeapon != WeaponType.FISTS && disarmTimer <= 0f) {
                disarmTimer = 3.0f;
                reduceHpWithArmor(amount);
                return true;
            }
        }

        reduceHpWithArmor(amount);
        return false;
    }

    private void reduceHpWithArmor(float amount) {
        if (armor > 0f) {
            float absorbed = Math.min(armor, amount * 0.65f);
            armor -= absorbed;
            amount -= absorbed;
        }
        hp = Math.max(0f, hp - amount);
    }

    public void healFull() {
        hp = maxHp;
        limpTimer = 0f;
    }

    public boolean isAlive() {
        return hp > 0f;
    }
}
