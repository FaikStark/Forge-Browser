package com.starkforge.browser;

import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.TextClock;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;


/** Yeni sekme sayfasi: arama kutusu, hizli dugmeler, kisayollar, haberler. */
final class NewTabPage {
    static View build(MainActivity a, boolean incognito) {
        ScrollView scroll = new ScrollView(a);
        LinearLayout box = column(a);
        box.setPadding(dp(a, 14), dp(a, 20), dp(a, 14), dp(a, 24));
        if (incognito) {
            box.addView(text(a, "Gizli sekme", 34, Ui.TEXT, Gravity.CENTER));
            box.addView(text(a, "Bu sekme geçmişe yazılmaz. Çerezler diğer sekmelerle ortaktır.", 13, Ui.DIM, Gravity.CENTER));
        } else {
            TextClock clock = new TextClock(a);
            clock.setFormat24Hour("HH:mm");
            clock.setFormat12Hour("HH:mm");
            clock.setTextSize(68);
            clock.setTextColor(Ui.TEXT);
            clock.setTypeface(android.graphics.Typeface.create("sans-serif-thin", android.graphics.Typeface.NORMAL));
            clock.setGravity(Gravity.CENTER);
            box.addView(clock);
            int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
            String hello = hour < 6 ? "İyi geceler" : hour < 12 ? "Günaydın" : hour < 18 ? "İyi günler" : "İyi akşamlar";
            String date = new java.text.SimpleDateFormat("d MMMM EEEE", new java.util.Locale("tr", "TR")).format(new java.util.Date());
            box.addView(text(a, hello + " · " + date, 14, 0xFFD8D8E0, Gravity.CENTER));
        }

        LinearLayout search = new LinearLayout(a);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setBackground(glass(a, 28));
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
        pills.addView(pill(a, "Arka plan", v -> a.extras.walls()), weighted(a));
        box.addView(pills);

        if (a.store.p.getBoolean("shortcuts", true)) box.addView(shortcuts(a));
        if (!incognito && a.store.p.getBoolean("news", true)) news(a, box);
        scroll.addView(box);
        scroll.setFillViewport(true);
        scroll.setBackground(incognito ? null : a.extras.wallpaper());
        return scroll;
    }

    /** Duzenlenebilir kisayollar: dokun ac, basili tut kaldir. */
    private static View shortcuts(MainActivity a) {
        JSONArray saved = a.store.list("tiles");
        if (saved.length() == 0) {
            saved.put(Store.item("YouTube", "https://m.youtube.com"));
            saved.put(Store.item("Wikipedia", "https://tr.wikipedia.org"));
            saved.put(Store.item("GitHub", "https://github.com"));
            saved.put(Store.item("Stark Forge", "https://starkforge.site"));
        }
        JSONArray tiles = saved;
        GridLayout grid = new GridLayout(a);
        grid.setColumnCount(4);
        grid.setPadding(0, dp(a, 6), 0, 0);
        int width = (a.getResources().getDisplayMetrics().widthPixels - dp(a, 28)) / 4 - dp(a, 8);
        for (int i = 0; i <= tiles.length(); i++) {
            JSONObject o = i < tiles.length() ? tiles.optJSONObject(i) : null;
            final int index = i;
            String name = o == null ? "Ekle" : o.optString("t");
            LinearLayout tile = column(a);
            tile.setBackground(glass(a, 18));
            tile.setPadding(dp(a, 4), dp(a, 10), dp(a, 4), dp(a, 8));
            TextView letter = text(a, o == null || name.isEmpty() ? "+" : name.substring(0, 1).toUpperCase(new java.util.Locale("tr")), 20, 0xFF000000, Gravity.CENTER);
            letter.setBackground(Ui.round(a, a.accent(), 14));
            tile.addView(letter, center(dp(a, 44), dp(a, 44)));
            TextView label = text(a, name, 12, Ui.TEXT, Gravity.CENTER);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setPadding(0, dp(a, 6), 0, 0);
            tile.addView(label);
            if (o == null) {
                tile.setOnClickListener(v -> Ui.ask(a, "Kısayol ekle", new String[]{"Ad", "Adres"}, null, x -> {
                    if (x[1].isEmpty()) return;
                    String url = x[1].startsWith("http") ? x[1] : "https://" + x[1];
                    tiles.put(Store.item(x[0].isEmpty() ? Vault.host(url) : x[0], url));
                    a.store.save("tiles", tiles);
                    a.refreshHome();
                }));
            } else {
                tile.setOnClickListener(v -> a.go(o.optString("u")));
                tile.setOnLongClickListener(v -> {
                    new android.app.AlertDialog.Builder(a).setTitle(name + " kaldırılsın mı?").setNegativeButton("Vazgeç", null)
                            .setPositiveButton("Kaldır", (d, w) -> { tiles.remove(index); a.store.save("tiles", tiles); a.refreshHome(); }).show();
                    return true;
                });
            }
            GridLayout.LayoutParams p = new GridLayout.LayoutParams();
            p.width = width;
            p.setMargins(dp(a, 4), dp(a, 4), dp(a, 4), dp(a, 4));
            grid.addView(tile, p);
        }
        return grid;
    }

    private static GradientDrawable glass(MainActivity a, int radius) {
        GradientDrawable g = Ui.round(a, 0x22FFFFFF, radius);
        g.setStroke(dp(a, 1), 0x2EFFFFFF);
        return g;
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
        t.setBackground(glass(a, 23));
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
