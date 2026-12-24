package com.gta9999999.arcane.game;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

import com.gta9999999.arcane.ui.ControlsOverlay;

/**
 * Optimized Canvas 2.5D top-down renderer for Arcane Vice.
 * Uses preallocated Paints/RectFs and viewport culling for smooth mobile FPS.
 */
public class Renderer {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textBold = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path arrowPath = new Path();

    public Renderer() {
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        text.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
        textBold.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
    }

    public void render(Canvas c, GameEngine e, ControlsOverlay ui) {
        float w = ui.width;
        float h = ui.height;
        float u = ui.unit;

        // Clear sky/ground base
        c.drawColor(0xFF141828);

        // Compute camera offset with screen shake
        float shakeX = 0f, shakeY = 0f;
        if (e.shakeTimer > 0f) {
            shakeX = (float) Math.sin(e.worldTime * 68f) * e.shakeMagnitude * (e.shakeTimer / 0.35f);
            shakeY = (float) Math.cos(e.worldTime * 57f) * e.shakeMagnitude * (e.shakeTimer / 0.35f);
        }
        float left = e.camX - w * 0.5f + shakeX;
        float top = e.camY - h * 0.5f + shakeY;

        // -------- WORLD SPACE PASS --------
        c.save();
        c.translate(-left, -top);

        drawGroundAndRoads(c, e, left, top, w, h);
        drawFountainAndTailors(c, e);
        drawMissionGroundMarker(c, e);
        drawLastSeenRing(c, e);
        drawNoiseRipple(c, e);
        drawVehicles(c, e, left, top, w, h);
        drawNpcs(c, e, left, top, w, h);
        if (e.state != GameState.TITLE) {
            drawPlayer(c, e);
        }
        drawProjectiles(c, e);
        drawBuildings(c, e, left, top, w, h);
        drawTrees(c, e, left, top, w, h);
        drawParticles(c, e);

        c.restore();

        // -------- SCREEN SPACE HUD / OVERLAYS --------
        if (e.state == GameState.TITLE) {
            drawTitleScreen(c, ui);
            return;
        }

        drawMissionEdgeArrow(c, e, left, top, w, h, u);
        drawMinimap(c, e, ui);
        drawTopHud(c, e, ui);
        drawControls(c, e, ui);
        drawToast(c, e, ui);

        if (e.state == GameState.DIALOG) {
            drawDialogCard(c, e, ui);
        } else if (e.state == GameState.PAUSED) {
            drawPausedOverlay(c, ui);
        } else if (e.state == GameState.GAME_OVER) {
            drawGameOverOverlay(c, e, ui);
        }
    }

    private void drawGroundAndRoads(Canvas c, GameEngine e, float left, float top, float w, float h) {
        // City base block pavement
        fill.setColor(0xFF1F2538);
        c.drawRect(0, 0, WorldMap.WORLD_SIZE, WorldMap.WORLD_SIZE, fill);

        // Parks
        fill.setColor(0xFF14532D);
        for (WorldMap.ParkZone pz : e.world.parkZones) {
            if (pz.x + pz.w < left || pz.x > left + w || pz.y + pz.h < top || pz.y > top + h) continue;
            c.drawRect(pz.x, pz.y, pz.x + pz.w, pz.y + pz.h, fill);
            stroke.setColor(0xFF22C55E);
            stroke.setStrokeWidth(4f);
            c.drawRect(pz.x + 12, pz.y + 12, pz.x + pz.w - 12, pz.y + pz.h - 12, stroke);
        }

        float rw = WorldMap.ROAD_WIDTH;
        float sw = WorldMap.SIDEWALK_WIDTH;

        // Sidewalks
        fill.setColor(0xFF3A4158);
        for (float rc : WorldMap.ROAD_CENTERS) {
            c.drawRect(0, rc - rw * 0.5f - sw, WorldMap.WORLD_SIZE, rc + rw * 0.5f + sw, fill);
            c.drawRect(rc - rw * 0.5f - sw, 0, rc + rw * 0.5f + sw, WorldMap.WORLD_SIZE, fill);
        }

        // Asphalt roads
        fill.setColor(0xFF171B26);
        for (float rc : WorldMap.ROAD_CENTERS) {
            c.drawRect(0, rc - rw * 0.5f, WorldMap.WORLD_SIZE, rc + rw * 0.5f, fill);
            c.drawRect(rc - rw * 0.5f, 0, rc + rw * 0.5f, WorldMap.WORLD_SIZE, fill);
        }

        // Gold dashed lane dividers (culled roughly to viewport)
        fill.setColor(0x66FFD166);
        int startDash = Math.max(0, (int) (left / 68f) * 68);
        int endDash = Math.min((int) WorldMap.WORLD_SIZE, (int) (left + w) + 68);
        int startDashY = Math.max(0, (int) (top / 68f) * 68);
        int endDashY = Math.min((int) WorldMap.WORLD_SIZE, (int) (top + h) + 68);

        for (float rc : WorldMap.ROAD_CENTERS) {
            if (rc + 10 >= top && rc - 10 <= top + h) {
                for (int x = startDash; x < endDash; x += 68) {
                    c.drawRect(x, rc - 3f, x + 32f, rc + 3f, fill);
                }
            }
            if (rc + 10 >= left && rc - 10 <= left + w) {
                for (int y = startDashY; y < endDashY; y += 68) {
                    c.drawRect(rc - 3f, y, rc + 3f, y + 32f, fill);
                }
            }
        }

        // Glowing city outer barrier
        stroke.setColor(0xFF38BDF8);
        stroke.setStrokeWidth(10f);
        c.drawRect(56, 56, WorldMap.WORLD_SIZE - 56, WorldMap.WORLD_SIZE - 56, stroke);
    }

    private void drawFountainAndTailors(Canvas c, GameEngine e) {
        // Central Arcane Plaza Ring at (1800, 1800)
        float pulse = 0.5f + 0.5f * (float) Math.sin(e.worldTime * 2.5f);
        stroke.setColor(Color.argb((int) (100 + 80 * pulse), 56, 189, 248));
        stroke.setStrokeWidth(5f);
        c.drawCircle(1800f, 1800f, 108f, stroke);
        stroke.setColor(0x55FFD166);
        stroke.setStrokeWidth(2f);
        c.drawCircle(1800f, 1800f, 126f, stroke);

        // Tailor shops (disguise change spots)
        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(14f);
        for (WorldMap.TailorShop s : e.world.tailorShops) {
            float p = 0.6f + 0.4f * (float) Math.sin(e.worldTime * 4f);
            fill.setColor(Color.argb((int) (60 * p), 192, 132, 252));
            c.drawCircle(s.x, s.y, s.radius, fill);
            stroke.setColor(0xFFC084FC);
            stroke.setStrokeWidth(4f);
            c.drawCircle(s.x, s.y, s.radius * (0.9f + 0.1f * p), stroke);
            fill.setColor(0xFFF5D0FE);
            c.drawText(s.label, s.x, s.y + 5f, textBold);
        }
    }

    private void drawMissionGroundMarker(Canvas c, GameEngine e) {
        Mission.Stage s = e.missions.getCurrentStage();
        if (s == null) return;
        float pulse = 0.5f + 0.5f * (float) Math.sin(e.worldTime * 5f);
        if (s.type == Mission.ObjectiveType.REACH_POINT) {
            fill.setColor(Color.argb((int) (45 + 35 * pulse), 255, 209, 102));
            c.drawCircle(s.targetX, s.targetY, 72f + pulse * 14f, fill);
            stroke.setColor(0xFFFFD166);
            stroke.setStrokeWidth(5f);
            c.drawCircle(s.targetX, s.targetY, 64f, stroke);
        }
    }

    private void drawLastSeenRing(Canvas c, GameEngine e) {
        if (e.wanted.stars <= 0 || !e.wanted.hasLastSeen) return;
        float p = 0.5f + 0.5f * (float) Math.sin(e.worldTime * 6f);
        stroke.setColor(Color.argb((int) (130 + 90 * p), 56, 189, 248));
        stroke.setStrokeWidth(4f);
        c.drawCircle(e.wanted.lastSeenX, e.wanted.lastSeenY, 44f + p * 22f, stroke);
    }

    private void drawNoiseRipple(Canvas c, GameEngine e) {
        if (e.noiseAlpha <= 0f) return;
        stroke.setColor(Color.argb((int) (e.noiseAlpha * 255), 239, 68, 68));
        stroke.setStrokeWidth(6f);
        c.drawCircle(e.noiseX, e.noiseY, e.noiseRadius, stroke);
    }

    private void drawBuildings(Canvas c, GameEngine e, float left, float top, float w, float h) {
        float pad = 100f;
        for (int i = 0; i < e.world.buildings.size(); i++) {
            WorldMap.Building b = e.world.buildings.get(i);
            if (b.x + b.w < left - pad || b.x > left + w + pad || b.y + b.h < top - pad || b.y > top + h + pad) {
                continue;
            }
            // Ground drop shadow
            fill.setColor(0x55000000);
            c.drawRoundRect(b.x + 14f, b.y + 18f, b.x + b.w + 14f, b.y + b.h + 18f, 10f, 10f, fill);

            // Extruded wall base
            fill.setColor(b.wallColor);
            c.drawRoundRect(b.x, b.y, b.x + b.w, b.y + b.h, 8f, 8f, fill);

            // Roof shifted up-left for 2.5D depth
            float rh = b.height * 0.42f;
            float rx1 = b.x - rh * 0.15f;
            float ry1 = b.y - rh;
            float rx2 = b.x + b.w - rh * 0.15f;
            float ry2 = b.y + b.h - rh;

            fill.setColor(b.roofColor);
            c.drawRoundRect(rx1, ry1, rx2, ry2, 10f, 10f, fill);

            stroke.setColor(b.trimColor);
            stroke.setStrokeWidth(3f);
            c.drawRoundRect(rx1 + 3, ry1 + 3, rx2 - 3, ry2 - 3, 8f, 8f, stroke);

            // Arcane rooftop rune circle
            if (b.hasRune) {
                float cx = (rx1 + rx2) * 0.5f;
                float cy = (ry1 + ry2) * 0.5f;
                stroke.setColor(0x8867E8F9);
                stroke.setStrokeWidth(3f);
                c.drawCircle(cx, cy, Math.min(b.w, b.h) * 0.22f, stroke);
                fill.setColor(0xAA38BDF8);
                c.drawCircle(cx, cy, 8f, fill);
            }

            // Facade glowing windows along south edge
            fill.setColor(0x88FDE68A);
            for (float wx = b.x + 22f; wx < b.x + b.w - 22f; wx += 34f) {
                c.drawRect(wx, b.y + b.h - 14f, wx + 16f, b.y + b.h - 6f, fill);
            }
        }
    }

    private void drawTrees(Canvas c, GameEngine e, float left, float top, float w, float h) {
        for (int i = 0; i < e.world.trees.size(); i++) {
            WorldMap.Tree t = e.world.trees.get(i);
            if (t.x + t.radius < left - 30 || t.x - t.radius > left + w + 30 ||
                t.y + t.radius < top - 30 || t.y - t.radius > top + h + 30) {
                continue;
            }
            fill.setColor(0x44000000);
            c.drawCircle(t.x + 8f, t.y + 10f, t.radius, fill);
            fill.setColor(t.color);
            c.drawCircle(t.x, t.y, t.radius, fill);
            fill.setColor(0x33BBF7D0);
            c.drawCircle(t.x - t.radius * 0.25f, t.y - t.radius * 0.25f, t.radius * 0.55f, fill);
        }
    }

    private void drawVehicles(Canvas c, GameEngine e, float left, float top, float w, float h) {
        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(12f);

        for (Vehicle v : e.vehicles) {
            if (v.x < left - 120 || v.x > left + w + 120 || v.y < top - 120 || v.y > top + h + 120) continue;

            // Telekinesis beam from player
            if (v.telekinesisActive) {
                stroke.setColor(0xAAC084FC);
                stroke.setStrokeWidth(5f);
                c.drawLine(e.player.x, e.player.y, v.x, v.y - v.zHeight, stroke);
            }

            // Shadow
            fill.setColor(0x55000000);
            c.save();
            c.translate(v.x + 6f, v.y + 8f);
            c.rotate((float) Math.toDegrees(v.angle));
            rect.set(-v.type.length * 0.5f, -v.type.width * 0.5f, v.type.length * 0.5f, v.type.width * 0.5f);
            c.drawRoundRect(rect, 9f, 9f, fill);
            c.restore();

            // Vehicle body
            c.save();
            c.translate(v.x, v.y - v.zHeight);
            c.rotate((float) Math.toDegrees(v.angle));
            rect.set(-v.type.length * 0.5f, -v.type.width * 0.5f, v.type.length * 0.5f, v.type.width * 0.5f);
            fill.setColor(v.wrecked ? 0xFF334155 : v.bodyColor);
            c.drawRoundRect(rect, 10f, 10f, fill);

            // Accent stripe
            fill.setColor(v.wrecked ? 0xFF1F2937 : v.accentColor);
            c.drawRect(-v.type.length * 0.38f, -3f, v.type.length * 0.38f, 3f, fill);

            // Windshield & roof
            fill.setColor(0xFF0F172A);
            rect.set(-v.type.length * 0.16f, -v.type.width * 0.36f, v.type.length * 0.24f, v.type.width * 0.36f);
            c.drawRoundRect(rect, 5f, 5f, fill);

            // Headlights
            fill.setColor(0xFFFEF08A);
            c.drawCircle(v.type.length * 0.44f, -v.type.width * 0.28f, 4f, fill);
            c.drawCircle(v.type.length * 0.44f, v.type.width * 0.28f, 4f, fill);

            // Police siren flashers
            if (v.isPolice && !v.wrecked) {
                boolean red = Math.sin(v.sirenPhase) > 0;
                fill.setColor(red ? 0xFFEF4444 : 0xFF38BDF8);
                c.drawRect(-6f, -12f, 6f, 0f, fill);
                fill.setColor(red ? 0xFF38BDF8 : 0xFFEF4444);
                c.drawRect(-6f, 0f, 6f, 12f, fill);
                if (v.sirenOn) {
                    fill.setColor(red ? 0x33EF4444 : 0x3338BDF8);
                    c.drawCircle(0f, 0f, 54f, fill);
                }
            }
            c.restore();

            // Highlight ring for mission target or nearby hijackable car
            if (v.missionTarget) {
                float p = 0.5f + 0.5f * (float) Math.sin(e.worldTime * 6f);
                stroke.setColor(Color.argb((int) (160 + 95 * p), 255, 209, 102));
                stroke.setStrokeWidth(4f);
                c.drawCircle(v.x, v.y - v.zHeight, 54f + p * 8f, stroke);
            } else if (v == e.nearbyVehicle) {
                stroke.setColor(0xAA67E8F9);
                stroke.setStrokeWidth(3f);
                c.drawCircle(v.x, v.y - v.zHeight, 52f, stroke);
            }

            // Show license plate badge when close or wanted or mission target
            boolean showPlate = v.missionTarget || v == e.nearbyVehicle ||
                    (e.wanted.knownVehiclePlate != null && e.wanted.knownVehiclePlate.equals(v.plate));
            if (showPlate) {
                fill.setColor(0xCC0D1021);
                rect.set(v.x - 36f, v.y - v.zHeight - 48f, v.x + 36f, v.y - v.zHeight - 30f);
                c.drawRoundRect(rect, 5f, 5f, fill);
                fill.setColor((e.wanted.knownVehiclePlate != null && e.wanted.knownVehiclePlate.equals(v.plate))
                        ? 0xFFFCA5A5 : 0xFFFEF08A);
                c.drawText(v.plate, v.x, v.y - v.zHeight - 35f, textBold);
            }
        }
    }

    private void drawNpcs(Canvas c, GameEngine e, float left, float top, float w, float h) {
        for (Npc n : e.npcs) {
            if (n.x < left - 60 || n.x > left + w + 60 || n.y < top - 60 || n.y > top + h + 60) continue;

            if (!n.alive) {
                fill.setColor(0x66475569);
                c.drawCircle(n.x, n.y, n.radius * 0.9f, fill);
                continue;
            }

            // Mind-control ally aura
            if (n.state == Npc.State.MIND_CONTROLLED) {
                stroke.setColor(0xFFF472B6);
                stroke.setStrokeWidth(3f);
                c.drawCircle(n.x, n.y, n.radius + 9f, stroke);
            }
            // Mission target halo
            if (n.missionMarker) {
                stroke.setColor(0xFFFFD166);
                stroke.setStrokeWidth(3.5f);
                c.drawCircle(n.x, n.y, n.radius + 12f, stroke);
            }

            // Shadow
            fill.setColor(0x44000000);
            c.drawCircle(n.x + 3f, n.y + 5f, n.radius, fill);

            // Body cloak
            fill.setColor(n.outfitColor);
            c.drawCircle(n.x, n.y, n.radius, fill);

            // Head / hair
            fill.setColor(n.hairColor);
            c.drawCircle(n.x + (float) Math.cos(n.angle) * 3f, n.y + (float) Math.sin(n.angle) * 3f, n.radius * 0.56f, fill);

            // Sleeping badge
            if (n.state == Npc.State.SLEEPING) {
                textBold.setTextAlign(Paint.Align.CENTER);
                textBold.setTextSize(15f);
                fill.setColor(0xFFC4B5FD);
                c.drawText("Zzz", n.x, n.y - n.radius - 8f, textBold);
            } else if (n.state == Npc.State.ALERT_CALL) {
                // Witness calling police arc
                stroke.setColor(0xFFEF4444);
                stroke.setStrokeWidth(4f);
                rect.set(n.x - 16f, n.y - n.radius - 32f, n.x + 16f, n.y - n.radius - 2f);
                c.drawArc(rect, -90f, n.alertProgress * 360f, false, stroke);
                textBold.setTextAlign(Paint.Align.CENTER);
                textBold.setTextSize(16f);
                fill.setColor(0xFFEF4444);
                c.drawText("!", n.x, n.y - n.radius - 11f, textBold);
            }

            // Health bar for enemies / damaged cops
            if (n.role == Npc.Role.BOSS || n.role == Npc.Role.TARGET || n.hp < n.maxHp) {
                float bw = n.role == Npc.Role.BOSS ? 48f : 30f;
                float ratio = Math.max(0f, n.hp / n.maxHp);
                fill.setColor(0xAA000000);
                c.drawRect(n.x - bw * 0.5f, n.y - n.radius - 11f, n.x + bw * 0.5f, n.y - n.radius - 6f, fill);
                fill.setColor(n.role == Npc.Role.BOSS ? 0xFFFFD166 : 0xFFEF4444);
                c.drawRect(n.x - bw * 0.5f, n.y - n.radius - 11f, n.x - bw * 0.5f + bw * ratio, n.y - n.radius - 6f, fill);
            }
        }
    }

    private void drawPlayer(Canvas c, GameEngine e) {
        Player p = e.player;
        if (p.currentVehicle != null) return; // drawn inside vehicle

        Outfit o = p.getOutfit();
        int alpha = p.isInvisible() ? 92 : 255;

        // Ground shadow (scales down when jumping high)
        float shadowScale = Math.max(0.45f, 1f - p.z / 240f);
        fill.setColor(Color.argb((int) (85 * shadowScale), 0, 0, 0));
        c.drawCircle(p.x + 4f, p.y + 6f, p.radius * shadowScale, fill);

        float drawY = p.y - p.z * 0.8f;

        // Hero aura (superspeed gold or invisibility cyan)
        if (p.isSuperSpeed()) {
            stroke.setColor(0xFFFACC15);
            stroke.setStrokeWidth(4f);
            c.drawCircle(p.x, drawY, p.radius + 9f, stroke);
        } else if (p.isInvisible()) {
            stroke.setColor(0xAA67E8F9);
            stroke.setStrokeWidth(3f);
            c.drawCircle(p.x, drawY, p.radius + 7f, stroke);
        }

        // Cloak
        fill.setColor(withAlpha(p.hitFlashTimer > 0f ? 0xFFFFFFFF : o.cloakColor, alpha));
        c.drawCircle(p.x, drawY, p.radius, fill);

        // Trim ring
        stroke.setColor(withAlpha(o.trimColor, alpha));
        stroke.setStrokeWidth(3f);
        c.drawCircle(p.x, drawY, p.radius - 1f, stroke);

        // Facing arcane hand / emblem
        float hx = p.x + (float) Math.cos(p.angle) * (p.radius + 5f);
        float hy = drawY + (float) Math.sin(p.angle) * (p.radius + 5f);
        fill.setColor(withAlpha(o.trimColor, alpha));
        c.drawCircle(hx, hy, p.attackAnimTimer > 0f ? 9f : 5.5f, fill);

        // Hood / Hair
        fill.setColor(withAlpha(o.hairColor, alpha));
        c.drawCircle(p.x, drawY, p.radius * 0.52f, fill);
    }

    private void drawProjectiles(Canvas c, GameEngine e) {
        for (Projectile p : e.projectiles) {
            if (p.kind == Projectile.Kind.METEOR) {
                // Ground warning shadow
                float progress = 1f - (p.life / p.maxLife);
                stroke.setColor(0xAAEF4444);
                stroke.setStrokeWidth(3f);
                c.drawCircle(p.targetX, p.targetY, 16f + progress * 90f, stroke);
                fill.setColor(0xFFEF4444);
                c.drawCircle(p.x, p.y, p.radius, fill);
                fill.setColor(0xFFFEF08A);
                c.drawCircle(p.x, p.y, p.radius * 0.55f, fill);
            } else {
                fill.setColor(withAlpha(p.color, 95));
                c.drawCircle(p.x, p.y, p.radius * 1.6f, fill);
                fill.setColor(p.color);
                c.drawCircle(p.x, p.y, p.radius, fill);
                fill.setColor(0xFFFFFFFF);
                c.drawCircle(p.x, p.y, p.radius * 0.42f, fill);
            }
        }
    }

    private void drawParticles(Canvas c, GameEngine e) {
        textBold.setTextAlign(Paint.Align.CENTER);
        for (Particle pt : e.particles) {
            if (!pt.active) continue;
            float t = Math.max(0f, pt.life / pt.maxLife);
            if (pt.ring) {
                stroke.setColor(withAlpha(pt.color, (int) (220 * t)));
                stroke.setStrokeWidth(5f * t + 2f);
                c.drawCircle(pt.x, pt.y, pt.size * (1f - t * 0.85f), stroke);
            } else if (pt.text != null) {
                textBold.setTextSize(pt.size);
                fill.setColor(withAlpha(pt.color, (int) (255 * t)));
                c.drawText(pt.text, pt.x, pt.y, textBold);
            } else {
                fill.setColor(withAlpha(pt.color, (int) (235 * t)));
                c.drawCircle(pt.x, pt.y, pt.size * t + 1f, fill);
            }
        }
    }

    // =========================================================
    // Screen-Space HUD & Controls
    // =========================================================

    private void drawMissionEdgeArrow(Canvas c, GameEngine e, float left, float top, float w, float h, float u) {
        Mission.Stage s = e.missions.getCurrentStage();
        if (s == null) return;
        float sx = s.targetX - left;
        float sy = s.targetY - top;
        if (sx >= 60 && sx <= w - 60 && sy >= 60 && sy <= h - 60) return;

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float angle = (float) Math.atan2(sy - cy, sx - cx);
        float dist = Math.min(w, h) * 0.36f;
        float ax = cx + (float) Math.cos(angle) * dist;
        float ay = cy + (float) Math.sin(angle) * dist;

        c.save();
        c.translate(ax, ay);
        c.rotate((float) Math.toDegrees(angle));
        arrowPath.reset();
        arrowPath.moveTo(18f * u, 0f);
        arrowPath.lineTo(-10f * u, -11f * u);
        arrowPath.lineTo(-5f * u, 0f);
        arrowPath.lineTo(-10f * u, 11f * u);
        arrowPath.close();
        fill.setColor(0xFFFFD166);
        c.drawPath(arrowPath, fill);
        c.restore();
    }

    private void drawMinimap(Canvas c, GameEngine e, ControlsOverlay ui) {
        float u = ui.unit;
        float mr = 68f * u;
        float mcx = 22f * u + mr;
        float mcy = 20f * u + mr;
        float scale = (mr * 2f) / WorldMap.WORLD_SIZE;

        c.save();
        arrowPath.reset();
        arrowPath.addCircle(mcx, mcy, mr, Path.Direction.CW);
        c.clipPath(arrowPath);

        fill.setColor(0xDD0B1020);
        c.drawCircle(mcx, mcy, mr, fill);

        float ox = mcx - mr;
        float oy = mcy - mr;

        // Roads on minimap
        fill.setColor(0xFF334155);
        for (float rc : WorldMap.ROAD_CENTERS) {
            float p = rc * scale;
            c.drawRect(ox, oy + p - 2.5f * u, ox + mr * 2f, oy + p + 2.5f * u, fill);
            c.drawRect(ox + p - 2.5f * u, oy, ox + p + 2.5f * u, oy + mr * 2f, fill);
        }

        // Tailor shops (magenta)
        fill.setColor(0xFFC084FC);
        for (WorldMap.TailorShop ts : e.world.tailorShops) {
            c.drawCircle(ox + ts.x * scale, oy + ts.y * scale, 4f * u, fill);
        }

        // Police (blue/red blinking)
        for (Vehicle v : e.vehicles) {
            if (v.isPolice && !v.wrecked) {
                fill.setColor(Math.sin(v.sirenPhase) > 0 ? 0xFFEF4444 : 0xFF38BDF8);
                c.drawCircle(ox + v.x * scale, oy + v.y * scale, 3.2f * u, fill);
            } else if (v.missionTarget) {
                fill.setColor(0xFFFFD166);
                c.drawCircle(ox + v.x * scale, oy + v.y * scale, 4.8f * u, fill);
            }
        }

        // Mission target dot
        Mission.Stage s = e.missions.getCurrentStage();
        if (s != null) {
            fill.setColor(0xFFFFD166);
            c.drawCircle(ox + s.targetX * scale, oy + s.targetY * scale, 5.2f * u, fill);
        }

        // Player dot
        fill.setColor(0xFFFFFFFF);
        c.drawCircle(ox + e.player.x * scale, oy + e.player.y * scale, 4.5f * u, fill);
        c.restore();

        stroke.setColor(0xAA38BDF8);
        stroke.setStrokeWidth(3f * u);
        c.drawCircle(mcx, mcy, mr, stroke);

        // District label under minimap
        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(13f * u);
        fill.setColor(0xFFE2E8F0);
        c.drawText(e.world.getDistrictName(e.player.x, e.player.y), mcx, mcy + mr + 16f * u, textBold);
    }

    private void drawTopHud(Canvas c, GameEngine e, ControlsOverlay ui) {
        float u = ui.unit;
        float hudLeft = 178f * u;
        float hudRight = ui.cheatBtn.left - 16f * u;
        float barW = Math.min(540f * u, hudRight - hudLeft);

        // Mission objective strip
        rect.set(hudLeft, 16f * u, hudLeft + barW, 56f * u);
        fill.setColor(0xCC0D1021);
        c.drawRoundRect(rect, 12f * u, 12f * u, fill);
        stroke.setColor(0x88FFD166);
        stroke.setStrokeWidth(2f * u);
        c.drawRoundRect(rect, 12f * u, 12f * u, stroke);

        textBold.setTextAlign(Paint.Align.LEFT);
        textBold.setTextSize(16f * u);
        fill.setColor(0xFFFFD166);
        c.drawText(e.missions.getObjectiveHudText(), hudLeft + 14f * u, 42f * u, textBold);

        // HP bar + "∞ МАНА" chip (explicit zero-mana indicator)
        float hpY = 66f * u;
        float hpW = 200f * u;
        rect.set(hudLeft, hpY, hudLeft + hpW, hpY + 20f * u);
        fill.setColor(0xBB1E293B);
        c.drawRoundRect(rect, 8f * u, 8f * u, fill);
        float hpRatio = Math.max(0f, e.player.hp / e.player.maxHp);
        rect.set(hudLeft, hpY, hudLeft + hpW * hpRatio, hpY + 20f * u);
        fill.setColor(hpRatio > 0.35f ? 0xFF22C55E : 0xFFEF4444);
        c.drawRoundRect(rect, 8f * u, 8f * u, fill);

        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(12f * u);
        fill.setColor(0xFFFFFFFF);
        c.drawText("HP " + (int) e.player.hp, hudLeft + hpW * 0.5f, hpY + 14.5f * u, textBold);

        // Infinite Mana chip
        rect.set(hudLeft + hpW + 10f * u, hpY, hudLeft + hpW + 122f * u, hpY + 20f * u);
        fill.setColor(0xCC3B0764);
        c.drawRoundRect(rect, 8f * u, 8f * u, fill);
        fill.setColor(0xFFE9D5FF);
        c.drawText("∞ МАНА: 0 витрат", rect.centerX(), hpY + 14.5f * u, textBold);

        // Outfit badge
        Outfit o = e.player.getOutfit();
        rect.set(hudLeft + hpW + 132f * u, hpY, hudLeft + hpW + 306f * u, hpY + 20f * u);
        fill.setColor(0xCC1E293B);
        c.drawRoundRect(rect, 8f * u, 8f * u, fill);
        fill.setColor(o.cloakColor);
        c.drawCircle(rect.left + 12f * u, rect.centerY(), 6f * u, fill);
        fill.setColor(0xFFE2E8F0);
        textBold.setTextAlign(Paint.Align.LEFT);
        c.drawText(o.name, rect.left + 23f * u, hpY + 14.5f * u, textBold);

        // Wanted level & Suspect Trait memory panel
        if (e.wanted.stars > 0) {
            float wy = 96f * u;
            rect.set(hudLeft, wy, hudLeft + barW, wy + 44f * u);
            int borderCol = e.player.isInvisible() ? 0xFF67E8F9
                    : (e.wanted.disguisedFromPolice ? 0xFF34D399 : 0xFFEF4444);
            fill.setColor(0xDD111827);
            c.drawRoundRect(rect, 10f * u, 10f * u, fill);
            stroke.setColor(borderCol);
            stroke.setStrokeWidth(2.5f * u);
            c.drawRoundRect(rect, 10f * u, 10f * u, stroke);

            StringBuilder starStr = new StringBuilder();
            for (int i = 0; i < 5; i++) starStr.append(i < e.wanted.stars ? "★" : "☆");
            textBold.setTextAlign(Paint.Align.LEFT);
            textBold.setTextSize(17f * u);
            fill.setColor(0xFFFACC15);
            c.drawText(starStr.toString(), hudLeft + 12f * u, wy + 19f * u, textBold);

            String statusTag = e.player.isInvisible() ? "НЕВИДИМИЙ ✓"
                    : (e.wanted.disguisedFromPolice ? "ПРИКМЕТИ НЕ ЗБІГАЮТЬСЯ ✓" : "РОЗШУК ЗА ПРИКМЕТАМИ!");
            textBold.setTextSize(12.5f * u);
            fill.setColor(borderCol);
            c.drawText(statusTag, hudLeft + 126f * u, wy + 18f * u, textBold);

            text.setTextAlign(Paint.Align.LEFT);
            text.setTextSize(12f * u);
            fill.setColor(0xFFE2E8F0);
            c.drawText("Прикмети: " + e.wanted.getTraitSummary(), hudLeft + 12f * u, wy + 36f * u, text);
        }

        // Top-right CHEAT button
        fill.setColor(0xDD3B0764);
        c.drawRoundRect(ui.cheatBtn, 12f * u, 12f * u, fill);
        stroke.setColor(0xFFC084FC);
        stroke.setStrokeWidth(2.5f * u);
        c.drawRoundRect(ui.cheatBtn, 12f * u, 12f * u, stroke);
        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(17f * u);
        fill.setColor(0xFFF5D0FE);
        c.drawText(">_ ЧИТ", ui.cheatBtn.centerX(), ui.cheatBtn.centerY() + 6f * u, textBold);

        // Top-right PAUSE button
        fill.setColor(0xCC0D1021);
        c.drawRoundRect(ui.pauseBtn, 12f * u, 12f * u, fill);
        stroke.setColor(0xAA94A3B8);
        stroke.setStrokeWidth(2f * u);
        c.drawRoundRect(ui.pauseBtn, 12f * u, 12f * u, stroke);
        fill.setColor(0xFFFFFFFF);
        c.drawText("II", ui.pauseBtn.centerX(), ui.pauseBtn.centerY() + 6f * u, textBold);
    }

    private void drawControls(Canvas c, GameEngine e, ControlsOverlay ui) {
        float u = ui.unit;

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
        boolean driving = (e.player.currentVehicle != null);
        fill.setColor(driving ? 0xCCF59E0B : 0xCCEF4444);
        c.drawCircle(ui.actX, ui.actY, ui.actRadius, fill);
        stroke.setColor(0xFFFFFFFF);
        stroke.setStrokeWidth(3f * u);
        c.drawCircle(ui.actX, ui.actY, ui.actRadius, stroke);
        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(17f * u);
        fill.setColor(0xFFFFFFFF);
        c.drawText(driving ? "ВИЙТИ" : "АТАКА", ui.actX, ui.actY + 6f * u, textBold);

        // Contextual 2-option Vehicle Hijack buttons
        if (e.nearbyVehicle != null && !driving) {
            // Loud hijack
            fill.setColor(0xDDDC2626);
            c.drawCircle(ui.loudX, ui.loudY, ui.hijackRadius, fill);
            stroke.setColor(0xFFFCA5A5);
            stroke.setStrokeWidth(2.5f * u);
            c.drawCircle(ui.loudX, ui.loudY, ui.hijackRadius, stroke);
            textBold.setTextSize(13f * u);
            fill.setColor(0xFFFFFFFF);
            c.drawText("ГУЧНО", ui.loudX, ui.loudY + 4f * u, textBold);

            // Magical silent hijack
            boolean canMagic = !e.nearbyVehicle.hasAiDriver || e.nearbyVehicle.driverSleeping ||
                    e.player.isUnlocked(PowerType.SLEEP) || e.player.isUnlocked(PowerType.TELEKINESIS);
            fill.setColor(canMagic ? 0xDD7C3AED : 0xAA334155);
            c.drawCircle(ui.magicX, ui.magicY, ui.hijackRadius, fill);
            stroke.setColor(canMagic ? 0xFF67E8F9 : 0xFF64748B);
            stroke.setStrokeWidth(2.5f * u);
            c.drawCircle(ui.magicX, ui.magicY, ui.hijackRadius, stroke);
            fill.setColor(0xFFFFFFFF);
            c.drawText("МАГІЯ", ui.magicX, ui.magicY + 4f * u, textBold);
        }

        // Contextual Tailor Shop button
        if (e.nearbyTailor != null) {
            fill.setColor(0xDDC026D3);
            c.drawCircle(ui.outfitX, ui.outfitY, ui.outfitRadius, fill);
            stroke.setColor(0xFFF5D0FE);
            stroke.setStrokeWidth(2.5f * u);
            c.drawCircle(ui.outfitX, ui.outfitY, ui.outfitRadius, stroke);
            textBold.setTextSize(12.5f * u);
            fill.setColor(0xFFFFFFFF);
            c.drawText("ОБРАЗ", ui.outfitX, ui.outfitY + 4f * u, textBold);
        }

        // 8-slot Superpower Dock (0 mana cost — only visual cooldown)
        PowerType[] powers = PowerType.values();
        for (int i = 0; i < powers.length; i++) {
            PowerType pt = powers[i];
            float px = ui.powerX[i];
            float py = ui.powerY[i];
            float r = ui.powerRadius;
            boolean unlocked = e.player.isUnlocked(pt);
            boolean active = e.player.isPowerActive(pt);
            float cdRatio = e.player.getCooldownRatio(pt);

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
                c.drawText(String.format("%.0fс", e.player.getActiveRemaining(pt)), px, py + 19f * u, textBold);
            }
        }
    }

    private void drawToast(Canvas c, GameEngine e, ControlsOverlay ui) {
        if (e.toastTimer <= 0f || e.toastMessage.isEmpty()) return;
        float u = ui.unit;
        textBold.setTextSize(17f * u);
        textBold.setTextAlign(Paint.Align.CENTER);
        float tw = textBold.measureText(e.toastMessage) + 40f * u;
        float cx = ui.width * 0.5f;
        float ty = 158f * u;
        float alpha = Math.min(1f, e.toastTimer * 1.4f);

        rect.set(cx - tw * 0.5f, ty - 22f * u, cx + tw * 0.5f, ty + 14f * u);
        fill.setColor(withAlpha(0xFF0D1021, (int) (225 * alpha)));
        c.drawRoundRect(rect, 12f * u, 12f * u, fill);
        stroke.setColor(withAlpha(e.toastColor, (int) (235 * alpha)));
        stroke.setStrokeWidth(2.5f * u);
        c.drawRoundRect(rect, 12f * u, 12f * u, stroke);
        fill.setColor(withAlpha(e.toastColor, (int) (255 * alpha)));
        c.drawText(e.toastMessage, cx, ty + 2f * u, textBold);
    }

    private void drawTitleScreen(Canvas c, ControlsOverlay ui) {
        float w = ui.width;
        float h = ui.height;
        float u = ui.unit;

        fill.setColor(0xAA080B18);
        c.drawRect(0, 0, w, h, fill);

        textBold.setTextAlign(Paint.Align.CENTER);
        textBold.setTextSize(68f * u);
        fill.setColor(0xFFFFD166);
        c.drawText("ARCANE VICE", w * 0.5f, h * 0.36f, textBold);

        textBold.setTextSize(22f * u);
        fill.setColor(0xFF67E8F9);
        c.drawText("Фентезі Open-World • Безкінечна магія • Стелс і Хаос", w * 0.5f, h * 0.45f, textBold);

        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(16f * u);
        fill.setColor(0xFFCBD5E1);
        c.drawText("Чити в грі: кнопка «>_ ЧИТ» → skip (пропуск місії) | all (всі сили)", w * 0.5f, h * 0.53f, text);

        fill.setColor(0xFF7C3AED);
        c.drawRoundRect(ui.startBtn, 20f * u, 20f * u, fill);
        stroke.setColor(0xFFFFD166);
        stroke.setStrokeWidth(4f * u);
        c.drawRoundRect(ui.startBtn, 20f * u, 20f * u, stroke);

        textBold.setTextSize(26f * u);
        fill.setColor(0xFFFFFFFF);
        c.drawText("ПОЧАТИ ГРУ", ui.startBtn.centerX(), ui.startBtn.centerY() + 9f * u, textBold);
    }

    private void drawDialogCard(Canvas c, GameEngine e, ControlsOverlay ui) {
        float w = ui.width;
        float h = ui.height;
        float u = ui.unit;

        fill.setColor(0x66000000);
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
        c.drawText(e.dialogSpeaker, rect.left + 26f * u, rect.top + 38f * u, textBold);

        // Simple wrapped text rendering
        text.setTextAlign(Paint.Align.LEFT);
        text.setTextSize(19f * u);
        fill.setColor(0xFFF8FAFC);
        drawWrappedText(c, e.dialogText, rect.left + 26f * u, rect.top + 74f * u,
                rect.width() - 250f * u, 28f * u, text);

        // Next button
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

    private void drawPausedOverlay(Canvas c, ControlsOverlay ui) {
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

    private void drawGameOverOverlay(Canvas c, GameEngine e, ControlsOverlay ui) {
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
        c.drawText("Знешкоджено ворогів: " + e.defeatedCount +
                " • Викрадено авто: " + e.hijacksCount +
                " (тихо: " + e.stealthHijacksCount + ")", w * 0.5f, h * 0.46f, text);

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
}
