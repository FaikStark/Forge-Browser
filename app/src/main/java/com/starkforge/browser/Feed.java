package com.starkforge.browser;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Xml;
import android.widget.ImageView;

import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Yeni sekme sayfasindaki haber akisi (RSS / Atom). */
final class Feed {
    static final class News {
        String title = "", link = "", image;
    }

    interface Done { void news(List<News> list); }

    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> IMAGES = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static final Pattern IMG = Pattern.compile("<img[^>]+src=[\"'](https://[^\"']+)");

    private static List<News> cache;
    private static String cacheUrl = "";
    private static long cacheTime;

    static void load(String url, Done done) {
        if (cache != null && url.equals(cacheUrl) && System.currentTimeMillis() - cacheTime < 600_000) {
            done.news(cache);
            return;
        }
        POOL.execute(() -> {
            List<News> list = new ArrayList<>();
            try { list = parse(bytes(url)); }
            catch (Exception ignored) { /* bos liste: ekranda uyari gosterilir */ }
            List<News> result = list;
            MAIN.post(() -> {
                if (!result.isEmpty()) { cache = result; cacheUrl = url; cacheTime = System.currentTimeMillis(); }
                done.news(result);
            });
        });
    }

    static void image(String url, ImageView view) {
        view.setTag(url);
        Bitmap hit = IMAGES.get(url);
        if (hit != null) { view.setImageBitmap(hit); return; }
        POOL.execute(() -> {
            try {
                byte[] data = bytes(url);
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, o);
                o.inSampleSize = Math.max(1, o.outWidth / 800);
                o.inJustDecodeBounds = false;
                Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
                if (b == null) return;
                IMAGES.put(url, b);
                MAIN.post(() -> { if (url.equals(view.getTag())) view.setImageBitmap(b); });
            } catch (Exception ignored) { /* resimsiz kalir */ }
        });
    }

    private static byte[] bytes(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
                if (out.size() > 4_000_000) break;
            }
            return out.toByteArray();
        } finally {
            c.disconnect();
        }
    }

    private static List<News> parse(byte[] data) throws Exception {
        XmlPullParser x = Xml.newPullParser();
        x.setInput(new java.io.ByteArrayInputStream(data), null);
        List<News> list = new ArrayList<>();
        News n = null;
        for (int e = x.next(); e != XmlPullParser.END_DOCUMENT && list.size() < 20; e = x.next()) {
            String tag = e == XmlPullParser.START_TAG || e == XmlPullParser.END_TAG ? x.getName() : "";
            if (e == XmlPullParser.END_TAG && (tag.equals("item") || tag.equals("entry"))) {
                if (n != null && !n.title.isEmpty() && n.link.startsWith("http")) list.add(n);
                n = null;
            }
            if (e != XmlPullParser.START_TAG) continue;
            if (tag.equals("item") || tag.equals("entry")) { n = new News(); continue; }
            if (n == null) continue;
            if (tag.equals("enclosure") || tag.equals("media:content") || tag.equals("media:thumbnail")) {
                String u = x.getAttributeValue(null, "url");
                if (u != null && u.startsWith("https://")) n.image = u;
            } else if (tag.equals("link") && x.getAttributeValue(null, "href") != null) {
                n.link = x.getAttributeValue(null, "href");
            } else if (tag.equals("title") || tag.equals("link") || tag.equals("description")
                    || tag.equals("content") || tag.equals("content:encoded") || tag.equals("imageUrl")) {
                if (x.next() != XmlPullParser.TEXT) continue;
                String text = x.getText().trim();
                if (tag.equals("title")) n.title = text;
                else if (tag.equals("link")) n.link = text;
                else if (tag.equals("imageUrl")) n.image = text;
                else if (n.image == null) {
                    Matcher m = IMG.matcher(text);
                    if (m.find()) n.image = m.group(1);
                }
            }
        }
        return list;
    }
}
