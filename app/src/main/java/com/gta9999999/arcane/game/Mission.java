package com.gta9999999.arcane.game;

/**
 * Definition of a single storyline mission with structured objectives, dialogs, and power reward.
 */
public class Mission {
    public enum ObjectiveType {
        REACH_POINT,
        ELIMINATE_TARGETS,
        STEALTH_HIJACK,
        HIJACK_VEHICLE,
        ESCAPE_POLICE
    }

    public static class Stage {
        public final ObjectiveType type;
        public final String description;
        public final float targetX;
        public final float targetY;
        public final int requiredCount;
        public final String vehiclePlateHint; // optional target vehicle plate

        public Stage(ObjectiveType type, String description, float targetX, float targetY,
                     int requiredCount, String vehiclePlateHint) {
            this.type = type;
            this.description = description;
            this.targetX = targetX;
            this.targetY = targetY;
            this.requiredCount = requiredCount;
            this.vehiclePlateHint = vehiclePlateHint;
        }
    }

    public final int index;
    public final String title;
    public final String speaker;
    public final String introDialog;
    public final String completeDialog;
    public final PowerType unlockReward;
    public final Stage[] stages;

    public Mission(int index, String title, String speaker, String introDialog,
                   String completeDialog, PowerType unlockReward, Stage[] stages) {
        this.index = index;
        this.title = title;
        this.speaker = speaker;
        this.introDialog = introDialog;
        this.completeDialog = completeDialog;
        this.unlockReward = unlockReward;
        this.stages = stages;
    }
}
