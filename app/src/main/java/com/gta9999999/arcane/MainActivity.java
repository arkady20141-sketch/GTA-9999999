package com.gta9999999.arcane;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.gta9999999.arcane.game.CheatConsole;
import com.gta9999999.arcane.game.GameEngine;
import com.gta9999999.arcane.gl.GLRenderer3D;
import com.gta9999999.arcane.ui.HudOverlayView;

/**
 * Fullscreen landscape Android Activity hosting the real-time OpenGL ES 2.0 3D world
 * (GLSurfaceView + GLRenderer3D), transparent 2D HUD & touch controls overlay,
 * and on-screen Cheat Console modal ("skip", "all", "skipall", etc.).
 */
public class MainActivity extends Activity implements HudOverlayView.HostListener {
    private GameEngine engine;
    private GLSurfaceView glView;
    private HudOverlayView hudView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        engine = new GameEngine();

        glView = new GLSurfaceView(this);
        glView.setEGLContextClientVersion(2);
        glView.setPreserveEGLContextOnPause(true);

        GLRenderer3D renderer3D = new GLRenderer3D(engine, () -> {
            if (hudView != null) {
                hudView.postInvalidate();
            }
        });
        glView.setRenderer(renderer3D);
        glView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);

        hudView = new HudOverlayView(this, engine, renderer3D, this);

        FrameLayout container = new FrameLayout(this);
        container.addView(glView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        container.addView(hudView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        setContentView(container);
        hideSystemBars();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemBars();
        if (glView != null) {
            glView.onResume();
        }
    }

    @Override
    protected void onPause() {
        if (glView != null) {
            glView.onPause();
        }
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemBars();
        }
    }

    @SuppressWarnings("deprecation")
    private void hideSystemBars() {
        View decor = getWindow().getDecorView();
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            );
        }
    }

    @Override
    public void onOpenCheatConsole() {
        runOnUiThread(this::showCheatDialog);
    }

    private void showCheatDialog() {
        int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF0F1326);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(2), 0xFFC084FC);
        root.setBackground(bg);

        TextView title = new TextView(this);
        title.setText(">_ КОНСОЛЬ ЧИТ-КОДІВ");
        title.setTextColor(0xFFFFD166);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("skip — пройти поточну місію | all — відкрити всі суперсили | skipall — вільний режим");
        hint.setTextColor(0xFFCBD5E1);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hint.setPadding(0, dp(4), 0, dp(10));
        root.addView(hint);

        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(0, 0, 0, dp(10));

        EditText input = new EditText(this);
        input.setHint("Введіть команду (наприклад: skip або all)");
        input.setHintTextColor(0xFF64748B);
        input.setTextColor(Color.WHITE);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(0xFF1E293B);
        inputBg.setCornerRadius(dp(10));
        inputBg.setStroke(dp(1), 0xFF38BDF8);
        input.setBackground(inputBg);
        input.setPadding(dp(12), dp(10), dp(12), dp(10));

        TextView output = new TextView(this);
        output.setTextColor(0xFF67E8F9);
        output.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        output.setPadding(0, dp(8), 0, dp(4));
        output.setText("Готово. Введіть help для повного списку.");

        String[] quickCmds = {"skip", "all", "skipall", "clear", "heal", "outfit", "car", "chaos", "help"};
        for (String cmd : quickCmds) {
            Button chip = new Button(this);
            chip.setText(cmd);
            chip.setAllCaps(false);
            chip.setTextColor(Color.WHITE);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            GradientDrawable cbg = new GradientDrawable();
            cbg.setColor((cmd.equals("skip") || cmd.equals("all")) ? 0xFF7C3AED : 0xFF334155);
            cbg.setCornerRadius(dp(8));
            chip.setBackground(cbg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
            lp.setMargins(0, 0, dp(6), 0);
            chip.setLayoutParams(lp);
            chip.setPadding(dp(12), 0, dp(12), 0);
            chip.setOnClickListener(v -> {
                input.setText(cmd);
                runCheatCommand(cmd, output);
            });
            chips.addView(chip);
        }
        scroll.addView(chips);
        root.addView(scroll);
        root.addView(input);
        root.addView(output);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END);
        btnRow.setPadding(0, dp(10), 0, 0);

        Button execBtn = new Button(this);
        execBtn.setText("ВИКОНАТИ");
        execBtn.setTextColor(Color.WHITE);
        GradientDrawable ebg = new GradientDrawable();
        ebg.setColor(0xFF7C3AED);
        ebg.setCornerRadius(dp(10));
        execBtn.setBackground(ebg);
        execBtn.setPadding(dp(18), dp(8), dp(18), dp(8));

        Button closeBtn = new Button(this);
        closeBtn.setText("ЗАКРИТИ");
        closeBtn.setTextColor(0xFFCBD5E1);
        GradientDrawable clbg = new GradientDrawable();
        clbg.setColor(0xFF1E293B);
        clbg.setCornerRadius(dp(10));
        closeBtn.setBackground(clbg);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, 0, dp(10), 0);
        closeBtn.setLayoutParams(clp);
        closeBtn.setPadding(dp(18), dp(8), dp(18), dp(8));

        btnRow.addView(closeBtn);
        btnRow.addView(execBtn);
        root.addView(btnRow);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(root)
                .setCancelable(true)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        execBtn.setOnClickListener(v -> {
            runCheatCommand(input.getText().toString(), output);
            input.setText("");
        });
        input.setOnEditorActionListener((tv, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                runCheatCommand(input.getText().toString(), output);
                input.setText("");
                return true;
            }
            return false;
        });
        closeBtn.setOnClickListener(v -> {
            dialog.dismiss();
            hideSystemBars();
        });
        dialog.setOnDismissListener(d -> hideSystemBars());
        dialog.show();
    }

    private void runCheatCommand(String raw, TextView output) {
        engine.enqueueAction(() -> {
            CheatConsole.Result res = CheatConsole.execute(raw, engine);
            runOnUiThread(() -> {
                output.setTextColor(res.ok ? 0xFF34D399 : 0xFFF87171);
                output.setText(res.message);
            });
        });
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }
}
