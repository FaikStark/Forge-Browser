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
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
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
    private static final int FILES = 1, BOOKMARKS = 2, VOICE = 3;
    private static final int[] ACCENTS = {0xFFFF6A1A, 0xFFFF2D2D, 0xFF22D3EE, 0xFF8B5CF6, 0xFF7CFF4F, 0xFFFF2BD6, 0xFFF5FF3B};
    private static final String[] ACCENT_NAMES = {"Kor turuncu", "Zırh kırmızısı", "Reaktör mavisi", "Mor", "Neon yeşil", "Neon pembe", "Neon sarı"};

    /** Bir sekme. web == null ise sekme uyuyor ya da ana sayfada. */
    static final class Tab {
        WebView web;
        Bitmap thumb;
        String group = "", space = "Genel";
        String url = "", title = "Yeni sekme";
        boolean incognito, desktop;
        long used;
        volatile int blocked;
    }

    final List<Tab> tabs = new ArrayList<>();
    Tab current;
    Store store;
    Screens screens;
    Extras extras;
    Tab split;
    String space = "Genel";
    private boolean locked, asking, ownScreen;
    private FrameLayout panel;
    private LinearLayout bar;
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
        screens = new Screens(this);
        extras = new Extras(this);
        // Tam sayfa ekran goruntusu icin ilk WebView'dan once
        WebView.enableSlowWholeDocumentDraw();
        space = store.p.getString("space", "Genel");
        build();
        JSONArray saved = store.list("tabs");
        for (int i = 0; i < saved.length(); i++) {
            JSONObject o = saved.optJSONObject(i);
            Tab t = new Tab();
            t.url = o.optString("u");
            t.title = o.optString("t");
            t.group = o.optString("g");
            t.space = o.optString("w", "Genel");
            tabs.add(t);
        }
        String link = linkOf(getIntent());
        if (link != null) newTab(link, false);
        else if (tabs.isEmpty()) newTab("", false);
        else {
            Tab t = tabs.get(Math.max(0, Math.min(store.p.getInt("current", 0), tabs.size() - 1)));
            space = t.space;
            select(t);
        }
        ChannelJob.schedule(this);
        if (store.p.getBoolean("appLock", false)) lock();
    }

    /** Kilit acilana kadar icerik gizli kalir. */
    private void lock() {
        locked = true;
        chrome.setVisibility(View.INVISIBLE);
        askUnlock();
    }

    @Override protected void onRestart() {
        super.onRestart();
        if (locked && !asking) askUnlock();
    }

    @Override protected void onResume() {
        super.onResume();
        ownScreen = false;
    }

    /** Kendi actigimiz secicilere gidip donmek kilitlemez. */
    @Override public void startActivityForResult(Intent i, int code) {
        ownScreen = true;
        super.startActivityForResult(i, code);
    }

    @Override protected void onStop() {
        super.onStop();
        if (isChangingConfigurations() || !store.p.getBoolean("appLock", false)
                || !getSystemService(android.app.KeyguardManager.class).isDeviceSecure()) return;
        if (ownScreen && getSystemService(android.os.PowerManager.class).isInteractive()) return;
        locked = true;
        exitFullscreen();
        closePanel();
        chrome.setVisibility(View.INVISIBLE);
    }

    private void askUnlock() {
        asking = true;
        extras.unlock("Forge kilitli", () -> { locked = false; chrome.setVisibility(View.VISIBLE); });
    }

    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (customCallback != null) extras.enterPip();
    }

    // ---------- Calisma alanlari ----------

    List<Tab> spaceTabs() {
        List<Tab> l = new ArrayList<>();
        for (Tab t : tabs) if (t.space.equals(space)) l.add(t);
        return l;
    }

    void switchSpace(String name) {
        space = name;
        split = null;
        store.p.edit().putString("space", name).apply();
        Tab best = null;
        for (Tab t : spaceTabs()) if (best == null || t.used > best.used) best = t;
        if (best == null) newTab("", false);
        else select(best);
    }

    void splitWith(Tab t) {
        split = t;
        if (t.web == null) { t.web = createWeb(t); t.web.loadUrl(t.url); }
        show();
    }

    void refresh() { show(); }

    void reload() { if (current.web != null) current.web.reload(); }

    void sleepAll() {
        split = null;
        for (Tab t : tabs) if (t != current) destroy(t);
        show();
    }

    void wipeTabs() {
        split = null;
        for (Tab t : tabs) destroy(t);
        tabs.clear();
        current = null;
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

        bar = new LinearLayout(this);
        LinearLayout top = bar;
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(4), dp(6), dp(4), dp(6));
        top.addView(Ui.icon(this, R.drawable.ic_home, "Ana sayfa", v -> home()), dp(44), dp(44));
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
        android.view.GestureDetector swipe = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onFling(android.view.MotionEvent x, android.view.MotionEvent y, float vx, float vy) {
                if (Math.abs(vx) < 1200 || Math.abs(vx) < 2 * Math.abs(vy) || !store.p.getBoolean("gestures", true)) return false;
                List<Tab> l = spaceTabs();
                if (l.size() > 1) select(l.get((l.indexOf(current) + (vx < 0 ? 1 : l.size() - 1)) % l.size()));
                return true;
            }
        });
        address.setOnTouchListener((v, e) -> !address.hasFocus() && swipe.onTouchEvent(e));
        address.setOnEditorActionListener((v, action, e) -> {
            if (action == EditorInfo.IME_ACTION_GO
                    || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER && e.getAction() == KeyEvent.ACTION_DOWN)) {
                go(address.getText().toString());
                return true;
            }
            return false;
        });
        top.addView(address, new LinearLayout.LayoutParams(0, dp(44), 1));
        FrameLayout tabsButton = new FrameLayout(this);
        tabsButton.addView(Ui.icon(this, R.drawable.ic_tabs, "Sekmeler", v -> screens.tabs()), -1, -1);
        tabCount = new TextView(this);
        tabCount.setTextSize(11);
        tabCount.setTextColor(Ui.TEXT);
        tabsButton.addView(tabCount, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        top.addView(tabsButton, dp(44), dp(44));
        top.addView(Ui.icon(this, R.drawable.ic_more, "Menü", v -> screens.menu(v)), dp(40), dp(44));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        content = new FrameLayout(this);
        panel = new FrameLayout(this);
        panel.setBackgroundColor(Ui.BG);
        panel.setClickable(true);
        panel.setVisibility(View.GONE);
        placeBar();

        FrameLayout stack = new FrameLayout(this);
        stack.addView(chrome);
        stack.addView(panel);
        outer.addView(stack);
        fullscreen = new FrameLayout(this);
        fullscreen.setVisibility(View.GONE);
        fullscreen.setBackgroundColor(Ui.BG);
        outer.addView(fullscreen);
        stack.setOnApplyWindowInsetsListener((v, in) -> {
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

    int accent() { return ACCENTS[store.p.getInt("accent", 0) % ACCENTS.length]; }

    String accentName() { return ACCENT_NAMES[store.p.getInt("accent", 0) % ACCENTS.length]; }

    void placeBar() {
        chrome.removeAllViews();
        boolean bottom = store.p.getBoolean("bottomBar", false);
        if (!bottom) chrome.addView(bar);
        if (!bottom) chrome.addView(progress, new LinearLayout.LayoutParams(-1, dp(3)));
        chrome.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        if (bottom) chrome.addView(progress, new LinearLayout.LayoutParams(-1, dp(3)));
        if (bottom) chrome.addView(bar);
    }

    void openPanel(View v) {
        panel.removeAllViews();
        panel.addView(v);
        panel.setVisibility(View.VISIBLE);
    }

    void closePanel() {
        panel.removeAllViews();
        panel.setVisibility(View.GONE);
    }

    void tint() {
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(accent()));
        shield.setColorFilter(store.p.getBoolean("adblock", true) ? accent() : Ui.DIM);
    }

    // ---------- Sekmeler ----------

    void newTab(String url, boolean incognito) {
        Tab t = new Tab();
        t.url = url;
        t.incognito = incognito;
        t.space = space;
        tabs.add(t);
        extras.beep();
        select(t);
    }

    void select(Tab t) {
        snapshot();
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
        if (current.web != null && split != null && split != current && split.web != null) {
            current.web.onResume();
            split.web.onResume();
            LinearLayout two = new LinearLayout(this);
            two.setOrientation(LinearLayout.VERTICAL);
            detach(current.web);
            detach(split.web);
            two.addView(current.web, new LinearLayout.LayoutParams(-1, 0, 1));
            View line = new View(this);
            line.setBackgroundColor(accent());
            two.addView(line, -1, dp(3));
            two.addView(split.web, new LinearLayout.LayoutParams(-1, 0, 1));
            content.addView(two);
        } else if (current.web != null) {
            current.web.onResume();
            detach(current.web);
            content.addView(current.web);
        } else {
            content.addView(NewTabPage.build(this, current.incognito));
        }
        address.setText(current.url);
        address.setVisibility(current.web == null ? View.INVISIBLE : View.VISIBLE);
        address.clearFocus();
        progress.setVisibility(View.INVISIBLE);
        tabCount.setText(String.valueOf(spaceTabs().size()));
    }

    private static void detach(View v) {
        if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v);
    }

    /** RAM siniri: en son kullanilan N sekme disindakiler uyutulur. */
    void sleepOldTabs() {
        int limit = store.p.getInt("limit", 5);
        List<Tab> awake = new ArrayList<>();
        for (Tab t : tabs) if (t.web != null) awake.add(t);
        awake.sort((a, b) -> Long.compare(b.used, a.used));
        for (int i = limit; i < awake.size(); i++) if (awake.get(i) != current && awake.get(i) != split) destroy(awake.get(i));
    }

    private void destroy(Tab t) {
        if (t.web == null) return;
        if (t.web.getParent() != null) ((ViewGroup) t.web.getParent()).removeView(t.web);
        t.web.destroy();
        t.web = null;
    }

    void close(Tab t) {
        if (t == split) split = null;
        extras.beep();
        int i = spaceTabs().indexOf(t);
        if (!t.incognito && !t.url.isEmpty()) {
            JSONArray old = store.list("closed"), a = new JSONArray();
            a.put(Store.item(t.title, t.url));
            for (int k = 0; k < old.length() && k < 24; k++) a.put(old.opt(k));
            store.save("closed", a);
        }
        destroy(t);
        tabs.remove(t);
        if (spaceTabs().isEmpty()) { current = null; newTab("", false); }
        else if (t == current) { current = null; select(spaceTabs().get(Math.max(0, i - 1))); }
        else { show(); persist(); }
    }

    void persist() {
        JSONArray a = new JSONArray();
        int index = 0;
        for (Tab t : tabs) {
            if (t.incognito) continue;
            if (t == current) index = a.length();
            JSONObject o = Store.item(t.title, t.url);
            try { o.put("g", t.group).put("w", t.space); }
            catch (org.json.JSONException e) { throw new IllegalStateException(e); }
            a.put(o);
        }
        store.p.edit().putString("tabs", a.toString()).putInt("current", index).apply();
    }

    /** Sekme izgarasi icin kucuk resim. */
    void snapshot() {
        if (current == null || content.getChildCount() == 0 || panel.getVisibility() == View.VISIBLE) return;
        View v = content.getChildAt(0);
        if (v.getWidth() == 0 || v.getHeight() == 0) return;
        float scale = 360f / v.getWidth();
        Bitmap b = Bitmap.createBitmap(360, Math.min(520, Math.max(1, (int) (v.getHeight() * scale))), Bitmap.Config.RGB_565);
        android.graphics.Canvas c = new android.graphics.Canvas(b);
        c.drawColor(Ui.BG);
        c.scale(scale, scale);
        c.translate(-v.getScrollX(), -v.getScrollY());
        v.draw(c);
        current.thumb = b;
    }

    void refreshHome() {
        if (current.web == null) show();
    }

    void focusAddress() {
        address.setVisibility(View.VISIBLE);
        address.requestFocus();
        getSystemService(InputMethodManager.class).showSoftInput(address, 0);
    }

    void voiceSearch() {
        try {
            startActivityForResult(new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM), VOICE);
        } catch (ActivityNotFoundException e) { Ui.toast(this, "Sesli arama bu telefonda yok"); }
    }

    // ---------- Gezinme ----------

    void go(String input) {
        String s = input.trim();
        if (s.isEmpty()) return;
        String url;
        if (s.startsWith("http://") || s.startsWith("https://")) url = s;
        else if (!s.contains(" ") && s.contains(".") && !s.startsWith(".") && !s.endsWith(".")) url = "https://" + s;
        else url = store.searchUrl(s);
        if (url.startsWith("http://") && store.p.getBoolean("httpsOnly", false)) url = "https://" + url.substring(7);
        String target = url;
        if (!extras.warn(target, () -> load(target))) load(target);
    }

    private void load(String url) {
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
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, store.p.getBoolean("cookies3", false));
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
                if (URLUtil.isHttpUrl(url) && r.isForMainFrame() && store.p.getBoolean("httpsOnly", false) && !r.isRedirect()) {
                    v.loadUrl("https://" + url.substring(7));
                    return true;
                }
                if (URLUtil.isHttpUrl(url) || URLUtil.isHttpsUrl(url))
                    return r.isForMainFrame() && extras.warn(url, () -> v.loadUrl(url));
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
                extras.dark(v, url);
                extras.inject(tab, v, url);
                persist();
            }

            @Override public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
                h.cancel();
                Ui.toast(MainActivity.this, "Güvenlik sertifikası geçersiz, sayfa engellendi");
            }

            @Override public void onReceivedError(WebView v, WebResourceRequest r, android.webkit.WebResourceError e) {
                if (r.isForMainFrame() && tab == current && e.getErrorCode() == ERROR_HOST_LOOKUP && !online()) extras.game(true);
            }

            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                destroy(tab);
                if (tab == current) show();
                return true;
            }
        };
    }

    private boolean online() {
        return getSystemService(android.net.ConnectivityManager.class).getActiveNetwork() != null;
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

    void bookmark() {
        if (!current.url.isEmpty())
            Ui.toast(this, store.addBookmark(current.title, current.url) ? "Yer imine eklendi" : "Zaten ekli");
    }

    void printPage() {
        if (current.web != null) getSystemService(PrintManager.class)
                .print("Forge", current.web.createPrintDocumentAdapter("Forge"), null);
    }

    void share() {
        if (!current.url.isEmpty()) startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                .setType("text/plain").putExtra(Intent.EXTRA_TEXT, current.url), "Paylaş"));
    }

    void toggleDesktop() {
        current.desktop = !current.desktop;
        if (current.web != null) { applySettings(current, current.web); current.web.reload(); }
    }

    void applyAll() {
        for (Tab t : tabs) if (t.web != null) {
            applySettings(t, t.web);
            CookieManager.getInstance().setAcceptThirdPartyCookies(t.web, store.p.getBoolean("cookies3", false));
        }
        if (current.web != null) current.web.reload();
    }

    void pickAccent() {
        new AlertDialog.Builder(this).setItems(ACCENT_NAMES, (d, x) -> {
            store.p.edit().putInt("accent", x).apply();
            tint();
            refreshHome();
            screens.settings();
        }).show();
    }

    void pickBookmarks() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("text/html"), BOOKMARKS);
    }

    void links(String title, String key) {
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

    void fill() {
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

    void capture() {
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

    void makeDefault() {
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
        if (req == Extras.LOCK) asking = false;
        if (extras.result(req, res, data)) return;
        if (req == FILES && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            fileCallback = null;
        } else if (req == VOICE && res == RESULT_OK && data != null) {
            ArrayList<String> said = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (said != null && !said.isEmpty()) go(said.get(0));
        } else if (req == BOOKMARKS && res == RESULT_OK && data != null) {
            importBookmarks(data.getData());
        }
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (locked) moveTaskToBack(true);
        else if (customCallback != null) exitFullscreen();
        else if (panel.getVisibility() == View.VISIBLE) closePanel();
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
