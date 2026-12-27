package com.starkforge.browser;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.print.PrintManager;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SslErrorHandler;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private static final int FILES = 1, BOOKMARKS = 2;
    private static final int[] ACCENTS = {0xFFFF6A1A, 0xFFFF2D2D, 0xFF22D3EE, 0xFF8B5CF6, 0xFF7CFF4F};
    private static final String[] ACCENT_NAMES = {"Kor turuncu", "Zırh kırmızısı", "Reaktör mavisi", "Mor", "Neon yeşil"};

    /** Bir sekme. web == null ise sekme uyuyor ya da ana sayfada. */
    private static final class Tab {
        WebView web;
        String url = "", title = "Yeni sekme";
        boolean incognito, desktop;
        long used;
        volatile int blocked;
    }

    private final List<Tab> tabs = new ArrayList<>();
    private Tab current;
    private Store store;
    private FrameLayout content, fullscreen;
    private LinearLayout chrome;
    private EditText address;
    private ProgressBar progress;
    private TextView tabCount;
    private ImageButton shield;
    private ValueCallback<Uri[]> fileCallback;
    private WebChromeClient.CustomViewCallback customCallback;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        build();
        JSONArray saved = store.list("tabs");
        for (int i = 0; i < saved.length(); i++) {
            JSONObject o = saved.optJSONObject(i);
            Tab t = new Tab();
            t.url = o.optString("u");
            t.title = o.optString("t");
            tabs.add(t);
        }
        String link = linkOf(getIntent());
        if (link != null) newTab(link, false);
        else if (tabs.isEmpty()) newTab("", false);
        else select(tabs.get(Math.max(0, Math.min(store.p.getInt("current", 0), tabs.size() - 1))));
    }

    private static String linkOf(Intent i) {
        if (i == null || !Intent.ACTION_VIEW.equals(i.getAction()) || i.getData() == null) return null;
        String s = i.getData().toString();
        return URLUtil.isHttpUrl(s) || URLUtil.isHttpsUrl(s) ? s : null;
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        String link = linkOf(i);
        if (link != null) newTab(link, false);
    }

    // ---------- Arayuz ----------

    private int dp(float v) { return Ui.dp(this, v); }

    @SuppressWarnings("deprecation")
    private void build() {
        FrameLayout outer = new FrameLayout(this);
        outer.setBackgroundColor(Ui.BG);
        chrome = new LinearLayout(this);
        chrome.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(8), dp(6), dp(8), dp(6));
        shield = Ui.icon(this, R.drawable.ic_shield, "Engelleyici", v -> shieldDialog());
        top.addView(shield, dp(44), dp(44));
        address = new EditText(this);
        address.setSingleLine(true);
        address.setHint("Ara ya da adres yaz");
        address.setTextSize(15);
        address.setTextColor(Ui.TEXT);
        address.setHintTextColor(Ui.DIM);
        address.setSelectAllOnFocus(true);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setBackground(Ui.round(this, Ui.FIELD, 22));
        address.setPadding(dp(16), 0, dp(16), 0);
        address.setOnEditorActionListener((v, action, e) -> {
            if (action == EditorInfo.IME_ACTION_GO
                    || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER && e.getAction() == KeyEvent.ACTION_DOWN)) {
                go(address.getText().toString());
                return true;
            }
            return false;
        });
        top.addView(address, new LinearLayout.LayoutParams(0, dp(44), 1));
        chrome.addView(top);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        chrome.addView(progress, new LinearLayout.LayoutParams(-1, dp(3)));
        content = new FrameLayout(this);
        chrome.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setBackgroundColor(Ui.PANEL);
        bottom.addView(Ui.icon(this, R.drawable.ic_back, "Geri", v -> {
            if (current.web != null && current.web.canGoBack()) current.web.goBack(); else home();
        }), new LinearLayout.LayoutParams(0, dp(54), 1));
        bottom.addView(Ui.icon(this, R.drawable.ic_forward, "İleri", v -> {
            if (current.web != null && current.web.canGoForward()) current.web.goForward();
        }), new LinearLayout.LayoutParams(0, dp(54), 1));
        bottom.addView(Ui.icon(this, R.drawable.ic_home, "Ana sayfa", v -> home()), new LinearLayout.LayoutParams(0, dp(54), 1));
        FrameLayout tabsButton = new FrameLayout(this);
        tabsButton.addView(Ui.icon(this, R.drawable.ic_tabs, "Sekmeler", v -> tabDialog()), -1, -1);
        tabCount = new TextView(this);
        tabCount.setTextSize(11);
        tabCount.setTextColor(Ui.TEXT);
        tabsButton.addView(tabCount, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        bottom.addView(tabsButton, new LinearLayout.LayoutParams(0, dp(54), 1));
        bottom.addView(Ui.icon(this, R.drawable.ic_menu, "Menü", v -> menu()), new LinearLayout.LayoutParams(0, dp(54), 1));
        chrome.addView(bottom);

        outer.addView(chrome);
        fullscreen = new FrameLayout(this);
        fullscreen.setVisibility(View.GONE);
        fullscreen.setBackgroundColor(Ui.BG);
        outer.addView(fullscreen);
        chrome.setOnApplyWindowInsetsListener((v, in) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets s = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime()
                        | WindowInsets.Type.displayCutout());
                v.setPadding(s.left, s.top, s.right, s.bottom);
            } else {
                v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                        in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            }
            return in;
        });
        setContentView(outer);
        tint();
    }

    private int accent() { return ACCENTS[store.p.getInt("accent", 0) % ACCENTS.length]; }

    private void tint() {
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(accent()));
        shield.setColorFilter(store.p.getBoolean("adblock", true) ? accent() : Ui.DIM);
    }

    /** Yerel ana sayfa: logo ve yer imi kutulari. */
    private View homeView() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(16), dp(40), dp(16), dp(24));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        box.addView(logo, dp(120), dp(120));
        box.addView(label(current.incognito ? "Gizli sekme" : "FORGE", 28, Ui.TEXT));
        box.addView(label(current.incognito ? "Bu sekme geçmişe yazılmaz. Çerezler diğer sekmelerle ortaktır."
                : store.p.getInt("total", 0) + " reklam ve izleyici engellendi", 13, Ui.DIM));
        JSONArray marks = store.list("bookmarks");
        if (marks.length() == 0) {
            marks.put(Store.item("YouTube", "https://m.youtube.com"));
            marks.put(Store.item("Wikipedia", "https://tr.wikipedia.org"));
            marks.put(Store.item("GitHub", "https://github.com"));
            marks.put(Store.item("Stark Forge", "https://starkforge.site"));
        }
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);
        grid.setPadding(0, dp(24), 0, 0);
        int cell = (getResources().getDisplayMetrics().widthPixels - dp(32)) / 4;
        for (int i = 0; i < marks.length() && i < 16; i++) {
            JSONObject m = marks.optJSONObject(i);
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setPadding(dp(4), dp(8), dp(4), dp(8));
            String name = m.optString("t").isEmpty() ? m.optString("u") : m.optString("t");
            TextView letter = label(name.substring(0, 1).toUpperCase(), 22, accent());
            letter.setBackground(Ui.round(this, Ui.FIELD, 16));
            tile.addView(letter, dp(56), dp(56));
            TextView text = label(name, 12, Ui.DIM);
            text.setSingleLine(true);
            text.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tile.addView(text, -1, -2);
            tile.setOnClickListener(v -> go(m.optString("u")));
            grid.addView(tile, new ViewGroup.LayoutParams(cell, -2));
        }
        box.addView(grid);
        scroll.addView(box);
        return scroll;
    }

    private TextView label(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    // ---------- Sekmeler ----------

    private void newTab(String url, boolean incognito) {
        Tab t = new Tab();
        t.url = url;
        t.incognito = incognito;
        tabs.add(t);
        select(t);
    }

    private void select(Tab t) {
        if (current != null && current.web != null) current.web.onPause();
        current = t;
        t.used = System.nanoTime();
        if (t.web == null && !t.url.isEmpty()) {
            t.web = createWeb(t);
            t.web.loadUrl(t.url);
        }
        show();
        sleepOldTabs();
        persist();
    }

    private void show() {
        content.removeAllViews();
        if (current.web != null) {
            current.web.onResume();
            content.addView(current.web);
        } else {
            content.addView(homeView());
        }
        address.setText(current.url);
        address.clearFocus();
        progress.setVisibility(View.INVISIBLE);
        tabCount.setText(String.valueOf(tabs.size()));
    }

    /** RAM siniri: en son kullanilan N sekme disindakiler uyutulur. */
    private void sleepOldTabs() {
        int limit = store.p.getInt("limit", 5);
        List<Tab> awake = new ArrayList<>();
        for (Tab t : tabs) if (t.web != null) awake.add(t);
        awake.sort((a, b) -> Long.compare(b.used, a.used));
        for (int i = limit; i < awake.size(); i++) if (awake.get(i) != current) destroy(awake.get(i));
    }

    private void destroy(Tab t) {
        if (t.web == null) return;
        if (t.web.getParent() != null) ((ViewGroup) t.web.getParent()).removeView(t.web);
        t.web.destroy();
        t.web = null;
    }

    private void close(Tab t) {
        int i = tabs.indexOf(t);
        destroy(t);
        tabs.remove(t);
        if (tabs.isEmpty()) { current = null; newTab("", false); }
        else if (t == current) { current = null; select(tabs.get(Math.max(0, i - 1))); }
        else { tabCount.setText(String.valueOf(tabs.size())); persist(); }
    }

    private void persist() {
        JSONArray a = new JSONArray();
        int index = 0;
        for (Tab t : tabs) {
            if (t.incognito) continue;
            if (t == current) index = a.length();
            a.put(Store.item(t.title, t.url));
        }
        store.p.edit().putString("tabs", a.toString()).putInt("current", index).apply();
    }

    private void tabDialog() {
        String[] names = new String[tabs.size()];
        for (int i = 0; i < names.length; i++) {
            Tab t = tabs.get(i);
            names[i] = (t == current ? "▸ " : "") + (t.incognito ? "[Gizli] " : "") + t.title
                    + (t.web == null && !t.url.isEmpty() ? "  (uyuyor)" : "");
        }
        new AlertDialog.Builder(this).setTitle("Sekmeler")
                .setItems(names, (d, w) -> new AlertDialog.Builder(this).setTitle(tabs.get(w).title)
                        .setItems(new String[]{"Aç", "Kapat"}, (d2, x) -> {
                            if (x == 0) select(tabs.get(w)); else close(tabs.get(w));
                        }).show())
                .setPositiveButton("Yeni sekme", (d, w) -> newTab("", false))
                .setNeutralButton("Gizli sekme", (d, w) -> newTab("", true))
                .show();
    }

    // ---------- Gezinme ----------

    private void go(String input) {
        String s = input.trim();
        if (s.isEmpty()) return;
        String url;
        if (s.startsWith("http://") || s.startsWith("https://")) url = s;
        else if (!s.contains(" ") && s.contains(".") && !s.startsWith(".") && !s.endsWith(".")) url = "https://" + s;
        else url = store.searchUrl(s);
        if (current.web == null) current.web = createWeb(current);
        current.url = url;
        current.web.loadUrl(url);
        show();
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(address.getWindowToken(), 0);
    }

    private void home() {
        destroy(current);
        current.url = "";
        current.title = "Yeni sekme";
        current.blocked = 0;
        show();
        persist();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private WebView createWeb(Tab tab) {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (tab.incognito) s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        applySettings(tab, w);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, false);
        w.setWebViewClient(client(tab));
        w.setWebChromeClient(chromeClient(tab));
        w.setDownloadListener((url, agent, disposition, mime, length) -> download(url, agent, disposition, mime));
        return w;
    }

    private void applySettings(Tab tab, WebView w) {
        WebSettings s = w.getSettings();
        s.setLoadsImagesAutomatically(!store.p.getBoolean("noimages", false));
        String mobile = WebSettings.getDefaultUserAgent(this);
        s.setUserAgentString(tab.desktop
                ? mobile.replaceAll("\\(Linux;[^)]*\\)", "(X11; Linux x86_64)").replace(" Mobile", "") : mobile);
    }

    private WebViewClient client(Tab tab) {
        return new WebViewClient() {
            private volatile String pageHost = "";

            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (r.isForMainFrame()) {
                    pageHost = Vault.host(r.getUrl().toString());
                    return null;
                }
                if (!store.p.getBoolean("adblock", true) || isAllowed(pageHost)
                        || !AdBlock.blocked(r.getUrl().getHost())) return null;
                tab.blocked++;
                runOnUiThread(() -> store.p.edit().putInt("total", store.p.getInt("total", 0) + 1).apply());
                return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
            }

            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String url = r.getUrl().toString();
                if (URLUtil.isHttpUrl(url) || URLUtil.isHttpsUrl(url)) return false;
                if (r.hasGesture()) openExternal(url);
                return true;
            }

            @Override public void onPageStarted(WebView v, String url, Bitmap icon) {
                tab.blocked = 0;
                tab.url = url;
                if (tab == current && !address.hasFocus()) address.setText(url);
            }

            @Override public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
                tab.url = url;
                if (tab == current && !address.hasFocus()) address.setText(url);
            }

            @Override public void onPageFinished(WebView v, String url) {
                tab.url = url;
                if (v.getTitle() != null) tab.title = v.getTitle();
                if (!tab.incognito) store.addHistory(tab.title, url);
                persist();
            }

            @Override public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
                h.cancel();
                Ui.toast(MainActivity.this, "Güvenlik sertifikası geçersiz, sayfa engellendi");
            }

            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                destroy(tab);
                if (tab == current) show();
                return true;
            }
        };
    }

    private WebChromeClient chromeClient(Tab tab) {
        return new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                if (tab != current) return;
                progress.setProgress(p);
                progress.setVisibility(p < 100 ? View.VISIBLE : View.INVISIBLE);
            }

            @Override public void onReceivedTitle(WebView v, String title) { tab.title = title; }

            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try { startActivityForResult(params.createIntent(), FILES); }
                catch (ActivityNotFoundException e) { fileCallback = null; return false; }
                return true;
            }

            @SuppressWarnings("deprecation")
            @Override public void onShowCustomView(View view, CustomViewCallback cb) {
                customCallback = cb;
                fullscreen.addView(view);
                fullscreen.setVisibility(View.VISIBLE);
                chrome.setVisibility(View.GONE);
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }

            @Override public void onHideCustomView() { exitFullscreen(); }
        };
    }

    @SuppressWarnings("deprecation")
    private void exitFullscreen() {
        if (customCallback == null) return;
        fullscreen.removeAllViews();
        fullscreen.setVisibility(View.GONE);
        chrome.setVisibility(View.VISIBLE);
        getWindow().getDecorView().setSystemUiVisibility(0);
        WebChromeClient.CustomViewCallback cb = customCallback;
        customCallback = null;
        cb.onCustomViewHidden();
    }

    private void openExternal(String url) {
        try {
            Intent i = url.startsWith("intent:") ? Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                    : new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addCategory(Intent.CATEGORY_BROWSABLE);
            i.setComponent(null);
            i.setSelector(null);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) { Ui.toast(this, "Bu bağlantıyı açan uygulama yok"); }
    }

    private void download(String url, String agent, String disposition, String mime) {
        if (!URLUtil.isHttpUrl(url) && !URLUtil.isHttpsUrl(url)) {
            Ui.toast(this, "Bu dosya türü henüz indirilemiyor");
            return;
        }
        String name = URLUtil.guessFileName(url, disposition, mime);
        new AlertDialog.Builder(this).setTitle("İndirilsin mi?").setMessage(name)
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("İndir", (d, w) -> {
                    DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
                    r.setMimeType(mime);
                    String cookie = CookieManager.getInstance().getCookie(url);
                    if (cookie != null) r.addRequestHeader("Cookie", cookie);
                    r.addRequestHeader("User-Agent", agent);
                    r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                    if (Build.VERSION.SDK_INT >= 29) r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
                    else r.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, name);
                    getSystemService(DownloadManager.class).enqueue(r);
                    Ui.toast(this, "İndirme başladı");
                }).show();
    }

    // ---------- Menu ----------

    private boolean isAllowed(String host) {
        return store.p.getString("allowed", " ").contains(" " + host + " ");
    }

    private void shieldDialog() {
        String host = Vault.host(current.url);
        boolean on = store.p.getBoolean("adblock", true);
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Forge Kalkan")
                .setMessage("Bu sayfada engellenen: " + current.blocked + "\nToplam: " + store.p.getInt("total", 0))
                .setPositiveButton(on ? "Engelleyiciyi kapat" : "Engelleyiciyi aç", (d, w) -> {
                    store.p.edit().putBoolean("adblock", !on).apply();
                    tint();
                    if (current.web != null) current.web.reload();
                });
        if (!host.isEmpty()) {
            boolean allowed = isAllowed(host);
            b.setNeutralButton(allowed ? "Bu sitede engelle" : "Bu sitede izin ver", (d, w) -> {
                String list = store.p.getString("allowed", " ");
                list = allowed ? list.replace(" " + host + " ", " ") : list + host + " ";
                store.p.edit().putString("allowed", list).apply();
                if (current.web != null) current.web.reload();
            });
        }
        b.show();
    }

    private void menu() {
        String[] items = {"Yeni sekme", "Gizli sekme", "Yenile", "Yer imine ekle", "Yer imleri", "Geçmiş",
                "İndirilenler", "Şifreler", "Bu siteye şifre doldur", "Bu sayfadaki şifreyi kaydet",
                "Sayfada bul", "Paylaş", "Masaüstü sitesi", "PDF olarak kaydet", "Ayarlar"};
        new AlertDialog.Builder(this).setItems(items, (d, w) -> {
            WebView web = current.web;
            switch (w) {
                case 0: newTab("", false); break;
                case 1: newTab("", true); break;
                case 2: if (web != null) web.reload(); break;
                case 3:
                    if (!current.url.isEmpty())
                        Ui.toast(this, store.addBookmark(current.title, current.url) ? "Eklendi" : "Zaten ekli");
                    break;
                case 4: links("Yer imleri", "bookmarks"); break;
                case 5: links("Geçmiş", "history"); break;
                case 6: startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); break;
                case 7: startActivity(new Intent(this, PasswordsActivity.class)); break;
                case 8: fill(); break;
                case 9: capture(); break;
                case 10:
                    if (web != null) Ui.ask(this, "Sayfada bul", new String[]{"Kelime"}, null, v -> web.findAllAsync(v[0]));
                    break;
                case 11:
                    if (!current.url.isEmpty()) startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                            .setType("text/plain").putExtra(Intent.EXTRA_TEXT, current.url), "Paylaş"));
                    break;
                case 12:
                    current.desktop = !current.desktop;
                    if (web != null) { applySettings(current, web); web.reload(); }
                    break;
                case 13:
                    if (web != null) getSystemService(PrintManager.class)
                            .print("Forge", web.createPrintDocumentAdapter("Forge"), null);
                    break;
                default: settings();
            }
        }).show();
    }

    private void links(String title, String key) {
        JSONArray a = store.list(key);
        String[] names = new String[a.length()];
        for (int i = 0; i < names.length; i++) {
            JSONObject o = a.optJSONObject(i);
            names[i] = o.optString("t") + "\n" + o.optString("u");
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(title).setNegativeButton("Kapat", null);
        if (names.length == 0) b.setMessage("Henüz bir şey yok");
        else b.setItems(names, (d, w) -> new AlertDialog.Builder(this)
                .setItems(new String[]{"Aç", "Sil"}, (d2, x) -> {
                    if (x == 0) go(a.optJSONObject(w).optString("u"));
                    else { a.remove(w); store.save(key, a); links(title, key); }
                }).show());
        if (key.equals("history")) b.setPositiveButton("Geçmişi temizle", (d, w) -> store.save(key, new JSONArray()));
        b.show();
    }

    // ---------- Sifre doldurma ----------

    private void fill() {
        if (current.web == null || !current.url.startsWith("https://")) {
            Ui.toast(this, "Şifre yalnızca güvenli (https) sayfalara doldurulur");
            return;
        }
        String host = Vault.host(current.url);
        List<JSONObject> found = new ArrayList<>();
        try {
            JSONArray a = Vault.load(this);
            for (int i = 0; i < a.length(); i++)
                if (Vault.host(a.getJSONObject(i).getString("url")).equals(host)) found.add(a.getJSONObject(i));
        } catch (Exception e) { Ui.toast(this, "Kasa okunamadı"); return; }
        if (found.isEmpty()) { Ui.toast(this, "Bu site için kayıtlı şifre yok"); return; }
        String[] names = new String[found.size()];
        for (int i = 0; i < names.length; i++) names[i] = found.get(i).optString("user");
        WebView web = current.web;
        new AlertDialog.Builder(this).setTitle(host).setItems(names, (d, w) -> {
            // Sayfa bu arada baska siteye gectiyse doldurma.
            if (!Vault.host(web.getUrl()).equals(host)) return;
            String user = JSONObject.quote(found.get(w).optString("user"));
            String pass = JSONObject.quote(found.get(w).optString("pass"));
            web.evaluateJavascript("(function(u,p){var f=document.querySelector('input[type=password]');if(!f)return;"
                    + "var all=Array.from(document.querySelectorAll('input'));var i=all.indexOf(f);var n=null;"
                    + "while(--i>=0){var t=all[i].type;if(t==='text'||t==='email'||t==='tel'){n=all[i];break}}"
                    + "var set=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;"
                    + "function put(e,v){set.call(e,v);e.dispatchEvent(new Event('input',{bubbles:true}));"
                    + "e.dispatchEvent(new Event('change',{bubbles:true}))}if(n)put(n,u);put(f,p)})(" + user + "," + pass + ")", null);
        }).show();
    }

    private void capture() {
        if (current.web == null) return;
        String url = current.url;
        current.web.evaluateJavascript("(function(){var f=document.querySelector('input[type=password]');"
                + "if(!f||!f.value)return null;var all=Array.from(document.querySelectorAll('input'));var i=all.indexOf(f);"
                + "var u='';while(--i>=0){var t=all[i].type;if(t==='text'||t==='email'||t==='tel'){u=all[i].value;break}}"
                + "return JSON.stringify([u,f.value])})()", result -> {
            try {
                Object value = new JSONTokener(result).nextValue();
                JSONArray pair = new JSONArray((String) value);
                String user = pair.getString(0), pass = pair.getString(1);
                new AlertDialog.Builder(this).setTitle("Şifre kaydedilsin mi?").setMessage(Vault.host(url) + "\n" + user)
                        .setNegativeButton("Vazgeç", null)
                        .setPositiveButton("Kaydet", (d, w) -> {
                            try {
                                JSONArray a = Vault.load(this);
                                Vault.put(a, url, user, pass);
                                Vault.save(this, a);
                                Ui.toast(this, "Kaydedildi");
                            } catch (Exception e) { Ui.toast(this, "Kaydedilemedi"); }
                        }).show();
            } catch (Exception e) { Ui.toast(this, "Önce şifreyi sayfadaki kutuya yaz"); }
        });
    }

    // ---------- Ayarlar ----------

    private void settings() {
        String[] items = {"Arama motoru", "Arama motoru ekle", "Tema rengi", "RAM sınırı (açık sekme)",
                store.p.getBoolean("noimages", false) ? "Veri tasarrufunu kapat" : "Veri tasarrufu (resimleri yükleme)",
                "Yer imlerini içe aktar (Chrome HTML)", "Varsayılan tarayıcı yap", "Gezinme verilerini temizle"};
        new AlertDialog.Builder(this).setTitle("Ayarlar").setItems(items, (d, w) -> {
            switch (w) {
                case 0: engines(); break;
                case 1: addEngine(); break;
                case 2:
                    new AlertDialog.Builder(this).setItems(ACCENT_NAMES, (d2, x) -> {
                        store.p.edit().putInt("accent", x).apply();
                        tint();
                        if (current.web == null) show();
                    }).show();
                    break;
                case 3: {
                    int[] limits = {2, 3, 5, 8, 12};
                    String[] names = {"2 sekme (en az RAM)", "3 sekme", "5 sekme", "8 sekme", "12 sekme"};
                    new AlertDialog.Builder(this).setItems(names, (d2, x) -> {
                        store.p.edit().putInt("limit", limits[x]).apply();
                        sleepOldTabs();
                    }).show();
                    break;
                }
                case 4:
                    store.p.edit().putBoolean("noimages", !store.p.getBoolean("noimages", false)).apply();
                    for (Tab t : tabs) if (t.web != null) applySettings(t, t.web);
                    if (current.web != null) current.web.reload();
                    break;
                case 5:
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType("text/html"), BOOKMARKS);
                    break;
                case 6: makeDefault(); break;
                default:
                    store.save("history", new JSONArray());
                    CookieManager.getInstance().removeAllCookies(null);
                    WebStorage.getInstance().deleteAllData();
                    for (Tab t : tabs) if (t.web != null) t.web.clearCache(true);
                    Ui.toast(this, "Temizlendi");
            }
        }).show();
    }

    private void engines() {
        JSONArray a = store.engines();
        String[] names = new String[a.length()];
        int checked = 0;
        String now = store.p.getString("engine", Store.ENGINES[0][1]);
        for (int i = 0; i < names.length; i++) {
            names[i] = a.optJSONObject(i).optString("t");
            if (now.equals(a.optJSONObject(i).optString("u"))) checked = i;
        }
        new AlertDialog.Builder(this).setTitle("Arama motoru").setSingleChoiceItems(names, checked, (d, w) -> {
            store.p.edit().putString("engine", a.optJSONObject(w).optString("u")).apply();
            d.dismiss();
        }).show();
    }

    private void addEngine() {
        Ui.ask(this, "Arama motoru ekle", new String[]{"Ad", "Adres (arama yerine %s yaz)"}, null, v -> {
            if (v[0].isEmpty() || !v[1].startsWith("https://") || !v[1].contains("%s")) {
                Ui.toast(this, "Adres https:// ile başlamalı ve %s içermeli");
                return;
            }
            JSONArray mine = store.list("engines");
            mine.put(Store.item(v[0], v[1]));
            store.save("engines", mine);
            store.p.edit().putString("engine", v[1]).apply();
            Ui.toast(this, "Eklendi ve seçildi");
        });
    }

    private void makeDefault() {
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager r = getSystemService(RoleManager.class);
            if (r.isRoleHeld(RoleManager.ROLE_BROWSER)) Ui.toast(this, "Zaten varsayılan");
            else startActivityForResult(r.createRequestRoleIntent(RoleManager.ROLE_BROWSER), 0);
        } else {
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
        }
    }

    private void importBookmarks(Uri uri) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                getContentResolver().openInputStream(uri), StandardCharsets.UTF_8))) {
            Pattern link = Pattern.compile("<A HREF=\"(https?://[^\"]+)\"[^>]*>([^<]*)</A>", Pattern.CASE_INSENSITIVE);
            int count = 0;
            for (String line; (line = in.readLine()) != null && count < 2000; ) {
                Matcher m = link.matcher(line);
                if (m.find() && store.addBookmark(android.text.Html.fromHtml(m.group(2), 0).toString(), m.group(1))) count++;
            }
            Ui.toast(this, count + " yer imi aktarıldı");
            if (current.web == null) show();
        } catch (Exception e) { Ui.toast(this, "Dosya okunamadı"); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == FILES && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            fileCallback = null;
        } else if (req == BOOKMARKS && res == RESULT_OK && data != null) {
            importBookmarks(data.getData());
        }
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (customCallback != null) exitFullscreen();
        else if (current.web != null && current.web.canGoBack()) current.web.goBack();
        else if (current.web != null) home();
        else if (tabs.size() > 1) close(current);
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        for (Tab t : tabs) destroy(t);
        super.onDestroy();
    }
}
