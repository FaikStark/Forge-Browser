package com.starkforge.browser;

import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.app.PictureInPictureParams;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Build;
import android.os.Debug;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 1.1 ozellikleri: arka plan, eklentiler, sayfa araclari, komut cubugu, GX, alanlar, bildirim, gonderme. */
final class Extras {
    static final int WALL = 10, EXT_IN = 11, EXT_OUT = 12, LOCK = 13;

    static final String[] WALL_NAMES = {"Forge közü", "Reaktör", "Zırh", "Gece mavisi", "Aurora", "Neon", "Sade siyah"};
    private static final int[][] WALLS = {
            {0xFF0B0B0F, 0xFF14100D, 0xFF5A2A10}, {0xFF03070D, 0xFF061626, 0xFF0B4A55}, {0xFF1A0305, 0xFF5C0B10, 0xFF7A5A0A},
            {0xFF070A1C, 0xFF0D1330, 0xFF2A3580}, {0xFF05080F, 0xFF0B4A3A, 0xFF3A2570}, {0xFF07040F, 0xFF4A1244, 0xFF0D4A55}, {0xFF000000, 0xFF000000, 0xFF000000}};

    private final MainActivity a;
    private String exporting;
    private Runnable unlocked;
    private ToneGenerator tone;

    Extras(MainActivity a) { this.a = a; }

    private int dp(float v) { return Ui.dp(a, v); }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private LinearLayout page(String title) {
        LinearLayout box = a.screens.column();
        box.setPadding(dp(14), dp(8), dp(14), dp(32));
        a.screens.head(box, title);
        return box;
    }

    private void open(LinearLayout box) { a.openPanel(a.screens.wrap(box)); }

    private void note(LinearLayout box, String s) {
        TextView t = text(s, 13, Ui.DIM);
        t.setPadding(dp(8), dp(6), dp(8), dp(10));
        box.addView(t);
    }

    private Button action(LinearLayout box, String label, Runnable r) {
        Button b = new Button(a);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(0xFF000000);
        b.setBackground(Ui.round(a, a.accent(), 24));
        b.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(48));
        p.setMargins(0, dp(6), 0, dp(6));
        box.addView(b, p);
        return b;
    }

    void beep() {
        if (!a.store.p.getBoolean("sounds", false)) return;
        if (tone == null) tone = new ToneGenerator(AudioManager.STREAM_SYSTEM, 40);
        tone.startTone(ToneGenerator.TONE_PROP_BEEP, 40);
    }

    // ---------- Arka plan ----------

    Drawable wallpaper() {
        int i = a.store.p.getInt("wallpaper", 0);
        if (i < 0) {
            Bitmap b = BitmapFactory.decodeFile(new File(a.getFilesDir(), "wallpaper").getPath());
            if (b != null) {
                BitmapDrawable d = new BitmapDrawable(a.getResources(), b) {
                    // Orantiyi bozmadan ekrani kapla
                    @Override public void draw(Canvas c) {
                        android.graphics.Rect r = getBounds();
                        float s = Math.max(r.width() / (float) b.getWidth(), r.height() / (float) b.getHeight());
                        c.save();
                        c.clipRect(r);
                        c.translate(r.exactCenterX() - b.getWidth() * s / 2, r.exactCenterY() - b.getHeight() * s / 2);
                        c.scale(s, s);
                        c.drawBitmap(b, 0, 0, getPaint());
                        c.drawColor((int) (a.store.p.getInt("dim", 30) * 2.55f) << 24);
                        c.restore();
                    }
                };
                return d;
            }
            i = 0;
        }
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, WALLS[i % WALLS.length]);
    }

    void walls() {
        LinearLayout box = page("Arka plan");
        for (int i = 0; i < WALLS.length; i++) {
            final int index = i;
            TextView t = text((a.store.p.getInt("wallpaper", 0) == i ? "✓  " : "") + WALL_NAMES[i], 16, Ui.TEXT);
            t.setGravity(Gravity.BOTTOM);
            t.setPadding(dp(14), 0, 0, dp(10));
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, WALLS[i]);
            g.setCornerRadius(dp(16));
            g.setStroke(dp(1), 0x44FFFFFF);
            t.setBackground(g);
            t.setOnClickListener(v -> { a.store.p.edit().putInt("wallpaper", index).apply(); a.refreshHome(); walls(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(84));
            p.bottomMargin = dp(8);
            box.addView(t, p);
        }
        action(box, "Galeriden resim seç", () -> a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), WALL));
        note(box, "Seçtiğin resmin karartması:");
        SeekBar dim = new SeekBar(a);
        dim.setMax(80);
        dim.setProgress(a.store.p.getInt("dim", 30));
        dim.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) {
                a.store.p.edit().putInt("dim", s.getProgress()).apply();
                a.refreshHome();
            }
        });
        box.addView(dim);
        open(box);
    }

    private void setWallpaper(Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = a.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 2200) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            Bitmap b;
            try (InputStream in = a.getContentResolver().openInputStream(uri)) { b = BitmapFactory.decodeStream(in, null, o); }
            try (OutputStream out = new FileOutputStream(new File(a.getFilesDir(), "wallpaper"))) {
                b.compress(Bitmap.CompressFormat.JPEG, 90, out);
            }
            a.store.p.edit().putInt("wallpaper", -1).apply();
            a.refreshHome();
            walls();
        } catch (Exception e) { Ui.toast(a, "Resim açılamadı"); }
    }

    // ---------- Eklentiler ----------

    private static JSONObject ext(String name, String match, String js, String css, boolean on) {
        try { return new JSONObject().put("name", name).put("match", match).put("js", js).put("css", css).put("on", on); }
        catch (JSONException e) { throw new IllegalStateException(e); }
    }

    /** Sayfa yuklenince eslesen eklentileri calistirir. Gizli sekmede calismaz. */
    void inject(MainActivity.Tab tab, WebView w, String url) {
        if (tab.incognito) return;
        JSONArray list = a.store.list("exts");
        for (int i = 0; i < list.length(); i++) {
            JSONObject x = list.optJSONObject(i);
            if (!x.optBoolean("on")) continue;
            boolean hit = false;
            for (String p : x.optString("match").split("[\\n,]+")) hit |= Logic.matches(p, url);
            if (!hit) continue;
            String css = x.optString("css"), name = x.optString("name");
            if (!css.isEmpty()) w.evaluateJavascript(style("forge-ext-" + i, css), null);
            if (!x.optString("js").isEmpty()) {
                w.evaluateJavascript("(function(){try{\n" + x.optString("js") + "\n;return ''}catch(e){return String(e)}})()", r -> {
                    if (r == null || r.equals("\"\"")) return;
                    Ui.toast(a, name + ": " + (r.equals("null") ? "kodda yazım hatası var" : r));
                });
            }
        }
    }

    static String style(String id, String css) {
        return "(function(){var s=document.getElementById(" + JSONObject.quote(id) + ");if(!s){s=document.createElement('style');s.id="
                + JSONObject.quote(id) + ";document.documentElement.appendChild(s)}s.textContent=" + JSONObject.quote(css) + "})()";
    }

    void extensions() {
        LinearLayout box = page("Eklentiler");
        boolean dev = a.store.p.getBoolean("dev", false);
        a.screens.toggle(box, "Geliştirici modu", "Kendi eklentini yaz", "dev", false, null, this::extensions);
        if (dev) action(box, "Yeni eklenti yaz", () -> editor(-1));
        action(box, "Dosyadan ekle", () -> a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), EXT_IN));
        note(box, "Eklenti, eşleştiği sayfada yazdığın her şeyi (şifreler dahil) okuyabilir. Tanımadığın kişinin eklentisini açma.");
        JSONArray list = a.store.list("exts");
        if (list.length() == 0) note(box, "Henüz eklenti yok.");
        for (int i = 0; i < list.length(); i++) {
            final int index = i;
            JSONObject x = list.optJSONObject(i);
            a.screens.row(box, x.optString("name"), (x.optBoolean("on") ? "Açık · " : "Kapalı · ") + x.optString("match"), () -> {
                List<String> items = new ArrayList<>();
                items.add(x.optBoolean("on") ? "Kapat" : "Aç");
                items.add("Dışa aktar");
                items.add("Sil");
                if (dev) items.add("Düzenle");
                new AlertDialog.Builder(a).setTitle(x.optString("name")).setItems(items.toArray(new String[0]), (d, which) -> {
                    JSONArray now = a.store.list("exts");
                    if (which == 0) {
                        now.optJSONObject(index).remove("on");
                        try { now.optJSONObject(index).put("on", !x.optBoolean("on")); }
                        catch (JSONException e) { throw new IllegalStateException(e); }
                        a.store.save("exts", now);
                        a.reload();
                        extensions();
                    } else if (which == 1) {
                        export(x);
                    } else if (which == 2) {
                        now.remove(index);
                        a.store.save("exts", now);
                        extensions();
                    } else editor(index);
                }).show();
            });
        }
        open(box);
    }

    private EditText field(LinearLayout box, String label, String value, int lines) {
        note(box, label);
        EditText e = new EditText(a);
        e.setContentDescription(label);
        e.setText(value);
        e.setTextSize(lines > 1 ? 13 : 15);
        e.setTextColor(Ui.TEXT);
        e.setBackground(Ui.round(a, Ui.FIELD, 12));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        if (lines > 1) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            e.setTypeface(android.graphics.Typeface.MONOSPACE);
            e.setMinLines(lines);
            e.setGravity(Gravity.TOP);
        } else e.setSingleLine(true);
        box.addView(e, -1, -2);
        return e;
    }

    private void editor(int index) {
        JSONObject x = index < 0 ? ext("Yeni eklentim", "example.com",
                "// Sayfa açılınca çalışır.\ndocument.querySelector('h1').textContent = 'Forge eklentisi çalışıyor!';", "h1 { color: #ff6a1a; }", true)
                : a.store.list("exts").optJSONObject(index);
        LinearLayout box = page(index < 0 ? "Yeni eklenti" : "Eklentiyi düzenle");
        EditText name = field(box, "Ad", x.optString("name"), 1);
        EditText match = field(box, "Hangi sitelerde (youtube.com, *.site.com/*, * = hepsi)", x.optString("match"), 1);
        EditText js = field(box, "JavaScript", x.optString("js"), 8);
        EditText css = field(box, "CSS", x.optString("css"), 4);
        action(box, "Kaydet", () -> {
            if (name.getText().toString().trim().isEmpty() || match.getText().toString().trim().isEmpty()) {
                Ui.toast(a, "Ad ve site gerekli");
                return;
            }
            JSONArray now = a.store.list("exts");
            JSONObject next = ext(name.getText().toString().trim(), match.getText().toString().trim(), js.getText().toString(),
                    css.getText().toString(), x.optBoolean("on", true));
            try { if (index < 0) now.put(next); else now.put(index, next); }
            catch (JSONException e) { throw new IllegalStateException(e); }
            a.store.save("exts", now);
            a.reload();
            extensions();
        });
        open(box);
    }

    private void export(JSONObject x) {
        try {
            exporting = new JSONObject(x.toString()).put("forge", 1).toString(2);
        } catch (JSONException e) { return; }
        a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json").putExtra(Intent.EXTRA_TITLE,
                        x.optString("name").replaceAll("[^\\p{L}\\p{N} _-]", "") + ".forge.json"), EXT_OUT);
    }

    private void importExtension(Uri uri) {
        try (InputStream in = a.getContentResolver().openInputStream(uri)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) {
                out.write(b, 0, n);
                if (out.size() > 1_000_000) throw new IllegalStateException();
            }
            JSONObject x = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            if (x.getInt("forge") != 1) throw new IllegalStateException();
            JSONArray now = a.store.list("exts");
            now.put(ext(x.getString("name"), x.optString("match"), x.optString("js"), x.optString("css"), false));
            a.store.save("exts", now);
            Ui.toast(a, "Eklendi, kapalı. Güveniyorsan aç.");
            extensions();
        } catch (Exception e) { Ui.toast(a, "Bu bir Forge eklentisi değil"); }
    }

    // ---------- Sayfa araclari ----------

    static final String DARK = "html{filter:invert(.9) hue-rotate(180deg)!important;background:#fff!important}"
            + "img,video,picture,canvas,iframe{filter:invert(1) hue-rotate(180deg)!important}";

    void dark(WebView w, String url) {
        if (a.store.p.getBoolean("dark", false) && !a.store.p.getString("darkOff", " ").contains(" " + Vault.host(url) + " "))
            w.evaluateJavascript(style("forge-dark", DARK), null);
    }

    void darkSite() {
        String host = Vault.host(a.current.url);
        String off = a.store.p.getString("darkOff", " ");
        if (!a.store.p.getBoolean("dark", false)) {
            off = off.replace(" " + host + " ", " ");
            a.store.p.edit().putBoolean("dark", true).putString("darkOff", off).apply();
        } else {
            off = off.contains(" " + host + " ") ? off.replace(" " + host + " ", " ") : off + host + " ";
            a.store.p.edit().putString("darkOff", off).apply();
        }
        a.reload();
    }

    void reader() {
        if (a.current.web == null) return;
        a.current.web.evaluateJavascript("(function(){var best=null,score=0;document.querySelectorAll('article,main,section,div').forEach(function(e){"
                + "var s=0;e.querySelectorAll(':scope > p').forEach(function(p){s+=p.innerText.length});if(s>score){score=s;best=e}});"
                + "return best&&score>200?JSON.stringify([document.title].concat(Array.from(best.querySelectorAll('h2,h3,p,li'))"
                + ".map(function(e){return e.innerText.trim()}).filter(Boolean).slice(0,600))):null})()", r -> {
            try {
                JSONArray parts = new JSONArray((String) new JSONTokener(r).nextValue());
                LinearLayout box = page("Okuma modu");
                for (int i = 0; i < parts.length(); i++) {
                    TextView t = text(parts.getString(i), i == 0 ? 24 : 18, Ui.TEXT);
                    t.setTextIsSelectable(true);
                    t.setLineSpacing(0, 1.35f);
                    t.setPadding(dp(8), dp(8), dp(8), dp(8));
                    box.addView(t);
                }
                open(box);
            } catch (Exception e) { Ui.toast(a, "Bu sayfada okunacak bir yazı bulunamadı"); }
        });
    }

    void translate() {
        if (!a.current.url.isEmpty()) a.go("https://translate.google.com/translate?sl=auto&tl=tr&u=" + Uri.encode(a.current.url));
    }

    void pip() {
        if (a.current.web == null) return;
        // Once videoyu tam ekran yapmak gerekir; tam ekrandayken ana ekrana donunce kucuk pencere acilir.
        Ui.toast(a, "Videoyu tam ekran yap, sonra ana ekran tuşuna bas");
    }

    void enterPip() {
        try { a.enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new android.util.Rational(16, 9)).build()); }
        catch (Exception e) { Ui.toast(a, "Bu telefonda küçük pencere yok"); }
    }

    void screenshot() {
        WebView w = a.current.web;
        if (w == null || w.getWidth() == 0) return;
        @SuppressWarnings("deprecation")
        int height = Math.min(Math.max(w.getHeight(), (int) (w.getContentHeight() * w.getScale())), 12000);
        try {
            Bitmap b = Bitmap.createBitmap(w.getWidth(), height, Bitmap.Config.RGB_565);
            Canvas c = new Canvas(b);
            w.draw(c);
            String name = "Forge-ekran-" + System.currentTimeMillis() + ".png";
            OutputStream out;
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(MediaStore.MediaColumns.MIME_TYPE, "image/png");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Forge");
                out = a.getContentResolver().openOutputStream(a.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v));
            } else out = new FileOutputStream(new File(a.getExternalFilesDir(Environment.DIRECTORY_PICTURES), name));
            try (OutputStream o = out) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
            Ui.toast(a, "Ekran görüntüsü galeriye kaydedildi");
        } catch (Exception | OutOfMemoryError e) { Ui.toast(a, "Ekran görüntüsü alınamadı"); }
    }

    // ---------- Sahte site ----------

    private final java.util.Set<String> trusted = new java.util.HashSet<>();

    /** true: uyari gosterildi, sayfa acilmasin. */
    boolean warn(String url, Runnable proceed) {
        if (!a.store.p.getBoolean("phish", true)) return false;
        String host = Vault.host(url);
        String reason = trusted.contains(host) ? "" : Logic.suspicious(url);
        if (reason.isEmpty()) return false;
        new AlertDialog.Builder(a).setTitle("Dikkat: sahte site olabilir").setMessage(host + "\n\n" + reason)
                .setNegativeButton("Geri dön", null)
                .setPositiveButton("Yine de aç", (d, w) -> { trusted.add(host); proceed.run(); }).show();
        return true;
    }

    // ---------- Komut cubugu ----------

    void command() {
        List<String> names = new ArrayList<>();
        List<Runnable> runs = new ArrayList<>();
        for (MainActivity.Tab t : a.spaceTabs()) if (t != a.current) { names.add("Sekme · " + t.title); runs.add(() -> a.select(t)); }
        Object[][] commands = {
                {"Yeni sekme", (Runnable) () -> a.newTab("", false)}, {"Gizli sekme", (Runnable) () -> a.newTab("", true)},
                {"Eklentiler", (Runnable) this::extensions}, {"GX Kontrol", (Runnable) this::gx}, {"Arka plan", (Runnable) this::walls},
                {"Ayarlar", (Runnable) a.screens::settings}, {"Geçmiş", (Runnable) () -> a.links("Geçmiş", "history")},
                {"Okuma modu", (Runnable) this::reader}, {"Sayfayı çevir", (Runnable) this::translate},
                {"Ekran görüntüsü", (Runnable) this::screenshot}, {"Yan yana aç", (Runnable) this::split},
                {"Cihaza gönder", (Runnable) this::devices}, {"Mini oyun", (Runnable) () -> game(false)}, {"Panik düğmesi", (Runnable) this::panic}};
        for (Object[] c : commands) { names.add("Komut · " + c[0]); runs.add((Runnable) c[1]); }
        for (String key : new String[]{"bookmarks", "history"}) {
            JSONArray l = a.store.list(key);
            for (int i = 0; i < l.length() && i < 150; i++) {
                JSONObject o = l.optJSONObject(i);
                names.add((key.equals("history") ? "Geçmiş · " : "Yer imi · ") + o.optString("t"));
                runs.add(() -> a.go(o.optString("u")));
            }
        }
        LinearLayout box = page("Komut çubuğu");
        EditText q = field(box, "Sekme, komut, yer imi ya da arama", "", 1);
        LinearLayout results = a.screens.column();
        box.addView(results);
        Runnable fill = () -> {
            results.removeAllViews();
            String s = q.getText().toString().toLowerCase(new Locale("tr"));
            int shown = 0;
            for (int i = 0; i < names.size() && shown < 14; i++) {
                if (!names.get(i).toLowerCase(new Locale("tr")).contains(s)) continue;
                shown++;
                Runnable r = runs.get(i);
                TextView t = text(names.get(i), 15, Ui.TEXT);
                t.setSingleLine(true);
                t.setPadding(dp(14), dp(13), dp(14), dp(13));
                t.setOnClickListener(v -> { a.closePanel(); r.run(); });
                results.addView(t);
            }
        };
        fill.run();
        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int i, int c, int n) { }
            @Override public void onTextChanged(CharSequence s, int i, int b, int c) { fill.run(); }
            @Override public void afterTextChanged(Editable e) { }
        });
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        q.setOnEditorActionListener((v, id, e) -> { String s = q.getText().toString(); a.closePanel(); a.go(s); return true; });
        open(box);
        q.requestFocus();
    }

    // ---------- GX ----------

    void gx() {
        LinearLayout box = page("GX Kontrol");
        TextView meter = text("…", 30, Ui.TEXT);
        meter.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable g = Ui.round(a, Ui.PANEL, 18);
        g.setStroke(dp(1), a.accent());
        meter.setBackground(g);
        box.addView(meter);
        Handler h = new Handler(Looper.getMainLooper());
        Runnable tick = new Runnable() {
            @Override public void run() {
                Debug.MemoryInfo m = new Debug.MemoryInfo();
                Debug.getMemoryInfo(m);
                ActivityManager.MemoryInfo all = new ActivityManager.MemoryInfo();
                a.getSystemService(ActivityManager.class).getMemoryInfo(all);
                int awake = 0;
                for (MainActivity.Tab t : a.tabs) if (t.web != null) awake++;
                meter.setText("Forge " + m.getTotalPss() / 1024 + " MB\nTelefonda boş " + all.availMem / 1048576 + " MB\nUyanık sekme " + awake);
                if (meter.isShown()) h.postDelayed(this, 1500);
            }
        };
        h.post(tick);
        a.screens.row(box, "Sekme sınırı", a.store.p.getInt("limit", 5) + " açık sekme; fazlası uyutulur", a.screens::limit);
        a.screens.row(box, "Diğer sekmeleri şimdi uyut", "Belleği hemen boşaltır", () -> { a.sleepAll(); gx(); });
        a.screens.toggle(box, "Veri tasarrufu", "Resimleri yükleme", "noimages", false, a::applyAll, this::gx);
        note(box, "İşlemci ve internet hızı sınırı Android'in web motorunda yok; bunlar yalnızca Windows sürümünde.");
        open(box);
    }

    // ---------- Calisma alanlari ve bolunmus ekran ----------

    List<String> spaceNames() {
        List<String> l = new ArrayList<>();
        for (String s : a.store.p.getString("spaces", "Genel\nOkul\nOyun\nİş").split("\n")) l.add(s);
        return l;
    }

    void addSpace() {
        Ui.ask(a, "Yeni çalışma alanı", new String[]{"Ad"}, null, v -> {
            if (v[0].isEmpty() || spaceNames().contains(v[0])) return;
            a.store.p.edit().putString("spaces", String.join("\n", spaceNames()) + "\n" + v[0]).apply();
            a.switchSpace(v[0]);
            a.screens.tabs();
        });
    }

    void split() {
        if (a.split != null) { a.split = null; a.refresh(); return; }
        List<MainActivity.Tab> others = new ArrayList<>();
        for (MainActivity.Tab t : a.spaceTabs()) if (t != a.current && !t.url.isEmpty()) others.add(t);
        if (a.current.web == null || others.isEmpty()) { Ui.toast(a, "Yan yana için iki açık sayfa gerekli"); return; }
        String[] names = new String[others.size()];
        for (int i = 0; i < names.length; i++) names[i] = others.get(i).title;
        new AlertDialog.Builder(a).setTitle("Altta hangi sekme açılsın?").setItems(names, (d, w) -> a.splitWith(others.get(w))).show();
    }

    // ---------- Panik, kilit, ozellikler ----------

    private long armed;

    void panic() {
        if (System.currentTimeMillis() - armed > 3000) {
            armed = System.currentTimeMillis();
            Ui.toast(a, "Her şeyi silmek için 3 saniye içinde bir daha seç");
            return;
        }
        armed = 0;
        a.wipeTabs();
        a.store.p.edit().remove("history").remove("closed").remove("tabs").apply();
        CookieManager.getInstance().removeAllCookies(null);
        WebStorage.getInstance().deleteAllData();
        a.newTab("", false);
        Ui.toast(a, "Geçmiş, sekmeler ve site verileri silindi");
    }

    /** Telefonun parmak izi / PIN ekranini gosterir. */
    void unlock(String title, Runnable ok) {
        KeyguardManager km = a.getSystemService(KeyguardManager.class);
        @SuppressWarnings("deprecation")
        Intent i = km.isDeviceSecure() ? km.createConfirmDeviceCredentialIntent(title, "Parmak izi ya da PIN") : null;
        if (i == null) { ok.run(); return; }
        unlocked = ok;
        a.startActivityForResult(i, LOCK);
    }

    void features() {
        LinearLayout box = page("Özellikler");
        a.screens.toggle(box, "Karanlık mod", "Tüm sitelerde", "dark", false, a::reload, this::features);
        a.screens.toggle(box, "Uygulama kilidi", "Açılışta parmak izi / PIN", "appLock", false, null, this::features);
        a.screens.toggle(box, "Sahte site uyarısı", "Adrese bakarak şüpheli siteleri sorar", "phish", true, null, this::features);
        a.screens.toggle(box, "Sekme sesleri", "Açma ve kapatma sesi", "sounds", false, null, this::features);
        a.screens.toggle(box, "Adres çubuğunda kaydırma", "Sağa/sola kaydırınca sekme değişir", "gestures", true, null, this::features);
        open(box);
    }

    // ---------- YouTube ----------

    void channels() {
        LinearLayout box = page("YouTube bildirimleri");
        note(box, "Yaklaşık 15 dakikada bir bakılır; yeni video ya da yayın olunca bildirim gelir.");
        action(box, "Kanal ekle", () -> Ui.ask(a, "Kanal", new String[]{"@kanaladı ya da kanal adresi"}, null, v -> follow(v[0])));
        JSONArray list = a.store.list("channels");
        for (int i = 0; i < list.length(); i++) {
            final int index = i;
            JSONObject c = list.optJSONObject(i);
            a.screens.row(box, c.optString("name"), c.optString("title", "Henüz video görülmedi"), () ->
                    new AlertDialog.Builder(a).setTitle(c.optString("name")).setItems(new String[]{"Son videoyu aç", "Takibi bırak"}, (d, w) -> {
                        if (w == 0) { if (!c.optString("last").isEmpty()) { a.closePanel(); a.go(c.optString("last")); } return; }
                        JSONArray now = a.store.list("channels");
                        now.remove(index);
                        a.store.save("channels", now);
                        ChannelJob.schedule(a);
                        channels();
                    }).show());
        }
        open(box);
    }

    private void follow(String input) {
        if (Build.VERSION.SDK_INT >= 33) a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        String s = input.startsWith("@") ? "https://www.youtube.com/" + input : input;
        Ui.toast(a, "Kanal aranıyor…");
        Net.run(() -> {
            Matcher direct = Pattern.compile("(UC[\\w-]{22})").matcher(s);
            String id, name = input;
            if (direct.find()) id = direct.group(1);
            else {
                if (!s.matches("https://(www\\.|m\\.)?youtube\\.com/.*")) throw new IllegalArgumentException("YouTube kanal adresi ya da @adı yaz");
                String html = Net.http(s, null);
                Matcher m = Pattern.compile("\"(?:externalId|channelId)\":\"(UC[\\w-]{22})\"").matcher(html);
                if (!m.find()) throw new IllegalStateException("Kanal bulunamadı");
                id = m.group(1);
                Matcher t = Pattern.compile("<meta property=\"og:title\" content=\"([^\"]+)\"").matcher(html);
                if (t.find()) name = android.text.Html.fromHtml(t.group(1), 0).toString();
            }
            JSONObject c = new JSONObject().put("id", id).put("name", name).put("last", "");
            String[] v = ChannelJob.latest(id);
            if (v != null) c.put("last", v[0]).put("title", v[1]);
            return c;
        }, (c, e) -> {
            if (e != null) { Ui.toast(a, "Kanal eklenemedi: " + e.getMessage()); return; }
            JSONArray now = a.store.list("channels");
            now.put(c);
            a.store.save("channels", now);
            ChannelJob.schedule(a);
            channels();
        });
    }

    // ---------- Telefon <-> PC ----------

    private String code() { return a.store.p.getString("pair", ""); }

    void devices() {
        LinearLayout box = page("Cihaza gönder");
        String code = code();
        if (code.isEmpty()) {
            note(box, "Telefon ve bilgisayardaki Forge aynı eşleştirme kodunu kullanır. Kodu bir cihazda oluştur, diğerine yaz.");
            action(box, "Yeni kod oluştur", () -> { a.store.p.edit().putString("pair", Logic.newCode()).apply(); devices(); });
            action(box, "Diğer cihazın kodunu yaz", () -> Ui.ask(a, "Eşleştirme kodu", new String[]{"12 karakter"}, null, v -> {
                String c = Logic.cleanCode(v[0]);
                if (c.isEmpty()) { Ui.toast(a, "Kod 12 karakter olmalı"); return; }
                a.store.p.edit().putString("pair", c).apply();
                devices();
            }));
        } else {
            TextView t = text(code.replaceAll("(.{4})(?!$)", "$1 "), 26, Ui.TEXT);
            t.setGravity(Gravity.CENTER);
            t.setTextIsSelectable(true);
            t.setPadding(0, dp(14), 0, dp(14));
            box.addView(t);
            action(box, "Açık sayfayı gönder", this::send);
            action(box, "Bana gönderilenleri getir", this::receive);
            a.screens.row(box, "Eşleştirmeyi kaldır", "Bu kodu sil", () -> { a.store.p.edit().remove("pair").apply(); devices(); });
            note(box, "Bağlantılar şifrelenip ntfy.sh sunucusundan geçer ve orada birkaç saat bekler. Kodu başkasıyla paylaşma.");
        }
        open(box);
    }

    private void send() {
        String url = a.current.url, code = code(), title = a.current.title;
        if (url.isEmpty()) { Ui.toast(a, "Önce bir sayfa aç"); return; }
        Net.run(() -> {
            String body = Logic.seal(code, new JSONObject().put("from", "telefon").put("u", url).put("t", title).toString());
            return Net.http("https://ntfy.sh/" + Logic.topic(code) + "?firebase=no", body);
        }, (r, e) -> Ui.toast(a, e == null ? "Gönderildi" : "Gönderilemedi (internet?)"));
    }

    private void receive() {
        String code = code();
        Net.run(() -> {
            String raw = Net.http("https://ntfy.sh/" + Logic.topic(code) + "/json?poll=1", null);
            List<String[]> out = new ArrayList<>();
            for (String line : raw.split("\n")) {
                try {
                    JSONObject m = new JSONObject(line);
                    if (!"message".equals(m.optString("event"))) continue;
                    JSONObject o = new JSONObject(Logic.unseal(code, m.getString("message")));
                    String u = o.getString("u");
                    if (!o.optString("from").equals("telefon") && u.matches("(?i)https?://.*")) out.add(0, new String[]{o.optString("t", u), u});
                } catch (Exception ignored) {
                    // bozuk ya da baska kodla yazilmis
                }
            }
            return out;
        }, (list, e) -> {
            if (e != null) { Ui.toast(a, "Alınamadı (internet?)"); return; }
            if (list.isEmpty()) { Ui.toast(a, "Gelen bağlantı yok"); return; }
            String[] names = new String[list.size()];
            for (int i = 0; i < names.length; i++) names[i] = list.get(i)[0] + "\n" + list.get(i)[1];
            new AlertDialog.Builder(a).setTitle("Gelen bağlantılar").setItems(names, (d, w) -> { a.closePanel(); a.newTab(list.get(w)[1], false); }).show();
        });
    }

    // ---------- Guncelleme, oyun, sonuclar ----------

    void update() {
        Net.run(() -> new JSONObject(Net.http("https://api.github.com/repos/FaikStark/Forge-Browser/releases/tags/android", null)).getString("name"),
                (name, e) -> {
                    Matcher m = e == null ? Pattern.compile("\\d+\\.\\d+\\.\\d+").matcher(name) : null;
                    if (m == null || !m.find()) { Ui.toast(a, "Güncelleme denetlenemedi"); return; }
                    if (!Logic.newer(m.group(), BuildConfig.VERSION_NAME)) { Ui.toast(a, "En güncel sürümdesin"); return; }
                    new AlertDialog.Builder(a).setTitle("Yeni sürüm: " + m.group()).setNegativeButton("Sonra", null)
                            .setPositiveButton("İndir", (d, w) -> a.go("https://github.com/FaikStark/Forge-Browser/releases/tag/android")).show();
                });
    }

    void game(boolean offline) {
        LinearLayout box = a.screens.column();
        box.setPadding(dp(14), dp(8), dp(14), dp(14));
        a.screens.head(box, offline ? "İnternet yok" : "Mini oyun");
        note(box, "Dokun: zıpla. Kor taşlarına çarpma.");
        box.addView(new GameView(a, a.accent()), -1, dp(260));
        a.openPanel(box);
    }

    boolean result(int req, int res, Intent data) {
        if (req == LOCK) {
            if (res == MainActivity.RESULT_OK && unlocked != null) unlocked.run();
            unlocked = null;
            return true;
        }
        if (req != WALL && req != EXT_IN && req != EXT_OUT) return false;
        if (res != MainActivity.RESULT_OK || data == null || data.getData() == null) return true;
        if (req == WALL) setWallpaper(data.getData());
        else if (req == EXT_IN) importExtension(data.getData());
        else if (exporting != null) {
            try (OutputStream out = a.getContentResolver().openOutputStream(data.getData())) {
                out.write(exporting.getBytes(StandardCharsets.UTF_8));
                Ui.toast(a, "Dışa aktarıldı");
            } catch (Exception e) { Ui.toast(a, "Kaydedilemedi"); }
        }
        return true;
    }
}
