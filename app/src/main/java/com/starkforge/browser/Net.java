package com.starkforge.browser;

import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Kisa ag istekleri (arka planda). */
final class Net {
    interface Work<T> { T run() throws Exception; }
    interface Done<T> { void done(T value, Exception error); }

    static <T> void run(Work<T> work, Done<T> done) {
        new Thread(() -> {
            T v = null;
            Exception err = null;
            try { v = work.run(); } catch (Exception e) { err = e; }
            T value = v;
            Exception error = err;
            new Handler(Looper.getMainLooper()).post(() -> done.done(value, error));
        }).start();
    }

    static String http(String url, String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        c.setRequestProperty("User-Agent", "ForgeBrowser");
        c.setRequestProperty("Cookie", "CONSENT=YES+1; SOCS=CAI");
        try {
            if (body != null) {
                c.setDoOutput(true);
                c.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
            }
            if (c.getResponseCode() >= 300) throw new java.io.IOException("Bağlanılamadı (" + c.getResponseCode() + ")");
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] b = new byte[16384];
                for (int n; (n = in.read(b)) > 0 && out.size() < 3_000_000; ) out.write(b, 0, n);
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally { c.disconnect(); }
    }
}
