package com.gta9999999.arcane.game;

/**
 * Advanced trait-based police memory & wanted system.
 * When witnesses or police see the player commit a crime, they memorize:
 *  - outfit & appearance traits (cloak + hair/mask)
 *  - vehicle color & license plate (if seen driving or hijacking)
 *  - last known position
 *
 * The player can escape by:
 *  1) Turning invisible (breaks recognition immediately)
 *  2) Changing outfit at a Tailor Shop (or cheat "outfit")
 *  3) Ditching the wanted vehicle for a clean one
 */
public class WantedSystem {
    public int stars; // 0..5
    public float heat; // 0..100+ decay meter per star tier
    public float searchTimer; // counts down when not actively spotted
    public float lastSeenX, lastSeenY;
    public boolean hasLastSeen;

    // Memorized suspect description (null / -1 means unknown)
    public int knownOutfitId = -1;
    public String knownOutfitName;
    public String knownAppearance;
    public String knownVehiclePlate;
    public String knownVehicleColor;

    // Live visibility status for HUD
    public boolean activelyRecognized;
    public boolean disguisedFromPolice;

    public static final float MAX_SEARCH_TIME = 18f;
    public static final float DISGUISED_DECAY_MULTIPLIER = 3.0f;
    public static final float INVISIBLE_DECAY_MULTIPLIER = 2.6f;

    public void reset() {
        stars = 0;
        heat = 0f;
        searchTimer = 0f;
        hasLastSeen = false;
        knownOutfitId = -1;
        knownOutfitName = null;
        knownAppearance = null;
        knownVehiclePlate = null;
        knownVehicleColor = null;
        activelyRecognized = false;
        disguisedFromPolice = false;
    }

    /**
     * Records a witnessed crime and updates the police profile with the hero's current traits.
     */
    public void reportCrime(Player player, Vehicle involvedVehicle, float crimeX, float crimeY, int minStars, String reason) {
        if (player.isInvisible()) {
            // Invisible crimes leave no visual description!
            lastSeenX = crimeX;
            lastSeenY = crimeY;
            hasLastSeen = true;
            return;
        }

        Outfit o = player.getOutfit();
        knownOutfitId = o.id;
        knownOutfitName = o.name;
        knownAppearance = o.appearanceTrait;

        Vehicle v = involvedVehicle != null ? involvedVehicle : player.currentVehicle;
        if (v != null) {
            knownVehiclePlate = v.plate;
            knownVehicleColor = v.colorName;
        }

        lastSeenX = crimeX;
        lastSeenY = crimeY;
        hasLastSeen = true;
        searchTimer = MAX_SEARCH_TIME;
        activelyRecognized = true;
        disguisedFromPolice = false;

        int nextStars = Math.max(stars, minStars);
        if (stars >= minStars && heat >= 35f && stars < 5) {
            nextStars = stars + 1;
            heat = 0f;
        } else {
            heat = Math.min(100f, heat + 25f);
        }
        stars = Math.min(5, nextStars);
    }

    /**
     * Determines whether a police officer looking directly at the player recognizes them
     * based on the memorized suspect traits.
     */
    public boolean matchesTraits(Player player) {
        if (stars <= 0) return false;
        if (player.isInvisible()) return false;

        boolean outfitMatches = (knownOutfitId != -1 && player.outfitId == knownOutfitId);
        boolean vehicleMatches = false;
        if (player.currentVehicle != null && knownVehiclePlate != null) {
            vehicleMatches = player.currentVehicle.plate.equals(knownVehiclePlate);
        }

        // If on foot, police check outfit & appearance.
        if (player.currentVehicle == null) {
            return outfitMatches;
        }
        // If driving, police check the wanted car plate OR if the driver's outfit matches
        // and the police haven't been fooled by a brand new car + disguise.
        if (vehicleMatches) {
            return true;
        }
        // Switched to a clean car! If also wearing a new outfit, completely disguised!
        return outfitMatches && (knownVehiclePlate == null);
    }

    /**
     * Updates wanted timers every frame. Returns true if the player just escaped the police!
     */
    public boolean update(float dt, Player player, boolean anyPoliceCanSee) {
        if (stars <= 0) {
            activelyRecognized = false;
            disguisedFromPolice = false;
            return false;
        }

        boolean matches = matchesTraits(player);
        disguisedFromPolice = !matches;

        if (anyPoliceCanSee && matches) {
            activelyRecognized = true;
            lastSeenX = player.x;
            lastSeenY = player.y;
            hasLastSeen = true;
            searchTimer = MAX_SEARCH_TIME;
            return false;
        }

        activelyRecognized = false;
        float rate = 1.0f;
        if (player.isInvisible()) {
            rate = INVISIBLE_DECAY_MULTIPLIER;
        } else if (disguisedFromPolice) {
            rate = DISGUISED_DECAY_MULTIPLIER;
        }

        searchTimer -= dt * rate;
        if (searchTimer <= 0f) {
            stars--;
            if (stars <= 0) {
                reset();
                return true; // Fully escaped!
            } else {
                searchTimer = MAX_SEARCH_TIME * 0.65f;
            }
        }
        return false;
    }

    public void setStarsForced(Player player, int targetStars) {
        int clamped = Math.max(0, Math.min(5, targetStars));
        if (clamped == 0) {
            reset();
            return;
        }
        Outfit o = player.getOutfit();
        knownOutfitId = o.id;
        knownOutfitName = o.name;
        knownAppearance = o.appearanceTrait;
        if (player.currentVehicle != null) {
            knownVehiclePlate = player.currentVehicle.plate;
            knownVehicleColor = player.currentVehicle.colorName;
        }
        stars = clamped;
        searchTimer = MAX_SEARCH_TIME;
        lastSeenX = player.x;
        lastSeenY = player.y;
        hasLastSeen = true;
        activelyRecognized = true;
    }

    /**
     * Called when the player changes clothes at a Clothing Shop.
     * If not directly spotted by police, clears memorized suspect clothing/appearance traits
     * so patrolling officers lose track of the hero.
     */
    public boolean clearOutfitTraitsIfUnseen(Player player, boolean anyPoliceCanSee) {
        if (stars <= 0) return false;
        if (anyPoliceCanSee && !player.isInvisible()) {
            // Seen changing clothes! Police record the new outfit.
            Outfit o = player.getOutfit();
            knownOutfitId = o.id;
            knownOutfitName = o.name;
            knownAppearance = o.appearanceTrait;
            return false;
        }
        knownOutfitId = -1;
        knownOutfitName = null;
        knownAppearance = null;
        disguisedFromPolice = true;
        activelyRecognized = false;
        searchTimer = Math.min(searchTimer, 6.5f);
        return true;
    }

    public String getTraitSummary() {
        if (stars <= 0) return "Чисто — не в розшуку";
        StringBuilder sb = new StringBuilder();
        if (knownOutfitName != null) {
            sb.append(knownOutfitName).append(" (").append(knownAppearance).append(")");
        } else {
            sb.append("Невідомий");
        }
        if (knownVehiclePlate != null) {
            sb.append(" • Авто: ").append(knownVehicleColor).append(" [").append(knownVehiclePlate).append("]");
        }
        return sb.toString();
    }
}
