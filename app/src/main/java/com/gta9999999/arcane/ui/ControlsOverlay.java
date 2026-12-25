package com.gta9999999.arcane.ui;

import android.graphics.RectF;

import com.gta9999999.arcane.game.PowerType;

/**
 * Resolution-independent layout & hit-testing for mobile touch controls:
 * virtual joystick, Attack/Exit button, Loud & Magic Hijack buttons, Tailor Shop button,
 * 8-slot superpower dock, Cheat Console trigger, and Pause button.
 */
public class ControlsOverlay {
    public float width = 1280f;
    public float height = 720f;
    public float unit = 1f;

    // Virtual joystick
    public float joyBaseX, joyBaseY, joyRadius;
    public float joyKnobX, joyKnobY;
    public float moveX, moveY; // normalized -1..1
    public int joyPointerId = -1;

    // Primary circular action button (Attack / Exit Vehicle)
    public float actX, actY, actRadius;

    // Two hijack buttons (Loud vs Magical stealth)
    public float loudX, loudY, hijackRadius;
    public float magicX, magicY;

    // Contextual Tailor Shop outfit button
    public float outfitX, outfitY, outfitRadius;

    // 8 superpower circular slots
    public final float[] powerX = new float[PowerType.values().length];
    public final float[] powerY = new float[PowerType.values().length];
    public float powerRadius;

    // Top bar rectangular buttons
    public final RectF cheatBtn = new RectF();
    public final RectF camBtn = new RectF();
    public final RectF pauseBtn = new RectF();

    // Title & GameOver / Dialog buttons
    public final RectF startBtn = new RectF();
    public final RectF dialogNextBtn = new RectF();
    public final RectF restartBtn = new RectF();

    public void layout(float w, float h) {
        this.width = w;
        this.height = h;
        this.unit = Math.min(w / 1280f, h / 720f);
        float pad = 26f * unit;

        // Joystick bottom-left
        joyRadius = 92f * unit;
        joyBaseX = pad + joyRadius + 24f * unit;
        joyBaseY = h - pad - joyRadius - 12f * unit;
        if (joyPointerId == -1) {
            joyKnobX = joyBaseX;
            joyKnobY = joyBaseY;
        }

        // Primary Attack / Exit button bottom-right
        actRadius = 62f * unit;
        actX = w - pad - actRadius - 16f * unit;
        actY = h - pad - actRadius - 12f * unit;

        // Contextual Hijack buttons just above-left of Attack button
        hijackRadius = 46f * unit;
        loudX = actX - 134f * unit;
        loudY = actY - 94f * unit;
        magicX = actX - 24f * unit;
        magicY = actY - 136f * unit;

        // Tailor outfit button above-left of hijack cluster
        outfitRadius = 44f * unit;
        outfitX = loudX - 108f * unit;
        outfitY = loudY - 10f * unit;

        // 8 superpower buttons in a clean 4x2 grid along bottom-center-right
        powerRadius = 35f * unit;
        float spacingX = 86f * unit;
        float spacingY = 84f * unit;
        float dockRightX = actX - actRadius - 58f * unit;
        float dockBottomY = h - pad - powerRadius - 6f * unit;

        for (int i = 0; i < PowerType.values().length; i++) {
            int row = i / 4; // 0 = top row, 1 = bottom row
            int col = i % 4; // 0..3 left to right
            // Position row 0 slightly above row 1, right-aligned near Attack button
            float x = dockRightX - (3 - col) * spacingX;
            float y = dockBottomY - (1 - row) * spacingY;
            powerX[i] = x;
            powerY[i] = y;
        }

        // Top-right HUD buttons: Cheat Console, Camera Mode & Pause
        float btnH = 54f * unit;
        float btnY = 18f * unit;
        pauseBtn.set(w - pad - 68f * unit, btnY, w - pad, btnY + btnH);
        camBtn.set(pauseBtn.left - 96f * unit, btnY, pauseBtn.left - 12f * unit, btnY + btnH);
        cheatBtn.set(camBtn.left - 118f * unit, btnY, camBtn.left - 12f * unit, btnY + btnH);

        // Title Start button
        float sbW = 300f * unit;
        float sbH = 78f * unit;
        startBtn.set(w * 0.5f - sbW * 0.5f, h * 0.62f, w * 0.5f + sbW * 0.5f, h * 0.62f + sbH);

        // Restart button (Game Over)
        restartBtn.set(w * 0.5f - sbW * 0.5f, h * 0.58f, w * 0.5f + sbW * 0.5f, h * 0.58f + sbH);

        // Dialog "ДАЛІ" button
        float dW = 190f * unit;
        float dH = 56f * unit;
        dialogNextBtn.set(w - 64f * unit - dW, h - 54f * unit - dH, w - 64f * unit, h - 54f * unit);
    }

    public boolean hitCircle(float px, float py, float cx, float cy, float r) {
        float dx = px - cx;
        float dy = py - cy;
        return dx * dx + dy * dy <= (r * 1.15f) * (r * 1.15f);
    }

    public void startJoystick(int pointerId, float px, float py) {
        joyPointerId = pointerId;
        updateJoystick(px, py);
    }

    public void updateJoystick(float px, float py) {
        float dx = px - joyBaseX;
        float dy = py - joyBaseY;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        if (dist > joyRadius) {
            dx = (dx / dist) * joyRadius;
            dy = (dy / dist) * joyRadius;
        }
        joyKnobX = joyBaseX + dx;
        joyKnobY = joyBaseY + dy;
        moveX = dx / joyRadius;
        moveY = dy / joyRadius;
        // Small deadzone for crisp idle
        if (Math.abs(moveX) < 0.08f && Math.abs(moveY) < 0.08f) {
            moveX = 0f;
            moveY = 0f;
        }
    }

    public void releaseJoystick() {
        joyPointerId = -1;
        joyKnobX = joyBaseX;
        joyKnobY = joyBaseY;
        moveX = 0f;
        moveY = 0f;
    }

    public int hitPowerSlot(float px, float py) {
        for (int i = 0; i < PowerType.values().length; i++) {
            if (hitCircle(px, py, powerX[i], powerY[i], powerRadius)) {
                return i;
            }
        }
        return -1;
    }
}
