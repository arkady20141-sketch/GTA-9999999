package com.gta9999999.arcane.game;

/**
 * Non-player character: civilians, police guards, mission targets, boss, and informants.
 */
public class Npc {
    public enum Role {
        CIVILIAN,
        POLICE,
        TARGET,
        BOSS,
        INFORMANT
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

    public float stateTimer;
    public float wanderTimer;
    public float attackCooldown;
    public float alertProgress; // 0..1 witness calling police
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
                break;
            case TARGET:
                this.maxHp = 110f;
                this.speed = 125f;
                break;
            case BOSS:
                this.maxHp = 280f;
                this.speed = 140f;
                this.radius = 20f;
                break;
            case INFORMANT:
                this.maxHp = 100f;
                this.speed = 0f;
                break;
            default:
                this.maxHp = 45f;
                this.speed = 82f;
                break;
        }
        this.hp = this.maxHp;
    }

    public boolean isIncapacitated() {
        return !alive || state == State.SLEEPING || state == State.DOWNED;
    }

    public void applyDamage(float amount) {
        if (!alive || role == Role.INFORMANT) return;
        hp -= amount;
        if (state == State.SLEEPING) {
            state = (role == Role.CIVILIAN) ? State.FLEE : State.CHASE_PLAYER;
            sleepTimer = 0f;
        }
        if (hp <= 0f) {
            hp = 0f;
            alive = false;
            state = State.DOWNED;
            downedTimer = 18f;
        }
    }
}
