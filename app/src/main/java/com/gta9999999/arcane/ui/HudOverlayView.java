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
import com.gta9999999.arcane.game.Mission;
import com.gta9999999.arcane.game.Npc;
import com.gta9999999.arcane.game.Outfit;
import com.gta9999999.arcane.game.Particle;
import com.gta9999999.arcane.game.PowerType;
import com.gta9999999.arcane.game.Vehicle;
import com.gta9999999.arcane.game.WorldMap;
import com.gta9999999.arcane.gl.GLRenderer3D;

/**
 * Transparent 2D HUD & multi-touch overlay drawn cleanly on top of the 3D GLSurfaceView.
 * Also projects floating 3D world-space labels (plates, Zzz, ! witness arcs, HP bars).
 */
public class HudOverlayView extends View {
    public interface HostListener {
        void onOpenCheatConsole();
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

    // Touch camera orbit state (drag anywhere outside controls)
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

    /**
     * Converts camera-relative joystick vector (joyX, joyY) into world movement vector
     * aligned with the active 3D camera yaw so UP always moves into the screen.
     */
    private void syncCameraRelativeInput() {
        float jx = ui.moveX;
        float jy = ui.moveY;
        float yaw = engine.camYaw;
        float fwdX = (float) Math.cos(yaw);
        float fwdY = (float) Math.sin(yaw);
        float rightX = -fwdY;
        float rightY = fwdX;
        // Pushing joystick UP gives jy < 0 -> positive forward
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
        drawMinimap(c);
        drawTopHud(c);
        drawControls(c);
        drawToast(c);

        if (engine.state == GameState.DIALOG) {
            drawDialogCard(c);
        } else if (engine.state == GameState.PAUSED) {
            drawPausedOverlay(c);
        } else if (engine.state == GameState.GAME_OVER) {
            drawGameOverOverlay(c);
        }
    }

    private void drawProjectedWorldLabels(Canvas c) {
        float u = ui.unit;
        textBold.setTextAlign(Paint.Align.CENTER);

        // Vehicle plates for nearby, mission target, or wanted vehicles
        for (Vehicle v : engine.vehicles) {
            boolean show = v.missionTarget || v == engine.nearbyVehicle ||
                    (engine.wanted.knownVehiclePlate != null && engine.wanted.knownVehiclePlate.equals(v.plate));
            if (!show) continue;
            if (!renderer3D.projectToScreen(v.x, v.y, 48f + v.zHeight, projXY)) continue;

            float sx = projXY[0], sy = projXY[1];
            fill.setColor(0xCC0D1021);
            rect.set(sx - 38f * u, sy - 16f * u, sx + 38f * u, sy + 6f * u);
            c.drawRoundRect(rect, 6f * u, 6f * u, fill);
            boolean wantedMatch = engine.wanted.knownVehiclePlate != null && engine.wanted.knownVehiclePlate.equals(v.plate);
            textBold.setTextSize(12.5f * u);
            fill.setColor(wantedMatch ? 0xFFFCA5A5 : 0xFFFEF08A);
            c.drawText(v.plate, sx, sy - 1f * u, textBold);
        }

        // NPC status labels (Zzz, witness ! call ring, Boss/Target HP bars)
        for (Npc n : engine.npcs) {
            if (!n.alive) continue;
            if (n.state == Npc.State.SLEEPING) {
                if (renderer3D.projectToScreen(n.x, n.y, 38f, projXY)) {
                    textBold.setTextSize(16f * u);
                    fill.setColor(0xFFC4B5FD);
                    c.drawText("Zzz", projXY[0], projXY[1], textBold);
                }
            } else if (n.state == Npc.State.ALERT_CALL) {
                if (renderer3D.projectToScreen(n.x, n.y, 68f, projXY)) {
                    float sx = projXY[0], sy = projXY[1];
                    stroke.setColor(0xFFEF4444);
                    stroke.setStrokeWidth(4f * u);
                    rect.set(sx - 16f * u, sy - 16f * u, sx + 16f * u, sy + 16f * u);
                    c.drawArc(rect, -90f, n.alertProgress * 360f, false, stroke);
                    textBold.setTextSize(18f * u);
                    fill.setColor(0xFFEF4444);
                    c.drawText("!", sx, sy + 6f * u, textBold);
                }
            }
            if (n.role == Npc.Role.BOSS || n.role == Npc.Role.TARGET || n.hp < n.maxHp) {
                float hgt = n.role == Npc.Role.BOSS ? 90f : 66f;
                if (renderer3D.projectToScreen(n.x, n.y, hgt, projXY)) {
                    float bw = (n.role == Npc.Role.BOSS ? 56f : 36f) * u;
                    float bh = 6f * u;
                    float sx = projXY[0], sy = projXY[1];
                    float ratio = Math.max(0f, n.hp / n.maxHp);
                    fill.setColor(0xBB000000);
                    c.drawRect(sx - bw * 0.5f, sy, sx + bw * 0.5f, sy + bh, fill);
                    fill.setColor(n.role == Npc.Role.BOSS ? 0xFFFFD166 : 0xFFEF4444);
                    c.drawRect(sx - bw * 0.5f, sy, sx - bw * 0.5f + bw * ratio, sy + bh, fill);
                }
            }
        }

        // Tailor shop floating 3D labels
        for (WorldMap.TailorShop ts : engine.world.tailorShops) {
            if (!renderer3D.projectToScreen(ts.x, ts.y, 68f, projXY)) continue;
            textBold.setTextSize(13f * u);
            fill.setColor(0xFFF5D0FE);
            c.drawText(ts.label, projXY[0], projXY[1], textBold);
        }

        // Floating Zzz text particles
        for (Particle pt : engine.particles) {
            if (!pt.active || pt.text == null) continue;
            if (!renderer3D.projectToScreen(pt.x, pt.y, 50f + (pt.maxLife - pt.life) * 28f, projXY)) continue;
            float t = Math.max(0f, pt.life / pt.maxLife);
            textBold.setTextSize(pt.size * u);
            fill.setColor(withAlpha(pt.color, (int) (255 * t)));
            c.drawText(pt.text, projXY[0], projXY[1], textBold);
        }
    }

    private void drawMinimap(Canvas c) {
        float u = ui.unit;
        float mr = 68f * u;
        float mcx = 22f * u + mr;
        float mcy = 20f * u + mr;
        float scale = (mr * 2f) / WorldMap.WORLD_SIZE;

        c.save();
        path.reset();
        path.addCircle(mcx, mcy, mr, Path.Direction.CW);
        c.clipPath(path);

        fill.setColor(0xDD0B1020);
        c.drawCircle(mcx, mcy, mr, fill);

        float ox = mcx - mr;
        float oy = mcy - mr;

        // Roads
        fill.setColor(0xFF334155);
        for (float rc : WorldMap.ROAD_CENTERS) {
            float p = rc * scale;
            c.drawRect(ox, oy + p - 2.5f * u, ox + mr * 2f, oy + p + 2.5f * u, fill);
            c.drawRect(ox + p - 2.5f * u, oy, ox + p + 2.5f * u, oy + mr * 2f, fill);
        }

        // Tailor shops
        fill.setColor(0xFFC084FC);
        for (WorldMap.TailorShop ts : engine.world.tailorShops) {
            c.drawCircle(ox + ts.x * scale, oy + ts.y * scale, 4f * u, fill);
        }

        // Police & mission cars
        for (Vehicle v : engine.vehicles) {
            if (v.isPolice && !v.wrecked) {
                fill.setColor(Math.sin(v.sirenPhase) > 0 ? 0xFFEF4444 : 0xFF38BDF8);
                c.drawCircle(ox + v.x * scale, oy + v.y * scale, 3.2f * u, fill);
            } else if (v.missionTarget) {
                fill.setColor(0xFFFFD166);
                c.drawCircle(ox + v.x * scale, oy + v.y * scale, 4.8f * u, fill);
            }
        }

        // Mission dot
        Mission.Stage s = engine.missions.getCurrentStage();
        if (s != null) {
            fill.setColor(0xFFFFD166);
            c.drawCircle(ox + s.targetX * scale, oy + s.targetY * scale, 5.2f * u, fill);
        }

        // Camera sight cone + player dot
        float px = ox + engine.player.x * scale;
        float py = oy + engine.player.y * scale;
        float cx = px + (float) Math.cos(engine.camYaw) * 16f * u;
        float cy = py + (float) Math.sin(engine.camYaw) * 16f * u;
        stroke.setColor(0x9967E8F9);
        stroke.setStrokeWidth(2.5f * u);
        c.drawLine(px, py, cx, cy, stroke);
        fill.setColor(0xFFFFFFFF);
        c.drawCircle(px, py, 4.5f * u, fill);
        c.restore();

        stroke.setColor(0xAA38BDF8);
        stroke.setStrokeWidth(3f * u);
        c.drawCircle(mcx, mcy, mr, stroke);

        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(13f * u);
        fill.setColor(0xFFE2E8F0);
        c.drawText(engine.world.getDistrictName(engine.player.x, engine.player.y), mcx, mcy + mr + 16f * u, textBold);
    }

    private void drawTopHud(Canvas c) {
        float u = ui.unit;
        float hudLeft = 178f * u;
        float hudRight = ui.cheatBtn.left - 16f * u;
        float barW = Math.min(540f * u, hudRight - hudLeft);

        // Mission strip
        rect.set(hudLeft, 16f * u, hudLeft + barW, 56f * u);
        fill.setColor(0xCC0D1021);
        c.drawRoundRect(rect, 12f * u, 12f * u, fill);
        stroke.setColor(0x88FFD166);
        stroke.setStrokeWidth(2f * u);
        c.drawRoundRect(rect, 12f * u, 12f * u, stroke);

        textBold.setTextAlign(Paint.Align.LEFT);
        textBold.setTextSize(15.5f * u);
        fill.setColor(0xFFFFD166);
        c.drawText(engine.missions.getObjectiveHudText(), hudLeft + 14f * u, 42f * u, textBold);

        // HP bar
        float hpY = 66f * u;
        float hpW = 190f * u;
        rect.set(hudLeft, hpY, hudLeft + hpW, hpY + 20f * u);
        fill.setColor(0xBB1E293B);
        c.drawRoundRect(rect, 8f * u, 8f * u, fill);
        float hpRatio = Math.max(0f, engine.player.hp / engine.player.maxHp);
        rect.set(hudLeft, hpY, hudLeft + hpW * hpRatio, hpY + 20f * u);
        fill.setColor(hpRatio > 0.35f ? 0xFF22C55E : 0xFFEF4444);
        c.drawRoundRect(rect, 8f * u, 8f * u, fill);
        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(12f * u);
        fill.setColor(0xFFFFFFFF);
        c.drawText("HP " + (int) engine.player.hp, hudLeft + hpW * 0.5f, hpY + 14.5f * u, textBold);

        // Zero-mana badge
        rect.set(hudLeft + hpW + 10f * u, hpY, hudLeft + hpW + 124f * u, hpY + 20f * u);
        fill.setColor(0xCC3B0764);
        c.drawRoundRect(rect, 8f * u, 8f * u, fill);
        fill.setColor(0xFFE9D5FF);
        c.drawText("∞ МАНА: 0", rect.centerX(), hpY + 14.5f * u, textBold);

        // Outfit badge
        Outfit o = engine.player.getOutfit();
        rect.set(hudLeft + hpW + 134f * u, hpY, hudLeft + hpW + 314f * u, hpY + 20f * u);
        fill.setColor(0xCC1E293B);
        c.drawRoundRect(rect, 8f * u, 8f * u, fill);
        fill.setColor(o.cloakColor);
        c.drawCircle(rect.left + 12f * u, rect.centerY(), 6f * u, fill);
        fill.setColor(0xFFE2E8F0);
        textBold.setTextAlign(Paint.Align.LEFT);
        c.drawText(o.name, rect.left + 23f * u, hpY + 14.5f * u, textBold);

        // Wanted trait card
        if (engine.wanted.stars > 0) {
            float wy = 96f * u;
            rect.set(hudLeft, wy, hudLeft + barW, wy + 44f * u);
            int borderCol = engine.player.isInvisible() ? 0xFF67E8F9
                    : (engine.wanted.disguisedFromPolice ? 0xFF34D399 : 0xFFEF4444);
            fill.setColor(0xDD111827);
            c.drawRoundRect(rect, 10f * u, 10f * u, fill);
            stroke.setColor(borderCol);
            stroke.setStrokeWidth(2.5f * u);
            c.drawRoundRect(rect, 10f * u, 10f * u, stroke);

            StringBuilder starStr = new StringBuilder();
            for (int i = 0; i < 5; i++) starStr.append(i < engine.wanted.stars ? "★" : "☆");
            textBold.setTextAlign(Paint.Align.LEFT);
            textBold.setTextSize(17f * u);
            fill.setColor(0xFFFACC15);
            c.drawText(starStr.toString(), hudLeft + 12f * u, wy + 19f * u, textBold);

            String statusTag = engine.player.isInvisible() ? "НЕВИДИМИЙ ✓"
                    : (engine.wanted.disguisedFromPolice ? "ПРИКМЕТИ НЕ ЗБІГАЮТЬСЯ ✓" : "РОЗШУК ЗА ПРИКМЕТАМИ!");
            textBold.setTextSize(12.5f * u);
            fill.setColor(borderCol);
            c.drawText(statusTag, hudLeft + 126f * u, wy + 18f * u, textBold);

            text.setTextAlign(Paint.Align.LEFT);
            text.setTextSize(12f * u);
            fill.setColor(0xFFE2E8F0);
            c.drawText("Прикмети: " + engine.wanted.getTraitSummary(), hudLeft + 12f * u, wy + 36f * u, text);
        }

        // CHEAT button
        fill.setColor(0xDD3B0764);
        c.drawRoundRect(ui.cheatBtn, 12f * u, 12f * u, fill);
        stroke.setColor(0xFFC084FC);
        stroke.setStrokeWidth(2.5f * u);
        c.drawRoundRect(ui.cheatBtn, 12f * u, 12f * u, stroke);
        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(16f * u);
        fill.setColor(0xFFF5D0FE);
        c.drawText(">_ ЧИТ", ui.cheatBtn.centerX(), ui.cheatBtn.centerY() + 6f * u, textBold);

        // CAMERA MODE toggle button
        fill.setColor(0xCC0F172A);
        c.drawRoundRect(ui.camBtn, 12f * u, 12f * u, fill);
        stroke.setColor(0xFF38BDF8);
        stroke.setStrokeWidth(2.2f * u);
        c.drawRoundRect(ui.camBtn, 12f * u, 12f * u, stroke);
        fill.setColor(0xFF67E8F9);
        c.drawText(engine.getCameraModeLabel(), ui.camBtn.centerX(), ui.camBtn.centerY() + 6f * u, textBold);

        // PAUSE button
        fill.setColor(0xCC0D1021);
        c.drawRoundRect(ui.pauseBtn, 12f * u, 12f * u, fill);
        stroke.setColor(0xAA94A3B8);
        stroke.setStrokeWidth(2f * u);
        c.drawRoundRect(ui.pauseBtn, 12f * u, 12f * u, stroke);
        fill.setColor(0xFFFFFFFF);
        c.drawText("II", ui.pauseBtn.centerX(), ui.pauseBtn.centerY() + 6f * u, textBold);
    }

    private void drawControls(Canvas c) {
        float u = ui.unit;

        // Subtle orbit hint at bottom-center
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(11.5f * u);
        fill.setColor(0x88CBD5E1);
        c.drawText("Свайп по екрану — огляд 360°", ui.width * 0.42f, ui.height - 14f * u, text);

        // Virtual Joystick
        fill.setColor(0x440F172A);
        c.drawCircle(ui.joyBaseX, ui.joyBaseY, ui.joyRadius, fill);
        stroke.setColor(0x8838BDF8);
        stroke.setStrokeWidth(3f * u);
        c.drawCircle(ui.joyBaseX, ui.joyBaseY, ui.joyRadius, stroke);

        fill.setColor(0xBB38BDF8);
        c.drawCircle(ui.joyKnobX, ui.joyKnobY, ui.joyRadius * 0.42f, fill);
        stroke.setColor(0xFFFFFFFF);
        stroke.setStrokeWidth(2f * u);
        c.drawCircle(ui.joyKnobX, ui.joyKnobY, ui.joyRadius * 0.42f, stroke);

        // Primary Attack / Exit Vehicle button
        boolean driving = (engine.player.currentVehicle != null);
        fill.setColor(driving ? 0xCCF59E0B : 0xCCEF4444);
        c.drawCircle(ui.actX, ui.actY, ui.actRadius, fill);
        stroke.setColor(0xFFFFFFFF);
        stroke.setStrokeWidth(3f * u);
        c.drawCircle(ui.actX, ui.actY, ui.actRadius, stroke);
        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(17f * u);
        fill.setColor(0xFFFFFFFF);
        c.drawText(driving ? "ВИЙТИ" : "АТАКА", ui.actX, ui.actY + 6f * u, textBold);

        // Contextual 2-option hijack buttons
        if (engine.nearbyVehicle != null && !driving) {
            fill.setColor(0xDDDC2626);
            c.drawCircle(ui.loudX, ui.loudY, ui.hijackRadius, fill);
            stroke.setColor(0xFFFCA5A5);
            stroke.setStrokeWidth(2.5f * u);
            c.drawCircle(ui.loudX, ui.loudY, ui.hijackRadius, stroke);
            textBold.setTextSize(13f * u);
            fill.setColor(0xFFFFFFFF);
            c.drawText("ГУЧНО", ui.loudX, ui.loudY + 4f * u, textBold);

            boolean canMagic = !engine.nearbyVehicle.hasAiDriver || engine.nearbyVehicle.driverSleeping ||
                    engine.player.isUnlocked(PowerType.SLEEP) || engine.player.isUnlocked(PowerType.TELEKINESIS);
            fill.setColor(canMagic ? 0xDD7C3AED : 0xAA334155);
            c.drawCircle(ui.magicX, ui.magicY, ui.hijackRadius, fill);
            stroke.setColor(canMagic ? 0xFF67E8F9 : 0xFF64748B);
            stroke.setStrokeWidth(2.5f * u);
            c.drawCircle(ui.magicX, ui.magicY, ui.hijackRadius, stroke);
            fill.setColor(0xFFFFFFFF);
            c.drawText("МАГІЯ", ui.magicX, ui.magicY + 4f * u, textBold);
        }

        // Tailor Shop button
        if (engine.nearbyTailor != null) {
            fill.setColor(0xDDC026D3);
            c.drawCircle(ui.outfitX, ui.outfitY, ui.outfitRadius, fill);
            stroke.setColor(0xFFF5D0FE);
            stroke.setStrokeWidth(2.5f * u);
            c.drawCircle(ui.outfitX, ui.outfitY, ui.outfitRadius, stroke);
            textBold.setTextSize(12.5f * u);
            fill.setColor(0xFFFFFFFF);
            c.drawText("ОБРАЗ", ui.outfitX, ui.outfitY + 4f * u, textBold);
        }

        // 8-slot Superpower Dock
        PowerType[] powers = PowerType.values();
        for (int i = 0; i < powers.length; i++) {
            PowerType pt = powers[i];
            float px = ui.powerX[i];
            float py = ui.powerY[i];
            float r = ui.powerRadius;
            boolean unlocked = engine.player.isUnlocked(pt);
            boolean active = engine.player.isPowerActive(pt);
            float cdRatio = engine.player.getCooldownRatio(pt);

            fill.setColor(unlocked ? 0xDD0F172A : 0x99111827);
            c.drawCircle(px, py, r, fill);

            if (unlocked && cdRatio > 0f) {
                stroke.setColor(pt.color);
                stroke.setStrokeWidth(5f * u);
                rect.set(px - r, py - r, px + r, py + r);
                c.drawArc(rect, -90f, 360f * (1f - cdRatio), false, stroke);
            } else {
                stroke.setColor(active ? 0xFFFFFFFF : (unlocked ? pt.color : 0xFF475569));
                stroke.setStrokeWidth(active ? 4.5f * u : 2.5f * u);
                c.drawCircle(px, py, r, stroke);
            }

            textBold.setTextAlign(Paint.Align.CENTER);
            textBold.setTextSize(12f * u);
            fill.setColor(unlocked ? pt.color : 0xFF64748B);
            c.drawText(unlocked ? pt.shortLabel : "LOCK", px, py + 4f * u, textBold);

            if (active) {
                textBold.setTextSize(10f * u);
                fill.setColor(0xFFFFFFFF);
                c.drawText(String.format("%.0fс", engine.player.getActiveRemaining(pt)), px, py + 19f * u, textBold);
            }
        }
    }

    private void drawToast(Canvas c) {
        if (engine.toastTimer <= 0f || engine.toastMessage.isEmpty()) return;
        float u = ui.unit;
        textBold.setTextSize(17f * u);
        textBold.setTextAlign(Paint.Align.CENTER);
        float tw = textBold.measureText(engine.toastMessage) + 40f * u;
        float cx = ui.width * 0.5f;
        float ty = 158f * u;
        float alpha = Math.min(1f, engine.toastTimer * 1.4f);

        rect.set(cx - tw * 0.5f, ty - 22f * u, cx + tw * 0.5f, ty + 14f * u);
        fill.setColor(withAlpha(0xFF0D1021, (int) (225 * alpha)));
        c.drawRoundRect(rect, 12f * u, 12f * u, fill);
        stroke.setColor(withAlpha(engine.toastColor, (int) (235 * alpha)));
        stroke.setStrokeWidth(2.5f * u);
        c.drawRoundRect(rect, 12f * u, 12f * u, stroke);
        fill.setColor(withAlpha(engine.toastColor, (int) (255 * alpha)));
        c.drawText(engine.toastMessage, cx, ty + 2f * u, textBold);
    }

    private void drawTitleScreen(Canvas c) {
        float w = ui.width;
        float h = ui.height;
        float u = ui.unit;

        fill.setColor(0x66080B18);
        c.drawRect(0, 0, w, h, fill);

        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(68f * u);
        fill.setColor(0xFFFFD166);
        c.drawText("ARCANE VICE 3D", w * 0.5f, h * 0.34f, textBold);

        textBold.setTextSize(22f * u);
        fill.setColor(0xFF67E8F9);
        c.drawText("OpenGL ES 3D • Відкритий світ • Безкінечна магія", w * 0.5f, h * 0.44f, textBold);

        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(16f * u);
        fill.setColor(0xFFE2E8F0);
        c.drawText("Чити: «>_ ЧИТ» → skip (пропуск місії) | all (усі 8 суперсил) | Свайп — огляд 360°", w * 0.5f, h * 0.53f, text);

        fill.setColor(0xFF7C3AED);
        c.drawRoundRect(ui.startBtn, 20f * u, 20f * u, fill);
        stroke.setColor(0xFFFFD166);
        stroke.setStrokeWidth(4f * u);
        c.drawRoundRect(ui.startBtn, 20f * u, 20f * u, stroke);

        textBold.setTextSize(26f * u);
        fill.setColor(0xFFFFFFFF);
        c.drawText("ПОЧАТИ 3D ГРУ", ui.startBtn.centerX(), ui.startBtn.centerY() + 9f * u, textBold);
    }

    private void drawDialogCard(Canvas c) {
        float w = ui.width;
        float h = ui.height;
        float u = ui.unit;

        fill.setColor(0x55000000);
        c.drawRect(0, 0, w, h, fill);

        rect.set(42f * u, h - 220f * u, w - 42f * u, h - 34f * u);
        fill.setColor(0xF00D1021);
        c.drawRoundRect(rect, 18f * u, 18f * u, fill);
        stroke.setColor(0xFFFFD166);
        stroke.setStrokeWidth(3f * u);
        c.drawRoundRect(rect, 18f * u, 18f * u, stroke);

        textBold.setTextAlign(Paint.Align.LEFT);
        textBold.setTextSize(22f * u);
        fill.setColor(0xFFFFD166);
        c.drawText(engine.dialogSpeaker, rect.left + 26f * u, rect.top + 38f * u, textBold);

        text.setTextAlign(Paint.Align.LEFT);
        text.setTextSize(19f * u);
        fill.setColor(0xFFF8FAFC);
        drawWrappedText(c, engine.dialogText, rect.left + 26f * u, rect.top + 74f * u,
                rect.width() - 250f * u, 28f * u, text);

        fill.setColor(0xFF2563EB);
        c.drawRoundRect(ui.dialogNextBtn, 14f * u, 14f * u, fill);
        stroke.setColor(0xFF67E8F9);
        stroke.setStrokeWidth(2.5f * u);
        c.drawRoundRect(ui.dialogNextBtn, 14f * u, 14f * u, stroke);
        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(20f * u);
        fill.setColor(0xFFFFFFFF);
        c.drawText("ДАЛІ ▸", ui.dialogNextBtn.centerX(), ui.dialogNextBtn.centerY() + 7f * u, textBold);
    }

    private void drawPausedOverlay(Canvas c) {
        float w = ui.width;
        float h = ui.height;
        float u = ui.unit;
        fill.setColor(0xAA080B18);
        c.drawRect(0, 0, w, h, fill);

        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(48f * u);
        fill.setColor(0xFFFFD166);
        c.drawText("ПАУЗА", w * 0.5f, h * 0.45f, textBold);

        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(20f * u);
        fill.setColor(0xFFE2E8F0);
        c.drawText("Торкніться екрана або «II» щоб продовжити", w * 0.5f, h * 0.55f, text);
    }

    private void drawGameOverOverlay(Canvas c) {
        float w = ui.width;
        float h = ui.height;
        float u = ui.unit;
        fill.setColor(0xCC0D060C);
        c.drawRect(0, 0, w, h, fill);

        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(54f * u);
        fill.setColor(0xFFEF4444);
        c.drawText("ЗНЕШКОДЖЕНО", w * 0.5f, h * 0.36f, textBold);

        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(20f * u);
        fill.setColor(0xFFE2E8F0);
        c.drawText("Знешкоджено ворогів: " + engine.defeatedCount +
                " • Викрадено авто: " + engine.hijacksCount +
                " (тихо: " + engine.stealthHijacksCount + ")", w * 0.5f, h * 0.46f, text);

        fill.setColor(0xFFDC2626);
        c.drawRoundRect(ui.restartBtn, 18f * u, 18f * u, fill);
        stroke.setColor(0xFFFFD166);
        stroke.setStrokeWidth(3f * u);
        c.drawRoundRect(ui.restartBtn, 18f * u, 18f * u, stroke);
        textBold.setTextSize(24f * u);
        fill.setColor(0xFFFFFFFF);
        c.drawText("ПОЧАТИ ЗАНОВО", ui.restartBtn.centerX(), ui.restartBtn.centerY() + 8f * u, textBold);
    }

    private void drawWrappedText(Canvas c, String str, float x, float y, float maxWidth, float lineHeight, Paint p) {
        String[] words = str.split(" ");
        StringBuilder line = new StringBuilder();
        float cy = y;
        for (String w : words) {
            String candidate = line.length() == 0 ? w : line + " " + w;
            if (p.measureText(candidate) > maxWidth && line.length() > 0) {
                c.drawText(line.toString(), x, cy, p);
                line = new StringBuilder(w);
                cy += lineHeight;
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (line.length() > 0) {
            c.drawText(line.toString(), x, cy, p);
        }
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(Math.max(0, Math.min(255, alpha)),
                Color.red(color), Color.green(color), Color.blue(color));
    }

    // =========================================================
    // Multi-touch Input (Joystick + 360° Orbit + Actions + Powers)
    // =========================================================

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int idx = event.getActionIndex();
        int pointerId = event.getPointerId(idx);
        float px = event.getX(idx);
        float py = event.getY(idx);

        if (engine.state == GameState.TITLE) {
            if (action == MotionEvent.ACTION_DOWN) {
                if (ui.startBtn.contains(px, py) || py > ui.height * 0.45f) {
                    engine.enqueueAction(engine::startGame);
                }
            }
            return true;
        }

        if (engine.state == GameState.DIALOG) {
            if (action == MotionEvent.ACTION_DOWN) {
                engine.enqueueAction(engine::advanceDialog);
            }
            return true;
        }

        if (engine.state == GameState.PAUSED) {
            if (action == MotionEvent.ACTION_DOWN) {
                if (ui.cheatBtn.contains(px, py)) {
                    if (hostListener != null) hostListener.onOpenCheatConsole();
                } else {
                    engine.enqueueAction(engine::togglePause);
                }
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
                handlePointerDown(pointerId, px, py);
                break;

            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < event.getPointerCount(); i++) {
                    int pid = event.getPointerId(i);
                    float mx = event.getX(i);
                    float my = event.getY(i);
                    if (pid == ui.joyPointerId) {
                        ui.updateJoystick(mx, my);
                    } else if (pid == orbitPointerId) {
                        float dx = mx - lastOrbitX;
                        lastOrbitX = mx;
                        engine.enqueueAction(() -> engine.orbitCamera(dx * 0.0065f));
                    }
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL:
                if (pointerId == ui.joyPointerId || action == MotionEvent.ACTION_CANCEL) {
                    ui.releaseJoystick();
                }
                if (pointerId == orbitPointerId || action == MotionEvent.ACTION_CANCEL) {
                    orbitPointerId = -1;
                }
                break;
        }
        return true;
    }

    private void handlePointerDown(int pointerId, float px, float py) {
        if (ui.cheatBtn.contains(px, py)) {
            if (hostListener != null) hostListener.onOpenCheatConsole();
            return;
        }
        if (ui.camBtn.contains(px, py)) {
            engine.enqueueAction(engine::cycleCameraMode);
            return;
        }
        if (ui.pauseBtn.contains(px, py)) {
            engine.enqueueAction(engine::togglePause);
            return;
        }
        if (ui.hitCircle(px, py, ui.actX, ui.actY, ui.actRadius)) {
            engine.enqueueAction(engine::onPrimaryAction);
            return;
        }
        if (engine.nearbyVehicle != null && engine.player.currentVehicle == null) {
            if (ui.hitCircle(px, py, ui.loudX, ui.loudY, ui.hijackRadius)) {
                engine.enqueueAction(() -> engine.hijackNearest(false));
                return;
            }
            if (ui.hitCircle(px, py, ui.magicX, ui.magicY, ui.hijackRadius)) {
                engine.enqueueAction(() -> engine.hijackNearest(true));
                return;
            }
        }
        if (engine.nearbyTailor != null &&
                ui.hitCircle(px, py, ui.outfitX, ui.outfitY, ui.outfitRadius)) {
            engine.enqueueAction(engine::useTailorShop);
            return;
        }
        int slot = ui.hitPowerSlot(px, py);
        if (slot >= 0) {
            PowerType type = PowerType.values()[slot];
            engine.enqueueAction(() -> engine.castPower(type));
            return;
        }
        if (px < ui.width * 0.36f && py > ui.height * 0.35f && ui.joyPointerId == -1) {
            ui.startJoystick(pointerId, px, py);
            return;
        }
        // Any remaining open screen touch smoothly orbits the 3D camera!
        if (orbitPointerId == -1) {
            orbitPointerId = pointerId;
            lastOrbitX = px;
        }
    }
}
