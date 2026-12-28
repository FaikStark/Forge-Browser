package com.starkforge.browser;

import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Acilir menu, sekme izgarasi ve ayarlar ekrani. */
final class Screens {
    private final MainActivity a;

    Screens(MainActivity a) { this.a = a; }

    private int dp(float v) { return Ui.dp(a, v); }

    TextView text(String s, int size, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    // ---------- Acilir menu ----------

    void menu(View anchor) {
        LinearLayout box = column();
        box.setPadding(dp(8), dp(8), dp(8), dp(8));
        ScrollView scroll = new ScrollView(a);
        scroll.addView(box);
        scroll.setBackground(Ui.round(a, Ui.FIELD, 24));
        scroll.setClipToOutline(true);
        PopupWindow pop = new PopupWindow(scroll, dp(270), -2, true);
        pop.setBackgroundDrawable(new ColorDrawable(0));
        pop.setElevation(dp(12));

        WebView web = a.current.web;
        LinearLayout icons = new LinearLayout(a);
        quick(icons, pop, R.drawable.ic_back, "Geri", () -> { if (web != null && web.canGoBack()) web.goBack(); });
        quick(icons, pop, R.drawable.ic_forward, "İleri", () -> { if (web != null && web.canGoForward()) web.goForward(); });
        quick(icons, pop, R.drawable.ic_star, "Yer imine ekle", a::bookmark);
        quick(icons, pop, R.drawable.ic_download, "Sayfayı kaydet", a::printPage);
        quick(icons, pop, R.drawable.ic_reload, "Yenile", () -> { if (web != null) web.reload(); });
        box.addView(icons);

        item(box, pop, "Yeni sekme", () -> a.newTab("", false));
        item(box, pop, "Yeni gizli sekme", () -> a.newTab("", true));
        item(box, pop, "Sekmeyi gruba ekle", () -> group(a.current));
        line(box);
        item(box, pop, "Geçmiş", () -> a.links("Geçmiş", "history"));
        item(box, pop, "Tarama verilerini sil", this::clearData);
        line(box);
        item(box, pop, "İndirilenler", () -> a.startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)));
        item(box, pop, "Yer imleri", () -> a.links("Yer imleri", "bookmarks"));
        item(box, pop, "Son sekmeler", () -> a.links("Son kapatılan sekmeler", "closed"));
        item(box, pop, "Şifreler", () -> a.startActivity(new Intent(a, PasswordsActivity.class)));
        if (web != null) {
            line(box);
            item(box, pop, "Bu siteye şifre doldur", a::fill);
            item(box, pop, "Bu sayfadaki şifreyi kaydet", a::capture);
            item(box, pop, "Sayfada bul", () -> Ui.ask(a, "Sayfada bul", new String[]{"Kelime"}, null, v -> web.findAllAsync(v[0])));
            item(box, pop, "Paylaş", a::share);
            item(box, pop, "Okuma modu", a.extras::reader);
            item(box, pop, "Sayfayı Türkçeye çevir", a.extras::translate);
            item(box, pop, "Videoyu küçük pencerede aç", a.extras::pip);
            item(box, pop, "Tam sayfa ekran görüntüsü", a.extras::screenshot);
            item(box, pop, a.split == null ? "Yan yana aç" : "Bölünmüş ekranı kapat", a.extras::split);
            item(box, pop, "Bu sitede karanlık mod aç/kapat", a.extras::darkSite);
            item(box, pop, a.current.desktop ? "Mobil site" : "Masaüstü sitesi", a::toggleDesktop);
        }
        line(box);
        item(box, pop, "Komut çubuğu", a.extras::command);
        item(box, pop, "Eklentiler", a.extras::extensions);
        item(box, pop, "GX Kontrol", a.extras::gx);
        item(box, pop, "Cihaza gönder (PC)", a.extras::devices);
        item(box, pop, "YouTube bildirimleri", a.extras::channels);
        item(box, pop, "Mini oyun", () -> a.extras.game(false));
        item(box, pop, "Panik düğmesi", a.extras::panic);
        line(box);
        item(box, pop, "Ayarlar", this::settings);
        item(box, pop, "Yeni sekmeyi özelleştir", this::customize);
        item(box, pop, "Yardım", this::help);

        pop.setHeight(Math.min(dp(640), a.getResources().getDisplayMetrics().heightPixels - dp(120)));
        boolean bottom = a.store.p.getBoolean("bottomBar", false);
        pop.showAtLocation(anchor, Gravity.END | (bottom ? Gravity.BOTTOM : Gravity.TOP), dp(8), dp(bottom ? 64 : 40));
    }

    private void quick(LinearLayout row, PopupWindow pop, int res, String label, Runnable r) {
        ImageButton b = Ui.icon(a, res, label, v -> { pop.dismiss(); r.run(); });
        row.addView(b, new LinearLayout.LayoutParams(0, dp(48), 1));
    }

    private void item(LinearLayout box, PopupWindow pop, String label, Runnable r) {
        TextView t = text(label, 16, Ui.TEXT);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(14), 0, dp(14), 0);
        t.setOnClickListener(v -> { pop.dismiss(); r.run(); });
        box.addView(t, -1, dp(46));
    }

    private void line(LinearLayout box) {
        View v = new View(a);
        v.setBackgroundColor(0xFF34343F);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(1));
        p.setMargins(dp(10), dp(6), dp(10), dp(6));
        box.addView(v, p);
    }

    private void group(MainActivity.Tab t) {
        Ui.ask(a, "Sekme grubu", new String[]{"Grup adı (boş bırakırsan gruptan çıkar)"}, new String[]{t.group}, v -> {
            t.group = v[0];
            a.persist();
            Ui.toast(a, v[0].isEmpty() ? "Gruptan çıkarıldı" : v[0] + " grubuna eklendi");
        });
    }

    // ---------- Sekme izgarasi ----------

    void tabs() {
        a.snapshot();
        LinearLayout page = column();
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(10), dp(8), dp(10), dp(8));
        ImageButton add = Ui.icon(a, R.drawable.ic_add, "Yeni sekme", v -> { a.closePanel(); a.newTab("", false); });
        add.setBackground(Ui.round(a, a.accent(), 14));
        add.setColorFilter(0xFF000000);
        head.addView(add, dp(44), dp(44));
        TextView count = text(a.space + " · " + a.spaceTabs().size() + " sekme", 17, Ui.TEXT);
        count.setGravity(Gravity.CENTER);
        head.addView(count, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(Ui.icon(a, R.drawable.ic_close, "Kapat", v -> a.closePanel()), dp(44), dp(44));
        page.addView(head);

        android.widget.HorizontalScrollView bar = new android.widget.HorizontalScrollView(a);
        LinearLayout spaces = new LinearLayout(a);
        spaces.setPadding(dp(12), 0, dp(12), dp(8));
        List<String> names = a.extras.spaceNames();
        names.add("+");
        for (String n : names) {
            TextView chip = text(n, 14, n.equals(a.space) ? 0xFF000000 : Ui.TEXT);
            chip.setBackground(Ui.round(a, n.equals(a.space) ? a.accent() : Ui.FIELD, 18));
            chip.setPadding(dp(16), dp(8), dp(16), dp(8));
            chip.setOnClickListener(v -> {
                if (n.equals("+")) { a.extras.addSpace(); return; }
                a.closePanel();
                a.switchSpace(n);
                tabs();
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            cp.rightMargin = dp(6);
            spaces.addView(chip, cp);
        }
        bar.addView(spaces);
        page.addView(bar);

        EditText search = new EditText(a);
        search.setHint("Sekmelerinizde arayın");
        search.setSingleLine(true);
        search.setTextSize(15);
        search.setTextColor(Ui.TEXT);
        search.setHintTextColor(Ui.DIM);
        search.setBackground(Ui.round(a, Ui.FIELD, 22));
        search.setPadding(dp(18), 0, dp(18), 0);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(44));
        sp.setMargins(dp(12), 0, dp(12), dp(6));
        page.addView(search, sp);

        ScrollView scroll = new ScrollView(a);
        GridLayout grid = new GridLayout(a);
        grid.setColumnCount(2);
        grid.setPadding(dp(6), dp(6), dp(6), dp(24));
        scroll.addView(grid);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        fill(grid, "");
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int i, int c, int n) { }
            @Override public void onTextChanged(CharSequence s, int i, int b, int c) { fill(grid, s.toString()); }
            @Override public void afterTextChanged(Editable e) { }
        });
        a.openPanel(page);
    }

    private void fill(GridLayout grid, String query) {
        grid.removeAllViews();
        String q = query.toLowerCase(Locale.getDefault());
        List<MainActivity.Tab> list = a.spaceTabs();
        list.sort((x, y) -> x.group.compareTo(y.group));
        int width = (a.getResources().getDisplayMetrics().widthPixels - dp(12)) / 2 - dp(12);
        for (MainActivity.Tab t : list) {
            if (!(t.title + " " + t.url + " " + t.group).toLowerCase(Locale.getDefault()).contains(q)) continue;
            LinearLayout card = column();
            GradientDrawable bg = Ui.round(a, Ui.FIELD, 18);
            if (t == a.current) bg.setStroke(dp(2), a.accent());
            card.setBackground(bg);
            card.setPadding(dp(6), dp(2), dp(6), dp(6));
            LinearLayout top = new LinearLayout(a);
            top.setGravity(Gravity.CENTER_VERTICAL);
            String name = (t.incognito ? "[Gizli] " : "") + (t.group.isEmpty() ? "" : t.group + " · ") + t.title;
            TextView title = text(name, 13, Ui.TEXT);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setPadding(dp(6), 0, 0, 0);
            top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
            top.addView(Ui.icon(a, R.drawable.ic_close, "Sekmeyi kapat", v -> {
                a.close(t);
                fill(grid, query);
            }), dp(36), dp(36));
            card.addView(top);
            ImageView thumb = new ImageView(a);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setBackground(Ui.round(a, Ui.BG, 14));
            thumb.setClipToOutline(true);
            if (t.thumb != null) thumb.setImageBitmap(t.thumb);
            else thumb.setImageResource(R.drawable.logo);
            card.addView(thumb, -1, dp(190));
            card.setOnClickListener(v -> { a.closePanel(); a.select(t); });
            GridLayout.LayoutParams p = new GridLayout.LayoutParams();
            p.width = width;
            p.setMargins(dp(6), dp(6), dp(6), dp(6));
            grid.addView(card, p);
        }
    }

    // ---------- Ayarlar ----------

    void settings() {
        LinearLayout box = column();
        box.setPadding(dp(14), dp(8), dp(14), dp(32));
        head(box, "Ayarlar");
        section(box, "Temel");
        row(box, "Arama motoru", a.store.engineName(), this::engines);
        row(box, "Arama motoru ekle", "Kendi arama adresini tanımla", this::addEngine);
        boolean bottom = a.store.p.getBoolean("bottomBar", false);
        row(box, "Adres çubuğu", bottom ? "Altta" : "Üstte", () -> {
            a.store.p.edit().putBoolean("bottomBar", !bottom).apply();
            a.placeBar();
            settings();
        });
        row(box, "Gizlilik ve güvenlik", "Engelleyici, çerezler, veriler", this::privacy);
        row(box, "Güvenlik kontrolü", "Kilit, şifreler ve korumayı denetle", this::securityCheck);
        row(box, "Varsayılan tarayıcı", "Bağlantılar Forge ile açılsın", a::makeDefault);
        row(box, "Otomatik doldurma ve şifreler", "Kasayı aç, Chrome'dan aktar",
                () -> a.startActivity(new Intent(a, PasswordsActivity.class)));
        row(box, "Özellikler", "Karanlık mod, uygulama kilidi, sesler", a.extras::features);
        row(box, "Güncellemeleri denetle", "Sürüm " + BuildConfig.VERSION_NAME, a.extras::update);
        section(box, "Gelişmiş");
        row(box, "Tema rengi", a.accentName(), a::pickAccent);
        row(box, "RAM sınırı", a.store.p.getInt("limit", 5) + " açık sekme", this::limit);
        toggle(box, "Veri tasarrufu", "Resimleri yükleme", "noimages", false, () -> a.applyAll(), this::settings);
        row(box, "Yer imlerini içe aktar", "Chrome HTML dosyasından", a::pickBookmarks);
        row(box, "Yeni sekme sayfası", "Kısayollar, haberler", this::customize);
        a.openPanel(wrap(box));
    }

    private void privacy() {
        LinearLayout box = column();
        box.setPadding(dp(14), dp(8), dp(14), dp(32));
        head(box, "Gizlilik ve güvenlik");
        toggle(box, "Forge Kalkan", "Reklam ve izleyicileri engelle", "adblock", true, a::tint, this::privacy);
        toggle(box, "Üçüncü taraf çerezleri", "Kapalıyken daha gizli", "cookies3", false, () -> a.applyAll(), this::privacy);
        toggle(box, "Her zaman https", "http adreslerini https olarak aç", "httpsOnly", false, null, this::privacy);
        row(box, "Tarama verilerini sil", "Geçmiş, çerezler, önbellek", this::clearData);
        a.openPanel(wrap(box));
    }

    private void securityCheck() {
        LinearLayout box = column();
        box.setPadding(dp(14), dp(8), dp(14), dp(32));
        head(box, "Güvenlik kontrolü");
        boolean locked = a.getSystemService(KeyguardManager.class).isDeviceSecure();
        row(box, "Ekran kilidi", locked ? "Açık: şifre kasası korunuyor" : "Yok: telefona bir kilit kur", null);
        row(box, "Forge Kalkan", a.store.p.getBoolean("adblock", true) ? "Açık" : "Kapalı", this::privacy);
        try {
            JSONArray v = Vault.load(a);
            Map<String, Integer> seen = new HashMap<>();
            int weak = 0, reused = 0;
            for (int i = 0; i < v.length(); i++) {
                String p = v.getJSONObject(i).getString("pass");
                if (p.length() < 10) weak++;
                seen.put(p, seen.containsKey(p) ? seen.get(p) + 1 : 1);
            }
            for (int n : seen.values()) if (n > 1) reused += n;
            row(box, "Şifreler", v.length() + " kayıt, " + weak + " kısa, " + reused + " tekrar kullanılan",
                    () -> a.startActivity(new Intent(a, PasswordsActivity.class)));
        } catch (Exception e) {
            row(box, "Şifreler", "Kasa okunamadı", null);
        }
        android.content.pm.PackageInfo web = android.os.Build.VERSION.SDK_INT >= 26 ? WebView.getCurrentWebViewPackage() : null;
        row(box, "Web motoru", web == null ? "Bilinmiyor" : "WebView " + web.versionName + " (Play Store'dan güncel tut)", null);
        a.openPanel(wrap(box));
    }

    void customize() {
        LinearLayout box = column();
        box.setPadding(dp(14), dp(8), dp(14), dp(32));
        head(box, "Yeni sekme sayfası");
        toggle(box, "Kısayollar", "Yer imleri ve sık gidilenler", "shortcuts", true, a::refreshHome, this::customize);
        toggle(box, "Haber akışı", "Sayfanın altında haberler", "news", true, a::refreshHome, this::customize);
        toggle(box, "AI Modu düğmesi", "Google AI Modu'nu açar", "aiButton", true, a::refreshHome, this::customize);
        row(box, "Haber kaynağı (RSS)", a.store.p.getString("feed", Store.FEED), () ->
                Ui.ask(a, "RSS adresi", new String[]{"https://…"}, new String[]{a.store.p.getString("feed", Store.FEED)}, v -> {
                    if (!v[0].startsWith("https://")) { Ui.toast(a, "Adres https:// ile başlamalı"); return; }
                    a.store.p.edit().putString("feed", v[0]).apply();
                    a.refreshHome();
                    customize();
                }));
        a.openPanel(wrap(box));
    }

    View wrap(LinearLayout box) {
        ScrollView s = new ScrollView(a);
        s.addView(box);
        return s;
    }

    void head(LinearLayout box, String title) {
        LinearLayout h = new LinearLayout(a);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(Ui.icon(a, R.drawable.ic_back, "Geri", v -> a.closePanel()), dp(44), dp(56));
        TextView t = text(title, 22, Ui.TEXT);
        t.setPadding(dp(8), 0, 0, 0);
        h.addView(t);
        box.addView(h);
    }

    private void section(LinearLayout box, String s) {
        TextView t = text(s, 14, a.accent());
        t.setPadding(dp(8), dp(18), 0, dp(8));
        box.addView(t);
    }

    LinearLayout row(LinearLayout box, String title, String sub, Runnable r) {
        LinearLayout row = column();
        row.setBackground(Ui.round(a, Ui.PANEL, 12));
        row.setPadding(dp(18), dp(14), dp(18), dp(14));
        row.addView(text(title, 16, Ui.TEXT));
        TextView s = text(sub, 13, Ui.DIM);
        s.setSingleLine(true);
        s.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(s);
        if (r != null) row.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(3);
        box.addView(row, p);
        return row;
    }

    void toggle(LinearLayout box, String title, String sub, String key, boolean def, Runnable apply, Runnable redraw) {
        boolean on = a.store.p.getBoolean(key, def);
        row(box, title, (on ? "Açık · " : "Kapalı · ") + sub, () -> {
            a.store.p.edit().putBoolean(key, !on).apply();
            if (apply != null) apply.run();
            redraw.run();
        });
    }

    void limit() {
        int[] limits = {2, 3, 5, 8, 12};
        String[] names = {"2 sekme (en az RAM)", "3 sekme", "5 sekme", "8 sekme", "12 sekme"};
        new AlertDialog.Builder(a).setItems(names, (d, x) -> {
            a.store.p.edit().putInt("limit", limits[x]).apply();
            a.sleepOldTabs();
            settings();
        }).show();
    }

    private void engines() {
        JSONArray list = a.store.engines();
        String[] names = new String[list.length()];
        int checked = 0;
        String now = a.store.p.getString("engine", Store.ENGINES[0][1]);
        for (int i = 0; i < names.length; i++) {
            JSONObject o = list.optJSONObject(i);
            names[i] = o.optString("t");
            if (now.equals(o.optString("u"))) checked = i;
        }
        new AlertDialog.Builder(a).setTitle("Arama motoru").setSingleChoiceItems(names, checked, (d, w) -> {
            a.store.p.edit().putString("engine", list.optJSONObject(w).optString("u")).apply();
            d.dismiss();
            a.refreshHome();
            settings();
        }).show();
    }

    private void addEngine() {
        Ui.ask(a, "Arama motoru ekle", new String[]{"Ad", "Adres (arama yerine %s yaz)"}, null, v -> {
            if (v[0].isEmpty() || !v[1].startsWith("https://") || !v[1].contains("%s")) {
                Ui.toast(a, "Adres https:// ile başlamalı ve %s içermeli");
                return;
            }
            JSONArray mine = a.store.list("engines");
            mine.put(Store.item(v[0], v[1]));
            a.store.save("engines", mine);
            a.store.p.edit().putString("engine", v[1]).apply();
            a.refreshHome();
            settings();
        });
    }

    private void clearData() {
        new AlertDialog.Builder(a).setTitle("Tarama verileri silinsin mi?")
                .setMessage("Geçmiş, son sekmeler, çerezler, site verileri ve önbellek silinir. Şifreler kalır.")
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Sil", (d, w) -> {
                    a.store.save("history", new JSONArray());
                    a.store.save("closed", new JSONArray());
                    CookieManager.getInstance().removeAllCookies(null);
                    WebStorage.getInstance().deleteAllData();
                    for (MainActivity.Tab t : a.tabs) if (t.web != null) t.web.clearCache(true);
                    a.refreshHome();
                    Ui.toast(a, "Temizlendi");
                }).show();
    }

    private void help() {
        new AlertDialog.Builder(a).setTitle("Yardım")
                .setMessage("Kalkan simgesi: engelleyici.\nSayı kutusu: sekmeler.\nÜç nokta: menü.\n"
                        + "Şifre aktarmak için: Ayarlar > Otomatik doldurma ve şifreler > İçe aktar.")
                .setPositiveButton("Tamam", null)
                .setNeutralButton("Geri bildirim", (d, w) -> a.go("https://github.com/FaikStark/Forge-Browser/issues"))
                .show();
    }
}
