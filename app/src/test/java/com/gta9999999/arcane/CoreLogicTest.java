package com.gta9999999.arcane;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.gta9999999.arcane.game.CheatConsole;
import com.gta9999999.arcane.game.DebrisParticle;
import com.gta9999999.arcane.game.DestructibleProp;
import com.gta9999999.arcane.game.GameEngine;
import com.gta9999999.arcane.game.HitZone;
import com.gta9999999.arcane.game.Mission;
import com.gta9999999.arcane.game.Npc;
import com.gta9999999.arcane.game.PowerType;
import com.gta9999999.arcane.game.Property;
import com.gta9999999.arcane.game.RobberySpot;
import com.gta9999999.arcane.game.StockMarket;
import com.gta9999999.arcane.game.Vehicle;
import com.gta9999999.arcane.game.WantedSystem;
import com.gta9999999.arcane.game.WeaponType;
import com.gta9999999.arcane.game.WorldPickup;

import org.junit.Test;

public class CoreLogicTest {

    @Test
    public void powersNeverConsumeManaAndAllCheatUnlocksEverything() {
        GameEngine engine = new GameEngine();
        engine.startGame();
        for (PowerType p : PowerType.values()) assertEquals(0, p.getManaCost());
        CheatConsole.Result res = CheatConsole.execute("all", engine);
        assertTrue(res.ok);
        assertEquals(PowerType.values().length, engine.player.getUnlockedCount());
    }

    @Test
    public void skipAndSkipAllCheatsWork() {
        GameEngine engine = new GameEngine();
        engine.startGame();
        int total = engine.missions.getTotalMissions();
        for (int i = 0; i < total; i++) {
            Mission before = engine.missions.getCurrentMission();
            assertNotNull(before);
            assertTrue(CheatConsole.execute(" SKIP ", engine).ok);
            if (before.unlockReward != null) assertTrue(engine.player.isUnlocked(before.unlockReward));
        }
        assertTrue(engine.missions.isFreeRoam());

        GameEngine e2 = new GameEngine();
        e2.startGame();
        assertTrue(CheatConsole.execute("skipall", e2).ok);
        assertTrue(e2.missions.isFreeRoam());
    }

    @Test
    public void zonalHitboxesHeadArmLegTorsoWorkCorrectly() {
        assertEquals(HitZone.HEAD, HitZone.resolve(44f, 0f, 1f));
        assertEquals(HitZone.LEG, HitZone.resolve(8f, 0f, 1f));
        assertEquals(HitZone.ARM, HitZone.resolve(28f, 10f, 1f));
        assertEquals(HitZone.TORSO, HitZone.resolve(28f, 2f, 1f));

        // ARM hit disarms armed NPC & returns dropped weapon
        Npc bandit = new Npc(1, Npc.Role.TARGET, 0, 0, 0xFFFF0000, 0xFF000000, "Бандит");
        assertEquals(WeaponType.ASSAULT, bandit.equippedWeapon);
        WeaponType dropped = bandit.applyZonalDamage(20f, HitZone.ARM);
        assertEquals(WeaponType.ASSAULT, dropped);
        assertTrue(bandit.disarmed);
        assertEquals(WeaponType.FISTS, bandit.equippedWeapon);

        // LEG hit drops to knee and reduces speed by 65%
        bandit.applyZonalDamage(20f, HitZone.LEG);
        assertTrue(bandit.limping);
        assertTrue(bandit.kneelTimer > 0f);
        assertEquals(0f, bandit.getSpeedMultiplier(), 0.001f);
        bandit.updateInjuryTimers(2.0f);
        assertEquals(0.35f, bandit.getSpeedMultiplier(), 0.001f);

        // HEAD hit without helmet is instant lethal critical!
        assertFalse(bandit.hasHelmet);
        bandit.applyZonalDamage(10f, HitZone.HEAD);
        assertFalse(bandit.alive);

        // HEAD hit WITH helmet absorbs damage and survives!
        Npc cop = new Npc(2, Npc.Role.POLICE, 0, 0, 0xFF0000FF, 0xFF000000, "Вартовий");
        assertTrue(cop.hasHelmet);
        cop.applyZonalDamage(25f, HitZone.HEAD);
        assertTrue(cop.alive);
        assertEquals(WeaponType.PISTOL, cop.forceDisarm());
        assertNull(cop.forceDisarm());
    }

    @Test
    public void clothingDisguiseResetsPoliceTraitsWhenUnseen() {
        GameEngine engine = new GameEngine();
        engine.startGame();
        WantedSystem ws = engine.wanted;
        ws.reportCrime(engine.player, null, engine.player.x, engine.player.y, 2, "Test");
        assertTrue(ws.matchesTraits(engine.player));

        // Clear traits when changing outfit outside police sight
        boolean wiped = ws.clearOutfitTraitsIfUnseen(engine.player, false);
        assertTrue(wiped);
        assertEquals(-1, ws.knownOutfitId);
        assertTrue(ws.disguisedFromPolice);
        assertFalse(ws.matchesTraits(engine.player));
    }

    @Test
    public void destructiblePropsAndDebrisPhysicsWork() {
        DestructibleProp barrel = new DestructibleProp(1, DestructibleProp.Kind.BARREL, 100f, 100f, 0f, "ARC");
        assertTrue(barrel.intact);
        assertTrue(barrel.applyDamage(50f));
        assertFalse(barrel.intact);
        barrel.update(46f);
        assertTrue(barrel.intact);

        DebrisParticle d = new DebrisParticle();
        d.reset(0, 0, 20f, 10f, 0f, 100f, 90f, 6f, 6f, 6f, 3f, 0xFFFF0000, false);
        for (int i = 0; i < 62; i++) d.update(0.05f);
        assertFalse(d.active);
    }

    @Test
    public void fourNewCheatsWorkMoneyGunsPropertiesDisarm() {
        GameEngine engine = new GameEngine();
        engine.resetWorld(false);
        engine.advanceDialog();

        int startMoney = engine.player.money;
        assertTrue(CheatConsole.execute("money", engine).ok);
        assertEquals(startMoney + 1_000_000, engine.player.money);

        assertTrue(CheatConsole.execute("guns", engine).ok);
        assertTrue(engine.player.infiniteAmmo);
        for (WeaponType w : WeaponType.values()) {
            assertTrue(engine.player.ownsWeapon(w));
        }

        assertTrue(CheatConsole.execute("properties", engine).ok);
        for (Property p : engine.properties) assertTrue(p.owned);

        // Place armed enemy right beside player and run "disarm"
        Npc target = new Npc(9001, Npc.Role.TARGET, engine.player.x + 60f, engine.player.y,
                0xFFFF0000, 0xFF000000, "Ворог");
        engine.npcs.add(target);
        int pickupsBefore = engine.pickups.size();
        assertTrue(CheatConsole.execute("disarm", engine).ok);
        assertTrue(target.disarmed);
        assertEquals(WeaponType.FISTS, target.equippedWeapon);
        assertTrue("Disarm should drop physical weapon pickup", engine.pickups.size() > pickupsBefore);
        boolean foundWeapon = false;
        for (WorldPickup pk : engine.pickups) {
            if (pk.kind == WorldPickup.Kind.WEAPON && pk.weapon == WeaponType.ASSAULT) foundWeapon = true;
        }
        assertTrue(foundWeapon);
    }

    @Test
    public void robberyPassiveIncomeAndStockMarketReactToChaos() {
        GameEngine engine = new GameEngine();
        engine.resetWorld(false);
        engine.advanceDialog();

        // Buy first property & confirm passive income after 30s
        engine.player.money = 10_000;
        Property p = engine.properties.get(0);
        engine.buyProperty(p);
        assertTrue(p.owned);
        int cashAfterBuy = engine.player.money;
        engine.passiveIncomeTimer = 0.01f;
        engine.update(0.05f);
        assertEquals(cashAfterBuy + p.incomePer30s, engine.player.money);

        // Stock market buy/sell & bank robbery shock
        StockMarket.Stock vlt = engine.stockMarket.find("VLT");
        double vltBefore = vlt.price;
        assertTrue(engine.stockMarket.buy(engine.player, "VLT", 5));
        assertEquals(5, vlt.sharesOwned);

        RobberySpot bank = engine.robberySpots.get(1); // VaultTrust Bank
        engine.nearbyRobbery = bank;
        engine.attemptRobbery();
        assertTrue(engine.wanted.stars >= 3);
        assertTrue("Bank stock should drop after robbery", vlt.price < vltBefore);
        assertTrue(engine.stockMarket.sell(engine.player, "VLT", 5));
        assertEquals(0, vlt.sharesOwned);
    }

    @Test
    public void hijackModesAndCameraModesWork() {
        GameEngine engine = new GameEngine();
        engine.resetWorld(false);
        engine.advanceDialog();
        Vehicle car = new Vehicle(5001, Vehicle.Type.COUPE, "Смарагдовий",
                0xFF059669, 0xFF6EE7B7, "STE-101", engine.player.x + 25f, engine.player.y, 0f, true);
        engine.vehicles.add(car);
        engine.npcs.add(new Npc(5002, Npc.Role.POLICE, engine.player.x + 80f, engine.player.y,
                0xFF1D4ED8, 0xFF0F172A, "Свідок"));
        engine.nearbyVehicle = car;
        engine.player.unlockPower(PowerType.SLEEP);
        engine.hijackNearest(true);
        assertEquals(0, engine.wanted.stars);

        engine.exitVehicle();
        car.hasAiDriver = true;
        car.driverSleeping = false;
        engine.nearbyVehicle = car;
        engine.hijackNearest(false);
        assertTrue(engine.wanted.stars >= 1);
        assertTrue("Door should fly open on loud hijack", car.doorOpenAngle > 0.8f);
        assertEquals("INFERNUS", engine.vehicleBannerName);
        assertTrue(engine.vehicleBannerTimer > 0f);
        assertTrue(engine.hijackAnimTimer > 0f);
        // Step past hijack animation -> door closes smoothly
        for (int i = 0; i < 30; i++) engine.update(0.05f);
        assertEquals(0f, car.targetDoorAngle, 0.01f);

        assertEquals("3D", engine.getCameraModeLabel());
        engine.cycleCameraMode();
        assertEquals("БЛИЗ", engine.getCameraModeLabel());
        engine.orbitCamera(12f);
        assertTrue(engine.camYaw >= -Math.PI && engine.camYaw <= Math.PI);
    }
}
