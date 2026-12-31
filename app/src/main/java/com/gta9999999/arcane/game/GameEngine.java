package com.gta9999999.arcane.game;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Core headless simulation engine for Arcane Vice 3D (v3.0.0).
 * Integrates:
 *  - 8 zero-mana superpowers & 2-mode car hijacking
 *  - Witness & trait-based police system with disguise reset
 *  - Zonal body-part hitboxes (Head/Helmet, Arm disarm weapon drop, Leg kneel/limp, Torso)
 *  - Clothing Shops (outfits, armor, helmet) & Weapon Shops (6 weapons + Aim/Zoom)
 *  - Destructible 3D props with pooled physics debris & loot drops
 *  - Purchasable real estate (passive income every 30s + Safe Zone)
 *  - Bank/shop robberies & dynamic real-time Stock Market reacting to city chaos
 *  - Cheat Console: skip, skipall, all, money, guns, properties, disarm, clear, heal, outfit, car, chaos
 */
public class GameEngine implements CheatConsole.Actions {
    public final WorldMap world = new WorldMap();
    public final Player player = new Player(1800f, 1980f);
    public final WantedSystem wanted = new WantedSystem();
    public final MissionManager missions = new MissionManager();
    public final StockMarket stockMarket = new StockMarket();

    public final List<Npc> npcs = new ArrayList<>();
    public final List<Vehicle> vehicles = new ArrayList<>();
    public final List<Projectile> projectiles = new ArrayList<>();
    public final List<DestructibleProp> props = new ArrayList<>();
    public final List<WorldPickup> pickups = new ArrayList<>();
    public final List<Property> properties = new ArrayList<>();
    public final List<RobberySpot> robberySpots = new ArrayList<>();

    // Pooled VFX & 3D physics debris (mobile GC-friendly!)
    public final Particle[] particles = new Particle[200];
    public final DebrisParticle[] debrisPool = new DebrisParticle[160];
    private int particleCursor = 0;
    private int debrisCursor = 0;

    public GameState state = GameState.TITLE;
    public String dialogSpeaker = "";
    public String dialogText = "";
    private Runnable dialogCallback;

    // 3D camera state
    public float camX = 1800f;
    public float camY = 1800f;
    public float camYaw = -1.57f;
    public int cameraMode = 0; // 0 = 3D ЧЕЙЗ, 1 = БЛИЗЬКО, 2 = ОГЛЯД
    public float shakeTimer = 0f;
    public float shakeMagnitude = 0f;
    public float titlePanTime = 0f;

    // Toast feedback banner
    public String toastMessage = "";
    public float toastTimer = 0f;
    public int toastColor = 0xFFFFD166;

    // Expanding noise ripple (loud crimes / robberies / explosions)
    public float noiseX, noiseY, noiseRadius, noiseMaxRadius, noiseAlpha;

    // Stats & economy timers
    public int defeatedCount = 0;
    public int hijacksCount = 0;
    public int stealthHijacksCount = 0;
    public int robberiesCount = 0;
    public float passiveIncomeTimer = 30f;

    // Input vector aligned with camera yaw
    public float inputX = 0f;
    public float inputY = 0f;

    // Live contextual interaction targets
    public Vehicle nearbyVehicle = null;
    public WorldMap.TailorShop nearbyTailor = null;
    public WorldMap.WeaponShop nearbyWeaponShop = null;
    public Property nearbyProperty = null;
    public RobberySpot nearbyRobbery = null;
    public boolean inOwnedSafeZone = false;
    public float worldTime = 0f;

    // GTA: San Andreas hijack animation & vehicle entry banner state
    public String vehicleBannerName = "";
    public String vehicleBannerPlate = "";
    public float vehicleBannerTimer = 0f;
    public Vehicle hijackVehicle = null;
    public float hijackAnimTimer = 0f;
    public float hijackAnimDuration = 0.72f;
    public boolean hijackWasStealth = false;

    private int nextEntityId = 1;
    private float policeSpawnTimer = 0f;
    private final Random rng = new Random(42);
    private final float[] tmpPos = new float[2];
    private final ConcurrentLinkedQueue<Runnable> pendingUiActions = new ConcurrentLinkedQueue<>();

    public interface UiCallback {
        void onStateChanged(GameState state);
    }

    public UiCallback uiCallback;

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
    private static final String[] COMPANY_TICKERS = {"ARC", "AET", "VLT", "STL", "GLD"};

    public GameEngine() {
        for (int i = 0; i < particles.length; i++) particles[i] = new Particle();
        for (int i = 0; i < debrisPool.length; i++) debrisPool[i] = new DebrisParticle();
        resetWorld(true);
    }

    public void enqueueAction(Runnable r) {
        pendingUiActions.add(r);
    }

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

    public void toggleAimMode() {
        if (player.currentVehicle != null) {
            showToast("Приціл доступний пішки!", 0xFF94A3B8);
            return;
        }
        player.aiming = !player.aiming;
        showToast(player.aiming ? "🎯 ПРИЦІЛ УВІМКНЕНО • Ціль: " + player.aimZone.displayName : "Приціл вимкнено",
                player.aiming ? 0xFFFFD166 : 0xFF94A3B8);
    }

    public void resetWorld(boolean keepTitle) {
        npcs.clear();
        vehicles.clear();
        projectiles.clear();
        props.clear();
        pickups.clear();
        properties.clear();
        robberySpots.clear();
        for (Particle p : particles) p.active = false;
        for (DebrisParticle d : debrisPool) d.active = false;

        player.x = 1800f;
        player.y = 1980f;
        player.vx = 0f;
        player.vy = 0f;
        player.angle = -1.57f;
        player.currentVehicle = null;
        player.airborne = false;
        player.z = 0f;
        player.vz = 0f;
        player.resetAll();

        wanted.reset();
        missions.reset();
        stockMarket.reset();

        defeatedCount = 0;
        hijacksCount = 0;
        stealthHijacksCount = 0;
        robberiesCount = 0;
        passiveIncomeTimer = 30f;
        noiseAlpha = 0f;
        shakeTimer = 0f;

        camX = player.x;
        camY = player.y;
        camYaw = -1.57f;

        spawnInitialPopulation();
        spawnPropsAndWorldEconomy();
        ensureMissionEntities();

        state = keepTitle ? GameState.TITLE : GameState.PLAYING;
        if (uiCallback != null) uiCallback.onStateChanged(state);

        if (!keepTitle) {
            showCurrentMissionIntro();
        }
    }

    public void startGame() {
        if (state == GameState.TITLE) resetWorld(false);
    }

    public void togglePause() {
        if (state == GameState.PLAYING) state = GameState.PAUSED;
        else if (state == GameState.PAUSED) state = GameState.PLAYING;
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
        if (m != null) showDialog(m.speaker, m.introDialog, null);
    }

    public void showToast(String msg, int color) {
        this.toastMessage = msg;
        this.toastColor = color;
        this.toastTimer = 3.2f;
    }

    private void spawnInitialPopulation() {
        for (int i = 0; i < 28; i++) {
            float rx = WorldMap.ROAD_CENTERS[rng.nextInt(WorldMap.ROAD_CENTERS.length)];
            float ry = 420f + rng.nextFloat() * 2760f;
            if (rng.nextBoolean()) {
                float t = rx; rx = ry; ry = t;
            }
            rx += (rng.nextBoolean() ? 1 : -1) * (WorldMap.ROAD_WIDTH * 0.5f + 16f);
            tmpPos[0] = rx;
            tmpPos[1] = ry;
            world.resolveCircleCollision(tmpPos, 18f);
            npcs.add(new Npc(nextEntityId++, Npc.Role.CIVILIAN, tmpPos[0], tmpPos[1],
                    CIV_OUTFITS[i % CIV_OUTFITS.length], CIV_HAIR[i % CIV_HAIR.length], "Житель"));
        }

        for (int i = 0; i < 14; i++) {
            boolean horizontal = (i % 2 == 0);
            float rc = WorldMap.ROAD_CENTERS[i % WorldMap.ROAD_CENTERS.length];
            float along = 520f + ((i * 397f) % 2560f);
            float x = horizontal ? along : rc + (i % 4 == 1 ? 38f : -38f);
            float y = horizontal ? rc + (i % 4 == 0 ? 38f : -38f) : along;
            float angle = horizontal ? (i % 4 == 0 ? 0f : (float) Math.PI)
                    : (i % 4 == 1 ? (float) (Math.PI * 0.5) : (float) (-Math.PI * 0.5));

            Vehicle.Type type;
            if (i % 5 == 0) type = Vehicle.Type.COUPE;
            else if (i % 4 == 0) type = Vehicle.Type.VAN;
            else type = Vehicle.Type.SEDAN;

            int ci = i % CAR_BODY_COLORS.length;
            String plate = PLATE_PREFIXES[i % PLATE_PREFIXES.length] + "-" + (110 + i * 73);
            boolean aiDriver = (i % 3 != 0);
            Vehicle v = new Vehicle(nextEntityId++, type, CAR_COLOR_NAMES[ci],
                    CAR_BODY_COLORS[ci], 0xFFE2E8F0, plate, x, y, angle, aiDriver);
            v.patrolDir = horizontal ? (i % 4 == 0 ? 0 : 2) : (i % 4 == 1 ? 1 : 3);
            if (type == Vehicle.Type.VAN) {
                v.companyTicker = COMPANY_TICKERS[i % COMPANY_TICKERS.length];
            }
            vehicles.add(v);
        }

        // Starter coupe parked near hero
        vehicles.add(new Vehicle(nextEntityId++, Vehicle.Type.COUPE, "Бурштиновий",
                0xFFD97706, 0xFFFEF08A, "ARC-007", 1730f, 1980f, -1.57f, false));

        // 2 roaming patrol police cars
        spawnPoliceCar(1080f, 1800f, 0f);
        spawnPoliceCar(2520f, 1080f, 1.57f);
    }

    private void spawnPropsAndWorldEconomy() {
        // Destructible 3D props clustered near central plaza, roads, and shops
        DestructibleProp.Kind[] ringKinds = {
                DestructibleProp.Kind.CRATE, DestructibleProp.Kind.BARREL,
                DestructibleProp.Kind.HYDRANT, DestructibleProp.Kind.LAMP,
                DestructibleProp.Kind.GLASS, DestructibleProp.Kind.FENCE
        };

        // Central plaza showcase props (immediate action within 3 seconds!)
        props.add(new DestructibleProp(nextEntityId++, DestructibleProp.Kind.CRATE, 1875f, 1925f, 0f, "ARC"));
        props.add(new DestructibleProp(nextEntityId++, DestructibleProp.Kind.CRATE, 1905f, 1925f, 12f, "GLD"));
        props.add(new DestructibleProp(nextEntityId++, DestructibleProp.Kind.BARREL, 1885f, 1885f, 0f, "ARC"));
        props.add(new DestructibleProp(nextEntityId++, DestructibleProp.Kind.BARREL, 1695f, 1895f, 0f, "AET"));
        props.add(new DestructibleProp(nextEntityId++, DestructibleProp.Kind.HYDRANT, 1710f, 1940f, 0f, null));
        props.add(new DestructibleProp(nextEntityId++, DestructibleProp.Kind.GLASS, 1935f, 1860f, 90f, "GLD"));
        props.add(new DestructibleProp(nextEntityId++, DestructibleProp.Kind.FENCE, 1660f, 1980f, 90f, null));
        props.add(new DestructibleProp(nextEntityId++, DestructibleProp.Kind.LAMP, 1880f, 2020f, 0f, null));

        // Scatter 40 more breakable props along roads & intersections
        for (int i = 0; i < 40; i++) {
            float rc = WorldMap.ROAD_CENTERS[i % WorldMap.ROAD_CENTERS.length];
            float along = 480f + ((i * 211f) % 2640f);
            boolean horiz = (i % 2 == 0);
            float side = (i % 4 < 2) ? 1f : -1f;
            float px = horiz ? along : rc + side * (WorldMap.ROAD_WIDTH * 0.5f + 18f);
            float py = horiz ? rc + side * (WorldMap.ROAD_WIDTH * 0.5f + 18f) : along;
            if (world.pointInBuilding(px, py)) continue;
            DestructibleProp.Kind kind = ringKinds[i % ringKinds.length];
            String ticker = (kind == DestructibleProp.Kind.BARREL || kind == DestructibleProp.Kind.GLASS)
                    ? COMPANY_TICKERS[i % COMPANY_TICKERS.length] : null;
            props.add(new DestructibleProp(nextEntityId++, kind, px, py, horiz ? 0f : 90f, ticker));
        }

        // 5 Purchasable Real Estate Properties (passive income every 30s + Safe Zone)
        properties.add(new Property(1, "Стара схованка", "Схованка", 1620f, 2080f, 54f, 4500, 600));
        properties.add(new Property(2, "Лавка Алхіміка", "Магазин", 2140f, 1620f, 56f, 8500, 1200));
        properties.add(new Property(3, "Неон-клуб «Етер»", "Нічний клуб", 2400f, 1980f, 62f, 18000, 2800));
        properties.add(new Property(4, "Гараж Порту Тіней", "Автомайстерня", 1080f, 2520f, 62f, 24000, 3600));
        properties.add(new Property(5, "Кристальний пентхаус", "Пентхаус", 1080f, 960f, 66f, 42000, 6500));

        // 4 Interactive Robbery Spots (Banks & Shop Cash Registers + Cashier NPCs)
        robberySpots.add(new RobberySpot(1, "Каса Ринку Сонця", false, 1885f, 1740f, 46f, 1800, 3500, "GLD"));
        robberySpots.add(new RobberySpot(2, "Банк VaultTrust (Центр)", true, 2240f, 1800f, 56f, 8000, 16000, "VLT"));
        robberySpots.add(new RobberySpot(3, "Сейф Порту Тіней", true, 960f, 2140f, 54f, 6500, 13000, "VLT"));
        robberySpots.add(new RobberySpot(4, "Ювелірна лавка", false, 2600f, 1440f, 48f, 2600, 5200, "ARC"));

        for (RobberySpot rs : robberySpots) {
            Npc cashier = new Npc(nextEntityId++, Npc.Role.CASHIER, rs.x, rs.y,
                    0xFF10B981, 0xFF1F2937, rs.isBank ? "Касир банку" : "Продавець");
            npcs.add(cashier);
        }

        // Handy starter ground pickup near hero so pickup glow is visible immediately
        pickups.add(new WorldPickup(WorldPickup.Kind.CASH, 1840f, 2005f, null, 350, 999f));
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

        for (Npc n : npcs) n.missionMarker = false;
        for (Vehicle v : vehicles) v.missionTarget = false;

        switch (m.index) {
            case 0:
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

            case 1:
                Vehicle vip = new Vehicle(nextEntityId++, Vehicle.Type.COUPE, "Смарагдовий",
                        0xFF059669, 0xFF6EE7B7, "VIP-777", 1440f, 1800f, 0f, true);
                vip.missionTarget = true;
                vip.speed = 0f;
                vip.patrolDir = 0;
                vehicles.add(vip);
                break;

            case 2:
                Vehicle van = new Vehicle(nextEntityId++, Vehicle.Type.VAN, "Сріблястий",
                        0xFF64748B, 0xFF38BDF8, "LAW-901", 2520f, 1800f, 3.14f, true);
                van.missionTarget = true;
                van.companyTicker = "STL";
                vehicles.add(van);
                break;

            case 3:
                for (int i = 0; i < 3; i++) {
                    Npc t = new Npc(nextEntityId++, Npc.Role.TARGET,
                            1040f + i * 52f, 1080f + (i == 1 ? -46f : 36f),
                            0xFF7E22CE, 0xFFE2E8F0, "Синдикат");
                    t.missionMarker = true;
                    npcs.add(t);
                }
                break;

            case 4:
                Vehicle hyper = new Vehicle(nextEntityId++, Vehicle.Type.HYPER, "Фіолетовий",
                        0xFF9333EA, 0xFFFDE047, "AET-999", 2520f, 2520f, -1.57f, true);
                hyper.missionTarget = true;
                hyper.companyTicker = "AET";
                vehicles.add(hyper);
                break;

            case 5:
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
        Runnable act;
        while ((act = pendingUiActions.poll()) != null) act.run();

        float dt = Math.min(rawDt, 0.05f);
        worldTime += dt;

        if (toastTimer > 0f) toastTimer -= dt;
        if (shakeTimer > 0f) shakeTimer -= dt;
        if (vehicleBannerTimer > 0f) vehicleBannerTimer -= dt;
        if (hijackAnimTimer > 0f) {
            hijackAnimTimer -= dt;
            if (hijackVehicle != null) {
                float progress = 1f - Math.max(0f, hijackAnimTimer / hijackAnimDuration);
                if (progress < 0.65f) {
                    hijackVehicle.targetDoorAngle = 1.18f;
                } else {
                    hijackVehicle.targetDoorAngle = 0f;
                }
            }
            if (hijackAnimTimer <= 0f && hijackVehicle != null) {
                hijackVehicle.targetDoorAngle = 0f;
                hijackVehicle = null;
            }
        }
        if (noiseAlpha > 0f) {
            noiseRadius += 520f * dt;
            noiseAlpha = Math.max(0f, noiseAlpha - dt * 1.15f);
        }

        if (state == GameState.TITLE) {
            titlePanTime += dt;
            camYaw = wrapAngle(titlePanTime * 0.22f);
            camX = 1800f + (float) Math.cos(titlePanTime * 0.22f) * 260f;
            camY = 1800f + (float) Math.sin(titlePanTime * 0.22f) * 260f;
            updateParticles(dt);
            updateDebris(dt);
            updateVehicles(dt);
            return;
        }

        if (state != GameState.PLAYING) return;

        ensureMissionEntities();
        player.updateTimers(dt);

        updatePlayerMovement(dt);
        updateVehicles(dt);
        updateNpcs(dt);
        updateProjectiles(dt);
        updatePropsAndPickups(dt);
        updateParticles(dt);
        updateDebris(dt);
        updateEconomyAndStocks(dt);
        updateWantedAndPoliceSpawning(dt);
        updateContextualTargets();
        updateMissionProgress();

        // Smooth camera follow & chase yaw when driving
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
            player.aiming = false;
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
                float turnStep = Math.max(-turnRate * dt, Math.min(turnRate * dt, diff));
                v.angle += turnStep;
                v.steerAngle = Math.max(-0.45f, Math.min(0.45f, diff * 0.65f));
                v.braking = Math.abs(diff) > 1.8f && Math.abs(v.speed) > 90f;

                float boost = player.isSuperSpeed() ? 1.35f : 1.0f;
                float targetSpeed = v.type.maxSpeed * mag * boost * (v.braking ? 0.35f : 1.0f);
                v.speed += (targetSpeed - v.speed) * Math.min(1f, dt * 4.5f);

                // Tire drift smoke when carving hard corners at high speed!
                if (Math.abs(diff) > 0.48f && Math.abs(v.speed) > 190f && rng.nextFloat() < dt * 16f) {
                    float cos = (float) Math.cos(v.angle), sin = (float) Math.sin(v.angle);
                    float bx = v.x - cos * (v.type.length * 0.32f);
                    float by = v.y - sin * (v.type.length * 0.32f);
                    spawnParticle(bx, by, -cos * 25f, -sin * 25f, 0.48f, 11f, 0xFFE5E7EB, null, false);
                }
            } else {
                v.steerAngle *= 0.85f;
                v.braking = Math.abs(v.speed) > 65f;
                v.speed *= (float) Math.pow(0.18, dt);
                if (Math.abs(v.speed) < 8f) v.speed = 0f;
            }
            // Subtle rear exhaust puff while idling/cruising
            if (v.exhaustTimer <= 0f) {
                v.exhaustTimer = Math.abs(v.speed) > 120f ? 0.08f : 0.28f;
                float cos = (float) Math.cos(v.angle), sin = (float) Math.sin(v.angle);
                spawnParticle(v.x - cos * (v.type.length * 0.48f), v.y - sin * (v.type.length * 0.48f),
                        -cos * 18f, -sin * 18f, 0.32f, 5.5f, 0xFFD1D5DB, null, false);
            }
            player.x = v.x;
            player.y = v.y;
            player.angle = v.angle;
            return;
        }

        // On-foot movement (respects superspeed, aiming slow, and 60% leg-injury limp!)
        float baseSpeed = 225f * player.getSpeedMultiplier();
        float mag = (float) Math.sqrt(inputX * inputX + inputY * inputY);
        if (mag > 0.05f) {
            float nx = inputX / Math.max(1f, mag);
            float ny = inputY / Math.max(1f, mag);
            player.vx = nx * baseSpeed * Math.min(1f, mag);
            player.vy = ny * baseSpeed * Math.min(1f, mag);
            player.angle = player.aiming ? camYaw : (float) Math.atan2(ny, nx);

            if (player.isSuperSpeed() && player.speedTrailTimer <= 0f) {
                player.speedTrailTimer = 0.05f;
                spawnParticle(player.x, player.y, -nx * 40f, -ny * 40f, 0.35f, 12f, 0xFFFACC15, null, false);
            }
        } else {
            player.vx = 0f;
            player.vy = 0f;
            if (player.aiming) player.angle = camYaw;
        }

        boolean wasAirborne = player.airborne;
        player.x += player.vx * dt;
        player.y += player.vy * dt;

        tmpPos[0] = player.x;
        tmpPos[1] = player.y;
        world.resolveCircleCollision(tmpPos, player.radius);
        player.x = tmpPos[0];
        player.y = tmpPos[1];

        if (wasAirborne && !player.airborne) {
            triggerScreenShake(0.22f, 9f);
            spawnRing(player.x, player.y, 130f, 0xFF38BDF8);
            damagePropsInRadius(player.x, player.y, 125f, 65f);
            for (Npc n : npcs) {
                if (n.isIncapacitated() || n.role == Npc.Role.INFORMANT) continue;
                float d = dist(player.x, player.y, n.x, n.y);
                if (d < 130f) {
                    applyNpcZonalHit(n, 32f, HitZone.LEG);
                    float dx = (n.x - player.x) / Math.max(1f, d);
                    float dy = (n.y - player.y) / Math.max(1f, d);
                    n.x += dx * 28f;
                    n.y += dy * 28f;
                }
            }
        }
    }

    private void updateVehicles(float dt) {
        for (Vehicle v : vehicles) {
            v.updateAnimation(dt);
            if (v.wrecked) {
                if (!v.wreckageReported) {
                    v.wreckageReported = true;
                    stockMarket.onVehicleDestroyed(v.companyTicker);
                    spawnDebrisBurst(v.x, v.y, 18f, 0xFF334155, 10, false);
                }
                v.speed *= (float) Math.pow(0.1, dt);
                v.vx = (float) Math.cos(v.angle) * v.speed;
                v.vy = (float) Math.sin(v.angle) * v.speed;
                continue;
            }

            v.sirenPhase += dt * 7f;
            if (v.telekinesisActive) {
                v.telekinesisTimer -= dt;
                v.zHeight = Math.min(34f, v.zHeight + dt * 110f);
                if (v.telekinesisTimer <= 0f) v.telekinesisActive = false;
            } else if (v.zHeight > 0f) {
                v.zHeight = Math.max(0f, v.zHeight - dt * 120f);
            }

            if (v.driverSleeping) {
                v.speed *= (float) Math.pow(0.08, dt);
                v.driverSleepTimer -= dt;
                if (rng.nextFloat() < dt * 1.4f) {
                    spawnParticle(v.x, v.y - 16f, 8f, -26f, 1.0f, 14f, 0xFFC4B5FD, "Z", false);
                }
                if (v.driverSleepTimer <= 0f) v.driverSleeping = false;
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

            // Vehicle ramming destructible props!
            float absSpeed = Math.abs(v.speed);
            if (absSpeed > 75f && (v.playerDriven || v.telekinesisActive)) {
                for (DestructibleProp p : props) {
                    if (!p.intact) continue;
                    if (dist(v.x, v.y, p.x, p.y) < v.getCollisionRadius() + p.getCollisionRadius()) {
                        damageProp(p, Math.max(40f, absSpeed * 0.35f));
                        v.speed *= 0.85f;
                    }
                }
            }

            // Vehicle vs NPC collisions (hits legs!)
            if (absSpeed > 110f && (v.playerDriven || v.telekinesisActive)) {
                for (Npc n : npcs) {
                    if (!n.alive || n.role == Npc.Role.INFORMANT || n.state == Npc.State.DOWNED) continue;
                    if (dist(v.x, v.y, n.x, n.y) < v.getCollisionRadius() + n.radius) {
                        applyNpcZonalHit(n, absSpeed * 0.28f, HitZone.LEG);
                        n.x += (float) Math.cos(v.angle) * 26f;
                        n.y += (float) Math.sin(v.angle) * 26f;
                        if (v.playerDriven && (n.role == Npc.Role.CIVILIAN || n.role == Npc.Role.POLICE)) {
                            reportWitnessedCrime(v.x, v.y, 1, "Наїзд авто", v);
                        }
                    }
                }
            }

            // Telekinesis flying car collision
            if (v.telekinesisActive && absSpeed > 240f) {
                for (Vehicle other : vehicles) {
                    if (other == v || other.wrecked) continue;
                    if (dist(v.x, v.y, other.x, other.y) < v.getCollisionRadius() + other.getCollisionRadius()) {
                        other.damage(95f);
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
                if (matches && wanted.activelyRecognized && v.aiTurnTimer <= 0f) {
                    v.aiTurnTimer = 1.6f;
                    fireProjectile(Projectile.Kind.POLICE_BOLT, v.x, v.y, player.x, player.y,
                            360f, 9f, 1.4f, false, 0xFF38BDF8, HitZone.TORSO);
                }
            }
            if (v.aiTurnTimer > 0f) v.aiTurnTimer -= dt;
            return;
        }

        v.sirenOn = false;
        float cruise = v.missionTarget ? 0f : 125f;
        if (cruise == 0f) {
            v.speed *= (float) Math.pow(0.15, dt);
            return;
        }
        v.speed += (cruise - v.speed) * Math.min(1f, dt * 2.5f);
        v.aiTurnTimer -= dt;
        if (v.aiTurnTimer <= 0f) {
            for (float rc : WorldMap.ROAD_CENTERS) {
                if (Math.abs(v.x - rc) < 35f && Math.abs(v.y - WorldMap.ROAD_CENTERS[Math.floorMod((int) (v.y / 720f), WorldMap.ROAD_CENTERS.length)]) < 35f) {
                    if (rng.nextFloat() < 0.35f) v.patrolDir = (v.patrolDir + (rng.nextBoolean() ? 1 : 3)) % 4;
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
            n.updateInjuryTimers(dt);
            if (!n.alive) {
                n.downedTimer -= dt;
                if (n.downedTimer <= 0f && n.role != Npc.Role.TARGET && n.role != Npc.Role.BOSS && n.role != Npc.Role.CASHIER) {
                    it.remove();
                }
                continue;
            }
            if (n.attackCooldown > 0f) n.attackCooldown -= dt;

            if (n.role == Npc.Role.INFORMANT || n.role == Npc.Role.CASHIER) {
                n.angle = (float) Math.atan2(player.y - n.y, player.x - n.x);
                continue;
            }

            if (n.state == Npc.State.SLEEPING) {
                n.sleepTimer -= dt;
                if (rng.nextFloat() < dt * 1.4f) {
                    spawnParticle(n.x, n.y - 12f, 6f, -24f, 1.0f, 14f, 0xFFC4B5FD, "Z", false);
                }
                if (n.sleepTimer <= 0f) n.state = Npc.State.WANDER;
                continue;
            }

            if (n.state == Npc.State.MIND_CONTROLLED) {
                n.mindControlTimer -= dt;
                updateMindControlledNpc(n, dt);
                if (n.mindControlTimer <= 0f) {
                    n.state = (n.role == Npc.Role.POLICE) ? Npc.State.CHASE_PLAYER : Npc.State.WANDER;
                }
                continue;
            }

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
            float spdMul = n.getSpeedMultiplier();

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
                    if (distToPlayer > (n.disarmed ? 42f : 170f)) {
                        moveNpc(n, (float) Math.cos(a) * n.speed * spdMul * dt, (float) Math.sin(a) * n.speed * spdMul * dt);
                    }
                    if (n.kneelTimer <= 0f && n.attackCooldown <= 0f) {
                        if (n.disarmed) {
                            // Disarmed enemy falls back to melee brawl!
                            if (distToPlayer < 65f) {
                                n.attackCooldown = 1.2f;
                                player.applyZonalDamage(6f, HitZone.TORSO);
                                spawnBurst(player.x, player.y, 0xFFFFD166, 4);
                            }
                        } else if (distToPlayer < 390f) {
                            n.attackCooldown = (n.role == Npc.Role.BOSS) ? 1.0f : 1.75f;
                            float dmg = (n.role == Npc.Role.BOSS) ? 14f : 8f;
                            int col = (n.role == Npc.Role.POLICE) ? 0xFF38BDF8 : 0xFFEF4444;
                            HitZone targetZone = HitZone.values()[rng.nextInt(10) < 2 ? HitZone.ARM.ordinal()
                                    : (rng.nextInt(10) < 3 ? HitZone.LEG.ordinal()
                                    : (rng.nextInt(10) < 1 ? HitZone.HEAD.ordinal() : HitZone.TORSO.ordinal()))];
                            fireProjectile(Projectile.Kind.POLICE_BOLT, n.x, n.y, player.x, player.y,
                                    350f, dmg, 1.35f, false, col, targetZone);
                        }
                    }
                } else if (n.state == Npc.State.SEARCHING && wanted.hasLastSeen) {
                    float sd = dist(n.x, n.y, n.searchX, n.searchY);
                    if (sd > 60f) {
                        float a = (float) Math.atan2(n.searchY - n.y, n.searchX - n.x);
                        n.angle = a;
                        moveNpc(n, (float) Math.cos(a) * n.speed * 0.7f * spdMul * dt, (float) Math.sin(a) * n.speed * 0.7f * spdMul * dt);
                    }
                } else {
                    wanderNpc(n, dt, spdMul);
                }
            } else if (n.state == Npc.State.FLEE) {
                float a = (float) Math.atan2(n.y - player.y, n.x - player.x);
                n.angle = a;
                moveNpc(n, (float) Math.cos(a) * n.speed * 1.45f * spdMul * dt, (float) Math.sin(a) * n.speed * 1.45f * spdMul * dt);
                n.stateTimer -= dt;
                if (n.stateTimer <= 0f && distToPlayer > 360f) n.state = Npc.State.WANDER;
            } else {
                wanderNpc(n, dt, spdMul);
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
        float spd = 145f * ally.getSpeedMultiplier();
        if (nearestEnemy != null) {
            float a = (float) Math.atan2(nearestEnemy.y - ally.y, nearestEnemy.x - ally.x);
            ally.angle = a;
            if (best > 140f) moveNpc(ally, (float) Math.cos(a) * spd * dt, (float) Math.sin(a) * spd * dt);
            if (ally.attackCooldown <= 0f) {
                ally.attackCooldown = 0.85f;
                fireProjectile(Projectile.Kind.ALLY_BOLT, ally.x, ally.y, nearestEnemy.x, nearestEnemy.y,
                        440f, 26f, 1.2f, true, 0xFFF472B6, HitZone.TORSO);
            }
        } else {
            float d = dist(ally.x, ally.y, player.x, player.y);
            if (d > 90f) {
                float a = (float) Math.atan2(player.y - ally.y, player.x - ally.x);
                ally.angle = a;
                moveNpc(ally, (float) Math.cos(a) * spd * dt, (float) Math.sin(a) * spd * dt);
            }
        }
    }

    private void wanderNpc(Npc n, float dt, float spdMul) {
        n.wanderTimer -= dt;
        if (n.wanderTimer <= 0f) {
            n.wanderTimer = 1.8f + rng.nextFloat() * 2.5f;
            n.angle = rng.nextFloat() * (float) (Math.PI * 2);
        }
        moveNpc(n, (float) Math.cos(n.angle) * n.speed * 0.55f * spdMul * dt,
                (float) Math.sin(n.angle) * n.speed * 0.55f * spdMul * dt);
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
                } else if (p.kind == Projectile.Kind.ROCKET) {
                    explodeAt(p.x, p.y, 135f, p.damage, 0xFFEF4444, true);
                }
                it.remove();
                continue;
            }

            if (p.kind == Projectile.Kind.METEOR) {
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                if (rng.nextFloat() < 0.7f) spawnParticle(p.x, p.y, -p.vx * 0.1f, -p.vy * 0.1f, 0.35f, 10f, 0xFFFF9F1C, null, false);
                continue;
            }

            p.x += p.vx * dt;
            p.y += p.vy * dt;

            if ((p.kind == Projectile.Kind.FIREBALL || p.kind == Projectile.Kind.ROCKET) && rng.nextFloat() < 0.7f) {
                spawnParticle(p.x, p.y, 0f, 0f, 0.25f, 7f, 0xFFFDBA74, null, false);
            }

            if (world.pointInBuilding(p.x, p.y)) {
                if (p.explosive) explodeAt(p.x, p.y, 105f, p.damage, p.color, true);
                else spawnBurst(p.x, p.y, p.color, 5);
                it.remove();
                continue;
            }

            // Destructible props hit!
            boolean propHit = false;
            for (DestructibleProp dp : props) {
                if (!dp.intact) continue;
                if (dist(p.x, p.y, dp.x, dp.y) < p.radius + dp.getCollisionRadius()) {
                    if (p.explosive) explodeAt(p.x, p.y, 115f, p.damage, p.color, true);
                    else damageProp(dp, p.damage);
                    propHit = true;
                    break;
                }
            }
            if (propHit) {
                it.remove();
                continue;
            }

            if (p.fromPlayer) {
                boolean hit = false;
                for (Npc n : npcs) {
                    if (!n.alive || n.role == Npc.Role.INFORMANT || n.state == Npc.State.MIND_CONTROLLED) continue;
                    if (dist(p.x, p.y, n.x, n.y) < p.radius + n.radius + 4f) {
                        if (p.explosive) {
                            explodeAt(p.x, p.y, 115f, p.damage, p.color, true);
                        } else {
                            // Threatening/shooting a cashier triggers robbery!
                            if (n.role == Npc.Role.CASHIER) {
                                triggerRobberyNear(n.x, n.y);
                            } else {
                                applyNpcZonalHit(n, p.damage, p.preferredZone);
                            }
                        }
                        hit = true;
                        break;
                    }
                }
                if (!hit) {
                    for (Vehicle v : vehicles) {
                        if (v == player.currentVehicle || v.wrecked) continue;
                        if (dist(p.x, p.y, v.x, v.y) < p.radius + v.getCollisionRadius()) {
                            if (p.explosive) explodeAt(p.x, p.y, 115f, p.damage, p.color, true);
                            else {
                                v.damage(p.damage * 0.7f);
                                spawnDebrisBurst(p.x, p.y, 20f, v.bodyColor, 4, false);
                            }
                            hit = true;
                            break;
                        }
                    }
                }
                if (hit) it.remove();
            } else {
                float hitRadius = player.currentVehicle != null ? player.currentVehicle.getCollisionRadius() : player.radius;
                if (dist(p.x, p.y, player.x, player.y) < p.radius + hitRadius) {
                    if (player.currentVehicle != null) {
                        player.currentVehicle.damage(p.damage * 0.8f);
                    } else {
                        boolean dropped = player.applyZonalDamage(p.damage, p.preferredZone);
                        spawnBurst(player.x, player.y, p.preferredZone.fxColor, 6);
                        if (dropped) {
                            WeaponType w = player.equippedWeapon;
                            player.equippedWeapon = WeaponType.FISTS;
                            pickups.add(new WorldPickup(WorldPickup.Kind.WEAPON,
                                    player.x + 28f, player.y + 18f, w, player.getAmmo(w), 40f));
                            showToast("⚠ Влучання в РУКУ! Ви випустили «" + w.displayName + "»!", 0xFFEF4444);
                        } else if (p.preferredZone == HitZone.LEG) {
                            showToast("⚠ Влучання в НОГУ! Швидкість знижено!", 0xFF38BDF8);
                        }
                    }
                    it.remove();
                }
            }
        }
    }

    private void applyNpcZonalHit(Npc n, float damage, HitZone zone) {
        WeaponType dropped = n.applyZonalDamage(damage, zone);
        spawnBurst(n.x, n.y, zone.fxColor, zone == HitZone.HEAD ? 12 : 6);
        spawnDebrisBurst(n.x, n.y, zone.centerHeight, zone.fxColor, zone == HitZone.HEAD ? 6 : 3, true);
        if (dropped != null) {
            pickups.add(new WorldPickup(WorldPickup.Kind.WEAPON,
                    n.x + (rng.nextFloat() - 0.5f) * 32f,
                    n.y + (rng.nextFloat() - 0.5f) * 32f,
                    dropped, Math.max(8, dropped.ammoPack / 2), 60f));
            showToast("✦ ЗБРОЮ ВИБИТО: " + dropped.displayName + " (підберіть!)", 0xFFC084FC);
        }
        if (zone == HitZone.TORSO && n.alive) {
            float pushA = (float) Math.atan2(n.y - player.y, n.x - player.x);
            n.x += (float) Math.cos(pushA) * 16f;
            n.y += (float) Math.sin(pushA) * 16f;
        }
        if (!n.alive) onNpcKilled(n);
    }

    private void damageProp(DestructibleProp p, float dmg) {
        if (!p.intact) return;
        boolean broke = p.applyDamage(dmg);
        spawnBurst(p.x, p.y, p.kind.debrisColor, 5);
        if (!broke) return;

        spawnDebrisBurst(p.x, p.y, p.kind.h * 0.5f, p.kind.debrisColor, p.kind.explosive ? 14 : 9,
                p.kind == DestructibleProp.Kind.LAMP || p.kind == DestructibleProp.Kind.GLASS);

        if (p.kind == DestructibleProp.Kind.HYDRANT) {
            spawnRing(p.x, p.y, 120f, 0xFF38BDF8);
            spawnBurst(p.x, p.y, 0xFF67E8F9, 14);
        }

        if (p.kind.explosive) {
            explodeAt(p.x, p.y, 145f, 110f, 0xFFFF6B35, true);
            if (p.companyTicker != null) {
                stockMarket.applyShock(p.companyTicker, -0.07, "💥 Вибух об'єкта " + p.companyTicker + "! Акції падають.");
            }
        } else {
            // Chance to drop money, ammo, or medkit!
            float roll = rng.nextFloat();
            if (roll < 0.42f) {
                pickups.add(new WorldPickup(WorldPickup.Kind.CASH, p.x, p.y, null, 180 + rng.nextInt(420), 45f));
            } else if (roll < 0.72f) {
                pickups.add(new WorldPickup(WorldPickup.Kind.AMMO, p.x, p.y, null, 24, 45f));
            } else if (roll < 0.90f) {
                pickups.add(new WorldPickup(WorldPickup.Kind.MEDKIT, p.x, p.y, null, 35, 45f));
            }
        }
    }

    private void damagePropsInRadius(float x, float y, float radius, float dmg) {
        // Snapshot avoid concurrent explosive chain issues
        for (int i = 0; i < props.size(); i++) {
            DestructibleProp dp = props.get(i);
            if (!dp.intact) continue;
            if (dist(x, y, dp.x, dp.y) <= radius) {
                damageProp(dp, dmg);
            }
        }
    }

    private void updatePropsAndPickups(float dt) {
        for (DestructibleProp dp : props) dp.update(dt);

        // Cap pickups so memory stays tiny
        while (pickups.size() > 36) pickups.remove(0);

        Iterator<WorldPickup> it = pickups.iterator();
        while (it.hasNext()) {
            WorldPickup pk = it.next();
            pk.update(dt);
            if (!pk.active) {
                it.remove();
                continue;
            }
            if (dist(player.x, player.y, pk.x, pk.y) < 42f) {
                switch (pk.kind) {
                    case WEAPON:
                        player.grantWeapon(pk.weapon, pk.value);
                        if (player.equippedWeapon == WeaponType.FISTS) player.equippedWeapon = pk.weapon;
                        showToast("Підібрано: " + pk.weapon.displayName + " (+" + pk.value + " патр.)", pk.weapon.color);
                        break;
                    case CASH:
                        player.money += pk.value;
                        showToast("+$" + pk.value, 0xFF22C55E);
                        break;
                    case AMMO:
                        WeaponType target = player.equippedWeapon.melee ? WeaponType.PISTOL : player.equippedWeapon;
                        player.grantWeapon(target, pk.value);
                        showToast("+" + pk.value + " патронів (" + target.shortLabel + ")", 0xFFFACC15);
                        break;
                    case MEDKIT:
                        player.healFull();
                        showToast("Аптечка: HP 100% і травми вилікувано!", 0xFF34D399);
                        break;
                }
                it.remove();
            }
        }
    }

    private void updateEconomyAndStocks(float dt) {
        for (RobberySpot rs : robberySpots) rs.update(dt);
        stockMarket.update(dt, wanted.stars);

        // Automatic passive income from all owned properties every 30 seconds!
        int totalIncome = 0;
        for (Property p : properties) {
            if (p.owned) totalIncome += p.incomePer30s;
        }
        if (totalIncome > 0) {
            passiveIncomeTimer -= dt;
            if (passiveIncomeTimer <= 0f) {
                passiveIncomeTimer = 30f;
                player.money += totalIncome;
                showToast("💰 Пасивний дохід з нерухомості: +$" + totalIncome, 0xFF22C55E);
            }
        } else {
            passiveIncomeTimer = 30f;
        }
    }

    private void explodeAt(float x, float y, float radius, float damage, int color, boolean loud) {
        triggerScreenShake(0.24f, 9f);
        spawnRing(x, y, radius, color);
        spawnBurst(x, y, color, 16);
        spawnBurst(x, y, 0xFFFDE047, 8);
        spawnDebrisBurst(x, y, 16f, color, 10, true);

        damagePropsInRadius(x, y, radius, damage);

        for (Npc n : npcs) {
            if (!n.alive || n.role == Npc.Role.INFORMANT) continue;
            if (dist(x, y, n.x, n.y) <= radius) {
                applyNpcZonalHit(n, damage, HitZone.TORSO);
            }
        }
        for (Vehicle v : vehicles) {
            if (v == player.currentVehicle) continue;
            if (dist(x, y, v.x, v.y) <= radius) {
                v.damage(damage * 0.85f);
            }
        }
        if (loud) {
            emitNoise(x, y, 420f);
            alertWitnessesNear(x, y, 400f, 1, "Вибух у місті");
        }
    }

    public boolean isPoliceCurrentlySeeingPlayer() {
        for (Npc n : npcs) {
            if (n.alive && n.role == Npc.Role.POLICE && !n.isIncapacitated()) {
                if (dist(n.x, n.y, player.x, player.y) < 420f) return true;
            }
        }
        for (Vehicle v : vehicles) {
            if (v.isPolice && !v.wrecked && v.hasAiDriver && !v.driverSleeping && !v.playerDriven) {
                if (dist(v.x, v.y, player.x, player.y) < 460f) return true;
            }
        }
        return false;
    }

    private void updateWantedAndPoliceSpawning(float dt) {
        // Standing inside an owned property Safe Zone rapidly clears wanted level!
        inOwnedSafeZone = false;
        for (Property pr : properties) {
            if (pr.owned && pr.contains(player.x, player.y)) {
                inOwnedSafeZone = true;
                break;
            }
        }
        if (inOwnedSafeZone && wanted.stars > 0) {
            wanted.searchTimer -= dt * 4.5f;
        }

        boolean anyPoliceCanSee = !inOwnedSafeZone && isPoliceCurrentlySeeingPlayer();
        boolean escaped = wanted.update(dt, player, anyPoliceCanSee);
        if (escaped) {
            showToast("Розшук знято! Поліція загубила слід ✓", 0xFF34D399);
            Mission.Stage st = missions.getCurrentStage();
            if (st != null && st.type == Mission.ObjectiveType.ESCAPE_POLICE) {
                handleMissionCompletion(missions.advanceStageProgress(1, player));
            }
        }

        if (wanted.stars > 0) {
            policeSpawnTimer -= dt;
            int aliveCops = 0;
            for (Npc n : npcs) if (n.alive && n.role == Npc.Role.POLICE) aliveCops++;
            int desiredCops = 2 + wanted.stars * 2;
            if (policeSpawnTimer <= 0f && aliveCops < desiredCops) {
                policeSpawnTimer = 4.2f;
                float angle = rng.nextFloat() * (float) (Math.PI * 2);
                float sx = clamp(player.x + (float) Math.cos(angle) * 580f, 120f, WorldMap.WORLD_SIZE - 120f);
                float sy = clamp(player.y + (float) Math.sin(angle) * 580f, 120f, WorldMap.WORLD_SIZE - 120f);
                tmpPos[0] = sx;
                tmpPos[1] = sy;
                world.resolveCircleCollision(tmpPos, 20f);
                npcs.add(new Npc(nextEntityId++, Npc.Role.POLICE, tmpPos[0], tmpPos[1], 0xFF1D4ED8, 0xFF0F172A, "Вартовий"));
            }
        }
    }

    private void updateContextualTargets() {
        nearbyTailor = world.getNearbyTailorShop(player.x, player.y);
        nearbyWeaponShop = world.getNearbyWeaponShop(player.x, player.y);

        nearbyProperty = null;
        for (Property p : properties) {
            if (p.contains(player.x, player.y)) {
                nearbyProperty = p;
                break;
            }
        }

        nearbyRobbery = null;
        for (RobberySpot rs : robberySpots) {
            if (rs.isAvailable() && rs.contains(player.x, player.y)) {
                nearbyRobbery = rs;
                break;
            }
        }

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
        if (s.type == Mission.ObjectiveType.REACH_POINT && dist(player.x, player.y, s.targetX, s.targetY) < 92f) {
            handleMissionCompletion(missions.advanceStageProgress(1, player));
        } else if (s.type == Mission.ObjectiveType.ESCAPE_POLICE && wanted.stars == 0) {
            handleMissionCompletion(missions.advanceStageProgress(1, player));
        }
    }

    private void onNpcKilled(Npc n) {
        defeatedCount++;
        if (n.role == Npc.Role.TARGET || n.role == Npc.Role.BOSS || n.role == Npc.Role.POLICE) {
            pickups.add(new WorldPickup(WorldPickup.Kind.CASH, n.x, n.y, null,
                    n.role == Npc.Role.BOSS ? 5000 : (150 + rng.nextInt(300)), 45f));
        }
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
        player.money += 1500;
        String rewardMsg = completed.unlockReward != null
                ? "Нова сила: " + completed.unlockReward.displayName + " • +$1500!"
                : "Місія завершена! +$1500";
        showToast("✓ " + completed.title + " • " + rewardMsg, 0xFFFFD166);

        showDialog(completed.speaker, completed.completeDialog, () -> {
            if (!missions.isFreeRoam()) showCurrentMissionIntro();
            else showToast("ВІЛЬНИЙ РЕЖИМ ВІДКРИТО!", 0xFF38BDF8);
        });
    }

    // =========================================================
    // Player Actions (Weapons, Zonal Aim, Hijack, Shops, Robbery, Powers)
    // =========================================================

    public void onPrimaryAction() {
        if (state != GameState.PLAYING) return;
        if (player.currentVehicle != null) {
            exitVehicle();
            return;
        }
        if (player.attackCooldown > 0f) return;

        WeaponType w = player.equippedWeapon;
        if (!w.melee && !player.canFireEquipped()) {
            showToast("Немає патронів! Завітайте у магазин «ЗБРОЯ» або чит «guns».", 0xFFFACC15);
            player.equippedWeapon = WeaponType.FISTS;
            w = WeaponType.FISTS;
        }

        player.attackCooldown = w.fireCooldown;
        player.attackAnimTimer = 0.16f;
        player.recoilKick = Math.min(0.24f, player.recoilKick + w.recoilKick);

        if (w.melee) {
            performMeleeAttack(w);
        } else {
            player.consumeAmmo(w);
            float aimAngle = player.aiming ? camYaw : findSoftAimAngle(player.angle, w.range, 0.72f);
            float spread = (rng.nextFloat() - 0.5f) * (player.aiming ? w.spread * 0.2f : w.spread);
            float fireA = aimAngle + spread;
            HitZone zone = player.aiming ? player.aimZone : HitZone.TORSO;
            float sx = player.x + (float) Math.cos(fireA) * 26f;
            float sy = player.y + (float) Math.sin(fireA) * 26f;
            Projectile.Kind kind = w.explosive ? Projectile.Kind.ROCKET : Projectile.Kind.BULLET;
            Projectile proj = new Projectile(kind, sx, sy,
                    (float) Math.cos(fireA) * w.projectileSpeed,
                    (float) Math.sin(fireA) * w.projectileSpeed,
                    w.explosive ? 13f : 7f, w.damage, w.range / w.projectileSpeed, true, w.color);
            proj.preferredZone = zone;
            proj.height = zone.centerHeight;
            proj.explosive = w.explosive;
            projectiles.add(proj);
            spawnBurst(sx, sy, 0xFFFEF08A, w.explosive ? 8 : 3);
            emitNoise(sx, sy, w.explosive ? 450f : 310f);
            alertWitnessesNear(sx, sy, w.explosive ? 420f : 260f, 1, "Стрілянина в місті");
        }
    }

    private void performMeleeAttack(WeaponType w) {
        float hitX = player.x + (float) Math.cos(player.angle) * (w.range * 0.65f);
        float hitY = player.y + (float) Math.sin(player.angle) * (w.range * 0.65f);
        spawnBurst(hitX, hitY, w.color, 6);

        boolean hitProp = false;
        for (DestructibleProp dp : props) {
            if (!dp.intact) continue;
            if (dist(hitX, hitY, dp.x, dp.y) < 52f + dp.getCollisionRadius()) {
                damageProp(dp, w.damage);
                hitProp = true;
            }
        }

        boolean hitNpc = false;
        HitZone zone = (w == WeaponType.BAT && rng.nextFloat() < 0.45f) ? HitZone.ARM : (player.aiming ? player.aimZone : HitZone.TORSO);
        for (Npc n : npcs) {
            if (!n.alive || n.role == Npc.Role.INFORMANT) continue;
            if (dist(hitX, hitY, n.x, n.y) < 58f) {
                if (n.role == Npc.Role.CASHIER) {
                    triggerRobberyNear(n.x, n.y);
                } else {
                    applyNpcZonalHit(n, w.damage, zone);
                }
                hitNpc = true;
            }
        }
        if (hitNpc || hitProp) {
            alertWitnessesNear(player.x, player.y, 320f, 1, "Бійка в місті");
        }
    }

    public void hijackNearest(boolean stealth) {
        if (state != GameState.PLAYING || player.currentVehicle != null) return;
        Vehicle v = nearbyVehicle;
        if (v == null) {
            showToast("Підійдіть ближче до авто!", 0xFF94A3B8);
            return;
        }
        if (stealth) {
            if (v.hasAiDriver && !v.driverSleeping && !player.isUnlocked(PowerType.SLEEP) && !player.isUnlocked(PowerType.TELEKINESIS)) {
                showToast("Для сну водія потрібна сила «Присипляння» (Місія 1 або чит all)", 0xFFC084FC);
                return;
            }
            if (v.hasAiDriver) {
                v.driverSleeping = true;
                spawnRing(v.x, v.y, 75f, 0xFFA78BFA);
                spawnParticle(v.x, v.y - 16f, 0f, -30f, 1.0f, 18f, 0xFFC4B5FD, "Zzz", false);
                showToast("💤 Тихе викрадення! Водій спить.", 0xFF34D399);
            } else {
                spawnRing(v.x, v.y, 65f, 0xFF67E8F9);
                showToast("✦ Магічний злам — " + v.type.label + " ваш без шуму!", 0xFF34D399);
            }
            hijackVehicle = v;
            hijackWasStealth = true;
            hijackAnimDuration = 0.58f;
            hijackAnimTimer = hijackAnimDuration;
            v.doorOpenAngle = 0.95f;
            v.targetDoorAngle = 0f;
            enterVehicle(v);
            hijacksCount++;
            stealthHijacksCount++;
            checkHijackMission(v, true);
        } else {
            // Classic GTA: San Andreas driver-door yank & tumble out onto the asphalt!
            v.getDriverDoorWorldPos(28f, tmpPos);
            float doorX = tmpPos[0], doorY = tmpPos[1];
            if (v.hasAiDriver) {
                Npc ejected = new Npc(nextEntityId++, v.isPolice ? Npc.Role.POLICE : Npc.Role.CIVILIAN,
                        doorX, doorY,
                        v.isPolice ? 0xFF1D4ED8 : 0xFFEA580C, 0xFF1F2937, "Водій");
                ejected.angle = v.angle + 1.57f;
                ejected.kneelTimer = 0.95f; // Tumbles onto the street before scrambling up!
                ejected.hitFlashTimer = 0.25f;
                // Angry SA drivers sometimes fight back; cops always pursue!
                boolean fightBack = !v.isPolice && rng.nextFloat() < 0.4f;
                ejected.state = (v.isPolice || fightBack) ? Npc.State.CHASE_PLAYER : Npc.State.FLEE;
                ejected.stateTimer = 10f;
                ejected.lastZoneLabel = v.isPolice ? "СТОЯТИ! LSPD!" : "ЕЙ! МОЯ ТАЧКА!";
                ejected.lastHitZoneTimer = 1.8f;
                npcs.add(ejected);

                // Dust puff & scuffle sparks at driver door
                spawnParticle(doorX, doorY, 0f, -24f, 1.3f, 15f, 0xFFFFD166, v.isPolice ? "LSPD!" : "ЕЙ!", false);
                spawnBurst(doorX, doorY, 0xFFD6D3D1, 8);
            }
            v.hasAiDriver = false;
            v.driverSleeping = false;
            v.doorOpenAngle = 1.18f; // Door flies wide open!
            v.targetDoorAngle = 1.18f;
            hijackVehicle = v;
            hijackWasStealth = false;
            hijackAnimDuration = 0.78f;
            hijackAnimTimer = hijackAnimDuration;

            triggerScreenShake(0.22f, 7.5f);
            emitNoise(v.x, v.y, 480f);
            spawnBurst(v.x, v.y, 0xFFFF9F1C, 9);
            enterVehicle(v);
            hijacksCount++;
            boolean seen = alertWitnessesNear(v.x, v.y, 480f, v.isPolice ? 2 : 1, "Гучне викрадення авто");
            if (seen) showToast("🚨 Угон " + v.type.label + "! Запам'ятали [" + v.plate + "] і образ!", 0xFFEF4444);
            else showToast("⚠ Угон " + v.type.label + "! Свідків поряд не було.", 0xFFFBBF24);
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
            if (missions.getCurrentMissionIndex() == 2) wanted.setStarsForced(player, Math.max(2, wanted.stars));
            else if (missions.getCurrentMissionIndex() == 4) wanted.setStarsForced(player, Math.max(3, wanted.stars));
            handleMissionCompletion(missions.advanceStageProgress(1, player));
        }
    }

    private void enterVehicle(Vehicle v) {
        player.aiming = false;
        v.playerDriven = true;
        v.hasAiDriver = false;
        v.sirenOn = false;
        player.currentVehicle = v;
        player.x = v.x;
        player.y = v.y;
        player.airborne = false;
        player.z = 0f;
        // Classic GTA: San Andreas vehicle name banner in bottom-right
        vehicleBannerName = v.type.label;
        vehicleBannerPlate = v.colorName + " • " + v.plate;
        vehicleBannerTimer = 2.8f;
    }

    public void exitVehicle() {
        Vehicle v = player.currentVehicle;
        if (v == null) return;
        v.playerDriven = false;
        v.braking = false;
        v.doorOpenAngle = 1.12f; // Door swings open as CJ/hero steps out
        v.targetDoorAngle = 0f;
        v.getDriverDoorWorldPos(30f, tmpPos);
        world.resolveCircleCollision(tmpPos, player.radius);
        player.x = tmpPos[0];
        player.y = tmpPos[1];
        player.currentVehicle = null;
        vehicleBannerTimer = 0f;
        showToast("Ви вийшли з " + v.type.label + " [" + v.plate + "]", 0xFFE2E8F0);
    }

    // =========================================================
    // Shops, Disguises, Properties & Robberies
    // =========================================================

    public String buyOrEquipOutfit(int outfitId) {
        Outfit o = Outfit.byId(outfitId);
        if (!player.unlockedOutfits[o.id]) {
            if (player.money < o.price) return "Недостатньо коштів ($" + o.price + ")";
            player.money -= o.price;
            player.unlockedOutfits[o.id] = true;
            if (o.armorBonus > 0) {
                player.armor = Math.min(player.maxArmor, player.armor + o.armorBonus);
            }
            stockMarket.applyShock("GLD", 0.04, null);
        }
        player.outfitId = o.id;
        boolean wiped = wanted.clearOutfitTraitsIfUnseen(player, isPoliceCurrentlySeeingPlayer());
        spawnRing(player.x, player.y, 85f, o.cloakColor);
        String msg = "Одягнуто: " + o.name + (wiped ? " • Прикмети скинуто ✓!" : "");
        showToast(msg, 0xFF67E8F9);
        return msg;
    }

    public String buyArmor() {
        if (player.money < Player.ARMOR_PRICE) return "Потрібно $" + Player.ARMOR_PRICE;
        player.money -= Player.ARMOR_PRICE;
        player.armor = player.maxArmor;
        showToast("Броню відновлено до 100%!", 0xFF38BDF8);
        return "Броня 100%!";
    }

    public String buyHelmet() {
        if (player.money < Player.HELMET_PRICE) return "Потрібно $" + Player.HELMET_PRICE;
        player.money -= Player.HELMET_PRICE;
        player.hasHelmet = true;
        player.helmetHp = 100f;
        showToast("Шолом одягнуто — захист від хедшоту!", 0xFFFFD166);
        return "Шолом одягнуто!";
    }

    public String buyOrEquipWeapon(WeaponType w) {
        if (!player.ownsWeapon(w)) {
            if (player.money < w.price) return "Потрібно $" + w.price;
            player.money -= w.price;
            player.grantWeapon(w, w.ammoPack);
        }
        player.equippedWeapon = w;
        showToast("Зброя: " + w.displayName, w.color);
        return "Активна зброя: " + w.displayName;
    }

    public String buyWeaponAmmo(WeaponType w) {
        if (w.melee) return "Не потребує патронів";
        int cost = w.getAmmoPrice();
        if (player.money < cost) return "Потрібно $" + cost;
        player.money -= cost;
        player.grantWeapon(w, w.ammoPack);
        return "+" + w.ammoPack + " патронів для " + w.shortLabel;
    }

    public String buyProperty(Property p) {
        if (p == null) return "Нерухомість не обрана.";
        if (p.owned) return "Вже у вашій власності (дохід +$" + p.incomePer30s + "/30с).";
        if (player.money < p.price) return "Потрібно $" + p.price + " (у вас $" + player.money + ")";
        player.money -= p.price;
        p.owned = true;
        spawnRing(p.x, p.y, 120f, 0xFF22C55E);
        stockMarket.applyShock("VLT", 0.05, "📈 Угода на ринку нерухомості: " + p.name);
        String msg = "✓ Куплено «" + p.name + "»! +$" + p.incomePer30s + " кожні 30 с";
        showToast(msg, 0xFF22C55E);
        return msg;
    }

    public void attemptRobbery() {
        if (nearbyRobbery == null) {
            showToast("Підійдіть до каси або сейфа банку!", 0xFF94A3B8);
            return;
        }
        executeRobbery(nearbyRobbery);
    }

    private void triggerRobberyNear(float x, float y) {
        for (RobberySpot rs : robberySpots) {
            if (rs.isAvailable() && dist(x, y, rs.x, rs.y) < 120f) {
                executeRobbery(rs);
                return;
            }
        }
    }

    private void executeRobbery(RobberySpot rs) {
        if (!rs.isAvailable()) {
            showToast("Сейф уже пограбовано! Почекайте.", 0xFF94A3B8);
            return;
        }
        int loot = rs.minLoot + rng.nextInt(Math.max(1, rs.maxLoot - rs.minLoot + 1));
        player.money += loot;
        robberiesCount++;
        rs.cooldownTimer = RobberySpot.RESPAWN_COOLDOWN;

        spawnBurst(rs.x, rs.y, 0xFF22C55E, 14);
        spawnDebrisBurst(rs.x, rs.y, 24f, 0xFFFFD166, 7, true);
        emitNoise(rs.x, rs.y, rs.isBank ? 600f : 420f);
        reportWitnessedCrime(rs.x, rs.y, rs.isBank ? 3 : 2, "Пограбування: " + rs.name, player.currentVehicle);
        stockMarket.onRobbery(rs.affectedTicker, rs.name);

        showToast("💰 ПОГРАБУВАННЯ! +$" + loot + " • Поліція виїхала!", 0xFFFFD166);
    }

    public void useTailorShop() {
        buyOrEquipOutfit(Outfit.next(player.outfitId).id);
    }

    // =========================================================
    // Superpowers (Zero Mana Cost!)
    // =========================================================

    public void castPower(PowerType type) {
        if (state != GameState.PLAYING) return;
        if (!player.isUnlocked(type)) {
            showToast("«" + type.displayName + "» заблокована! Пройди сюжет або введи чит «all».", 0xFF94A3B8);
            return;
        }
        if (!player.canCast(type)) return;
        player.markCast(type);

        switch (type) {
            case FIREBALL:
                float aimAngle = player.aiming ? camYaw : findSoftAimAngle(player.angle, 480f, 0.9f);
                float sx = player.x + (float) Math.cos(aimAngle) * 28f;
                float sy = player.y + (float) Math.sin(aimAngle) * 28f;
                Projectile fb = new Projectile(Projectile.Kind.FIREBALL, sx, sy,
                        (float) Math.cos(aimAngle) * 580f, (float) Math.sin(aimAngle) * 580f,
                        14f, 65f, 1.1f, true, 0xFFFF6B35);
                projectiles.add(fb);
                spawnBurst(sx, sy, 0xFFFDBA74, 5);
                break;
            case HIGH_JUMP:
                if (player.currentVehicle != null) {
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
                showToast("Невидимість активна (7 с)!", 0xFF67E8F9);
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
        showToast("💤 Присипляння: заснуло цілей — " + affected + "!", 0xFFC4B5FD);
    }

    private void castTelekinesis() {
        Vehicle nearest = null;
        float best = 380f;
        for (Vehicle v : vehicles) {
            if (v == player.currentVehicle || v.wrecked) continue;
            float d = dist(player.x, player.y, v.x, v.y);
            if (d < best) { best = d; nearest = v; }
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
            nearest.angle = (float) Math.atan2(player.y - nearest.y, player.x - nearest.x);
            nearest.speed = 320f;
            nearest.hasAiDriver = false;
            showToast("🌀 Телекінез притягує авто [" + nearest.plate + "]!", 0xFFC084FC);
        } else {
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
            if (d < best) { best = d; nearest = n; }
        }
        if (nearest == null) {
            showToast("Немає цілі поряд для контролю розуму!", 0xFFF472B6);
            return;
        }
        nearest.state = Npc.State.MIND_CONTROLLED;
        nearest.mindControlTimer = PowerType.MIND_CONTROL.durationSeconds;
        spawnRing(nearest.x, nearest.y, 85f, 0xFFF472B6);
        showToast("🔮 " + nearest.name + " під вашим контролем (10 с)!", 0xFFF472B6);
    }

    private void castMeteorStorm() {
        triggerScreenShake(0.35f, 12f);
        float centerX = player.x + (float) Math.cos(player.angle) * 200f;
        float centerY = player.y + (float) Math.sin(player.angle) * 200f;
        for (int i = 0; i < 5; i++) {
            float tx = centerX + (rng.nextFloat() - 0.5f) * 300f;
            float ty = centerY + (rng.nextFloat() - 0.5f) * 300f;
            float fallTime = 0.45f + i * 0.14f;
            Projectile m = new Projectile(Projectile.Kind.METEOR,
                    tx - 160f, ty - 280f, 160f / fallTime, 280f / fallTime,
                    22f, 95f, fallTime, true, 0xFFEF4444);
            m.targetX = tx;
            m.targetY = ty;
            projectiles.add(m);
        }
        emitNoise(centerX, centerY, 580f);
        showToast("☄ МЕТЕОРИТНИЙ ШТОРМ!", 0xFFEF4444);
    }

    // =========================================================
    // Witness, Particles & Pooled 3D Debris Helpers
    // =========================================================

    private void emitNoise(float x, float y, float radius) {
        noiseX = x; noiseY = y; noiseRadius = 18f; noiseMaxRadius = radius; noiseAlpha = 0.85f;
    }

    private boolean alertWitnessesNear(float x, float y, float radius, int minStars, String reason) {
        if (player.isInvisible()) return false;
        boolean witnessed = false;
        for (Npc n : npcs) {
            if (!n.alive || n.isIncapacitated() || n.state == Npc.State.MIND_CONTROLLED || n.role == Npc.Role.INFORMANT) continue;
            if (dist(x, y, n.x, n.y) <= radius) {
                witnessed = true;
                if (n.role == Npc.Role.POLICE) {
                    reportWitnessedCrime(x, y, Math.max(minStars, 1), reason, player.currentVehicle);
                } else if ((n.role == Npc.Role.CIVILIAN || n.role == Npc.Role.CASHIER) && n.state == Npc.State.WANDER) {
                    n.state = Npc.State.ALERT_CALL;
                    n.alertProgress = 0.15f;
                }
            }
        }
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
                                float speed, float damage, float life, boolean fromPlayer, int color, HitZone targetZone) {
        float a = (float) Math.atan2(ty - sy, tx - sx);
        Projectile proj = new Projectile(kind, sx, sy,
                (float) Math.cos(a) * speed, (float) Math.sin(a) * speed,
                8f, damage, life, fromPlayer, color);
        proj.preferredZone = targetZone;
        proj.height = targetZone.centerHeight;
        projectiles.add(proj);
    }

    private float findSoftAimAngle(float defaultAngle, float maxRange, float maxCone) {
        float bestAngle = defaultAngle;
        float bestScore = Float.MAX_VALUE;
        for (Npc n : npcs) {
            if (!n.alive || n.role == Npc.Role.INFORMANT || n.state == Npc.State.MIND_CONTROLLED || n.role == Npc.Role.CIVILIAN) continue;
            float d = dist(player.x, player.y, n.x, n.y);
            if (d > maxRange) continue;
            float a = (float) Math.atan2(n.y - player.y, n.x - player.x);
            if (Math.abs(wrapAngle(a - defaultAngle)) < maxCone && d < bestScore) {
                bestScore = d;
                bestAngle = a;
            }
        }
        return bestAngle;
    }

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

    public void spawnDebrisBurst(float x, float y, float z, int color, int count, boolean emissive) {
        for (int i = 0; i < count; i++) {
            DebrisParticle d = debrisPool[debrisCursor];
            debrisCursor = (debrisCursor + 1) % debrisPool.length;
            float a = rng.nextFloat() * (float) (Math.PI * 2);
            float sp = 65f + rng.nextFloat() * 180f;
            float vz = 130f + rng.nextFloat() * 210f;
            float sz = 5f + rng.nextFloat() * 7f;
            d.reset(x, y, z, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp, vz,
                    (rng.nextFloat() - 0.5f) * 480f, sz, sz * 0.8f, sz * 1.1f,
                    2.6f + rng.nextFloat() * 1.6f, color, emissive);
        }
    }

    private void updateParticles(float dt) {
        for (Particle p : particles) if (p.active) p.update(dt);
    }

    private void updateDebris(float dt) {
        for (DebrisParticle d : debrisPool) if (d.active) d.update(dt);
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
        if (missions.isFreeRoam()) return "Усі місії вже завершено — ви у Вільному режимі!";
        Mission skipped = missions.skipCurrentMission(player);
        if (skipped == null) return "Немає активної місії.";
        for (Npc n : npcs) n.missionMarker = false;
        for (Vehicle v : vehicles) v.missionTarget = false;
        wanted.reset();
        ensureMissionEntities();
        String msg = "Пропущено «" + skipped.title + "»";
        if (skipped.unlockReward != null) msg += " • Відкрито: " + skipped.unlockReward.displayName;
        if (missions.isFreeRoam()) msg += " • ВІЛЬНИЙ РЕЖИМ!";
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
        showToast("ЧИТ all: Усі 8 суперсил розблоковано!", 0xFFA855F7);
        return "Усі суперсили розблоковано (" + PowerType.values().length + "/8)!";
    }

    @Override
    public String addMillionMoney() {
        player.money += 1_000_000;
        spawnBurst(player.x, player.y, 0xFF22C55E, 14);
        showToast("ЧИТ money: +$1,000,000 на баланс!", 0xFF22C55E);
        return "Додано $1,000,000! Баланс: $" + player.money;
    }

    @Override
    public String unlockAllGuns() {
        player.unlockAllWeaponsInfinite();
        spawnRing(player.x, player.y, 110f, 0xFF38BDF8);
        showToast("ЧИТ guns: Уся зброя відкрита (∞ патронів)!", 0xFF38BDF8);
        return "Відкрито всю зброю (" + WeaponType.values().length + ") з нескінченними патронами!";
    }

    @Override
    public String unlockAllProperties() {
        for (Property p : properties) {
            p.owned = true;
            spawnRing(p.x, p.y, 100f, 0xFF22C55E);
        }
        int income = 0;
        for (Property p : properties) income += p.incomePer30s;
        showToast("ЧИТ properties: Уся нерухомість ваша (+$" + income + "/30с)!", 0xFF22C55E);
        return "Уся нерухомість відкрита (" + properties.size() + " об'єктів)! Дохід: +$" + income + "/30с.";
    }

    @Override
    public String disarmNearbyEnemies() {
        int count = 0;
        for (Npc n : npcs) {
            if (!n.alive || n.role == Npc.Role.INFORMANT || n.role == Npc.Role.CASHIER || n.role == Npc.Role.CIVILIAN) continue;
            if (dist(player.x, player.y, n.x, n.y) <= 680f) {
                WeaponType dropped = n.forceDisarm();
                if (dropped != null) {
                    pickups.add(new WorldPickup(WorldPickup.Kind.WEAPON,
                            n.x + 22f, n.y + 18f, dropped, dropped.ammoPack, 60f));
                    spawnBurst(n.x, n.y, 0xFFC084FC, 6);
                    count++;
                }
            }
        }
        showToast("ЧИТ disarm: Роззброєно ворогів поруч — " + count + "!", 0xFFC084FC);
        return "Вибито зброю у " + count + " ворогів поруч.";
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
        player.armor = player.maxArmor;
        if (player.currentVehicle != null) {
            player.currentVehicle.hp = player.currentVehicle.maxHp;
            player.currentVehicle.wrecked = false;
        }
        showToast("ЧИТ heal: HP і Броня відновлені на 100%!", 0xFF34D399);
        return "HP та броня відновлено.";
    }

    @Override
    public String cycleOutfit() {
        return buyOrEquipOutfit(Outfit.next(player.outfitId).id);
    }

    @Override
    public String spawnHyperCar() {
        float sx = player.x + (float) Math.cos(player.angle) * 95f;
        float sy = player.y + (float) Math.sin(player.angle) * 95f;
        tmpPos[0] = sx; tmpPos[1] = sy;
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

    public static float dist(float x1, float y1, float x2, float y2) {
        float dx = x2 - x1, dy = y2 - y1;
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
