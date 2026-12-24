package com.gta9999999.arcane.game;

import java.util.Locale;

/**
 * In-game cheat console processor.
 * Required commands:
 *  - "skip": instantly completes the current mission (advances story or opens Free Roam)
 *  - "all":  instantly unlocks ALL superpowers regardless of story progress
 *
 * Bonus commands:
 *  - "skipall": skips entire storyline into Free Roam
 *  - "clear":   clears wanted stars & police trait memory
 *  - "heal":    full HP restore
 *  - "outfit":  instant disguise change (fools police traits)
 *  - "car":     spawns an Arcane Hyper-Coupe next to the player
 *  - "chaos":   instant 4-star wanted pursuit
 *  - "help":    lists available commands
 */
public class CheatConsole {

    public interface Actions {
        String skipMission();
        String skipAllStory();
        String unlockAllPowers();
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
            return new Result(false, "Введіть команду (наприклад: skip, all, help)");
        }
        String cmd = rawInput.trim().toLowerCase(Locale.ROOT);
        if (cmd.isEmpty()) {
            return new Result(false, "Порожня команда. Спробуйте: skip, all, help");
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
                        "Команди: skip (пройти місію), all (всі сили), skipall (вільний режим), " +
                                "clear (зняти розшук), heal (HP), outfit (змінити образ), " +
                                "car (гіперкар), chaos (4★ погоня)");
            default:
                return new Result(false, "Невідомий чит: «" + cmd + "». Введіть help");
        }
    }
}
