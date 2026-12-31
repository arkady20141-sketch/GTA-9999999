package com.gta9999999.arcane;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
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
import android.widget.ScrollView;
import android.widget.TextView;

import com.gta9999999.arcane.game.CheatConsole;
import com.gta9999999.arcane.game.GameEngine;
import com.gta9999999.arcane.game.Outfit;
import com.gta9999999.arcane.game.Player;
import com.gta9999999.arcane.game.Property;
import com.gta9999999.arcane.game.StockMarket;
import com.gta9999999.arcane.game.WeaponType;
import com.gta9999999.arcane.gl.GLRenderer3D;
import com.gta9999999.arcane.ui.HudOverlayView;

import java.util.Locale;

/**
 * Fullscreen landscape Android Activity hosting:
 *  - Real-time OpenGL ES 2.0 3D world (GLSurfaceView + GLRenderer3D)
 *  - Transparent 2D HUD, Aim/Zoom crosshair, multi-touch controls (HudOverlayView)
 *  - Interactive modals: Clothing Shop, Weapon Shop, Property, Phone/Stock Market, Cheat Console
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
            if (hudView != null) hudView.postInvalidate();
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
        if (glView != null) glView.onResume();
    }

    @Override
    protected void onPause() {
        if (glView != null) glView.onPause();
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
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

    // =========================================================
    // Modal Helpers
    // =========================================================

    private LinearLayout createModalRoot(int borderColor, String heading, String subtitle) {
        int pad = dp(14);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackground(roundedBg(0xFF0F1326, borderColor, 16, 2));

        TextView title = new TextView(this);
        title.setText(heading);
        title.setTextColor(0xFFFFD166);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        if (subtitle != null) {
            TextView sub = new TextView(this);
            sub.setText(subtitle);
            sub.setTextColor(0xFFCBD5E1);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            sub.setPadding(0, dp(2), 0, dp(8));
            root.addView(sub);
        }
        return root;
    }

    private AlertDialog showStyledDialog(LinearLayout root) {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(root)
                .setCancelable(true)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        dialog.setOnDismissListener(d -> hideSystemBars());
        dialog.show();
        return dialog;
    }

    private Button makeBtn(String label, int bgColor, int textColor) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(textColor);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setBackground(roundedBg(bgColor, 0x00000000, 9, 0));
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        return b;
    }

    private GradientDrawable roundedBg(int fill, int stroke, int radiusDp, int strokeDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) gd.setStroke(dp(strokeDp), stroke);
        return gd;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    // =========================================================
    // 1. Clothing Shop Modal (Outfits / Disguise / Armor / Helmet)
    // =========================================================

    @Override
    public void onOpenClothingShop() {
        runOnUiThread(this::showClothingShopDialog);
    }

    private void showClothingShopDialog() {
        LinearLayout root = createModalRoot(0xFFC084FC,
                "МАГАЗИН ОДЯГУ ТА ЗАХИСТУ",
                "Баланс: $" + engine.player.money + " • Зміна одягу поза полем зору поліції скидає прикмети!");

        TextView status = new TextView(this);
        status.setTextColor(0xFF67E8F9);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        status.setPadding(0, 0, 0, dp(6));
        root.addView(status);

        // Armor & Helmet quick row
        LinearLayout gearRow = new LinearLayout(this);
        gearRow.setOrientation(LinearLayout.HORIZONTAL);
        Button armorBtn = makeBtn("Броня 100% ($" + Player.ARMOR_PRICE + ")", 0xFF0284C7, Color.WHITE);
        Button helmetBtn = makeBtn("Шолом ($" + Player.HELMET_PRICE + ")", 0xFFD97706, Color.WHITE);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        gp.setMargins(0, 0, dp(6), dp(8));
        armorBtn.setLayoutParams(gp);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        hp.setMargins(0, 0, 0, dp(8));
        helmetBtn.setLayoutParams(hp);
        armorBtn.setOnClickListener(v -> engine.enqueueAction(() -> {
            String msg = engine.buyArmor();
            runOnUiThread(() -> status.setText(msg + " • Баланс: $" + engine.player.money));
        }));
        helmetBtn.setOnClickListener(v -> engine.enqueueAction(() -> {
            String msg = engine.buyHelmet();
            runOnUiThread(() -> status.setText(msg + " • Баланс: $" + engine.player.money));
        }));
        gearRow.addView(armorBtn);
        gearRow.addView(helmetBtn);
        root.addView(gearRow);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        for (Outfit o : Outfit.CATALOG) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(7), dp(10), dp(7));
            row.setBackground(roundedBg(0xFF1E293B, o.cloakColor, 10, 1));
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rp.setMargins(0, 0, 0, dp(6));
            row.setLayoutParams(rp);

            TextView info = new TextView(this);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            info.setTextColor(Color.WHITE);
            info.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            info.setText(o.name + " [" + o.styleTag + "]\n" + o.appearanceTrait + " • +" + o.armorBonus + " броні");

            boolean owned = engine.player.unlockedOutfits[o.id];
            boolean equipped = engine.player.outfitId == o.id;
            Button buyBtn = makeBtn(equipped ? "ОДЯГНЕНО" : (owned ? "ОДЯГТИ" : "$" + o.price),
                    equipped ? 0xFF059669 : (owned ? 0xFF4F46E5 : 0xFF7C3AED), Color.WHITE);
            buyBtn.setOnClickListener(v -> engine.enqueueAction(() -> {
                String msg = engine.buyOrEquipOutfit(o.id);
                runOnUiThread(() -> {
                    status.setText(msg + " • Баланс: $" + engine.player.money);
                    buyBtn.setText("ОДЯГНЕНО");
                });
            }));

            row.addView(info);
            row.addView(buyBtn);
            list.addView(row);
        }
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(195)));

        AlertDialog dialog = showStyledDialog(root);
        Button close = makeBtn("ЗАКРИТИ", 0xFF334155, 0xFFE2E8F0);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(38));
        cp.gravity = Gravity.END;
        cp.topMargin = dp(8);
        close.setLayoutParams(cp);
        close.setOnClickListener(v -> dialog.dismiss());
        root.addView(close);
    }

    // =========================================================
    // 2. Weapon Shop Modal (Full Arsenal + Ammo)
    // =========================================================

    @Override
    public void onOpenWeaponShop() {
        runOnUiThread(this::showWeaponShopDialog);
    }

    private void showWeaponShopDialog() {
        LinearLayout root = createModalRoot(0xFFF59E0B,
                "ЗБРОЙОВИЙ МАГАЗИН",
                "Баланс: $" + engine.player.money + " • Використовуйте «ПРИЦІЛ» для точних пострілів у руки/ноги/голову!");

        TextView status = new TextView(this);
        status.setTextColor(0xFFFEF08A);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        status.setPadding(0, 0, 0, dp(6));
        root.addView(status);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        for (WeaponType w : WeaponType.values()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(7), dp(10), dp(7));
            row.setBackground(roundedBg(0xFF1E293B, w.color, 10, 1));
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rp.setMargins(0, 0, 0, dp(6));
            row.setLayoutParams(rp);

            TextView info = new TextView(this);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            info.setTextColor(Color.WHITE);
            info.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            info.setText(w.displayName + "\nШкода: " + (int) w.damage +
                    " • Дальн.: " + (int) w.range +
                    (w.melee ? " • Ближній" : " • Патр.: " + (engine.player.infiniteAmmo ? "∞" : engine.player.getAmmo(w))));

            boolean owned = engine.player.ownsWeapon(w);
            Button actionBtn = makeBtn(engine.player.equippedWeapon == w ? "АКТИВНА"
                    : (owned ? "ВЗЯТИ" : "$" + w.price),
                    owned ? 0xFF059669 : 0xFFD97706, Color.WHITE);
            actionBtn.setOnClickListener(v -> engine.enqueueAction(() -> {
                String msg = engine.buyOrEquipWeapon(w);
                runOnUiThread(() -> {
                    status.setText(msg + " • Баланс: $" + engine.player.money);
                    actionBtn.setText("АКТИВНА");
                });
            }));
            row.addView(info);
            row.addView(actionBtn);

            if (!w.melee && owned) {
                Button ammoBtn = makeBtn("+" + w.ammoPack + " ($" + w.getAmmoPrice() + ")", 0xFF334155, 0xFFFEF08A);
                LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                ap.leftMargin = dp(6);
                ammoBtn.setLayoutParams(ap);
                ammoBtn.setOnClickListener(v -> engine.enqueueAction(() -> {
                    String msg = engine.buyWeaponAmmo(w);
                    runOnUiThread(() -> status.setText(msg + " • Баланс: $" + engine.player.money));
                }));
                row.addView(ammoBtn);
            }
            list.addView(row);
        }
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(220)));

        AlertDialog dialog = showStyledDialog(root);
        Button close = makeBtn("ЗАКРИТИ", 0xFF334155, 0xFFE2E8F0);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(38));
        cp.gravity = Gravity.END; cp.topMargin = dp(8);
        close.setLayoutParams(cp);
        close.setOnClickListener(v -> dialog.dismiss());
        root.addView(close);
    }

    // =========================================================
    // 3. Real Estate Property Modal
    // =========================================================

    @Override
    public void onOpenPropertyDialog(Property property) {
        runOnUiThread(() -> showPropertyDialog(property));
    }

    private void showPropertyDialog(Property pr) {
        int totalIncome = 0;
        for (Property p : engine.properties) if (p.owned) totalIncome += p.incomePer30s;

        LinearLayout root = createModalRoot(pr.owned ? 0xFF22C55E : 0xFFFFD166,
                "НЕРУХОМІСТЬ: " + pr.name,
                pr.typeLabel + " • Баланс: $" + engine.player.money + " • Загальний дохід: +$" + totalIncome + "/30с");

        TextView desc = new TextView(this);
        desc.setTextColor(Color.WHITE);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        desc.setPadding(0, dp(4), 0, dp(12));
        desc.setText("Ціна: $" + pr.price +
                "\nПасивний дохід: +$" + pr.incomePer30s + " кожні 30 секунд" +
                "\nФункція: Безпечна зона (швидко скидає рівень розшуку поліції!)" +
                "\nСтатус: " + (pr.owned ? "У ВАШІЙ ВЛАСНОСТІ ✓" : "ДОСТУПНО ДЛЯ КУПІВЛІ"));
        root.addView(desc);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);

        AlertDialog dialog = showStyledDialog(root);
        Button close = makeBtn("ЗАКРИТИ", 0xFF334155, 0xFFE2E8F0);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(40));
        cp.rightMargin = dp(8);
        close.setLayoutParams(cp);
        close.setOnClickListener(v -> dialog.dismiss());
        row.addView(close);

        if (!pr.owned) {
            Button buy = makeBtn("КУПИТИ ЗА $" + pr.price, 0xFF16A34A, Color.WHITE);
            buy.setOnClickListener(v -> engine.enqueueAction(() -> {
                String msg = engine.buyProperty(pr);
                runOnUiThread(() -> {
                    desc.setText(msg);
                    dialog.dismiss();
                });
            }));
            row.addView(buy);
        }
        root.addView(row);
    }

    // =========================================================
    // 4. Phone / Dynamic Stock Market Modal
    // =========================================================

    @Override
    public void onOpenStockPhone() {
        runOnUiThread(this::showStockPhoneDialog);
    }

    private void showStockPhoneDialog() {
        LinearLayout root = createModalRoot(0xFF34D399,
                "ТЕЛЕФОН • БІРЖА АКЦІЙ",
                engine.stockMarket.lastNews);

        TextView header = new TextView(this);
        header.setTextColor(0xFF4ADE80);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        header.setTypeface(null, Typeface.BOLD);
        header.setPadding(0, 0, 0, dp(8));
        header.setText("Готівка: $" + engine.player.money + " • Портфель: $" + engine.stockMarket.getPortfolioValue());
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        Runnable[] refreshRef = new Runnable[1];
        refreshRef[0] = () -> {
            list.removeAllViews();
            header.setText("Готівка: $" + engine.player.money + " • Портфель: $" + engine.stockMarket.getPortfolioValue());
            for (StockMarket.Stock s : engine.stockMarket.stocks) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(8), dp(6), dp(8), dp(6));
                row.setBackground(roundedBg(0xFF1E293B, s.color, 10, 1));
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rp.setMargins(0, 0, 0, dp(6));
                row.setLayoutParams(rp);

                double delta = s.getDeltaPercent();
                String arrow = delta >= 0 ? "▲" : "▼";
                TextView info = new TextView(this);
                info.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                info.setTextColor(Color.WHITE);
                info.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                info.setText(String.format(Locale.US, "%s (%s)\n$%.1f %s %.1f%% • У вас: %d",
                        s.name, s.ticker, s.price, arrow, Math.abs(delta), s.sharesOwned));

                SparklineView chart = new SparklineView(this, s.history, s.color);
                LinearLayout.LayoutParams chartLp = new LinearLayout.LayoutParams(dp(74), dp(32));
                chartLp.setMargins(dp(4), 0, dp(6), 0);
                chart.setLayoutParams(chartLp);

                Button buy1 = makeBtn("+1", 0xFF059669, Color.WHITE);
                Button buy10 = makeBtn("+10", 0xFF047857, Color.WHITE);
                Button sell1 = makeBtn("-1", 0xFFDC2626, Color.WHITE);
                Button sellAll = makeBtn("-10", 0xFF991B1B, Color.WHITE);

                for (Button b : new Button[]{buy1, buy10, sell1, sellAll}) {
                    LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(44), dp(34));
                    blp.leftMargin = dp(4);
                    b.setLayoutParams(blp);
                    b.setPadding(0, 0, 0, 0);
                }

                buy1.setOnClickListener(v -> engine.enqueueAction(() -> {
                    engine.stockMarket.buy(engine.player, s.ticker, 1);
                    runOnUiThread(refreshRef[0]);
                }));
                buy10.setOnClickListener(v -> engine.enqueueAction(() -> {
                    engine.stockMarket.buy(engine.player, s.ticker, 10);
                    runOnUiThread(refreshRef[0]);
                }));
                sell1.setOnClickListener(v -> engine.enqueueAction(() -> {
                    engine.stockMarket.sell(engine.player, s.ticker, 1);
                    runOnUiThread(refreshRef[0]);
                }));
                sellAll.setOnClickListener(v -> engine.enqueueAction(() -> {
                    engine.stockMarket.sell(engine.player, s.ticker, 10);
                    runOnUiThread(refreshRef[0]);
                }));

                row.addView(info);
                row.addView(chart);
                row.addView(buy1);
                row.addView(buy10);
                row.addView(sell1);
                row.addView(sellAll);
                list.addView(row);
            }
        };
        refreshRef[0].run();

        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(220)));

        AlertDialog dialog = showStyledDialog(root);
        Button refreshBtn = makeBtn("ОНОВИТИ", 0xFF2563EB, Color.WHITE);
        Button close = makeBtn("ЗАКРИТИ", 0xFF334155, 0xFFE2E8F0);
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END);
        btnRow.setPadding(0, dp(8), 0, 0);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
        rlp.rightMargin = dp(8);
        refreshBtn.setLayoutParams(rlp);
        refreshBtn.setOnClickListener(v -> refreshRef[0].run());
        close.setOnClickListener(v -> dialog.dismiss());
        btnRow.addView(refreshBtn);
        btnRow.addView(close);
        root.addView(btnRow);
    }

    /** Lightweight Canvas sparkline chart for the in-game Stock Market phone app. */
    private static class SparklineView extends View {
        private final float[] data;
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path p = new Path();

        SparklineView(Context ctx, float[] data, int color) {
            super(ctx);
            this.data = data;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(3f);
            line.setColor(color);
        }

        @Override
        protected void onDraw(Canvas c) {
            if (data == null || data.length < 2) return;
            float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
            for (float v : data) {
                if (v < min) min = v;
                if (v > max) max = v;
            }
            float span = Math.max(1f, max - min);
            float w = getWidth(), h = getHeight();
            p.reset();
            for (int i = 0; i < data.length; i++) {
                float x = (i / (float) (data.length - 1)) * w;
                float y = h - 4f - ((data[i] - min) / span) * (h - 8f);
                if (i == 0) p.moveTo(x, y);
                else p.lineTo(x, y);
            }
            c.drawPath(p, line);
        }
    }

    // =========================================================
    // 5. Cheat Console Modal (money, guns, properties, disarm, skip, all, ...)
    // =========================================================

    @Override
    public void onOpenCheatConsole() {
        runOnUiThread(this::showCheatDialog);
    }

    private void showCheatDialog() {
        LinearLayout root = createModalRoot(0xFFC084FC,
                ">_ КОНСОЛЬ ЧИТ-КОДІВ",
                "money (+$1M) | guns (вся зброя ∞) | properties (всі будинки) | disarm (роззброїти) | skip | all");

        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(0, 0, 0, dp(10));

        EditText input = new EditText(this);
        input.setHint("Введіть команду (наприклад: money, guns, disarm, skip, all)");
        input.setHintTextColor(0xFF64748B);
        input.setTextColor(Color.WHITE);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setBackground(roundedBg(0xFF1E293B, 0xFF38BDF8, 10, 1));
        input.setPadding(dp(12), dp(10), dp(12), dp(10));

        TextView output = new TextView(this);
        output.setTextColor(0xFF67E8F9);
        output.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        output.setPadding(0, dp(8), 0, dp(4));
        output.setText("Готово. Введіть help для повного списку.");

        String[] quickCmds = {"money", "guns", "properties", "disarm", "skip", "all",
                "skipall", "clear", "heal", "outfit", "car", "chaos", "help"};
        for (String cmd : quickCmds) {
            boolean highlight = cmd.equals("money") || cmd.equals("guns") ||
                    cmd.equals("properties") || cmd.equals("disarm") ||
                    cmd.equals("skip") || cmd.equals("all");
            Button chip = makeBtn(cmd, highlight ? 0xFF7C3AED : 0xFF334155, Color.WHITE);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
            lp.setMargins(0, 0, dp(6), 0);
            chip.setLayoutParams(lp);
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

        Button execBtn = makeBtn("ВИКОНАТИ", 0xFF7C3AED, Color.WHITE);
        Button closeBtn = makeBtn("ЗАКРИТИ", 0xFF1E293B, 0xFFCBD5E1);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, 0, dp(10), 0);
        closeBtn.setLayoutParams(clp);
        btnRow.addView(closeBtn);
        btnRow.addView(execBtn);
        root.addView(btnRow);

        AlertDialog dialog = showStyledDialog(root);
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
        closeBtn.setOnClickListener(v -> dialog.dismiss());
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
}
