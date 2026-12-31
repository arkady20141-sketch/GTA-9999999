package com.gta9999999.arcane.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Dynamic in-game stock exchange with 5 fictional companies.
 * Prices drift in real time AND react to city chaos (bank robberies, destroyed company trucks,
 * high wanted levels, broken props).
 */
public class StockMarket {
    public static final int HISTORY_LEN = 18;

    public static class Stock {
        public final String ticker;
        public final String name;
        public final String sector;
        public double price;
        public double prevPrice;
        public int sharesOwned;
        public final float[] history = new float[HISTORY_LEN];
        public int color;

        public Stock(String ticker, String name, String sector, double startPrice, int color) {
            this.ticker = ticker;
            this.name = name;
            this.sector = sector;
            this.price = startPrice;
            this.prevPrice = startPrice;
            this.color = color;
            for (int i = 0; i < HISTORY_LEN; i++) {
                history[i] = (float) startPrice;
            }
        }

        public void pushHistory(double newPrice) {
            this.prevPrice = this.price;
            this.price = Math.max(5.0, Math.min(2500.0, newPrice));
            System.arraycopy(history, 1, history, 0, HISTORY_LEN - 1);
            history[HISTORY_LEN - 1] = (float) this.price;
        }

        public double getDeltaPercent() {
            if (prevPrice <= 0.01) return 0.0;
            return ((price - prevPrice) / prevPrice) * 100.0;
        }
    }

    public final List<Stock> stocks = new ArrayList<>();
    public String lastNews = "Ринок стабільний. Слідкуйте за хаосом у місті!";
    private float tickTimer = 0f;
    private final Random rng = new Random(77);

    public StockMarket() {
        reset();
    }

    public void reset() {
        stocks.clear();
        stocks.add(new Stock("ARC", "ArcaneCorp", "Магія та енергія", 120.0, 0xFF38BDF8));
        stocks.add(new Stock("AET", "Aether Motors", "Авто та вантажівки", 85.0, 0xFFD97706));
        stocks.add(new Stock("VLT", "VaultTrust Bank", "Банки та сейфи", 150.0, 0xFF22C55E));
        stocks.add(new Stock("STL", "SteelGuard", "Охорона та поліція", 64.0, 0xFFEF4444));
        stocks.add(new Stock("GLD", "Gilded Cloth", "Мода і рітейл", 95.0, 0xFFC084FC));
        lastNews = "Ринок відкрито! Впливайте на ціни діями у місті.";
        tickTimer = 0f;
    }

    public Stock find(String ticker) {
        if (ticker == null) return null;
        for (Stock s : stocks) {
            if (s.ticker.equals(ticker)) return s;
        }
        return null;
    }

    public void update(float dt, int wantedStars) {
        tickTimer += dt;
        if (tickTimer < 2.2f) return;
        tickTimer = 0f;

        for (Stock s : stocks) {
            double drift = (rng.nextDouble() - 0.49) * 0.08;
            // Security stock benefits from active chaos/wanted stars!
            if (s.ticker.equals("STL") && wantedStars > 0) {
                drift += 0.022 * wantedStars;
            }
            // Bank slightly dips when city is under lockdown
            if (s.ticker.equals("VLT") && wantedStars >= 3) {
                drift -= 0.025;
            }
            s.pushHistory(s.price * (1.0 + drift));
        }
    }

    public void applyShock(String ticker, double pctChange, String headline) {
        Stock s = find(ticker);
        if (s != null) {
            s.pushHistory(s.price * (1.0 + pctChange));
        }
        if (headline != null && !headline.isEmpty()) {
            lastNews = headline;
        }
    }

    public void onVehicleDestroyed(String companyTicker) {
        if (companyTicker != null) {
            applyShock(companyTicker, -0.14, "📉 Знищено вантажівку " + companyTicker + "! Акції падають.");
        } else {
            applyShock("AET", -0.05, "📉 Масові аварії авто знизили акції Aether Motors.");
        }
        applyShock("STL", 0.06, null);
    }

    public void onRobbery(String affectedTicker, String spotName) {
        String tk = affectedTicker != null ? affectedTicker : "VLT";
        applyShock(tk, -0.18, "🚨 Пограбування: " + spotName + "! " + tk + " втрачає 18%.");
        applyShock("STL", 0.11, null);
    }

    public boolean buy(Player player, String ticker, int count) {
        Stock s = find(ticker);
        if (s == null || count <= 0) return false;
        int cost = (int) Math.ceil(s.price * count);
        if (player.money < cost) return false;
        player.money -= cost;
        s.sharesOwned += count;
        return true;
    }

    public boolean sell(Player player, String ticker, int count) {
        Stock s = find(ticker);
        if (s == null || count <= 0 || s.sharesOwned < count) return false;
        int gain = (int) Math.floor(s.price * count);
        s.sharesOwned -= count;
        player.money += gain;
        return true;
    }

    public int getPortfolioValue() {
        double total = 0.0;
        for (Stock s : stocks) {
            total += s.sharesOwned * s.price;
        }
        return (int) Math.round(total);
    }
}
