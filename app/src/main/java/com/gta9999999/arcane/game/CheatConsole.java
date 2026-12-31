package com.gta9999999.arcane.game;

import java.util.Locale;

/**
 * In-game cheat console processor.
 * Required commands:
 *  - "skip":       instantly completes current mission (advances story or opens Free Roam)
 *  - "all":        instantly unlocks ALL superpowers regardless of story progress
 *  - "money":      adds $1,000,000 to player balance
 *  - "guns":       unlocks ALL weapons with infinite ammo
 *  - "properties": unlocks ALL real estate properties on the map
 *  - "disarm":     instantly knocks weapons out of the hands of all nearby enemies
 *
 * Bonus commands: "skipall", "clear", "heal", "outfit", "car", "chaos", "help"
 */
public class CheatConsole {

    public interface Actions {
        String skipMission();
        String skipAllStory();
        String unlockAllPowers();
        String addMillionMoney();
        String unlockAllGuns();
        String unlockAllProperties();
        String disarmNearbyEnemies();
        String clearWanted();
        String healPlayer();
        String cycleOutfit();
        String spawnHyperCar();
        String triggerChaos();
    }

    public static class Result {
        public final boolean ok;
        public final String message;

        public Result(boolean ok, String message) {
            this.ok = ok;
            this.message = message;
        }
    }

    public static Result execute(String rawInput, Actions actions) {
        if (rawInput == null) {
            return new Result(false, "Введіть команду (skip, all, money, guns, properties, disarm, help)");
        }
        String cmd = rawInput.trim().toLowerCase(Locale.ROOT);
        if (cmd.isEmpty()) {
            return new Result(false, "Порожня команда. Спробуйте: money, guns, disarm, help");
        }

        switch (cmd) {
            case "skip":
                return new Result(true, actions.skipMission());
            case "skipall":
            case "skip all":
            case "freeroam":
                return new Result(true, actions.skipAllStory());
            case "all":
                return new Result(true, actions.unlockAllPowers());
            case "money":
                return new Result(true, actions.addMillionMoney());
            case "guns":
                return new Result(true, actions.unlockAllGuns());
            case "properties":
                return new Result(true, actions.unlockAllProperties());
            case "disarm":
                return new Result(true, actions.disarmNearbyEnemies());
            case "clear":
                return new Result(true, actions.clearWanted());
            case "heal":
                return new Result(true, actions.healPlayer());
            case "outfit":
                return new Result(true, actions.cycleOutfit());
            case "car":
            case "spawn":
                return new Result(true, actions.spawnHyperCar());
            case "chaos":
                return new Result(true, actions.triggerChaos());
            case "help":
                return new Result(true,
                        "Чити: money (+$1M), guns (уся зброя ∞), properties (усі будинки), " +
                                "disarm (роззброїти ворогів), skip (пройти місію), all (всі сили), " +
                                "skipall, clear, heal, outfit, car, chaos");
            default:
                return new Result(false, "Невідомий чит: «" + cmd + "». Введіть help");
        }
    }
}
