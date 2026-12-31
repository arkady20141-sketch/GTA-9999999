package com.gta9999999.arcane.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import com.gta9999999.arcane.game.GameEngine;
import com.gta9999999.arcane.game.GameState;
import com.gta9999999.arcane.game.HitZone;
import com.gta9999999.arcane.game.Mission;
import com.gta9999999.arcane.game.Npc;
import com.gta9999999.arcane.game.Outfit;
import com.gta9999999.arcane.game.Particle;
import com.gta9999999.arcane.game.PowerType;
import com.gta9999999.arcane.game.Property;
import com.gta9999999.arcane.game.RobberySpot;
import com.gta9999999.arcane.game.Vehicle;
import com.gta9999999.arcane.game.WeaponType;
import com.gta9999999.arcane.game.WorldMap;
import com.gta9999999.arcane.gl.GLRenderer3D;

/**
 * Transparent 2D HUD & multi-touch overlay drawn cleanly on top of the 3D GLSurfaceView.
 * Renders: minimap, HP/Armor/Helmet/Cash/$∞MANA, weapon selector, Aim/Zoom crosshair + HitZone chips,
 * Wanted trait card, contextual buttons (Hijack Loud/Magic, Clothing, Weapon, Property, Robbery),
 * Phone/Stocks trigger, Cheat Console trigger, and 3D-projected labels (plates, hit-zone tags, Zzz, !).
 */
public class HudOverlayView extends View {
    public interface HostListener {
        void onOpenCheatConsole();
        void onOpenClothingShop();
        void onOpenWeaponShop();
        void onOpenPropertyDialog(Property property);
        void onOpenStockPhone();
    }

    private final GameEngine engine;
    private final GLRenderer3D renderer3D;
    private final ControlsOverlay ui = new ControlsOverlay();
    private final HostListener hostListener;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textBold = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private final float[] projXY = new float[2];

    private int orbitPointerId = -1;
    private float lastOrbitX = 0f;

    public HudOverlayView(Context context, GameEngine engine, GLRenderer3D renderer3D, HostListener hostListener) {
        super(context);
        this.engine = engine;
        this.renderer3D = renderer3D;
        this.hostListener = hostListener;

        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        text.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
        textBold.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        setBackgroundColor(Color.TRANSPARENT);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        ui.layout(w, h);
    }

    private void syncCameraRelativeInput() {
        float jx = ui.moveX, jy = ui.moveY;
        float yaw = engine.camYaw;
        float fwdX = (float) Math.cos(yaw), fwdY = (float) Math.sin(yaw);
        float rightX = -fwdY, rightY = fwdX;
        engine.inputX = fwdX * (-jy) + rightX * jx;
        engine.inputY = fwdY * (-jy) + rightY * jx;
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        syncCameraRelativeInput();

        if (engine.state == GameState.TITLE) {
            drawTitleScreen(c);
            return;
        }

        drawProjectedWorldLabels(c);
        if (engine.player.aiming && engine.player.currentVehicle == null) {
            drawAimCrosshair(c);
        }
        drawMinimap(c);
        drawTopHud(c);
        drawControls(c);
        drawVehicleBannerAndSpeedo(c);
        drawToast(c);

        if (engine.state == GameState.DIALOG) drawDialogCard(c);
        else if (engine.state == GameState.PAUSED) drawPausedOverlay(c);
        else if (engine.state == GameState.GAME_OVER) drawGameOverOverlay(c);
    }

    private void drawAimCrosshair(Canvas c) {
        float u = ui.unit;
        float cx = ui.width * 0.5f, cy = ui.height * 0.5f;
        int col = engine.player.aimZone.fxColor;
        float r = 24f * u + engine.player.recoilKick * 90f * u;

        stroke.setColor(col);
        stroke.setStrokeWidth(2.6f * u);
        c.drawCircle(cx, cy, r, stroke);
        c.drawLine(cx - r - 12f * u, cy, cx - r * 0.4f, cy, stroke);
        c.drawLine(cx + r * 0.4f, cy, cx + r + 12f * u, cy, stroke);
        c.drawLine(cx, cy - r - 12f * u, cx, cy - r * 0.4f, stroke);
        c.drawLine(cx, cy + r * 0.4f, cx, cy + r + 12f * u, stroke);
        fill.setColor(col);
        c.drawCircle(cx, cy, 3f * u, fill);

        // Hit-zone targeting selector chips
        HitZone[] vals = HitZone.values();
        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(13f * u);
        for (int i = 0; i < vals.length; i++) {
            HitZone z = vals[i];
            boolean sel = (z == engine.player.aimZone);
            RectF rc = ui.zoneChipRects[i];
            fill.setColor(sel ? withAlpha(z.fxColor, 225) : 0xCC0D1021);
            c.drawRoundRect(rc, 9f * u, 9f * u, fill);
            stroke.setColor(z.fxColor);
            stroke.setStrokeWidth(sel ? 2.5f * u : 1.5f * u);
            c.drawRoundRect(rc, 9f * u, 9f * u, stroke);
            fill.setColor(sel ? 0xFF0D1021 : z.fxColor);
            c.drawText(z.shortLabel, rc.centerX(), rc.centerY() + 4.5f * u, textBold);
        }
    }

    private void drawProjectedWorldLabels(Canvas c) {
        float u = ui.unit;
        textBold.setTextAlign(Paint.Align.CENTER);

        // Vehicle plates
        for (Vehicle v : engine.vehicles) {
            boolean show = v.missionTarget || v == engine.nearbyVehicle ||
                    (engine.wanted.knownVehiclePlate != null && engine.wanted.knownVehiclePlate.equals(v.plate));
            if (!show || !renderer3D.projectToScreen(v.x, v.y, 48f + v.zHeight, projXY)) continue;
            float sx = projXY[0], sy = projXY[1];
            fill.setColor(0xCC0D1021);
            rect.set(sx - 40f * u, sy - 16f * u, sx + 40f * u, sy + 6f * u);
            c.drawRoundRect(rect, 6f * u, 6f * u, fill);
            boolean wantedMatch = engine.wanted.knownVehiclePlate != null && engine.wanted.knownVehiclePlate.equals(v.plate);
            textBold.setTextSize(12f * u);
            fill.setColor(wantedMatch ? 0xFFFCA5A5 : 0xFFFEF08A);
            c.drawText(v.plate, sx, sy - 1f * u, textBold);
        }

        // NPC labels (Zzz, witness !, HP bars, HitZone reaction callouts!)
        for (Npc n : engine.npcs) {
            if (!n.alive) continue;
            if (n.lastHitZoneTimer > 0f && n.lastZoneLabel != null &&
                    renderer3D.projectToScreen(n.x, n.y, (n.role == Npc.Role.BOSS ? 105f : 78f), projXY)) {
                textBold.setTextSize(13.5f * u);
                fill.setColor(n.lastHitZone != null ? n.lastHitZone.fxColor : 0xFFFFD166);
                c.drawText(n.lastZoneLabel, projXY[0], projXY[1] - (1f - n.lastHitZoneTimer) * 18f * u, textBold);
            }
            if (n.state == Npc.State.SLEEPING && renderer3D.projectToScreen(n.x, n.y, 38f, projXY)) {
                textBold.setTextSize(16f * u);
                fill.setColor(0xFFC4B5FD);
                c.drawText("Zzz", projXY[0], projXY[1], textBold);
            } else if (n.state == Npc.State.ALERT_CALL && renderer3D.projectToScreen(n.x, n.y, 68f, projXY)) {
                float sx = projXY[0], sy = projXY[1];
                stroke.setColor(0xFFEF4444);
                stroke.setStrokeWidth(4f * u);
                rect.set(sx - 16f * u, sy - 16f * u, sx + 16f * u, sy + 16f * u);
                c.drawArc(rect, -90f, n.alertProgress * 360f, false, stroke);
                textBold.setTextSize(18f * u);
                fill.setColor(0xFFEF4444);
                c.drawText("!", sx, sy + 6f * u, textBold);
            }
            if ((n.role == Npc.Role.BOSS || n.role == Npc.Role.TARGET || n.hp < n.maxHp) &&
                    renderer3D.projectToScreen(n.x, n.y, n.role == Npc.Role.BOSS ? 90f : 66f, projXY)) {
                float bw = (n.role == Npc.Role.BOSS ? 56f : 36f) * u, bh = 6f * u;
                float sx = projXY[0], sy = projXY[1], ratio = Math.max(0f, n.hp / n.maxHp);
                fill.setColor(0xBB000000);
                c.drawRect(sx - bw * 0.5f, sy, sx + bw * 0.5f, sy + bh, fill);
                fill.setColor(n.role == Npc.Role.BOSS ? 0xFFFFD166 : 0xFFEF4444);
                c.drawRect(sx - bw * 0.5f, sy, sx - bw * 0.5f + bw * ratio, sy + bh, fill);
            }
        }

        // Shops / Properties / Robbery floating 3D tags
        textBold.setTextSize(12.5f * u);
        for (WorldMap.TailorShop ts : engine.world.tailorShops) {
            if (renderer3D.projectToScreen(ts.x, ts.y, 68f, projXY)) {
                fill.setColor(0xFFF5D0FE);
                c.drawText("ОДЯГ", projXY[0], projXY[1], textBold);
            }
        }
        for (WorldMap.WeaponShop ws : engine.world.weaponShops) {
            if (renderer3D.projectToScreen(ws.x, ws.y, 68f, projXY)) {
                fill.setColor(0xFFFEF08A);
                c.drawText("ЗБРОЯ", projXY[0], projXY[1], textBold);
            }
        }
        for (Property pr : engine.properties) {
            if (renderer3D.projectToScreen(pr.x, pr.y, 76f, projXY)) {
                fill.setColor(pr.owned ? 0xFF4ADE80 : 0xFFFFD166);
                c.drawText(pr.owned ? (pr.typeLabel + " ✓") : ("$" + pr.price), projXY[0], projXY[1], textBold);
            }
        }
        for (RobberySpot rs : engine.robberySpots) {
            if (rs.isAvailable() && renderer3D.projectToScreen(rs.x, rs.y, 62f, projXY)) {
                fill.setColor(0xFFFCA5A5);
                c.drawText(rs.isBank ? "БАНК $" : "КАСА $", projXY[0], projXY[1], textBold);
            }
        }
        for (Particle pt : engine.particles) {
            if (!pt.active || pt.text == null) continue;
            if (!renderer3D.projectToScreen(pt.x, pt.y, 50f + (pt.maxLife - pt.life) * 28f, projXY)) continue;
            textBold.setTextSize(pt.size * u);
            fill.setColor(withAlpha(pt.color, (int) (255 * Math.max(0f, pt.life / pt.maxLife))));
            c.drawText(pt.text, projXY[0], projXY[1], textBold);
        }
    }

    private void drawMinimap(Canvas c) {
        float u = ui.unit, mr = 64f * u, mcx = 20f * u + mr, mcy = 18f * u + mr;
        float scale = (mr * 2f) / WorldMap.WORLD_SIZE;

        c.save();
        path.reset();
        path.addCircle(mcx, mcy, mr, Path.Direction.CW);
        c.clipPath(path);
        fill.setColor(0xDD0B1020);
        c.drawCircle(mcx, mcy, mr, fill);
        float ox = mcx - mr, oy = mcy - mr;

        fill.setColor(0xFF334155);
        for (float rc : WorldMap.ROAD_CENTERS) {
            float p = rc * scale;
            c.drawRect(ox, oy + p - 2.3f * u, ox + mr * 2f, oy + p + 2.3f * u, fill);
            c.drawRect(ox + p - 2.3f * u, oy, ox + p + 2.3f * u, oy + mr * 2f, fill);
        }
        for (WorldMap.TailorShop ts : engine.world.tailorShops) {
            fill.setColor(0xFFC084FC); c.drawCircle(ox + ts.x * scale, oy + ts.y * scale, 3.6f * u, fill);
        }
        for (WorldMap.WeaponShop ws : engine.world.weaponShops) {
            fill.setColor(0xFFF59E0B); c.drawCircle(ox + ws.x * scale, oy + ws.y * scale, 3.6f * u, fill);
        }
        for (Property pr : engine.properties) {
            fill.setColor(pr.owned ? 0xFF22C55E : 0xFF86EFAC);
            c.drawCircle(ox + pr.x * scale, oy + pr.y * scale, 3.4f * u, fill);
        }
        for (RobberySpot rs : engine.robberySpots) {
            if (rs.isAvailable()) {
                fill.setColor(0xFFEF4444); c.drawCircle(ox + rs.x * scale, oy + rs.y * scale, 3.2f * u, fill);
            }
        }
        Mission.Stage s = engine.missions.getCurrentStage();
        if (s != null) {
            fill.setColor(0xFFFFD166); c.drawCircle(ox + s.targetX * scale, oy + s.targetY * scale, 5f * u, fill);
        }
        float px = ox + engine.player.x * scale, py = oy + engine.player.y * scale;
        stroke.setColor(0x9967E8F9); stroke.setStrokeWidth(2.2f * u);
        c.drawLine(px, py, px + (float) Math.cos(engine.camYaw) * 14f * u, py + (float) Math.sin(engine.camYaw) * 14f * u, stroke);
        fill.setColor(0xFFFFFFFF); c.drawCircle(px, py, 4.2f * u, fill);
        c.restore();

        stroke.setColor(engine.inOwnedSafeZone ? 0xFF22C55E : 0xAA38BDF8);
        stroke.setStrokeWidth(3f * u);
        c.drawCircle(mcx, mcy, mr, stroke);
        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(12.5f * u);
        fill.setColor(engine.inOwnedSafeZone ? 0xFF4ADE80 : 0xFFE2E8F0);
        c.drawText(engine.inOwnedSafeZone ? "БЕЗПЕЧНА ЗОНА ✓" : engine.world.getDistrictName(engine.player.x, engine.player.y),
                mcx, mcy + mr + 15f * u, textBold);
    }

    private void drawTopHud(Canvas c) {
        float u = ui.unit, hudLeft = 166f * u;
        float barW = Math.min(540f * u, ui.cheatBtn.left - hudLeft - 12f * u);

        // Mission strip
        rect.set(hudLeft, 16f * u, hudLeft + barW, 50f * u);
        fill.setColor(0xCC0D1021); c.drawRoundRect(rect, 11f * u, 11f * u, fill);
        stroke.setColor(0x88FFD166); stroke.setStrokeWidth(2f * u); c.drawRoundRect(rect, 11f * u, 11f * u, stroke);
        textBold.setTextAlign(Paint.Align.LEFT);
        textBold.setTextSize(14.5f * u);
        fill.setColor(0xFFFFD166);
        c.drawText(engine.missions.getObjectiveHudText(), hudLeft + 12f * u, 39f * u, textBold);

        // Row 2: HP | Armor | Cash | ∞ MANA | Helmet
        float y2 = 58f * u, bh = 20f * u;
        float hpW = 135f * u;
        rect.set(hudLeft, y2, hudLeft + hpW, y2 + bh);
        fill.setColor(0xBB1E293B); c.drawRoundRect(rect, 7f * u, 7f * u, fill);
        float hpR = Math.max(0f, engine.player.hp / engine.player.maxHp);
        rect.set(hudLeft, y2, hudLeft + hpW * hpR, y2 + bh);
        fill.setColor(hpR > 0.35f ? 0xFF22C55E : 0xFFEF4444); c.drawRoundRect(rect, 7f * u, 7f * u, fill);
        textBold.setTextAlign(Paint.Align.CENTER); textBold.setTextSize(11.5f * u); fill.setColor(0xFFFFFFFF);
        c.drawText("HP " + (int) engine.player.hp, hudLeft + hpW * 0.5f, y2 + 14.5f * u, textBold);

        float armX = hudLeft + hpW + 8f * u, armW = 92f * u;
        rect.set(armX, y2, armX + armW, y2 + bh);
        fill.setColor(0xBB1E293B); c.drawRoundRect(rect, 7f * u, 7f * u, fill);
        float arR = Math.max(0f, engine.player.armor / engine.player.maxArmor);
        rect.set(armX, y2, armX + armW * arR, y2 + bh);
        fill.setColor(0xFF38BDF8); c.drawRoundRect(rect, 7f * u, 7f * u, fill);
        fill.setColor(0xFFFFFFFF);
        c.drawText((engine.player.hasHelmet ? "🪖 " : "") + "БР " + (int) engine.player.armor, armX + armW * 0.5f, y2 + 14.5f * u, textBold);

        float cashX = armX + armW + 8f * u;
        rect.set(cashX, y2, cashX + 120f * u, y2 + bh);
        fill.setColor(0xCC064E3B); c.drawRoundRect(rect, 7f * u, 7f * u, fill);
        fill.setColor(0xFF4ADE80);
        c.drawText("$" + engine.player.money, rect.centerX(), y2 + 14.5f * u, textBold);

        float manaX = cashX + 128f * u;
        rect.set(manaX, y2, manaX + 94f * u, y2 + bh);
        fill.setColor(0xCC3B0764); c.drawRoundRect(rect, 7f * u, 7f * u, fill);
        fill.setColor(0xFFE9D5FF);
        c.drawText("∞ МАНА: 0", rect.centerX(), y2 + 14.5f * u, textBold);

        // Wanted & Trait Memory panel
        if (engine.wanted.stars > 0) {
            float wy = 86f * u;
            rect.set(hudLeft, wy, hudLeft + barW, wy + 42f * u);
            int bc = engine.player.isInvisible() ? 0xFF67E8F9
                    : (engine.wanted.disguisedFromPolice ? 0xFF34D399 : 0xFFEF4444);
            fill.setColor(0xDD111827); c.drawRoundRect(rect, 10f * u, 10f * u, fill);
            stroke.setColor(bc); stroke.setStrokeWidth(2.2f * u); c.drawRoundRect(rect, 10f * u, 10f * u, stroke);
            StringBuilder st = new StringBuilder();
            for (int i = 0; i < 5; i++) st.append(i < engine.wanted.stars ? "★" : "☆");
            textBold.setTextAlign(Paint.Align.LEFT); textBold.setTextSize(16f * u); fill.setColor(0xFFFACC15);
            c.drawText(st.toString(), hudLeft + 10f * u, wy + 18f * u, textBold);
            textBold.setTextSize(12f * u); fill.setColor(bc);
            c.drawText(engine.player.isInvisible() ? "НЕВИДИМИЙ ✓"
                    : (engine.wanted.disguisedFromPolice ? "ПРИКМЕТИ СКИНУТО ✓" : "РОЗШУК ЗА ПРИКМЕТАМИ!"),
                    hudLeft + 114f * u, wy + 18f * u, textBold);
            text.setTextAlign(Paint.Align.LEFT); text.setTextSize(11.5f * u); fill.setColor(0xFFE2E8F0);
            c.drawText(engine.wanted.getTraitSummary(), hudLeft + 10f * u, wy + 34f * u, text);
        }

        // Top-right Buttons: CHEAT | STOCKS | CAM | PAUSE
        textBold.setTextAlign(Paint.Align.CENTER); textBold.setTextSize(14.5f * u);
        drawTopBtn(c, ui.cheatBtn, ">_ ЧИТ", 0xDD3B0764, 0xFFC084FC, 0xFFF5D0FE, u);
        drawTopBtn(c, ui.phoneBtn, "АКЦІЇ", 0xDD064E3B, 0xFF34D399, 0xFFD1FAE5, u);
        drawTopBtn(c, ui.camBtn, engine.getCameraModeLabel(), 0xCC0F172A, 0xFF38BDF8, 0xFF67E8F9, u);
        drawTopBtn(c, ui.pauseBtn, "II", 0xCC0D1021, 0xFF94A3B8, 0xFFFFFFFF, u);

        // Weapon selector bar (right edge under top buttons)
        WeaponType eq = engine.player.equippedWeapon;
        fill.setColor(0xCC0D1021);
        c.drawRoundRect(ui.weapPrevBtn, 9f * u, 9f * u, fill);
        c.drawRoundRect(ui.weapNextBtn, 9f * u, 9f * u, fill);
        c.drawRect(ui.weapLabelRect, fill);
        stroke.setColor(eq.color); stroke.setStrokeWidth(1.8f * u);
        rect.set(ui.weapPrevBtn.left, ui.weapPrevBtn.top, ui.weapNextBtn.right, ui.weapNextBtn.bottom);
        c.drawRoundRect(rect, 9f * u, 9f * u, stroke);
        textBold.setTextSize(13f * u); fill.setColor(0xFFFFFFFF);
        c.drawText("◀", ui.weapPrevBtn.centerX(), ui.weapPrevBtn.centerY() + 5f * u, textBold);
        c.drawText("▶", ui.weapNextBtn.centerX(), ui.weapNextBtn.centerY() + 5f * u, textBold);
        String ammoTxt = eq.melee ? "" : (engine.player.infiniteAmmo ? " ∞" : " " + engine.player.getAmmo(eq));
        fill.setColor(eq.color);
        c.drawText(eq.shortLabel + ammoTxt, ui.weapLabelRect.centerX(), ui.weapLabelRect.centerY() + 5f * u, textBold);
    }

    private void drawTopBtn(Canvas c, RectF r, String label, int bg, int border, int tc, float u) {
        fill.setColor(bg); c.drawRoundRect(r, 11f * u, 11f * u, fill);
        stroke.setColor(border); stroke.setStrokeWidth(2f * u); c.drawRoundRect(r, 11f * u, 11f * u, stroke);
        fill.setColor(tc); c.drawText(label, r.centerX(), r.centerY() + 5f * u, textBold);
    }

    private void drawControls(Canvas c) {
        float u = ui.unit;
        text.setTextAlign(Paint.Align.CENTER); text.setTextSize(11f * u); fill.setColor(0x88CBD5E1);
        c.drawText("Свайп — огляд 360°", ui.width * 0.42f, ui.height - 12f * u, text);

        // Joystick
        fill.setColor(0x440F172A); c.drawCircle(ui.joyBaseX, ui.joyBaseY, ui.joyRadius, fill);
        stroke.setColor(0x8838BDF8); stroke.setStrokeWidth(3f * u); c.drawCircle(ui.joyBaseX, ui.joyBaseY, ui.joyRadius, stroke);
        fill.setColor(0xBB38BDF8); c.drawCircle(ui.joyKnobX, ui.joyKnobY, ui.joyRadius * 0.42f, fill);
        stroke.setColor(0xFFFFFFFF); stroke.setStrokeWidth(2f * u); c.drawCircle(ui.joyKnobX, ui.joyKnobY, ui.joyRadius * 0.42f, stroke);

        // Primary Fire / Exit button
        boolean driving = (engine.player.currentVehicle != null);
        fill.setColor(driving ? 0xCCF59E0B : 0xCCEF4444);
        c.drawCircle(ui.actX, ui.actY, ui.actRadius, fill);
        stroke.setColor(0xFFFFFFFF); stroke.setStrokeWidth(3f * u); c.drawCircle(ui.actX, ui.actY, ui.actRadius, stroke);
        textBold.setTextAlign(Paint.Align.CENTER); textBold.setTextSize(16f * u); fill.setColor(0xFFFFFFFF);
        c.drawText(driving ? "ВИЙТИ" : (engine.player.equippedWeapon.melee ? "УДАР" : "ВОГОНЬ"),
                ui.actX, ui.actY + 5f * u, textBold);

        // Aim / Zoom toggle button
        if (!driving) {
            fill.setColor(engine.player.aiming ? 0xDDFFD166 : 0xCC0F172A);
            c.drawCircle(ui.aimX, ui.aimY, ui.aimRadius, fill);
            stroke.setColor(engine.player.aiming ? 0xFFFFFFFF : 0xFFFFD166);
            stroke.setStrokeWidth(2.5f * u); c.drawCircle(ui.aimX, ui.aimY, ui.aimRadius, stroke);
            textBold.setTextSize(11.5f * u);
            fill.setColor(engine.player.aiming ? 0xFF0D1021 : 0xFFFFD166);
            c.drawText("ПРИЦІЛ", ui.aimX, ui.aimY + 4f * u, textBold);
        }

        // Contextual 2-option hijack buttons
        if (engine.nearbyVehicle != null && !driving) {
            fill.setColor(0xDDDC2626); c.drawCircle(ui.loudX, ui.loudY, ui.hijackRadius, fill);
            stroke.setColor(0xFFFCA5A5); stroke.setStrokeWidth(2.5f * u); c.drawCircle(ui.loudX, ui.loudY, ui.hijackRadius, stroke);
            textBold.setTextSize(12f * u); fill.setColor(0xFFFFFFFF);
            c.drawText("ГУЧНО", ui.loudX, ui.loudY + 4f * u, textBold);

            boolean canMagic = !engine.nearbyVehicle.hasAiDriver || engine.nearbyVehicle.driverSleeping ||
                    engine.player.isUnlocked(PowerType.SLEEP) || engine.player.isUnlocked(PowerType.TELEKINESIS);
            fill.setColor(canMagic ? 0xDD7C3AED : 0xAA334155); c.drawCircle(ui.magicX, ui.magicY, ui.hijackRadius, fill);
            stroke.setColor(canMagic ? 0xFF67E8F9 : 0xFF64748B); stroke.setStrokeWidth(2.5f * u); c.drawCircle(ui.magicX, ui.magicY, ui.hijackRadius, stroke);
            fill.setColor(0xFFFFFFFF); c.drawText("МАГІЯ", ui.magicX, ui.magicY + 4f * u, textBold);
        }

        // Contextual Shop / Property / Robbery button
        String ctxLabel = getContextButtonLabel();
        if (ctxLabel != null) {
            int bg = engine.nearbyRobbery != null ? 0xDDDC2626
                    : (engine.nearbyWeaponShop != null ? 0xDDD97706
                    : (engine.nearbyProperty != null ? 0xDD16A34A : 0xDDC026D3));
            fill.setColor(bg); c.drawCircle(ui.ctxX, ui.ctxY, ui.ctxRadius, fill);
            stroke.setColor(0xFFFFFFFF); stroke.setStrokeWidth(2.5f * u); c.drawCircle(ui.ctxX, ui.ctxY, ui.ctxRadius, stroke);
            textBold.setTextSize(12f * u); fill.setColor(0xFFFFFFFF);
            c.drawText(ctxLabel, ui.ctxX, ui.ctxY + 4f * u, textBold);
        }

        // 8-slot Superpower Dock
        PowerType[] powers = PowerType.values();
        for (int i = 0; i < powers.length; i++) {
            PowerType pt = powers[i];
            float px = ui.powerX[i], py = ui.powerY[i], r = ui.powerRadius;
            boolean unlocked = engine.player.isUnlocked(pt);
            boolean active = engine.player.isPowerActive(pt);
            float cdRatio = engine.player.getCooldownRatio(pt);

            fill.setColor(unlocked ? 0xDD0F172A : 0x99111827);
            c.drawCircle(px, py, r, fill);
            if (unlocked && cdRatio > 0f) {
                stroke.setColor(pt.color); stroke.setStrokeWidth(5f * u);
                rect.set(px - r, py - r, px + r, py + r);
                c.drawArc(rect, -90f, 360f * (1f - cdRatio), false, stroke);
            } else {
                stroke.setColor(active ? 0xFFFFFFFF : (unlocked ? pt.color : 0xFF475569));
                stroke.setStrokeWidth(active ? 4f * u : 2.2f * u);
                c.drawCircle(px, py, r, stroke);
            }
            textBold.setTextAlign(Paint.Align.CENTER); textBold.setTextSize(11f * u);
            fill.setColor(unlocked ? pt.color : 0xFF64748B);
            c.drawText(unlocked ? pt.shortLabel : "LOCK", px, py + 4f * u, textBold);
        }
    }

    private String getContextButtonLabel() {
        if (engine.nearbyRobbery != null) return "ГРАБ!";
        if (engine.nearbyWeaponShop != null) return "ЗБРОЯ";
        if (engine.nearbyTailor != null) return "ОДЯГ";
        if (engine.nearbyProperty != null) return engine.nearbyProperty.owned ? "БАЗА" : "КУПИТИ";
        return null;
    }

    private void drawVehicleBannerAndSpeedo(Canvas c) {
        float u = ui.unit;
        // Compact speedometer badge while driving
        if (engine.player.currentVehicle != null) {
            Vehicle v = engine.player.currentVehicle;
            int kmh = Math.round(Math.abs(v.speed) * 0.38f);
            float sx = ui.actX - 6f * u;
            float sy = ui.actY - ui.actRadius - 42f * u;
            rect.set(sx - 56f * u, sy - 20f * u, sx + 56f * u, sy + 14f * u);
            fill.setColor(0xCC0D1021);
            c.drawRoundRect(rect, 10f * u, 10f * u, fill);
            stroke.setColor(0xAAFFD166);
            stroke.setStrokeWidth(2f * u);
            c.drawRoundRect(rect, 10f * u, 10f * u, stroke);
            textBold.setTextAlign(Paint.Align.CENTER);
            textBold.setTextSize(15f * u);
            fill.setColor(0xFFFFFFFF);
            c.drawText(kmh + " KM/H", sx, sy + 2f * u, textBold);
        }

        // Classic GTA: San Andreas fading golden vehicle name banner!
        if (engine.vehicleBannerTimer > 0f && !engine.vehicleBannerName.isEmpty()) {
            float alpha = Math.min(1f, engine.vehicleBannerTimer / 0.8f);
            float bx = ui.width - 36f * u;
            float by = ui.height * 0.56f;
            textBold.setTextAlign(Paint.Align.RIGHT);

            // Dark outline drop shadow
            textBold.setTextSize(34f * u);
            fill.setColor(withAlpha(0xFF000000, (int) (210 * alpha)));
            c.drawText(engine.vehicleBannerName, bx + 2.5f * u, by + 2.5f * u, textBold);
            fill.setColor(withAlpha(0xFFFFD166, (int) (255 * alpha)));
            c.drawText(engine.vehicleBannerName, bx, by, textBold);

            textBold.setTextSize(15f * u);
            fill.setColor(withAlpha(0xFF000000, (int) (190 * alpha)));
            c.drawText(engine.vehicleBannerPlate, bx + 1.5f * u, by + 21.5f * u, textBold);
            fill.setColor(withAlpha(0xFFF8FAFC, (int) (240 * alpha)));
            c.drawText(engine.vehicleBannerPlate, bx, by + 20f * u, textBold);
        }
    }

    private void drawToast(Canvas c) {
        if (engine.toastTimer <= 0f || engine.toastMessage.isEmpty()) return;
        float u = ui.unit;
        textBold.setTextSize(16f * u); textBold.setTextAlign(Paint.Align.CENTER);
        float tw = textBold.measureText(engine.toastMessage) + 38f * u;
        float cx = ui.width * 0.5f, ty = 150f * u;
        float alpha = Math.min(1f, engine.toastTimer * 1.4f);
        rect.set(cx - tw * 0.5f, ty - 20f * u, cx + tw * 0.5f, ty + 14f * u);
        fill.setColor(withAlpha(0xFF0D1021, (int) (225 * alpha))); c.drawRoundRect(rect, 11f * u, 11f * u, fill);
        stroke.setColor(withAlpha(engine.toastColor, (int) (235 * alpha))); stroke.setStrokeWidth(2.2f * u); c.drawRoundRect(rect, 11f * u, 11f * u, stroke);
        fill.setColor(withAlpha(engine.toastColor, (int) (255 * alpha)));
        c.drawText(engine.toastMessage, cx, ty + 2f * u, textBold);
    }

    private void drawTitleScreen(Canvas c) {
        float w = ui.width, h = ui.height, u = ui.unit;
        fill.setColor(0x66080B18); c.drawRect(0, 0, w, h, fill);
        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(64f * u); fill.setColor(0xFFFFD166);
        c.drawText("ARCANE VICE 3D", w * 0.5f, h * 0.34f, textBold);
        textBold.setTextSize(21f * u); fill.setColor(0xFF67E8F9);
        c.drawText("v3.0 • Хітбокси • Зброя • Руйнація • Біржа • Нерухомість", w * 0.5f, h * 0.44f, textBold);
        text.setTextAlign(Paint.Align.CENTER); text.setTextSize(15f * u); fill.setColor(0xFFE2E8F0);
        c.drawText("Чити: money | guns | properties | disarm | skip | all", w * 0.5f, h * 0.53f, text);
        fill.setColor(0xFF7C3AED); c.drawRoundRect(ui.startBtn, 20f * u, 20f * u, fill);
        stroke.setColor(0xFFFFD166); stroke.setStrokeWidth(4f * u); c.drawRoundRect(ui.startBtn, 20f * u, 20f * u, stroke);
        textBold.setTextSize(26f * u); fill.setColor(0xFFFFFFFF);
        c.drawText("ПОЧАТИ 3D ГРУ", ui.startBtn.centerX(), ui.startBtn.centerY() + 9f * u, textBold);
    }

    private void drawDialogCard(Canvas c) {
        float w = ui.width, h = ui.height, u = ui.unit;
        fill.setColor(0x55000000); c.drawRect(0, 0, w, h, fill);
        rect.set(42f * u, h - 220f * u, w - 42f * u, h - 34f * u);
        fill.setColor(0xF00D1021); c.drawRoundRect(rect, 18f * u, 18f * u, fill);
        stroke.setColor(0xFFFFD166); stroke.setStrokeWidth(3f * u); c.drawRoundRect(rect, 18f * u, 18f * u, stroke);
        textBold.setTextAlign(Paint.Align.LEFT); textBold.setTextSize(22f * u); fill.setColor(0xFFFFD166);
        c.drawText(engine.dialogSpeaker, rect.left + 26f * u, rect.top + 38f * u, textBold);
        text.setTextAlign(Paint.Align.LEFT); text.setTextSize(19f * u); fill.setColor(0xFFF8FAFC);
        drawWrappedText(c, engine.dialogText, rect.left + 26f * u, rect.top + 74f * u, rect.width() - 250f * u, 28f * u, text);
        fill.setColor(0xFF2563EB); c.drawRoundRect(ui.dialogNextBtn, 14f * u, 14f * u, fill);
        stroke.setColor(0xFF67E8F9); stroke.setStrokeWidth(2.5f * u); c.drawRoundRect(ui.dialogNextBtn, 14f * u, 14f * u, stroke);
        textBold.setTextAlign(Paint.Align.CENTER); textBold.setTextSize(20f * u); fill.setColor(0xFFFFFFFF);
        c.drawText("ДАЛІ ▸", ui.dialogNextBtn.centerX(), ui.dialogNextBtn.centerY() + 7f * u, textBold);
    }

    private void drawPausedOverlay(Canvas c) {
        float w = ui.width, h = ui.height, u = ui.unit;
        fill.setColor(0xAA080B18); c.drawRect(0, 0, w, h, fill);
        textBold.setTextAlign(Paint.Align.CENTER); textBold.setTextSize(48f * u); fill.setColor(0xFFFFD166);
        c.drawText("ПАУЗА", w * 0.5f, h * 0.45f, textBold);
        text.setTextAlign(Paint.Align.CENTER); text.setTextSize(20f * u); fill.setColor(0xFFE2E8F0);
        c.drawText("Торкніться екрана або «II» щоб продовжити", w * 0.5f, h * 0.55f, text);
    }

    private void drawGameOverOverlay(Canvas c) {
        float w = ui.width, h = ui.height, u = ui.unit;
        fill.setColor(0xCC0D060C); c.drawRect(0, 0, w, h, fill);
        textBold.setTextAlign(Paint.Align.CENTER); textBold.setTextSize(54f * u); fill.setColor(0xFFEF4444);
        c.drawText("ЗНЕШКОДЖЕНО", w * 0.5f, h * 0.36f, textBold);
        text.setTextAlign(Paint.Align.CENTER); text.setTextSize(19f * u); fill.setColor(0xFFE2E8F0);
        c.drawText("Баланс: $" + engine.player.money + " • Пограбувань: " + engine.robberiesCount +
                " • Ворогів: " + engine.defeatedCount, w * 0.5f, h * 0.46f, text);
        fill.setColor(0xFFDC2626); c.drawRoundRect(ui.restartBtn, 18f * u, 18f * u, fill);
        stroke.setColor(0xFFFFD166); stroke.setStrokeWidth(3f * u); c.drawRoundRect(ui.restartBtn, 18f * u, 18f * u, stroke);
        textBold.setTextSize(24f * u); fill.setColor(0xFFFFFFFF);
        c.drawText("ПОЧАТИ ЗАНОВО", ui.restartBtn.centerX(), ui.restartBtn.centerY() + 8f * u, textBold);
    }

    private void drawWrappedText(Canvas c, String str, float x, float y, float maxWidth, float lineHeight, Paint p) {
        String[] words = str.split(" ");
        StringBuilder line = new StringBuilder();
        float cy = y;
        for (String w : words) {
            String cand = line.length() == 0 ? w : line + " " + w;
            if (p.measureText(cand) > maxWidth && line.length() > 0) {
                c.drawText(line.toString(), x, cy, p);
                line = new StringBuilder(w);
                cy += lineHeight;
            } else {
                line = new StringBuilder(cand);
            }
        }
        if (line.length() > 0) c.drawText(line.toString(), x, cy, p);
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(Math.max(0, Math.min(255, alpha)), Color.red(color), Color.green(color), Color.blue(color));
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int idx = event.getActionIndex();
        int pid = event.getPointerId(idx);
        float px = event.getX(idx), py = event.getY(idx);

        if (engine.state == GameState.TITLE) {
            if (action == MotionEvent.ACTION_DOWN && (ui.startBtn.contains(px, py) || py > ui.height * 0.45f)) {
                engine.enqueueAction(engine::startGame);
            }
            return true;
        }
        if (engine.state == GameState.DIALOG) {
            if (action == MotionEvent.ACTION_DOWN) engine.enqueueAction(engine::advanceDialog);
            return true;
        }
        if (engine.state == GameState.PAUSED) {
            if (action == MotionEvent.ACTION_DOWN) {
                if (ui.cheatBtn.contains(px, py) && hostListener != null) hostListener.onOpenCheatConsole();
                else engine.enqueueAction(engine::togglePause);
            }
            return true;
        }
        if (engine.state == GameState.GAME_OVER) {
            if (action == MotionEvent.ACTION_DOWN && ui.restartBtn.contains(px, py)) {
                engine.enqueueAction(() -> engine.resetWorld(false));
            }
            return true;
        }

        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                handlePointerDown(pid, px, py);
                break;
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < event.getPointerCount(); i++) {
                    int id = event.getPointerId(i);
                    float mx = event.getX(i), my = event.getY(i);
                    if (id == ui.joyPointerId) ui.updateJoystick(mx, my);
                    else if (id == orbitPointerId) {
                        float dx = mx - lastOrbitX;
                        lastOrbitX = mx;
                        engine.enqueueAction(() -> engine.orbitCamera(dx * (engine.player.aiming ? 0.0038f : 0.0065f)));
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL:
                if (pid == ui.joyPointerId || action == MotionEvent.ACTION_CANCEL) ui.releaseJoystick();
                if (pid == orbitPointerId || action == MotionEvent.ACTION_CANCEL) orbitPointerId = -1;
                break;
        }
        return true;
    }

    private void handlePointerDown(int pid, float px, float py) {
        if (ui.cheatBtn.contains(px, py)) { if (hostListener != null) hostListener.onOpenCheatConsole(); return; }
        if (ui.phoneBtn.contains(px, py)) { if (hostListener != null) hostListener.onOpenStockPhone(); return; }
        if (ui.camBtn.contains(px, py)) { engine.enqueueAction(engine::cycleCameraMode); return; }
        if (ui.pauseBtn.contains(px, py)) { engine.enqueueAction(engine::togglePause); return; }

        if (ui.weapPrevBtn.contains(px, py)) { engine.enqueueAction(() -> engine.player.cycleWeapon(-1)); return; }
        if (ui.weapNextBtn.contains(px, py)) { engine.enqueueAction(() -> engine.player.cycleWeapon(1)); return; }

        if (engine.player.aiming && engine.player.currentVehicle == null) {
            HitZone z = ui.hitZoneChip(px, py);
            if (z != null) {
                engine.enqueueAction(() -> {
                    engine.player.aimZone = z;
                    engine.showToast("Ціль прицілу: " + z.displayName, z.fxColor);
                });
                return;
            }
        }

        if (ui.hitCircle(px, py, ui.actX, ui.actY, ui.actRadius)) {
            engine.enqueueAction(engine::onPrimaryAction);
            return;
        }
        if (engine.player.currentVehicle == null && ui.hitCircle(px, py, ui.aimX, ui.aimY, ui.aimRadius)) {
            engine.enqueueAction(engine::toggleAimMode);
            return;
        }
        if (engine.nearbyVehicle != null && engine.player.currentVehicle == null) {
            if (ui.hitCircle(px, py, ui.loudX, ui.loudY, ui.hijackRadius)) {
                engine.enqueueAction(() -> engine.hijackNearest(false)); return;
            }
            if (ui.hitCircle(px, py, ui.magicX, ui.magicY, ui.hijackRadius)) {
                engine.enqueueAction(() -> engine.hijackNearest(true)); return;
            }
        }
        if (getContextButtonLabel() != null && ui.hitCircle(px, py, ui.ctxX, ui.ctxY, ui.ctxRadius)) {
            if (engine.nearbyRobbery != null) engine.enqueueAction(engine::attemptRobbery);
            else if (engine.nearbyWeaponShop != null && hostListener != null) hostListener.onOpenWeaponShop();
            else if (engine.nearbyTailor != null && hostListener != null) hostListener.onOpenClothingShop();
            else if (engine.nearbyProperty != null && hostListener != null) hostListener.onOpenPropertyDialog(engine.nearbyProperty);
            return;
        }
        int slot = ui.hitPowerSlot(px, py);
        if (slot >= 0) {
            PowerType type = PowerType.values()[slot];
            engine.enqueueAction(() -> engine.castPower(type));
            return;
        }
        if (px < ui.width * 0.36f && py > ui.height * 0.35f && ui.joyPointerId == -1) {
            ui.startJoystick(pid, px, py);
            return;
        }
        if (orbitPointerId == -1) {
            orbitPointerId = pid;
            lastOrbitX = px;
        }
    }
}
