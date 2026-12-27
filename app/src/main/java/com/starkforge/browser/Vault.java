package com.starkforge.browser;

import android.content.Context;
import android.net.Uri;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.List;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Sifre kasasi: AES-256-GCM, anahtar Android Keystore icinde. */
final class Vault {
    private static final String ALIAS = "forge_vault";

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) return (SecretKey) ks.getKey(ALIAS, null);
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build());
        return g.generateKey();
    }

    /** Okunamazsa istisna firlatir; boylece mevcut kasanin uzerine bos liste yazilmaz. */
    static JSONArray load(Context c) throws Exception {
        String s = c.getSharedPreferences("vault", 0).getString("data", null);
        if (s == null) return new JSONArray();
        String[] p = s.split(":");
        Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
        ci.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(p[0], Base64.NO_WRAP)));
        return new JSONArray(new String(ci.doFinal(Base64.decode(p[1], Base64.NO_WRAP)), StandardCharsets.UTF_8));
    }

    static void save(Context c, JSONArray a) throws Exception {
        Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
        ci.init(Cipher.ENCRYPT_MODE, key());
        byte[] out = ci.doFinal(a.toString().getBytes(StandardCharsets.UTF_8));
        c.getSharedPreferences("vault", 0).edit().putString("data",
                Base64.encodeToString(ci.getIV(), Base64.NO_WRAP) + ":" + Base64.encodeToString(out, Base64.NO_WRAP)).apply();
    }

    static String host(String url) {
        if (url == null) return "";
        if (!url.contains("://")) url = "https://" + url;
        String h = Uri.parse(url).getHost();
        if (h == null) return "";
        h = h.toLowerCase(Locale.ROOT);
        return h.startsWith("www.") ? h.substring(4) : h;
    }

    static void put(JSONArray a, String url, String user, String pass) throws Exception {
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            if (host(o.getString("url")).equals(host(url)) && o.getString("user").equals(user)) {
                o.put("pass", pass);
                return;
            }
        }
        a.put(new JSONObject().put("url", url).put("user", user).put("pass", pass));
    }

    static int importCsv(Context c, String text) throws Exception {
        List<List<String>> rows = Csv.parse(text);
        if (rows.isEmpty()) return 0;
        int u = -1, n = -1, p = -1;
        List<String> head = rows.get(0);
        for (int i = 0; i < head.size(); i++) {
            String h = head.get(i).trim().toLowerCase(Locale.ROOT);
            if (h.equals("url") || h.equals("login_uri")) u = i;
            if (h.equals("username") || h.equals("login_username")) n = i;
            if (h.equals("password") || h.equals("login_password")) p = i;
        }
        if (u < 0 || n < 0 || p < 0) return -1;
        JSONArray a = load(c);
        int count = 0;
        for (int i = 1; i < rows.size(); i++) {
            List<String> r = rows.get(i);
            if (r.size() <= Math.max(u, Math.max(n, p)) || r.get(p).isEmpty()) continue;
            put(a, r.get(u), r.get(n), r.get(p));
            count++;
        }
        save(c, a);
        return count;
    }
}
