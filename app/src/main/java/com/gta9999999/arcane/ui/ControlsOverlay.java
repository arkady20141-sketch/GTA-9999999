package com.gta9999999.arcane.ui;

import android.graphics.RectF;

import com.gta9999999.arcane.game.HitZone;
import com.gta9999999.arcane.game.PowerType;

/**
 * Resolution-independent layout & hit-testing for mobile touch controls:
 * joystick, fire/exit, Aim/Zoom, weapon cycle, 2-option hijack, Clothing/Weapon/Property/Robbery
 * contextual buttons, 8 superpower slots, Phone/Stocks button, Cheat Console, Cam, Pause,
 * and Hit-Zone selector chips while aiming.
 */
public class ControlsOverlay {
    public float width = 1280f;
    public float height = 720f;
    public float unit = 1f;

    // Virtual joystick
    public float joyBaseX, joyBaseY, joyRadius;
    public float joyKnobX, joyKnobY;
    public float moveX, moveY;
    public int joyPointerId = -1;

    // Primary circular action button (Fire / Melee / Exit Vehicle)
    public float actX, actY, actRadius;

    // Aim / Zoom toggle button
    public float aimX, aimY, aimRadius;

    // Contextual hijack buttons
    public float loudX, loudY, hijackRadius;
    public float magicX, magicY;

    // Contextual interaction button (Clothing Shop / Weapon Shop / Property / Robbery)
    public float ctxX, ctxY, ctxRadius;

    // Weapon cycle buttons (prev / next)
    public final RectF weapPrevBtn = new RectF();
    public final RectF weapNextBtn = new RectF();
    public final RectF weapLabelRect = new RectF();

    // 4 Hit-Zone chips rendered near crosshair when aiming
    public final RectF[] zoneChipRects = new RectF[HitZone.values().length];

    // 8 superpower circular slots
    public final float[] powerX = new float[PowerType.values().length];
    public final float[] powerY = new float[PowerType.values().length];
    public float powerRadius;

    // Top bar rectangular buttons
    public final RectF cheatBtn = new RectF();
    public final RectF phoneBtn = new RectF();
    public final RectF camBtn = new RectF();
    public final RectF pauseBtn = new RectF();

    // Title / Dialog / GameOver buttons
    public final RectF startBtn = new RectF();
    public final RectF dialogNextBtn = new RectF();
    public final RectF restartBtn = new RectF();

    public ControlsOverlay() {
        for (int i = 0; i < zoneChipRects.length; i++) zoneChipRects[i] = new RectF();
    }

    public void layout(float w, float h) {
        this.width = w;
        this.height = h;
        this.unit = Math.min(w / 1280f, h / 720f);
        float pad = 24f * unit;

        // Joystick bottom-left
        joyRadius = 88f * unit;
        joyBaseX = pad + joyRadius + 20f * unit;
        joyBaseY = h - pad - joyRadius - 12f * unit;
        if (joyPointerId == -1) {
            joyKnobX = joyBaseX;
            joyKnobY = joyBaseY;
        }

        // Primary Fire / Exit button bottom-right
        actRadius = 60f * unit;
        actX = w - pad - actRadius - 14f * unit;
        actY = h - pad - actRadius - 12f * unit;

        // Aim / Zoom toggle button right above-right of Fire
        aimRadius = 38f * unit;
        aimX = actX - 18f * unit;
        aimY = actY - actRadius - 56f * unit;

        // Contextual Hijack buttons
        hijackRadius = 42f * unit;
        loudX = actX - 128f * unit;
        loudY = actY - 108f * unit;
        magicX = actX - 118f * unit;
        magicY = actY - 208f * unit;

        // Contextual Shop/Property/Robbery button
        ctxRadius = 44f * unit;
        ctxX = actX - 226f * unit;
        ctxY = actY - 196f * unit;

        // Weapon cycle bar top of right edge below top buttons
        float wbW = 196f * unit;
        float wbH = 42f * unit;
        float wbX = w - pad - wbW;
        float wbY = 82f * unit;
        weapPrevBtn.set(wbX, wbY, wbX + 40f * unit, wbY + wbH);
        weapNextBtn.set(wbX + wbW - 40f * unit, wbY, wbX + wbW, wbY + wbH);
        weapLabelRect.set(weapPrevBtn.right, wbY, weapNextBtn.left, wbY + wbH);

        // 4 Hit-Zone targeting chips centered below crosshair when aiming
        float zW = 68f * unit;
        float zH = 38f * unit;
        float zGap = 8f * unit;
        float totalZW = zW * 4 + zGap * 3;
        float zStartX = w * 0.5f - totalZW * 0.5f;
        float zY = h * 0.5f + 56f * unit;
        for (int i = 0; i < zoneChipRects.length; i++) {
            float zx = zStartX + i * (zW + zGap);
            zoneChipRects[i].set(zx, zY, zx + zW, zY + zH);
        }

        // 8 superpower buttons in 4x2 grid along bottom-center-right
        powerRadius = 33f * unit;
        float spacingX = 80f * unit;
        float spacingY = 78f * unit;
        float dockRightX = actX - actRadius - 52f * unit;
        float dockBottomY = h - pad - powerRadius - 6f * unit;
        for (int i = 0; i < PowerType.values().length; i++) {
            int row = i / 4;
            int col = i % 4;
            powerX[i] = dockRightX - (3 - col) * spacingX;
            powerY[i] = dockBottomY - (1 - row) * spacingY;
        }

        // Top-right bar: CHEAT | STOCKS/PHONE | CAM | PAUSE
        float btnH = 50f * unit;
        float btnY = 16f * unit;
        pauseBtn.set(w - pad - 60f * unit, btnY, w - pad, btnY + btnH);
        camBtn.set(pauseBtn.left - 80f * unit, btnY, pauseBtn.left - 10f * unit, btnY + btnH);
        phoneBtn.set(camBtn.left - 114f * unit, btnY, camBtn.left - 10f * unit, btnY + btnH);
        cheatBtn.set(phoneBtn.left - 106f * unit, btnY, phoneBtn.left - 10f * unit, btnY + btnH);

        // Title / GameOver / Dialog buttons
        float sbW = 310f * unit;
        float sbH = 76f * unit;
        startBtn.set(w * 0.5f - sbW * 0.5f, h * 0.62f, w * 0.5f + sbW * 0.5f, h * 0.62f + sbH);
        restartBtn.set(w * 0.5f - sbW * 0.5f, h * 0.58f, w * 0.5f + sbW * 0.5f, h * 0.58f + sbH);
        float dW = 190f * unit;
        float dH = 56f * unit;
        dialogNextBtn.set(w - 64f * unit - dW, h - 54f * unit - dH, w - 64f * unit, h - 54f * unit);
    }

    public boolean hitCircle(float px, float py, float cx, float cy, float r) {
        float dx = px - cx, dy = py - cy;
        return dx * dx + dy * dy <= (r * 1.15f) * (r * 1.15f);
    }

    public void startJoystick(int pointerId, float px, float py) {
        joyPointerId = pointerId;
        updateJoystick(px, py);
    }

    public void updateJoystick(float px, float py) {
        float dx = px - joyBaseX, dy = py - joyBaseY;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        if (dist > joyRadius) {
            dx = (dx / dist) * joyRadius;
            dy = (dy / dist) * joyRadius;
        }
        joyKnobX = joyBaseX + dx;
        joyKnobY = joyBaseY + dy;
        moveX = dx / joyRadius;
        moveY = dy / joyRadius;
        if (Math.abs(moveX) < 0.08f && Math.abs(moveY) < 0.08f) {
            moveX = 0f; moveY = 0f;
        }
    }

    public void releaseJoystick() {
        joyPointerId = -1;
        joyKnobX = joyBaseX;
        joyKnobY = joyBaseY;
        moveX = 0f; moveY = 0f;
    }

    public int hitPowerSlot(float px, float py) {
        for (int i = 0; i < PowerType.values().length; i++) {
            if (hitCircle(px, py, powerX[i], powerY[i], powerRadius)) return i;
        }
        return -1;
    }

    public HitZone hitZoneChip(float px, float py) {
        HitZone[] vals = HitZone.values();
        for (int i = 0; i < vals.length; i++) {
            if (zoneChipRects[i].contains(px, py)) return vals[i];
        }
        return null;
    }
}
