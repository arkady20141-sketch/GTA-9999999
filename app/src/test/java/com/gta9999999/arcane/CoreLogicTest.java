package com.gta9999999.arcane;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.gta9999999.arcane.game.CheatConsole;
import com.gta9999999.arcane.game.GameEngine;
import com.gta9999999.arcane.game.Mission;
import com.gta9999999.arcane.game.Npc;
import com.gta9999999.arcane.game.PowerType;
import com.gta9999999.arcane.game.Vehicle;
import com.gta9999999.arcane.game.WantedSystem;

import org.junit.Test;

public class CoreLogicTest {

    @Test
    public void powersNeverConsumeManaAndAllCheatUnlocksEverything() {
        GameEngine engine = new GameEngine();
        engine.startGame();

        for (PowerType p : PowerType.values()) {
            assertEquals("Every power must have 0 mana cost", 0, p.getManaCost());
        }

        // Initially only starter powers are unlocked
        assertTrue(engine.player.isUnlocked(PowerType.FIREBALL));
        assertTrue(engine.player.isUnlocked(PowerType.HIGH_JUMP));
        assertFalse(engine.player.isUnlocked(PowerType.METEOR_STORM));

        CheatConsole.Result res = CheatConsole.execute("all", engine);
        assertTrue(res.ok);
        assertEquals(PowerType.values().length, engine.player.getUnlockedCount());
        for (PowerType p : PowerType.values()) {
            assertTrue("Expected unlocked after cheat 'all': " + p, engine.player.isUnlocked(p));
        }

        // Can cast repeatedly after cooldown expires with zero mana limit
        engine.player.updateTimers(10f);
        assertTrue(engine.player.canCast(PowerType.FIREBALL));
        engine.player.markCast(PowerType.FIREBALL);
        assertFalse(engine.player.canCast(PowerType.FIREBALL));
        engine.player.updateTimers(PowerType.FIREBALL.cooldownSeconds + 0.1f);
        assertTrue(engine.player.canCast(PowerType.FIREBALL));
    }

    @Test
    public void skipCheatCompletesMissionsAndOpensFreeRoam() {
        GameEngine engine = new GameEngine();
        engine.startGame();
        assertFalse(engine.missions.isFreeRoam());

        int total = engine.missions.getTotalMissions();
        for (int i = 0; i < total; i++) {
            Mission before = engine.missions.getCurrentMission();
            assertNotNull(before);
            CheatConsole.Result r = CheatConsole.execute(" SKIP ", engine);
            assertTrue(r.ok);
            if (before.unlockReward != null) {
                assertTrue(engine.player.isUnlocked(before.unlockReward));
            }
        }
        assertTrue(engine.missions.isFreeRoam());
    }

    @Test
    public void skipAllCheatEntersFreeRoamImmediately() {
        GameEngine engine = new GameEngine();
        engine.startGame();
        CheatConsole.Result r = CheatConsole.execute("skipall", engine);
        assertTrue(r.ok);
        assertTrue(engine.missions.isFreeRoam());
    }

    @Test
    public void wantedSystemTracksTraitsAndSupportsDisguiseAndInvisibility() {
        GameEngine engine = new GameEngine();
        engine.startGame();
        WantedSystem ws = engine.wanted;

        Vehicle stolenCar = new Vehicle(999, Vehicle.Type.COUPE, "Рубіновий",
                0xFFDC2626, 0xFFFFFFFF, "TST-777", engine.player.x, engine.player.y, 0f, false);
        engine.player.currentVehicle = stolenCar;
        ws.reportCrime(engine.player, stolenCar, engine.player.x, engine.player.y, 2, "Test hijack");

        assertEquals(2, ws.stars);
        assertEquals("TST-777", ws.knownVehiclePlate);
        assertEquals(engine.player.outfitId, ws.knownOutfitId);
        assertTrue(ws.matchesTraits(engine.player));

        // Turning invisible breaks recognition immediately
        engine.player.unlockPower(PowerType.INVISIBILITY);
        engine.player.markCast(PowerType.INVISIBILITY);
        assertFalse(ws.matchesTraits(engine.player));

        // Expire invisibility -> still matched in same outfit + same car
        engine.player.updateTimers(PowerType.INVISIBILITY.durationSeconds + 0.5f);
        assertTrue(ws.matchesTraits(engine.player));

        // Ditch car and change outfit -> police can no longer recognize!
        engine.player.currentVehicle = null;
        engine.player.cycleOutfit();
        assertFalse(ws.matchesTraits(engine.player));

        // Driving clean car while wearing new outfit -> still unrecognizable!
        Vehicle cleanCar = new Vehicle(1000, Vehicle.Type.SEDAN, "Сапфіровий",
                0xFF2563EB, 0xFFFFFFFF, "NEW-123", engine.player.x, engine.player.y, 0f, false);
        engine.player.currentVehicle = cleanCar;
        assertFalse(ws.matchesTraits(engine.player));
    }

    @Test
    public void hijackModesDifferBetweenStealthAndLoud() {
        GameEngine engine = new GameEngine();
        engine.resetWorld(false);
        engine.advanceDialog(); // dismiss intro dialog so state == PLAYING

        // Place occupied car right next to hero and a police witness nearby
        Vehicle car = new Vehicle(5001, Vehicle.Type.COUPE, "Смарагдовий",
                0xFF059669, 0xFF6EE7B7, "STE-101", engine.player.x + 25f, engine.player.y, 0f, true);
        engine.vehicles.add(car);
        Npc witness = new Npc(5002, Npc.Role.POLICE, engine.player.x + 80f, engine.player.y,
                0xFF1D4ED8, 0xFF0F172A, "Свідок");
        engine.npcs.add(witness);
        engine.nearbyVehicle = car;

        // Unlock Sleep and perform stealth magic hijack -> 0 wanted stars!
        engine.player.unlockPower(PowerType.SLEEP);
        engine.hijackNearest(true);
        assertEquals(car, engine.player.currentVehicle);
        assertEquals(0, engine.wanted.stars);
        assertEquals(1, engine.stealthHijacksCount);

        // Exit and perform loud hijack -> witness alerts police & plate is memorized!
        engine.exitVehicle();
        car.hasAiDriver = true;
        car.driverSleeping = false;
        engine.nearbyVehicle = car;
        engine.hijackNearest(false);
        assertTrue("Loud hijack with nearby officer should trigger wanted stars", engine.wanted.stars >= 1);
        assertEquals("STE-101", engine.wanted.knownVehiclePlate);
    }

    @Test
    public void unknownCheatReturnsError() {
        GameEngine engine = new GameEngine();
        CheatConsole.Result r = CheatConsole.execute("iddqd", engine);
        assertFalse(r.ok);
    }

    @Test
    public void cameraModesAndOrbitWrapProperly() {
        GameEngine engine = new GameEngine();
        assertEquals(0, engine.cameraMode);
        assertEquals("3D", engine.getCameraModeLabel());
        engine.cycleCameraMode();
        assertEquals(1, engine.cameraMode);
        assertEquals("БЛИЗ", engine.getCameraModeLabel());
        engine.cycleCameraMode();
        assertEquals(2, engine.cameraMode);
        assertEquals("ОГЛ", engine.getCameraModeLabel());
        engine.cycleCameraMode();
        assertEquals(0, engine.cameraMode);

        engine.orbitCamera(10f);
        assertTrue("camYaw must stay within [-PI, PI]",
                engine.camYaw >= -Math.PI && engine.camYaw <= Math.PI);
    }
}
