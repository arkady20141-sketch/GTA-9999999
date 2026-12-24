package com.gta9999999.arcane.game;

import android.content.Context;
import android.graphics.Canvas;
import android.os.Build;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import com.gta9999999.arcane.ui.ControlsOverlay;

/**
 * High-performance SurfaceView driving the 60 FPS game loop and multi-touch controls.
 */
public class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {
    public interface HostListener {
        void onOpenCheatConsole();
    }

    public final GameEngine engine = new GameEngine();
    public final ControlsOverlay controls = new ControlsOverlay();
    private final Renderer renderer = new Renderer();
    private final HostListener hostListener;

    private Thread loopThread;
    private volatile boolean running = false;

    public GameView(Context context, HostListener hostListener) {
        super(context);
        this.hostListener = hostListener;
        getHolder().addCallback(this);
        setFocusable(true);
        setKeepScreenOn(true);
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        controls.layout(getWidth(), getHeight());
        startLoop();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        controls.layout(width, height);
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        stopLoop();
    }

    public void resume() {
        if (getHolder().getSurface().isValid()) {
            startLoop();
        }
    }

    public void pause() {
        stopLoop();
    }

    private void startLoop() {
        if (running) return;
        running = true;
        loopThread = new Thread(this, "ArcaneViceLoop");
        loopThread.start();
    }

    private void stopLoop() {
        running = false;
        if (loopThread != null) {
            try {
                loopThread.join(1000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            loopThread = null;
        }
    }

    @Override
    public void run() {
        long prevTime = System.nanoTime();
        SurfaceHolder holder = getHolder();

        while (running) {
            long now = System.nanoTime();
            float dt = (now - prevTime) / 1_000_000_000f;
            prevTime = now;

            // Sync joystick input into engine
            engine.inputX = controls.moveX;
            engine.inputY = controls.moveY;
            engine.update(dt);

            Canvas canvas = null;
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    canvas = holder.lockHardwareCanvas();
                } else {
                    canvas = holder.lockCanvas();
                }
                if (canvas != null) {
                    renderer.render(canvas, engine, controls);
                }
            } catch (Exception ignored) {
                // Gracefully skip frame if surface is tearing down
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas);
                    } catch (Exception ignored) {
                    }
                }
            }

            // Cap loop gently around ~60 FPS to save battery & thermals
            long frameMs = (System.nanoTime() - now) / 1_000_000L;
            long sleepMs = 16L - frameMs;
            if (sleepMs > 1L) {
                try {
                    Thread.sleep(sleepMs);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int idx = event.getActionIndex();
        int pointerId = event.getPointerId(idx);
        float px = event.getX(idx);
        float py = event.getY(idx);

        // State-specific modal touch routing
        if (engine.state == GameState.TITLE) {
            if (action == MotionEvent.ACTION_DOWN) {
                if (controls.startBtn.contains(px, py) || py > controls.height * 0.45f) {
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
                if (controls.cheatBtn.contains(px, py)) {
                    if (hostListener != null) hostListener.onOpenCheatConsole();
                } else {
                    engine.enqueueAction(engine::togglePause);
                }
            }
            return true;
        }

        if (engine.state == GameState.GAME_OVER) {
            if (action == MotionEvent.ACTION_DOWN) {
                if (controls.restartBtn.contains(px, py)) {
                    engine.enqueueAction(() -> engine.resetWorld(false));
                }
            }
            return true;
        }

        // Active multi-touch PLAYING routing
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                handlePointerDown(pointerId, px, py);
                break;

            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < event.getPointerCount(); i++) {
                    if (event.getPointerId(i) == controls.joyPointerId) {
                        controls.updateJoystick(event.getX(i), event.getY(i));
                    }
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL:
                if (pointerId == controls.joyPointerId || action == MotionEvent.ACTION_CANCEL) {
                    controls.releaseJoystick();
                }
                break;
        }
        return true;
    }

    private void handlePointerDown(int pointerId, float px, float py) {
        // 1. Top bar buttons (Cheat console & Pause)
        if (controls.cheatBtn.contains(px, py)) {
            if (hostListener != null) hostListener.onOpenCheatConsole();
            return;
        }
        if (controls.pauseBtn.contains(px, py)) {
            engine.enqueueAction(engine::togglePause);
            return;
        }

        // 2. Primary Attack / Exit button
        if (controls.hitCircle(px, py, controls.actX, controls.actY, controls.actRadius)) {
            engine.enqueueAction(engine::onPrimaryAction);
            return;
        }

        // 3. Contextual 2-option hijack buttons
        if (engine.nearbyVehicle != null && engine.player.currentVehicle == null) {
            if (controls.hitCircle(px, py, controls.loudX, controls.loudY, controls.hijackRadius)) {
                engine.enqueueAction(() -> engine.hijackNearest(false));
                return;
            }
            if (controls.hitCircle(px, py, controls.magicX, controls.magicY, controls.hijackRadius)) {
                engine.enqueueAction(() -> engine.hijackNearest(true));
                return;
            }
        }

        // 4. Contextual Tailor Shop button
        if (engine.nearbyTailor != null &&
                controls.hitCircle(px, py, controls.outfitX, controls.outfitY, controls.outfitRadius)) {
            engine.enqueueAction(engine::useTailorShop);
            return;
        }

        // 5. Superpower dock (8 slots, zero mana!)
        int slot = controls.hitPowerSlot(px, py);
        if (slot >= 0) {
            PowerType type = PowerType.values()[slot];
            engine.enqueueAction(() -> engine.castPower(type));
            return;
        }

        // 6. Left side virtual joystick
        if (px < controls.width * 0.42f && controls.joyPointerId == -1) {
            controls.startJoystick(pointerId, px, py);
        }
    }
}
