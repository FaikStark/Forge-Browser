package com.starkforge.browser;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Ayarlar, yer imleri, gecmis, arama motorlari. */
final class Store {
    final SharedPreferences p;

    static final String FEED = "https://www.trthaber.com/sondakika_articles.rss";

    static final String[][] ENGINES = {
            {"Google", "https://www.google.com/search?q=%s"},
            {"DuckDuckGo", "https://duckduckgo.com/?q=%s"},
            {"Bing", "https://www.bing.com/search?q=%s"},
            {"Yandex", "https://yandex.com.tr/search/?text=%s"},
            {"Brave Search", "https://search.brave.com/search?q=%s"},
            {"Startpage", "https://www.startpage.com/do/search?q=%s"}};

    Store(Context c) { p = c.getSharedPreferences("forge", 0); }

    JSONArray list(String key) {
        try { return new JSONArray(p.getString(key, "[]")); }
        catch (JSONException e) { return new JSONArray(); }
    }

    void save(String key, JSONArray a) { p.edit().putString(key, a.toString()).apply(); }

    static JSONObject item(String title, String url) {
        try { return new JSONObject().put("t", title).put("u", url); }
        catch (JSONException e) { throw new IllegalStateException(e); }
    }

    /** Yerlesik + kullanicinin ekledikleri: {t: ad, u: %s iceren adres}. */
    JSONArray engines() {
        JSONArray a = new JSONArray();
        for (String[] e : ENGINES) a.put(item(e[0], e[1]));
        JSONArray mine = list("engines");
        for (int i = 0; i < mine.length(); i++) a.put(mine.opt(i));
        return a;
    }

    String engineName() {
        JSONArray a = engines();
        String now = p.getString("engine", ENGINES[0][1]);
        for (int i = 0; i < a.length(); i++)
            if (now.equals(a.optJSONObject(i).optString("u"))) return a.optJSONObject(i).optString("t");
        return ENGINES[0][0];
    }

    String searchUrl(String query) {
        String tpl = p.getString("engine", ENGINES[0][1]);
        return tpl.replace("%s", Uri.encode(query));
    }

    void addHistory(String title, String url) {
        JSONArray old = list("history"), a = new JSONArray();
        a.put(item(title, url));
        for (int i = 0; i < old.length() && a.length() < 500; i++) {
            JSONObject o = old.optJSONObject(i);
            if (o != null && !url.equals(o.optString("u"))) a.put(o);
        }
        save("history", a);
    }

    boolean addBookmark(String title, String url) {
        JSONArray a = list("bookmarks");
        for (int i = 0; i < a.length(); i++)
            if (url.equals(a.optJSONObject(i).optString("u"))) return false;
        a.put(item(title, url));
        save("bookmarks", a);
        return true;
    }
}
