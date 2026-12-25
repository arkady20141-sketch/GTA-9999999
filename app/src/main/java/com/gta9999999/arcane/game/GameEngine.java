package com.gta9999999.arcane.game;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Core headless simulation engine for Arcane Vice (open-world fantasy GTA).
 * Handles physics, AI, police trait memory, 2-option car hijacking, 8 zero-mana superpowers,
 * story missions, cheat commands, particle pool, and smooth camera tracking.
 */
public class GameEngine implements CheatConsole.Actions {
    public final WorldMap world = new WorldMap();
    public final Player player = new Player(1800f, 1980f);
    public final WantedSystem wanted = new WantedSystem();
    public final MissionManager missions = new MissionManager();

    public final List<Npc> npcs = new ArrayList<>();
    public final List<Vehicle> vehicles = new ArrayList<>();
    public final List<Projectile> projectiles = new ArrayList<>();
    public final Particle[] particles = new Particle[200];
    private int particleCursor = 0;

    public GameState state = GameState.TITLE;
    public String dialogSpeaker = "";
    public String dialogText = "";
    private Runnable dialogCallback;

    // Camera state (used by 3D OpenGL ES chase camera & HUD minimap/controls)
    public float camX = 1800f;
    public float camY = 1800f;
    public float camYaw = -1.57f; // radians in world atan2(dy, dx); default North (-Y)
    public int cameraMode = 0; // 0 = 3D ЧЕЙЗ, 1 = БЛИЗЬКО, 2 = ОГЛЯД
    public float shakeTimer = 0f;
    public float shakeMagnitude = 0f;
    public float titlePanTime = 0f;

    public void cycleCameraMode() {
        cameraMode = (cameraMode + 1) % 3;
        String label = cameraMode == 0 ? "3D ЧЕЙЗ" : (cameraMode == 1 ? "БЛИЗЬКО" : "ОГЛЯД");
        showToast("Камера: " + label, 0xFF67E8F9);
    }

    public String getCameraModeLabel() {
        return cameraMode == 0 ? "3D" : (cameraMode == 1 ? "БЛИЗ" : "ОГЛ");
    }

    public void orbitCamera(float deltaYaw) {
        camYaw = wrapAngle(camYaw + deltaYaw);
    }

    // Feedback toast banner
    public String toastMessage = "";
    public float toastTimer = 0f;
    public int toastColor = 0xFFFFD166;

    // Noise ripple visual (when loud crime/hijack happens)
    public float noiseX, noiseY, noiseRadius, noiseMaxRadius, noiseAlpha;

    // Player runtime stats
    public int defeatedCount = 0;
    public int hijacksCount = 0;
    public int stealthHijacksCount = 0;

    // Input vector from ControlsOverlay
    public float inputX = 0f;
    public float inputY = 0f;

    // Live contextual targets
    public Vehicle nearbyVehicle = null;
    public WorldMap.TailorShop nearbyTailor = null;
    public float worldTime = 0f;

    private int nextEntityId = 1;
    private float policeSpawnTimer = 0f;
    private final Random rng = new Random(42);
    private final float[] tmpPos = new float[2];
    private final ConcurrentLinkedQueue<Runnable> pendingUiActions = new ConcurrentLinkedQueue<>();

    // Callback to tell MainActivity to open/update cheat console if needed
    public interface UiCallback {
        void onStateChanged(GameState state);
    }

    public UiCallback uiCallback;

    // Palette for civilian & vehicle generation
    private static final int[] CIV_OUTFITS = {
            0xFF3B82F6, 0xFF10B981, 0xFFF59E0B, 0xFFEC4899, 0xFF6366F1, 0xFF14B8A6, 0xFFEA580C
    };
    private static final int[] CIV_HAIR = {
            0xFF1F2937, 0xFF78350F, 0xFFD97706, 0xFF9CA3AF, 0xFF451A03, 0xFFFDE68A
    };
    private static final String[] CAR_COLOR_NAMES = {
            "Рубіновий", "Сапфіровий", "Смарагдовий", "Бурштиновий", "Сріблястий", "Фіолетовий"
    };
    private static final int[] CAR_BODY_COLORS = {
            0xFFDC2626, 0xFF2563EB, 0xFF059669, 0xFFD97706, 0xFF94A3B8, 0xFF7C3AED
    };
    private static final String[] PLATE_PREFIXES = {"ARC", "MGC", "RUN", "AET", "STR", "LUX"};

    public GameEngine() {
        for (int i = 0; i < particles.length; i++) {
            particles[i] = new Particle();
        }
        resetWorld(true);
    }

    public void enqueueAction(Runnable r) {
        pendingUiActions.add(r);
    }

    public void resetWorld(boolean keepTitle) {
        npcs.clear();
        vehicles.clear();
        projectiles.clear();
        for (Particle p : particles) p.active = false;

        player.x = 1800f;
        player.y = 1980f;
        player.vx = 0f;
        player.vy = 0f;
        player.angle = -1.57f;
        player.hp = player.maxHp;
        player.currentVehicle = null;
        player.airborne = false;
        player.z = 0f;
        player.vz = 0f;
        player.outfitId = 0;
        player.resetPowersToDefault();

        wanted.reset();
        missions.reset();

        defeatedCount = 0;
        hijacksCount = 0;
        stealthHijacksCount = 0;
        noiseAlpha = 0f;
        shakeTimer = 0f;

        camX = player.x;
        camY = player.y;

        spawnInitialPopulation();
        ensureMissionEntities();

        state = keepTitle ? GameState.TITLE : GameState.PLAYING;
        if (uiCallback != null) uiCallback.onStateChanged(state);

        if (!keepTitle) {
            showCurrentMissionIntro();
        }
    }

    public void startGame() {
        if (state == GameState.TITLE) {
            resetWorld(false);
        }
    }

    public void togglePause() {
        if (state == GameState.PLAYING) {
            state = GameState.PAUSED;
        } else if (state == GameState.PAUSED) {
            state = GameState.PLAYING;
        }
        if (uiCallback != null) uiCallback.onStateChanged(state);
    }

    public void advanceDialog() {
        if (state != GameState.DIALOG) return;
        state = GameState.PLAYING;
        Runnable cb = dialogCallback;
        dialogCallback = null;
        if (cb != null) cb.run();
        if (uiCallback != null) uiCallback.onStateChanged(state);
    }

    private void showDialog(String speaker, String text, Runnable onClose) {
        this.dialogSpeaker = speaker;
        this.dialogText = text;
        this.dialogCallback = onClose;
        this.state = GameState.DIALOG;
        if (uiCallback != null) uiCallback.onStateChanged(state);
    }

    private void showCurrentMissionIntro() {
        Mission m = missions.getCurrentMission();
        if (m != null) {
            showDialog(m.speaker, m.introDialog, null);
        }
    }

    public void showToast(String msg, int color) {
        this.toastMessage = msg;
        this.toastColor = color;
        this.toastTimer = 3.2f;
    }

    private void spawnInitialPopulation() {
        // Civilians roaming along roads/plazas
        for (int i = 0; i < 28; i++) {
            float rx = WorldMap.ROAD_CENTERS[rng.nextInt(WorldMap.ROAD_CENTERS.length)];
            float ry = 420f + rng.nextFloat() * 2760f;
            if (rng.nextBoolean()) {
                float t = rx;
                rx = ry;
                ry = t;
            }
            rx += (rng.nextBoolean() ? 1 : -1) * (WorldMap.ROAD_WIDTH * 0.5f + 16f);
            tmpPos[0] = rx;
            tmpPos[1] = ry;
            world.resolveCircleCollision(tmpPos, 18f);
            int oc = CIV_OUTFITS[i % CIV_OUTFITS.length];
            int hc = CIV_HAIR[i % CIV_HAIR.length];
            npcs.add(new Npc(nextEntityId++, Npc.Role.CIVILIAN, tmpPos[0], tmpPos[1], oc, hc, "Житель"));
        }

        // Initial parked & cruising cars near roads
        for (int i = 0; i < 12; i++) {
            boolean horizontal = (i % 2 == 0);
            float rc = WorldMap.ROAD_CENTERS[i % WorldMap.ROAD_CENTERS.length];
            float along = 520f + ((i * 397f) % 2560f);
            float x = horizontal ? along : rc + (i % 4 == 1 ? 38f : -38f);
            float y = horizontal ? rc + (i % 4 == 0 ? 38f : -38f) : along;
            float angle = horizontal ? (i % 4 == 0 ? 0f : (float) Math.PI) : (i % 4 == 1 ? (float) (Math.PI * 0.5) : (float) (-Math.PI * 0.5));

            Vehicle.Type type;
            if (i % 5 == 0) type = Vehicle.Type.COUPE;
            else if (i % 7 == 0) type = Vehicle.Type.VAN;
            else type = Vehicle.Type.SEDAN;

            int ci = i % CAR_BODY_COLORS.length;
            String plate = PLATE_PREFIXES[i % PLATE_PREFIXES.length] + "-" + (110 + i * 73);
            boolean aiDriver = (i % 3 != 0); // 1/3 parked, 2/3 cruising traffic
            Vehicle v = new Vehicle(nextEntityId++, type, CAR_COLOR_NAMES[ci],
                    CAR_BODY_COLORS[ci], 0xFFE2E8F0, plate, x, y, angle, aiDriver);
            v.patrolDir = horizontal ? (i % 4 == 0 ? 0 : 2) : (i % 4 == 1 ? 1 : 3);
            vehicles.add(v);
        }

        // Handy starter coupe parked right next to the hero!
        vehicles.add(new Vehicle(nextEntityId++, Vehicle.Type.COUPE, "Бурштиновий",
                0xFFD97706, 0xFFFEF08A, "ARC-007", 1730f, 1980f, -1.57f, false));

        // 2 roaming patrol police cars
        spawnPoliceCar(1080f, 1800f, 0f);
        spawnPoliceCar(2520f, 1080f, 1.57f);
    }

    private Vehicle spawnPoliceCar(float x, float y, float angle) {
        String plate = "VRT-" + (100 + rng.nextInt(899));
        Vehicle cop = new Vehicle(nextEntityId++, Vehicle.Type.POLICE, "Патрульний",
                0xFF0F172A, 0xFF38BDF8, plate, x, y, angle, true);
        cop.isPolice = true;
        vehicles.add(cop);
        return cop;
    }

    private void ensureMissionEntities() {
        if (!missions.needsSpawn()) return;
        Mission m = missions.getCurrentMission();
        if (m == null) return;
        missions.markSpawned();

        // Clear old mission markers
        for (Npc n : npcs) n.missionMarker = false;
        for (Vehicle v : vehicles) v.missionTarget = false;

        switch (m.index) {
            case 0: // Mission 1: Informant Lira + 2 corrupt guards
                Npc lira = new Npc(nextEntityId++, Npc.Role.INFORMANT, 1960f, 1800f, 0xFFA855F7, 0xFFFDE68A, "Ліра");
                lira.missionMarker = true;
                npcs.add(lira);

                Npc g1 = new Npc(nextEntityId++, Npc.Role.TARGET, 2140f, 1760f, 0xFFB91C1C, 0xFF1F2937, "Корумп. вартовий");
                g1.missionMarker = true;
                npcs.add(g1);

                Npc g2 = new Npc(nextEntityId++, Npc.Role.TARGET, 2200f, 1845f, 0xFFB91C1C, 0xFF1F2937, "Корумп. вартовий");
                g2.missionMarker = true;
                npcs.add(g2);
                break;

            case 1: // Mission 2: Target emerald coupe VIP-777 (silent hijack)
                Vehicle vip = new Vehicle(nextEntityId++, Vehicle.Type.COUPE, "Смарагдовий",
                        0xFF059669, 0xFF6EE7B7, "VIP-777", 1440f, 1800f, 0f, true);
                vip.missionTarget = true;
                vip.speed = 0f;
                vip.hasAiDriver = true; // occupied so player can sleep driver silently!
                vip.patrolDir = 0;
                vehicles.add(vip);
                break;

            case 2: // Mission 3: Armored Van LAW-901
                Vehicle van = new Vehicle(nextEntityId++, Vehicle.Type.VAN, "Сріблястий",
                        0xFF64748B, 0xFF38BDF8, "LAW-901", 2520f, 1800f, 3.14f, true);
                van.missionTarget = true;
                vehicles.add(van);
                break;

            case 3: // Mission 4: 3 Syndicate enforcers at Crystal Tower
                for (int i = 0; i < 3; i++) {
                    Npc t = new Npc(nextEntityId++, Npc.Role.TARGET,
                            1040f + i * 52f, 1080f + (i == 1 ? -46f : 36f),
                            0xFF7E22CE, 0xFFE2E8F0, "Синдикат");
                    t.missionMarker = true;
                    npcs.add(t);
                }
                break;

            case 4: // Mission 5: Hyper-Coupe AET-999
                Vehicle hyper = new Vehicle(nextEntityId++, Vehicle.Type.HYPER, "Фіолетовий",
                        0xFF9333EA, 0xFFFDE047, "AET-999", 2520f, 2520f, -1.57f, true);
                hyper.missionTarget = true;
                vehicles.add(hyper);
                break;

            case 5: // Mission 6: Inquisitor Boss + 3 guards
                Npc boss = new Npc(nextEntityId++, Npc.Role.BOSS, 1800f, 1800f, 0xFF7F1D1D, 0xFFFFD166, "Інквізитор");
                boss.missionMarker = true;
                npcs.add(boss);

                for (int i = 0; i < 3; i++) {
                    double a = i * (Math.PI * 2 / 3);
                    Npc g = new Npc(nextEntityId++, Npc.Role.TARGET,
                            1800f + (float) Math.cos(a) * 90f,
                            1800f + (float) Math.sin(a) * 90f,
                            0xFF991B1B, 0xFFF8FAFC, "Елітний вартовий");
                    g.missionMarker = true;
                    npcs.add(g);
                }
                break;
        }
    }

    public void update(float rawDt) {
        // Drain any UI-thread cheat/dialog actions safely
        Runnable act;
        while ((act = pendingUiActions.poll()) != null) {
            act.run();
        }

        float dt = Math.min(rawDt, 0.05f);
        worldTime += dt;

        if (toastTimer > 0f) toastTimer -= dt;
        if (shakeTimer > 0f) shakeTimer -= dt;
        if (noiseAlpha > 0f) {
            noiseRadius += 520f * dt;
            noiseAlpha = Math.max(0f, noiseAlpha - dt * 1.15f);
        }

        // Animated live 3D city drone camera on Title screen
        if (state == GameState.TITLE) {
            titlePanTime += dt;
            camYaw = wrapAngle(titlePanTime * 0.22f);
            camX = 1800f + (float) Math.cos(titlePanTime * 0.22f) * 260f;
            camY = 1800f + (float) Math.sin(titlePanTime * 0.22f) * 260f;
            updateParticles(dt);
            updateVehicles(dt);
            return;
        }

        if (state != GameState.PLAYING) {
            return;
        }

        ensureMissionEntities();
        player.updateTimers(dt);

        updatePlayerMovement(dt);
        updateVehicles(dt);
        updateNpcs(dt);
        updateProjectiles(dt);
        updateParticles(dt);
        updateWantedAndPoliceSpawning(dt);
        updateContextualTargets();
        updateMissionProgress();

        // Smooth camera follow with speed lookahead & chase yaw when driving fast
        float targetCamX = player.x;
        float targetCamY = player.y;
        if (player.currentVehicle != null) {
            targetCamX += player.currentVehicle.vx * 0.22f;
            targetCamY += player.currentVehicle.vy * 0.22f;
            if (Math.abs(player.currentVehicle.speed) > 85f) {
                float diff = wrapAngle(player.currentVehicle.angle - camYaw);
                camYaw = wrapAngle(camYaw + diff * Math.min(1f, dt * 2.8f));
            }
        }
        camX += (targetCamX - camX) * Math.min(1f, dt * 6.5f);
        camY += (targetCamY - camY) * Math.min(1f, dt * 6.5f);

        if (!player.isAlive()) {
            state = GameState.GAME_OVER;
            if (uiCallback != null) uiCallback.onStateChanged(state);
        }
    }

    private void updatePlayerMovement(float dt) {
        if (player.currentVehicle != null) {
            Vehicle v = player.currentVehicle;
            if (v.wrecked) {
                exitVehicle();
                return;
            }
            float mag = (float) Math.sqrt(inputX * inputX + inputY * inputY);
            if (mag > 0.1f) {
                float desiredAngle = (float) Math.atan2(inputY, inputX);
                float diff = wrapAngle(desiredAngle - v.angle);
                float turnRate = 4.6f;
                v.angle += Math.max(-turnRate * dt, Math.min(turnRate * dt, diff));
                float boost = player.isSuperSpeed() ? 1.35f : 1.0f;
                float targetSpeed = v.type.maxSpeed * mag * boost;
                v.speed += (targetSpeed - v.speed) * Math.min(1f, dt * 4.5f);
            } else {
                v.speed *= (float) Math.pow(0.18, dt);
                if (Math.abs(v.speed) < 8f) v.speed = 0f;
            }
            player.x = v.x;
            player.y = v.y;
            player.angle = v.angle;
            return;
        }

        // On-foot movement
        float baseSpeed = player.isSuperSpeed() ? 510f : 225f;
        float mag = (float) Math.sqrt(inputX * inputX + inputY * inputY);
        if (mag > 0.05f) {
            float nx = inputX / Math.max(1f, mag);
            float ny = inputY / Math.max(1f, mag);
            player.vx = nx * baseSpeed * Math.min(1f, mag);
            player.vy = ny * baseSpeed * Math.min(1f, mag);
            player.angle = (float) Math.atan2(ny, nx);

            if (player.isSuperSpeed() && player.speedTrailTimer <= 0f) {
                player.speedTrailTimer = 0.05f;
                spawnParticle(player.x, player.y, -nx * 40f, -ny * 40f, 0.35f, 12f, 0xFFFACC15, null, false);
            }
        } else {
            player.vx = 0f;
            player.vy = 0f;
        }

        boolean wasAirborne = player.airborne;
        player.x += player.vx * dt;
        player.y += player.vy * dt;

        // While high-jumping, player can sail over low clutter; still keep inside city border & tall buildings
        tmpPos[0] = player.x;
        tmpPos[1] = player.y;
        world.resolveCircleCollision(tmpPos, player.radius);
        player.x = tmpPos[0];
        player.y = tmpPos[1];

        // Landing shockwave from High Jump!
        if (wasAirborne && !player.airborne) {
            triggerScreenShake(0.22f, 9f);
            spawnRing(player.x, player.y, 130f, 0xFF38BDF8);
            for (Npc n : npcs) {
                if (n.isIncapacitated() || n.role == Npc.Role.INFORMANT) continue;
                float d = dist(player.x, player.y, n.x, n.y);
                if (d < 130f) {
                    n.applyDamage(28f);
                    float dx = (n.x - player.x) / Math.max(1f, d);
                    float dy = (n.y - player.y) / Math.max(1f, d);
                    n.x += dx * 28f;
                    n.y += dy * 28f;
                    if (!n.alive) onNpcKilled(n);
                }
            }
        }
    }

    private void updateVehicles(float dt) {
        for (Vehicle v : vehicles) {
            if (v.wrecked) {
                v.speed *= (float) Math.pow(0.1, dt);
                v.vx = (float) Math.cos(v.angle) * v.speed;
                v.vy = (float) Math.sin(v.angle) * v.speed;
                continue;
            }

            v.sirenPhase += dt * 7f;

            // Telekinesis levitation & launch
            if (v.telekinesisActive) {
                v.telekinesisTimer -= dt;
                v.zHeight = Math.min(34f, v.zHeight + dt * 110f);
                if (v.telekinesisTimer <= 0f) {
                    v.telekinesisActive = false;
                }
            } else if (v.zHeight > 0f) {
                v.zHeight = Math.max(0f, v.zHeight - dt * 120f);
            }

            // Sleeping driver countdown
            if (v.driverSleeping) {
                v.speed *= (float) Math.pow(0.08, dt);
                v.driverSleepTimer -= dt;
                if (rng.nextFloat() < dt * 1.4f) {
                    spawnParticle(v.x, v.y - 16f, 8f, -26f, 1.0f, 14f, 0xFFC4B5FD, "Z", false);
                }
                if (v.driverSleepTimer <= 0f) {
                    v.driverSleeping = false;
                }
            } else if (!v.playerDriven && v.hasAiDriver && !v.telekinesisActive) {
                updateAiVehicle(v, dt);
            } else if (!v.playerDriven && !v.telekinesisActive) {
                v.speed *= (float) Math.pow(0.22, dt);
            }

            v.vx = (float) Math.cos(v.angle) * v.speed;
            v.vy = (float) Math.sin(v.angle) * v.speed;
            v.x += v.vx * dt;
            v.y += v.vy * dt;

            tmpPos[0] = v.x;
            tmpPos[1] = v.y;
            boolean hitWall = world.resolveCircleCollision(tmpPos, v.getCollisionRadius());
            v.x = tmpPos[0];
            v.y = tmpPos[1];
            if (hitWall) {
                if (v.playerDriven && Math.abs(v.speed) > 180f) {
                    triggerScreenShake(0.14f, 5f);
                    v.damage(8f);
                }
                if (!v.playerDriven && v.hasAiDriver) {
                    v.patrolDir = (v.patrolDir + 1) % 4;
                    v.angle = v.patrolDir * (float) (Math.PI * 0.5);
                }
                v.speed *= 0.45f;
            }

            // Vehicle vs NPC collisions (ramming / running over!)
            float absSpeed = Math.abs(v.speed);
            if (absSpeed > 110f && (v.playerDriven || v.telekinesisActive)) {
                for (Npc n : npcs) {
                    if (!n.alive || n.role == Npc.Role.INFORMANT || n.state == Npc.State.DOWNED) continue;
                    float d = dist(v.x, v.y, n.x, n.y);
                    if (d < v.getCollisionRadius() + n.radius) {
                        float dmg = absSpeed * 0.28f;
                        n.applyDamage(dmg);
                        n.x += (float) Math.cos(v.angle) * 26f;
                        n.y += (float) Math.sin(v.angle) * 26f;
                        spawnBurst(n.x, n.y, 0xFFEF4444, 6);
                        if (!n.alive) {
                            onNpcKilled(n);
                        }
                        if (v.playerDriven && (n.role == Npc.Role.CIVILIAN || n.role == Npc.Role.POLICE)) {
                            reportWitnessedCrime(v.x, v.y, 1, "Наїзд авто", v);
                        }
                    }
                }
            }

            // Telekinesis flying car slamming another car
            if (v.telekinesisActive && absSpeed > 240f) {
                for (Vehicle other : vehicles) {
                    if (other == v || other.wrecked) continue;
                    if (dist(v.x, v.y, other.x, other.y) < v.getCollisionRadius() + other.getCollisionRadius()) {
                        other.damage(75f);
                        v.damage(25f);
                        v.speed *= 0.3f;
                        v.telekinesisActive = false;
                        triggerScreenShake(0.28f, 10f);
                        spawnBurst(other.x, other.y, 0xFFFF6B35, 16);
                        spawnRing(other.x, other.y, 110f, 0xFFC084FC);
                        break;
                    }
                }
            }
        }
    }

    private void updateAiVehicle(Vehicle v, float dt) {
        if (v.isPolice && wanted.stars > 0) {
            v.sirenOn = true;
            boolean matches = wanted.matchesTraits(player);
            float tx = matches ? player.x : wanted.lastSeenX;
            float ty = matches ? player.y : wanted.lastSeenY;
            float d = dist(v.x, v.y, tx, ty);
            if (d > 140f) {
                float desired = (float) Math.atan2(ty - v.y, tx - v.x);
                v.angle += Math.max(-3.0f * dt, Math.min(3.0f * dt, wrapAngle(desired - v.angle)));
                v.speed = Math.min(v.type.maxSpeed * 0.72f, v.speed + 200f * dt);
            } else {
                v.speed *= (float) Math.pow(0.15, dt);
                // Officer fires stasis bolt if actively recognizing player!
                if (matches && wanted.activelyRecognized && v.aiTurnTimer <= 0f) {
                    v.aiTurnTimer = 1.6f;
                    fireProjectile(Projectile.Kind.POLICE_BOLT, v.x, v.y, player.x, player.y,
                            360f, 9f, 1.4f, false, 0xFF38BDF8);
                }
            }
            if (v.aiTurnTimer > 0f) v.aiTurnTimer -= dt;
            return;
        }

        v.sirenOn = false;
        // Normal traffic smoothly cruises along road grid
        float cruise = v.missionTarget ? 0f : 125f;
        if (cruise == 0f) {
            v.speed *= (float) Math.pow(0.15, dt);
            return;
        }
        v.speed += (cruise - v.speed) * Math.min(1f, dt * 2.5f);
        v.aiTurnTimer -= dt;
        if (v.aiTurnTimer <= 0f) {
            // Turn occasionally near intersections
            for (float rc : WorldMap.ROAD_CENTERS) {
                if (Math.abs(v.x - rc) < 35f && Math.abs(v.y - WorldMap.ROAD_CENTERS[Math.floorMod((int) (v.y / 720f), WorldMap.ROAD_CENTERS.length)]) < 35f) {
                    if (rng.nextFloat() < 0.35f) {
                        v.patrolDir = (v.patrolDir + (rng.nextBoolean() ? 1 : 3)) % 4;
                    }
                    v.aiTurnTimer = 2.4f;
                    break;
                }
            }
        }
        v.angle = v.patrolDir * (float) (Math.PI * 0.5);
    }

    private void updateNpcs(float dt) {
        Iterator<Npc> it = npcs.iterator();
        while (it.hasNext()) {
            Npc n = it.next();
            if (!n.alive) {
                n.downedTimer -= dt;
                if (n.downedTimer <= 0f && n.role != Npc.Role.TARGET && n.role != Npc.Role.BOSS) {
                    it.remove();
                }
                continue;
            }

            if (n.attackCooldown > 0f) n.attackCooldown -= dt;

            if (n.role == Npc.Role.INFORMANT) {
                n.angle = (float) Math.atan2(player.y - n.y, player.x - n.x);
                continue;
            }

            // Sleeping state (silent!)
            if (n.state == Npc.State.SLEEPING) {
                n.sleepTimer -= dt;
                if (rng.nextFloat() < dt * 1.4f) {
                    spawnParticle(n.x, n.y - 12f, 6f, -24f, 1.0f, 14f, 0xFFC4B5FD, "Z", false);
                }
                if (n.sleepTimer <= 0f) {
                    n.state = Npc.State.WANDER;
                }
                continue;
            }

            // Mind controlled ally!
            if (n.state == Npc.State.MIND_CONTROLLED) {
                n.mindControlTimer -= dt;
                updateMindControlledNpc(n, dt);
                if (n.mindControlTimer <= 0f) {
                    n.state = (n.role == Npc.Role.POLICE) ? Npc.State.CHASE_PLAYER : Npc.State.WANDER;
                }
                continue;
            }

            // Witness calling police timer
            if (n.state == Npc.State.ALERT_CALL) {
                n.alertProgress += dt * 0.9f;
                if (n.alertProgress >= 1f) {
                    n.alertProgress = 0f;
                    n.state = Npc.State.FLEE;
                    reportWitnessedCrime(n.x, n.y, 1, "Свідок викликав варту", player.currentVehicle);
                }
                continue;
            }

            float distToPlayer = dist(n.x, n.y, player.x, player.y);

            // Police / Target / Boss AI
            if (n.role == Npc.Role.POLICE || n.role == Npc.Role.TARGET || n.role == Npc.Role.BOSS) {
                boolean shouldAttack = false;
                if (n.role == Npc.Role.TARGET || n.role == Npc.Role.BOSS) {
                    shouldAttack = (distToPlayer < 460f && !player.isInvisible());
                } else if (wanted.stars > 0) {
                    if (distToPlayer < 440f && wanted.matchesTraits(player)) {
                        shouldAttack = true;
                        n.state = Npc.State.CHASE_PLAYER;
                    } else {
                        n.state = Npc.State.SEARCHING;
                        n.searchX = wanted.lastSeenX;
                        n.searchY = wanted.lastSeenY;
                    }
                } else {
                    n.state = Npc.State.WANDER;
                }

                if (shouldAttack) {
                    float a = (float) Math.atan2(player.y - n.y, player.x - n.x);
                    n.angle = a;
                    if (distToPlayer > 170f) {
                        moveNpc(n, (float) Math.cos(a) * n.speed * dt, (float) Math.sin(a) * n.speed * dt);
                    }
                    if (n.attackCooldown <= 0f && distToPlayer < 390f) {
                        n.attackCooldown = (n.role == Npc.Role.BOSS) ? 1.0f : 1.7f;
                        float dmg = (n.role == Npc.Role.BOSS) ? 14f : 8f;
                        int col = (n.role == Npc.Role.POLICE) ? 0xFF38BDF8 : 0xFFEF4444;
                        fireProjectile(Projectile.Kind.POLICE_BOLT, n.x, n.y, player.x, player.y,
                                350f, dmg, 1.35f, false, col);
                    }
                } else if (n.state == Npc.State.SEARCHING && wanted.hasLastSeen) {
                    float sd = dist(n.x, n.y, n.searchX, n.searchY);
                    if (sd > 60f) {
                        float a = (float) Math.atan2(n.searchY - n.y, n.searchX - n.x);
                        n.angle = a;
                        moveNpc(n, (float) Math.cos(a) * n.speed * 0.7f * dt, (float) Math.sin(a) * n.speed * 0.7f * dt);
                    }
                } else {
                    wanderNpc(n, dt);
                }
            } else if (n.state == Npc.State.FLEE) {
                float a = (float) Math.atan2(n.y - player.y, n.x - player.x);
                n.angle = a;
                moveNpc(n, (float) Math.cos(a) * n.speed * 1.45f * dt, (float) Math.sin(a) * n.speed * 1.45f * dt);
                n.stateTimer -= dt;
                if (n.stateTimer <= 0f && distToPlayer > 360f) {
                    n.state = Npc.State.WANDER;
                }
            } else {
                wanderNpc(n, dt);
            }
        }
    }

    private void updateMindControlledNpc(Npc ally, float dt) {
        Npc nearestEnemy = null;
        float best = 520f;
        for (Npc other : npcs) {
            if (other == ally || !other.alive || other.state == Npc.State.MIND_CONTROLLED || other.state == Npc.State.SLEEPING) continue;
            if (other.role == Npc.Role.POLICE || other.role == Npc.Role.TARGET || other.role == Npc.Role.BOSS) {
                float d = dist(ally.x, ally.y, other.x, other.y);
                if (d < best) {
                    best = d;
                    nearestEnemy = other;
                }
            }
        }
        if (nearestEnemy != null) {
            float a = (float) Math.atan2(nearestEnemy.y - ally.y, nearestEnemy.x - ally.x);
            ally.angle = a;
            if (best > 140f) {
                moveNpc(ally, (float) Math.cos(a) * 145f * dt, (float) Math.sin(a) * 145f * dt);
            }
            if (ally.attackCooldown <= 0f) {
                ally.attackCooldown = 0.85f;
                fireProjectile(Projectile.Kind.ALLY_BOLT, ally.x, ally.y,
                        nearestEnemy.x, nearestEnemy.y, 440f, 26f, 1.2f, true, 0xFFF472B6);
            }
        } else {
            // Follow player closely like a loyal guard
            float d = dist(ally.x, ally.y, player.x, player.y);
            if (d > 90f) {
                float a = (float) Math.atan2(player.y - ally.y, player.x - ally.x);
                ally.angle = a;
                moveNpc(ally, (float) Math.cos(a) * 145f * dt, (float) Math.sin(a) * 145f * dt);
            }
        }
    }

    private void wanderNpc(Npc n, float dt) {
        n.wanderTimer -= dt;
        if (n.wanderTimer <= 0f) {
            n.wanderTimer = 1.8f + rng.nextFloat() * 2.5f;
            n.angle = rng.nextFloat() * (float) (Math.PI * 2);
        }
        moveNpc(n, (float) Math.cos(n.angle) * n.speed * 0.55f * dt, (float) Math.sin(n.angle) * n.speed * 0.55f * dt);
    }

    private void moveNpc(Npc n, float dx, float dy) {
        tmpPos[0] = n.x + dx;
        tmpPos[1] = n.y + dy;
        boolean hit = world.resolveCircleCollision(tmpPos, n.radius);
        n.x = tmpPos[0];
        n.y = tmpPos[1];
        if (hit) n.angle += 1.6f;
    }

    private void updateProjectiles(float dt) {
        Iterator<Projectile> it = projectiles.iterator();
        while (it.hasNext()) {
            Projectile p = it.next();
            p.life -= dt;
            if (p.life <= 0f) {
                if (p.kind == Projectile.Kind.METEOR) {
                    explodeAt(p.targetX, p.targetY, 130f, 95f, 0xFFEF4444, true);
                }
                it.remove();
                continue;
            }

            if (p.kind == Projectile.Kind.METEOR) {
                // Falling diagonally toward target
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                if (rng.nextFloat() < 0.7f) {
                    spawnParticle(p.x, p.y, -p.vx * 0.1f, -p.vy * 0.1f, 0.35f, 10f, 0xFFFF9F1C, null, false);
                }
                continue;
            }

            p.x += p.vx * dt;
            p.y += p.vy * dt;

            if (p.kind == Projectile.Kind.FIREBALL && rng.nextFloat() < 0.7f) {
                spawnParticle(p.x, p.y, 0f, 0f, 0.25f, 7f, 0xFFFDBA74, null, false);
            }

            if (world.pointInBuilding(p.x, p.y)) {
                if (p.kind == Projectile.Kind.FIREBALL) {
                    explodeAt(p.x, p.y, 95f, p.damage, 0xFFFF6B35, true);
                } else {
                    spawnBurst(p.x, p.y, p.color, 5);
                }
                it.remove();
                continue;
            }

            if (p.fromPlayer) {
                boolean hit = false;
                for (Npc n : npcs) {
                    if (!n.alive || n.role == Npc.Role.INFORMANT || n.state == Npc.State.MIND_CONTROLLED) continue;
                    if (dist(p.x, p.y, n.x, n.y) < p.radius + n.radius) {
                        if (p.kind == Projectile.Kind.FIREBALL) {
                            explodeAt(p.x, p.y, 105f, p.damage, 0xFFFF6B35, true);
                        } else {
                            n.applyDamage(p.damage);
                            spawnBurst(n.x, n.y, p.color, 6);
                            if (!n.alive) onNpcKilled(n);
                        }
                        hit = true;
                        break;
                    }
                }
                if (!hit && p.kind == Projectile.Kind.FIREBALL) {
                    for (Vehicle v : vehicles) {
                        if (v == player.currentVehicle || v.wrecked) continue;
                        if (dist(p.x, p.y, v.x, v.y) < p.radius + v.getCollisionRadius()) {
                            explodeAt(p.x, p.y, 110f, p.damage, 0xFFFF6B35, true);
                            hit = true;
                            break;
                        }
                    }
                }
                if (hit) it.remove();
            } else {
                // Enemy / Police projectile hitting player
                float hitRadius = player.currentVehicle != null ? player.currentVehicle.getCollisionRadius() : player.radius;
                if (dist(p.x, p.y, player.x, player.y) < p.radius + hitRadius) {
                    if (player.currentVehicle != null) {
                        player.currentVehicle.damage(p.damage * 0.8f);
                    } else {
                        player.applyDamage(p.damage);
                    }
                    spawnBurst(player.x, player.y, p.color, 6);
                    it.remove();
                }
            }
        }
    }

    private void explodeAt(float x, float y, float radius, float damage, int color, boolean loud) {
        triggerScreenShake(0.24f, 9f);
        spawnRing(x, y, radius, color);
        spawnBurst(x, y, color, 16);
        spawnBurst(x, y, 0xFFFDE047, 8);

        for (Npc n : npcs) {
            if (!n.alive || n.role == Npc.Role.INFORMANT) continue;
            float d = dist(x, y, n.x, n.y);
            if (d <= radius) {
                n.applyDamage(damage);
                if (!n.alive) onNpcKilled(n);
            }
        }
        for (Vehicle v : vehicles) {
            if (v == player.currentVehicle) continue;
            float d = dist(x, y, v.x, v.y);
            if (d <= radius) {
                v.damage(damage * 0.85f);
                if (v.wrecked) {
                    spawnBurst(v.x, v.y, 0xFFEF4444, 18);
                }
            }
        }
        if (loud) {
            emitNoise(x, y, 420f);
            alertWitnessesNear(x, y, 400f, 1, "Магічний вибух");
        }
    }

    private void updateWantedAndPoliceSpawning(float dt) {
        boolean anyPoliceCanSee = false;
        if (wanted.stars > 0) {
            for (Npc n : npcs) {
                if (n.alive && n.role == Npc.Role.POLICE && !n.isIncapacitated()) {
                    if (dist(n.x, n.y, player.x, player.y) < 420f) {
                        anyPoliceCanSee = true;
                        break;
                    }
                }
            }
            if (!anyPoliceCanSee) {
                for (Vehicle v : vehicles) {
                    if (v.isPolice && !v.wrecked && v.hasAiDriver && !v.driverSleeping && !v.playerDriven) {
                        if (dist(v.x, v.y, player.x, player.y) < 460f) {
                            anyPoliceCanSee = true;
                            break;
                        }
                    }
                }
            }
        }

        boolean escaped = wanted.update(dt, player, anyPoliceCanSee);
        if (escaped) {
            showToast("Розшук знято! Поліція загубила слід ✓", 0xFF34D399);
            Mission.Stage st = missions.getCurrentStage();
            if (st != null && st.type == Mission.ObjectiveType.ESCAPE_POLICE) {
                handleMissionCompletion(missions.advanceStageProgress(1, player));
            }
        }

        // Dynamic police reinforcement proportional to stars
        if (wanted.stars > 0) {
            policeSpawnTimer -= dt;
            int aliveCops = 0;
            for (Npc n : npcs) {
                if (n.alive && n.role == Npc.Role.POLICE) aliveCops++;
            }
            int desiredCops = 2 + wanted.stars * 2;
            if (policeSpawnTimer <= 0f && aliveCops < desiredCops) {
                policeSpawnTimer = 4.2f;
                float angle = rng.nextFloat() * (float) (Math.PI * 2);
                float sx = clamp(player.x + (float) Math.cos(angle) * 580f, 120f, WorldMap.WORLD_SIZE - 120f);
                float sy = clamp(player.y + (float) Math.sin(angle) * 580f, 120f, WorldMap.WORLD_SIZE - 120f);
                tmpPos[0] = sx;
                tmpPos[1] = sy;
                world.resolveCircleCollision(tmpPos, 20f);
                Npc cop = new Npc(nextEntityId++, Npc.Role.POLICE, tmpPos[0], tmpPos[1], 0xFF1D4ED8, 0xFF0F172A, "Вартовий");
                npcs.add(cop);
            }
        }
    }

    private void updateContextualTargets() {
        nearbyTailor = world.getNearbyTailorShop(player.x, player.y);

        if (player.currentVehicle != null) {
            nearbyVehicle = null;
            return;
        }
        Vehicle best = null;
        float bestDist = 112f;
        for (Vehicle v : vehicles) {
            if (v.wrecked) continue;
            float d = dist(player.x, player.y, v.x, v.y);
            if (d < bestDist) {
                bestDist = d;
                best = v;
            }
        }
        nearbyVehicle = best;
    }

    private void updateMissionProgress() {
        Mission.Stage s = missions.getCurrentStage();
        if (s == null) return;

        if (s.type == Mission.ObjectiveType.REACH_POINT) {
            if (dist(player.x, player.y, s.targetX, s.targetY) < 92f) {
                handleMissionCompletion(missions.advanceStageProgress(1, player));
            }
        } else if (s.type == Mission.ObjectiveType.ESCAPE_POLICE && wanted.stars == 0) {
            // If player is already clear (e.g. cleared via cheat or already escaped)
            handleMissionCompletion(missions.advanceStageProgress(1, player));
        }
    }

    private void onNpcKilled(Npc n) {
        defeatedCount++;
        if (n.role == Npc.Role.TARGET || n.role == Npc.Role.BOSS) {
            Mission.Stage s = missions.getCurrentStage();
            if (s != null && s.type == Mission.ObjectiveType.ELIMINATE_TARGETS) {
                handleMissionCompletion(missions.advanceStageProgress(1, player));
            }
        } else if (n.role == Npc.Role.CIVILIAN || n.role == Npc.Role.POLICE) {
            reportWitnessedCrime(n.x, n.y, n.role == Npc.Role.POLICE ? 2 : 1, "Атака на NPC", player.currentVehicle);
        }
    }

    private void handleMissionCompletion(Mission completed) {
        if (completed == null) return;
        String rewardMsg = completed.unlockReward != null
                ? "Нова сила відкрита: " + completed.unlockReward.displayName + "!"
                : "Місія завершена!";
        showToast("✓ " + completed.title + " • " + rewardMsg, 0xFFFFD166);

        showDialog(completed.speaker, completed.completeDialog, () -> {
            if (!missions.isFreeRoam()) {
                showCurrentMissionIntro();
            } else {
                showToast("ВІЛЬНИЙ РЕЖИМ ВІДКРИТО! Весь світ ваш.", 0xFF38BDF8);
            }
        });
    }

    // =========================================================
    // Player actions (Attack, Hijack Loud/Stealth, Powers, Outfit)
    // =========================================================

    public void onPrimaryAction() {
        if (state != GameState.PLAYING) return;
        if (player.currentVehicle != null) {
            exitVehicle();
            return;
        }
        if (player.attackCooldown > 0f) return;

        player.attackCooldown = 0.34f;
        player.attackAnimTimer = 0.18f;

        // Close arcane strike hitting enemies in front of hero
        float hitX = player.x + (float) Math.cos(player.angle) * 42f;
        float hitY = player.y + (float) Math.sin(player.angle) * 42f;
        spawnBurst(hitX, hitY, 0xFFFFD166, 6);

        boolean hitSomeone = false;
        for (Npc n : npcs) {
            if (!n.alive || n.role == Npc.Role.INFORMANT) continue;
            if (dist(hitX, hitY, n.x, n.y) < 58f) {
                n.applyDamage(34f);
                hitSomeone = true;
                if (!n.alive) onNpcKilled(n);
            }
        }
        if (hitSomeone) {
            alertWitnessesNear(player.x, player.y, 320f, 1, "Бійка в місті");
        }
    }

    /**
     * 2-option vehicle hijack system:
     *  - stealth == false ("ГУЧНО"): smash door & throw driver out! Loud noise, witnesses call police!
     *  - stealth == true  ("МАГІЯ"): silent sleep / magic lockpick! Zero noise, zero police attention!
     */
    public void hijackNearest(boolean stealth) {
        if (state != GameState.PLAYING || player.currentVehicle != null) return;
        Vehicle v = nearbyVehicle;
        if (v == null) {
            showToast("Підійдіть ближче до авто!", 0xFF94A3B8);
            return;
        }

        if (stealth) {
            // Occupied awake vehicle requires SLEEP or TELEKINESIS unlocked (parked cars always allow silent magic lockpick!)
            if (v.hasAiDriver && !v.driverSleeping && !player.isUnlocked(PowerType.SLEEP) && !player.isUnlocked(PowerType.TELEKINESIS)) {
                showToast("Для сну водія потрібна сила «Присипляння» (Місія 1 або чит all)", 0xFFC084FC);
                return;
            }
            if (v.hasAiDriver) {
                v.driverSleeping = true;
                spawnRing(v.x, v.y, 75f, 0xFFA78BFA);
                spawnParticle(v.x, v.y - 16f, 0f, -30f, 1.0f, 18f, 0xFFC4B5FD, "Zzz", false);
                showToast("💤 Тихе викрадення! Водій спить, поліція нічого не бачила.", 0xFF34D399);
            } else {
                spawnRing(v.x, v.y, 65f, 0xFF67E8F9);
                showToast("✦ Магічний злам — авто ваше без єдиного звуку!", 0xFF34D399);
            }
            enterVehicle(v);
            hijacksCount++;
            stealthHijacksCount++;
            checkHijackMission(v, true);
        } else {
            // Loud hijack! Kick door & eject driver, alert witnesses
            if (v.hasAiDriver) {
                Npc ejected = new Npc(nextEntityId++, v.isPolice ? Npc.Role.POLICE : Npc.Role.CIVILIAN,
                        v.x + (float) Math.cos(v.angle + 1.57f) * 44f,
                        v.y + (float) Math.sin(v.angle + 1.57f) * 44f,
                        v.isPolice ? 0xFF1D4ED8 : 0xFFF59E0B, 0xFF1F2937, "Водій");
                ejected.state = v.isPolice ? Npc.State.CHASE_PLAYER : Npc.State.FLEE;
                ejected.stateTimer = 8f;
                npcs.add(ejected);
            }
            v.hasAiDriver = false;
            v.driverSleeping = false;
            triggerScreenShake(0.18f, 6f);
            emitNoise(v.x, v.y, 480f);
            spawnBurst(v.x, v.y, 0xFFFF6B35, 10);
            enterVehicle(v);
            hijacksCount++;

            boolean seen = alertWitnessesNear(v.x, v.y, 480f, v.isPolice ? 2 : 1, "Гучне викрадення авто");
            if (seen) {
                showToast("🚨 Гучне викрадення! Свідки запам'ятали авто [" + v.plate + "] і ваш образ!", 0xFFEF4444);
            } else {
                showToast("⚠ Гучне викрадення! Але поряд не було свідків.", 0xFFFBBF24);
            }
            checkHijackMission(v, false);
        }
    }

    private void checkHijackMission(Vehicle v, boolean wasStealth) {
        Mission.Stage s = missions.getCurrentStage();
        if (s == null) return;
        boolean plateMatches = (s.vehiclePlateHint == null || s.vehiclePlateHint.equals(v.plate));
        if (!plateMatches) return;

        if (s.type == Mission.ObjectiveType.STEALTH_HIJACK && wasStealth) {
            handleMissionCompletion(missions.advanceStageProgress(1, player));
        } else if (s.type == Mission.ObjectiveType.HIJACK_VEHICLE) {
            // Escalate pursuit if Mission 3 or Mission 5 calls for escape stage
            if (missions.getCurrentMissionIndex() == 2) {
                wanted.setStarsForced(player, Math.max(2, wanted.stars));
            } else if (missions.getCurrentMissionIndex() == 4) {
                wanted.setStarsForced(player, Math.max(3, wanted.stars));
            }
            handleMissionCompletion(missions.advanceStageProgress(1, player));
        }
    }

    private void enterVehicle(Vehicle v) {
        v.playerDriven = true;
        v.hasAiDriver = false;
        v.sirenOn = false;
        player.currentVehicle = v;
        player.x = v.x;
        player.y = v.y;
        player.airborne = false;
        player.z = 0f;
    }

    public void exitVehicle() {
        Vehicle v = player.currentVehicle;
        if (v == null) return;
        v.playerDriven = false;
        float exitAngle = v.angle - 1.57f;
        tmpPos[0] = v.x + (float) Math.cos(exitAngle) * 52f;
        tmpPos[1] = v.y + (float) Math.sin(exitAngle) * 52f;
        world.resolveCircleCollision(tmpPos, player.radius);
        player.x = tmpPos[0];
        player.y = tmpPos[1];
        player.currentVehicle = null;
        showToast("Ви вийшли з " + v.type.label + " [" + v.plate + "]", 0xFFE2E8F0);
    }

    public void useTailorShop() {
        if (state != GameState.PLAYING) return;
        if (nearbyTailor == null) {
            showToast("Підійдіть до Крамниці образів (фіолетовий маркер)", 0xFFC084FC);
            return;
        }
        applyOutfitChange(true);
    }

    private String applyOutfitChange(boolean showEffect) {
        player.cycleOutfit();
        Outfit o = player.getOutfit();
        if (showEffect) {
            spawnRing(player.x, player.y, 90f, o.cloakColor);
            spawnBurst(player.x, player.y, o.trimColor, 14);
        }
        String suffix = "";
        if (wanted.stars > 0 && !wanted.matchesTraits(player)) {
            suffix = " • Прикмети скинуто ✓!";
        }
        String msg = "Новий образ: " + o.name + " (" + o.appearanceTrait + ")" + suffix;
        showToast(msg, 0xFF67E8F9);
        return msg;
    }

    /**
     * Casts one of the 8 zero-mana superpowers!
     */
    public void castPower(PowerType type) {
        if (state != GameState.PLAYING) return;
        if (!player.isUnlocked(type)) {
            showToast("«" + type.displayName + "» заблокована! Пройди сюжет або введи чит «all».", 0xFF94A3B8);
            return;
        }
        if (!player.canCast(type)) {
            return; // On brief visual cooldown
        }

        player.markCast(type);

        switch (type) {
            case FIREBALL:
                castFireball();
                break;
            case HIGH_JUMP:
                if (player.currentVehicle != null) {
                    // Car hop boost!
                    player.currentVehicle.zHeight = 28f;
                    player.currentVehicle.speed = Math.min(player.currentVehicle.type.maxSpeed * 1.25f,
                            player.currentVehicle.speed + 180f);
                    spawnRing(player.x, player.y, 85f, 0xFF38BDF8);
                } else {
                    player.airborne = true;
                    player.vz = 460f;
                    spawnRing(player.x, player.y, 65f, 0xFF38BDF8);
                }
                break;
            case SLEEP:
                castSleepWave();
                break;
            case INVISIBILITY:
                spawnRing(player.x, player.y, 95f, 0xFF67E8F9);
                spawnBurst(player.x, player.y, 0xFF67E8F9, 12);
                showToast("Невидимість активна (7 с) — поліція втрачає слід!", 0xFF67E8F9);
                break;
            case TELEKINESIS:
                castTelekinesis();
                break;
            case SUPERSPEED:
                spawnRing(player.x, player.y, 85f, 0xFFFACC15);
                showToast("Супершвидкість активна (6 с)!", 0xFFFACC15);
                break;
            case MIND_CONTROL:
                castMindControl();
                break;
            case METEOR_STORM:
                castMeteorStorm();
                break;
        }
    }

    private void castFireball() {
        float aimAngle = findSoftAimAngle(player.angle, 480f, 0.9f);
        float sx = player.x + (float) Math.cos(aimAngle) * 28f;
        float sy = player.y + (float) Math.sin(aimAngle) * 28f;
        Projectile fb = new Projectile(
                Projectile.Kind.FIREBALL,
                sx, sy,
                (float) Math.cos(aimAngle) * 580f,
                (float) Math.sin(aimAngle) * 580f,
                14f, 65f, 1.1f, true, 0xFFFF6B35
        );
        projectiles.add(fb);
        spawnBurst(sx, sy, 0xFFFDBA74, 5);
    }

    private void castSleepWave() {
        float radius = 250f;
        spawnRing(player.x, player.y, radius, 0xFFA78BFA);
        int affected = 0;
        for (Npc n : npcs) {
            if (!n.alive || n.role == Npc.Role.INFORMANT || n.role == Npc.Role.BOSS) continue;
            if (dist(player.x, player.y, n.x, n.y) <= radius) {
                n.state = Npc.State.SLEEPING;
                n.sleepTimer = 14f;
                n.alertProgress = 0f;
                spawnParticle(n.x, n.y - 12f, 0f, -28f, 1.1f, 16f, 0xFFC4B5FD, "Zzz", false);
                affected++;
            }
        }
        for (Vehicle v : vehicles) {
            if (v.hasAiDriver && dist(player.x, player.y, v.x, v.y) <= radius) {
                v.driverSleeping = true;
                v.driverSleepTimer = 16f;
                v.speed *= 0.2f;
                spawnParticle(v.x, v.y - 16f, 0f, -28f, 1.1f, 16f, 0xFFC4B5FD, "Zzz", false);
                affected++;
            }
        }
        showToast("💤 Присипляння: заснуло цілей — " + affected + " (без шуму!)", 0xFFC4B5FD);
    }

    private void castTelekinesis() {
        Vehicle nearest = null;
        float best = 380f;
        for (Vehicle v : vehicles) {
            if (v == player.currentVehicle || v.wrecked) continue;
            float d = dist(player.x, player.y, v.x, v.y);
            if (d < best) {
                best = d;
                nearest = v;
            }
        }
        if (nearest == null) {
            showToast("Немає авто поряд для телекінезу!", 0xFFC084FC);
            return;
        }
        nearest.telekinesisActive = true;
        nearest.telekinesisTimer = 1.6f;
        nearest.zHeight = 20f;
        spawnRing(nearest.x, nearest.y, 90f, 0xFFC084FC);

        if (best > 115f && player.currentVehicle == null) {
            // Pull car straight to the player for effortless remote hijacking!
            float pullAngle = (float) Math.atan2(player.y - nearest.y, player.x - nearest.x);
            nearest.angle = pullAngle;
            nearest.speed = 320f;
            nearest.hasAiDriver = false;
            showToast("🌀 Телекінез притягує авто [" + nearest.plate + "]!", 0xFFC084FC);
        } else {
            // Launch car forward like a flying cannonball!
            nearest.angle = player.angle;
            nearest.speed = 620f;
            triggerScreenShake(0.18f, 7f);
            showToast("🌀 Авто запущено телекінезом!", 0xFFC084FC);
            alertWitnessesNear(nearest.x, nearest.y, 380f, 1, "Атака телекінезом");
        }
    }

    private void castMindControl() {
        Npc nearest = null;
        float best = 380f;
        for (Npc n : npcs) {
            if (!n.alive || n.role == Npc.Role.INFORMANT || n.role == Npc.Role.BOSS || n.state == Npc.State.MIND_CONTROLLED) continue;
            float d = dist(player.x, player.y, n.x, n.y);
            if (d < best) {
                best = d;
                nearest = n;
            }
        }
        if (nearest == null) {
            showToast("Немає цілі поряд для контролю розуму!", 0xFFF472B6);
            return;
        }
        nearest.state = Npc.State.MIND_CONTROLLED;
        nearest.mindControlTimer = PowerType.MIND_CONTROL.durationSeconds;
        spawnRing(nearest.x, nearest.y, 85f, 0xFFF472B6);
        showToast("🔮 " + nearest.name + " тепер під вашим контролем (10 с)!", 0xFFF472B6);
    }

    private void castMeteorStorm() {
        triggerScreenShake(0.35f, 12f);
        float centerX = player.x + (float) Math.cos(player.angle) * 200f;
        float centerY = player.y + (float) Math.sin(player.angle) * 200f;
        for (int i = 0; i < 5; i++) {
            float tx = centerX + (rng.nextFloat() - 0.5f) * 300f;
            float ty = centerY + (rng.nextFloat() - 0.5f) * 300f;
            float fallTime = 0.45f + i * 0.14f;
            Projectile m = new Projectile(
                    Projectile.Kind.METEOR,
                    tx - 160f, ty - 280f,
                    160f / fallTime, 280f / fallTime,
                    22f, 95f, fallTime, true, 0xFFEF4444
            );
            m.targetX = tx;
            m.targetY = ty;
            projectiles.add(m);
        }
        emitNoise(centerX, centerY, 580f);
        showToast("☄ МЕТЕОРИТНИЙ ШТОРМ!", 0xFFEF4444);
    }

    // =========================================================
    // Witness & Noise Helpers
    // =========================================================

    private void emitNoise(float x, float y, float radius) {
        noiseX = x;
        noiseY = y;
        noiseRadius = 18f;
        noiseMaxRadius = radius;
        noiseAlpha = 0.85f;
    }

    private boolean alertWitnessesNear(float x, float y, float radius, int minStars, String reason) {
        if (player.isInvisible()) return false;
        boolean witnessed = false;
        for (Npc n : npcs) {
            if (!n.alive || n.isIncapacitated() || n.state == Npc.State.MIND_CONTROLLED || n.role == Npc.Role.INFORMANT) {
                continue;
            }
            if (dist(x, y, n.x, n.y) <= radius) {
                witnessed = true;
                if (n.role == Npc.Role.POLICE) {
                    reportWitnessedCrime(x, y, Math.max(minStars, 1), reason, player.currentVehicle);
                } else if (n.role == Npc.Role.CIVILIAN && n.state == Npc.State.WANDER) {
                    n.state = Npc.State.ALERT_CALL;
                    n.alertProgress = 0.15f;
                }
            }
        }
        // Also check patrolling police cars
        for (Vehicle v : vehicles) {
            if (v.isPolice && v.hasAiDriver && !v.driverSleeping && !v.wrecked) {
                if (dist(x, y, v.x, v.y) <= radius + 80f) {
                    witnessed = true;
                    reportWitnessedCrime(x, y, Math.max(minStars, 1), reason, player.currentVehicle);
                }
            }
        }
        return witnessed;
    }

    private void reportWitnessedCrime(float x, float y, int minStars, String reason, Vehicle involved) {
        int prevStars = wanted.stars;
        wanted.reportCrime(player, involved, x, y, minStars, reason);
        if (wanted.stars > prevStars) {
            showToast("★ Розшук: " + wanted.stars + " зір. • " + wanted.getTraitSummary(), 0xFFEF4444);
        }
    }

    private void fireProjectile(Projectile.Kind kind, float sx, float sy, float tx, float ty,
                                float speed, float damage, float life, boolean fromPlayer, int color) {
        float a = (float) Math.atan2(ty - sy, tx - sx);
        projectiles.add(new Projectile(kind, sx, sy,
                (float) Math.cos(a) * speed, (float) Math.sin(a) * speed,
                8f, damage, life, fromPlayer, color));
    }

    private float findSoftAimAngle(float defaultAngle, float maxRange, float maxCone) {
        float bestAngle = defaultAngle;
        float bestScore = Float.MAX_VALUE;
        for (Npc n : npcs) {
            if (!n.alive || n.role == Npc.Role.INFORMANT || n.state == Npc.State.MIND_CONTROLLED) continue;
            if (n.role == Npc.Role.CIVILIAN) continue;
            float d = dist(player.x, player.y, n.x, n.y);
            if (d > maxRange) continue;
            float a = (float) Math.atan2(n.y - player.y, n.x - player.x);
            float diff = Math.abs(wrapAngle(a - defaultAngle));
            if (diff < maxCone && d < bestScore) {
                bestScore = d;
                bestAngle = a;
            }
        }
        return bestAngle;
    }

    // =========================================================
    // Particles & Juice
    // =========================================================

    private void spawnParticle(float x, float y, float vx, float vy, float life, float size, int color, String text, boolean ring) {
        Particle p = particles[particleCursor];
        particleCursor = (particleCursor + 1) % particles.length;
        p.reset(x, y, vx, vy, life, size, color, text, ring);
    }

    private void spawnRing(float x, float y, float maxSize, int color) {
        spawnParticle(x, y, 0f, 0f, 0.42f, maxSize, color, null, true);
    }

    private void spawnBurst(float x, float y, int color, int count) {
        for (int i = 0; i < count; i++) {
            float a = rng.nextFloat() * (float) (Math.PI * 2);
            float sp = 60f + rng.nextFloat() * 190f;
            spawnParticle(x, y, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp,
                    0.3f + rng.nextFloat() * 0.35f, 4f + rng.nextFloat() * 5f, color, null, false);
        }
    }

    private void updateParticles(float dt) {
        for (Particle p : particles) {
            if (p.active) p.update(dt);
        }
    }

    private void triggerScreenShake(float duration, float magnitude) {
        shakeTimer = Math.max(shakeTimer, duration);
        shakeMagnitude = Math.max(shakeMagnitude, magnitude);
    }

    // =========================================================
    // CheatConsole.Actions Implementation
    // =========================================================

    @Override
    public String skipMission() {
        if (missions.isFreeRoam()) {
            return "Усі місії вже завершено — ви у Вільному режимі!";
        }
        Mission skipped = missions.skipCurrentMission(player);
        if (skipped == null) {
            return "Немає активної місії.";
        }
        // Clear any leftover mission targets cleanly
        for (Npc n : npcs) n.missionMarker = false;
        for (Vehicle v : vehicles) v.missionTarget = false;
        wanted.reset();
        ensureMissionEntities();
        String msg = "Пропущено «" + skipped.title + "»";
        if (skipped.unlockReward != null) {
            msg += " • Відкрито: " + skipped.unlockReward.displayName;
        }
        if (missions.isFreeRoam()) {
            msg += " • ВІЛЬНИЙ РЕЖИМ!";
        }
        state = GameState.PLAYING;
        if (uiCallback != null) uiCallback.onStateChanged(state);
        showToast("ЧИТ skip: " + msg, 0xFFFFD166);
        return msg;
    }

    @Override
    public String skipAllStory() {
        missions.skipAllMissions();
        for (Npc n : npcs) n.missionMarker = false;
        for (Vehicle v : vehicles) v.missionTarget = false;
        state = GameState.PLAYING;
        if (uiCallback != null) uiCallback.onStateChanged(state);
        showToast("ЧИТ skipall: Відкрито ВІЛЬНИЙ РЕЖИМ!", 0xFF38BDF8);
        return "Увесь сюжет пропущено — Вільний режим активовано!";
    }

    @Override
    public String unlockAllPowers() {
        player.unlockAllPowers();
        spawnRing(player.x, player.y, 150f, 0xFFFFD166);
        spawnBurst(player.x, player.y, 0xFFA855F7, 18);
        showToast("ЧИТ all: Усі 8 суперсил розблоковано (0 мана)!", 0xFFA855F7);
        return "Абсолютно всі суперсили розблоковано (" + PowerType.values().length + "/8)!";
    }

    @Override
    public String clearWanted() {
        wanted.reset();
        showToast("ЧИТ clear: Розшук і прикмети повністю стерто!", 0xFF34D399);
        return "Рівень розшуку очищено.";
    }

    @Override
    public String healPlayer() {
        player.healFull();
        if (player.currentVehicle != null) {
            player.currentVehicle.hp = player.currentVehicle.maxHp;
            player.currentVehicle.wrecked = false;
        }
        showToast("ЧИТ heal: Здоров'я відновлено на 100%!", 0xFF34D399);
        return "HP гравця та авто відновлено.";
    }

    @Override
    public String cycleOutfit() {
        return applyOutfitChange(true);
    }

    @Override
    public String spawnHyperCar() {
        float sx = player.x + (float) Math.cos(player.angle) * 95f;
        float sy = player.y + (float) Math.sin(player.angle) * 95f;
        tmpPos[0] = sx;
        tmpPos[1] = sy;
        world.resolveCircleCollision(tmpPos, 32f);
        Vehicle hyper = new Vehicle(nextEntityId++, Vehicle.Type.HYPER, "Фіолетовий",
                0xFF9333EA, 0xFF67E8F9, "GOD-" + (100 + rng.nextInt(899)),
                tmpPos[0], tmpPos[1], player.angle, false);
        vehicles.add(hyper);
        spawnRing(tmpPos[0], tmpPos[1], 80f, 0xFF67E8F9);
        showToast("ЧИТ car: Заспавнено Гіпер-Aether [" + hyper.plate + "]!", 0xFF67E8F9);
        return "Спавн Гіпер-Aether [" + hyper.plate + "] поруч.";
    }

    @Override
    public String triggerChaos() {
        wanted.setStarsForced(player, 4);
        showToast("ЧИТ chaos: 4★ ПОГОНЯ ПОЧАЛАСЬ!", 0xFFEF4444);
        return "Увімкнено 4-зіркову облаву поліції!";
    }

    // Math utilities
    public static float dist(float x1, float y1, float x2, float y2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private static float wrapAngle(float a) {
        while (a > Math.PI) a -= (float) (Math.PI * 2);
        while (a < -Math.PI) a += (float) (Math.PI * 2);
        return a;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
