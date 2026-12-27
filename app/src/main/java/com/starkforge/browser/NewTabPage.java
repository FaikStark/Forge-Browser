package com.starkforge.browser;

import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Yeni sekme sayfasi: arama kutusu, hizli dugmeler, kisayollar, haberler. */
final class NewTabPage {
    static View build(MainActivity a, boolean incognito) {
        ScrollView scroll = new ScrollView(a);
        LinearLayout box = column(a);
        box.setPadding(dp(a, 14), dp(a, 20), dp(a, 14), dp(a, 24));
        ImageView logo = new ImageView(a);
        logo.setImageResource(R.drawable.logo);
        box.addView(logo, center(dp(a, 84), dp(a, 84)));
        box.addView(text(a, incognito ? "Gizli sekme" : "Forge", 34, Ui.TEXT, Gravity.CENTER));
        if (incognito) {
            box.addView(text(a, "Bu sekme geçmişe yazılmaz. Çerezler diğer sekmelerle ortaktır.", 13, Ui.DIM, Gravity.CENTER));
        }

        LinearLayout search = new LinearLayout(a);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setBackground(Ui.round(a, Ui.FIELD, 28));
        search.setPadding(dp(a, 20), 0, dp(a, 8), 0);
        TextView hint = text(a, a.store.engineName() + " ile ara ya da adres yaz", 16, Ui.DIM, Gravity.START);
        hint.setSingleLine(true);
        hint.setEllipsize(TextUtils.TruncateAt.END);
        search.addView(hint, new LinearLayout.LayoutParams(0, -2, 1));
        search.addView(Ui.icon(a, R.drawable.ic_mic, "Sesli arama", v -> a.voiceSearch()), dp(a, 48), dp(a, 48));
        search.setOnClickListener(v -> a.focusAddress());
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(a, 56));
        sp.topMargin = dp(a, 16);
        box.addView(search, sp);

        LinearLayout pills = new LinearLayout(a);
        pills.setPadding(0, dp(a, 10), 0, dp(a, 10));
        if (a.store.p.getBoolean("aiButton", true)) {
            pills.addView(pill(a, "AI Modu", v -> a.go("https://www.google.com/search?udm=50")), weighted(a));
        }
        pills.addView(pill(a, "Gizli mod", v -> a.newTab("", true)), weighted(a));
        box.addView(pills);

        if (a.store.p.getBoolean("shortcuts", true)) box.addView(shortcuts(a));
        if (!incognito && a.store.p.getBoolean("news", true)) news(a, box);
        scroll.addView(box);
        return scroll;
    }

    /** Yer imleri ve en cok gidilen siteler. */
    private static View shortcuts(MainActivity a) {
        Map<String, String> items = new LinkedHashMap<>();
        JSONArray marks = a.store.list("bookmarks");
        for (int i = 0; i < marks.length() && items.size() < 6; i++) {
            JSONObject m = marks.optJSONObject(i);
            items.put(m.optString("u"), m.optString("t"));
        }
        Map<String, Integer> visits = new LinkedHashMap<>();
        JSONArray history = a.store.list("history");
        for (int i = 0; i < history.length(); i++) {
            String h = Vault.host(history.optJSONObject(i).optString("u"));
            if (!h.isEmpty()) visits.put(h, visits.containsKey(h) ? visits.get(h) + 1 : 1);
        }
        List<String> hosts = new ArrayList<>(visits.keySet());
        hosts.sort((x, y) -> visits.get(y) - visits.get(x));
        for (int i = 0; i < hosts.size() && items.size() < 10; i++) items.put("https://" + hosts.get(i), hosts.get(i));
        if (items.isEmpty()) {
            items.put("https://m.youtube.com", "YouTube");
            items.put("https://tr.wikipedia.org", "Wikipedia");
            items.put("https://github.com", "GitHub");
            items.put("https://starkforge.site", "Stark Forge");
        }
        HorizontalScrollView side = new HorizontalScrollView(a);
        side.setHorizontalScrollBarEnabled(false);
        side.setBackground(Ui.round(a, Ui.PANEL, 24));
        LinearLayout row = new LinearLayout(a);
        row.setPadding(dp(a, 6), dp(a, 14), dp(a, 6), dp(a, 10));
        for (Map.Entry<String, String> e : items.entrySet()) {
            String name = e.getValue().isEmpty() ? Uri.parse(e.getKey()).getHost() : e.getValue();
            if (name == null || name.isEmpty()) name = "?";
            LinearLayout tile = column(a);
            TextView letter = text(a, name.substring(0, 1).toUpperCase(), 20, a.accent(), Gravity.CENTER);
            letter.setBackground(Ui.round(a, Ui.FIELD, 26));
            tile.addView(letter, center(dp(a, 52), dp(a, 52)));
            TextView label = text(a, name, 12, Ui.DIM, Gravity.CENTER);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setPadding(dp(a, 4), dp(a, 6), dp(a, 4), 0);
            tile.addView(label);
            tile.setOnClickListener(v -> a.go(e.getKey()));
            row.addView(tile, dp(a, 76), -2);
        }
        side.addView(row);
        return side;
    }

    private static void news(MainActivity a, LinearLayout box) {
        TextView status = text(a, "Haberler yükleniyor…", 13, Ui.DIM, Gravity.CENTER);
        status.setPadding(0, dp(a, 20), 0, 0);
        box.addView(status);
        Feed.load(a.store.p.getString("feed", Store.FEED), list -> {
            if (list.isEmpty()) {
                status.setText("Haberler alınamadı");
                return;
            }
            box.removeView(status);
            for (Feed.News n : list) {
                LinearLayout card = column(a);
                card.setBackground(Ui.round(a, Ui.PANEL, 20));
                card.setClipToOutline(true);
                if (n.image != null && !a.store.p.getBoolean("noimages", false)) {
                    ImageView img = new ImageView(a);
                    img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    img.setBackgroundColor(Ui.FIELD);
                    card.addView(img, new LinearLayout.LayoutParams(-1, dp(a, 190)));
                    Feed.image(n.image, img);
                }
                TextView title = text(a, n.title, 17, Ui.TEXT, Gravity.START);
                title.setPadding(dp(a, 16), dp(a, 14), dp(a, 16), dp(a, 4));
                card.addView(title);
                TextView source = text(a, Vault.host(n.link), 12, Ui.DIM, Gravity.START);
                source.setPadding(dp(a, 16), 0, dp(a, 16), dp(a, 14));
                card.addView(source);
                card.setOnClickListener(v -> a.go(n.link));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = dp(a, 12);
                box.addView(card, lp);
            }
        });
    }

    private static int dp(MainActivity a, float v) { return Ui.dp(a, v); }

    private static LinearLayout column(MainActivity a) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private static LinearLayout.LayoutParams center(int w, int h) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.gravity = Gravity.CENTER_HORIZONTAL;
        return p;
    }

    private static LinearLayout.LayoutParams weighted(MainActivity a) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(a, 46), 1);
        p.setMargins(dp(a, 4), 0, dp(a, 4), 0);
        return p;
    }

    private static TextView pill(MainActivity a, String s, View.OnClickListener l) {
        TextView t = text(a, s, 15, Ui.TEXT, Gravity.CENTER);
        GradientDrawable g = Ui.round(a, Ui.PANEL, 23);
        g.setStroke(dp(a, 1), 0xFF2A2A33);
        t.setBackground(g);
        t.setOnClickListener(l);
        return t;
    }

    private static TextView text(MainActivity a, String s, int size, int color, int gravity) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(gravity | Gravity.CENTER_VERTICAL);
        return t;
    }
}
