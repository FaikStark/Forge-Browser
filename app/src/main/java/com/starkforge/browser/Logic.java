package com.starkforge.browser;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** Android'e bagli olmayan mantik; bilgisayar surumundeki lib.js ile ayni kurallar. */
final class Logic {
    static boolean matches(String pattern, String url) {
        URI u;
        try { u = new URI(url.replace(" ", "%20").replace("|", "%7C")); } catch (Exception e) { return false; }
        String sch = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
        if (!(sch.equals("http") || sch.equals("https")) || u.getHost() == null) return false;
        String p = pattern.trim().toLowerCase(Locale.ROOT);
        if (p.isEmpty()) return false;
        if (p.equals("*") || p.equals("<all_urls>")) return true;
        int at = p.indexOf("://");
        if (at >= 0) {
            String want = p.substring(0, at);
            if (!want.equals("*") && !want.equals(sch)) return false;
            p = p.substring(at + 3);
        }
        int slash = p.indexOf('/');
        String hp = slash < 0 ? p : p.substring(0, slash), pp = slash < 0 ? "*" : p.substring(slash);
        String host = u.getHost().toLowerCase(Locale.ROOT);
        boolean ok = hp.equals("*") || (hp.startsWith("*.") ? host.equals(hp.substring(2)) || host.endsWith(hp.substring(1))
                : host.replaceFirst("^www\\.", "").equals(hp.replaceFirst("^www\\.", "")));
        if (!ok) return false;
        StringBuilder re = new StringBuilder();
        for (String part : pp.split("\\*", -1)) re.append(Pattern.quote(part)).append(".*");
        re.setLength(re.length() - 2);
        String path = (u.getRawPath() == null || u.getRawPath().isEmpty() ? "/" : u.getRawPath())
                + (u.getRawQuery() == null ? "" : "?" + u.getRawQuery());
        return Pattern.compile(re.toString(), Pattern.CASE_INSENSITIVE).matcher(path).matches();
    }

    private static final List<String> BRANDS = Arrays.asList(("google youtube paypal instagram facebook whatsapp github microsoft apple netflix "
            + "steamcommunity discord twitter trendyol hepsiburada sahibinden ziraatbank garantibbva isbank akbank roblox").split(" "));

    private static boolean oneEdit(String a, String b) {
        if (a.equals(b) || Math.abs(a.length() - b.length()) > 1) return false;
        int i = 0;
        while (i < a.length() && i < b.length() && a.charAt(i) == b.charAt(i)) i++;
        if (a.length() == b.length()) {
            return a.substring(i + 1).equals(b.substring(i + 1)) || (i + 1 < a.length() && a.charAt(i) == b.charAt(i + 1)
                    && a.charAt(i + 1) == b.charAt(i) && a.substring(i + 2).equals(b.substring(i + 2)));
        }
        return a.length() > b.length() ? a.substring(i + 1).equals(b.substring(i)) : a.substring(i).equals(b.substring(i + 1));
    }

    /** Sahte site sezgisi; bos metin: supheli degil. */
    static String suspicious(String url) {
        URI u;
        try { u = new URI(url.replace(" ", "%20").replace("|", "%7C")); } catch (Exception e) { return ""; }
        String sch = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
        if (!(sch.equals("http") || sch.equals("https"))) return "";
        String auth = u.getRawAuthority() == null ? "" : u.getRawAuthority();
        if (auth.contains("@")) return "Adresin içinde kullanıcı adı var; gerçek site \"@\" işaretinden sonraki yer.";
        String host = auth.toLowerCase(Locale.ROOT).replaceFirst(":\\d+$", "").replaceFirst("\\.$", "");
        for (String l : host.split("\\.")) if (l.startsWith("xn--")) return "Adres, başka harflere benzeyen özel karakterler içeriyor.";
        if (host.chars().anyMatch(c -> c > 127)) return "Adres, başka harflere benzeyen özel karakterler içeriyor.";
        if (host.matches("[\\d.]+") || !host.contains(".")) return "";
        String[] parts = host.split("\\.");
        boolean two = parts.length > 2 && Arrays.asList("com", "net", "org", "gov", "edu", "co").contains(parts[parts.length - 2]);
        String name = parts[parts.length - (two ? 3 : 2)];
        if (BRANDS.contains(name)) return "";
        String plain = name.replace('0', 'o').replace('1', 'l').replace("rn", "m").replace("vv", "w");
        for (String b : BRANDS) {
            if (plain.equals(b) || (b.length() >= 6 && oneEdit(name, b))) return "\"" + name + "\" adı \"" + b + "\" adına çok benziyor.";
            if (name.contains("-") && Arrays.asList(name.split("-")).contains(b)
                    && name.matches(".*(login|giris|secure|guvenli|verify|dogrula|hediye|free|bonus).*"))
                return "Adres \"" + b + "\" markasını giriş/hediye sözcükleriyle birlikte kullanıyor.";
        }
        return "";
    }

    static boolean newer(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < 3; i++) {
            int m = i < x.length ? Integer.parseInt(x[i]) : 0, n = i < y.length ? Integer.parseInt(y[i]) : 0;
            if (m != n) return m > n;
        }
        return false;
    }

    // ---------- Cihazlar arasi baglanti gonderme (ntfy.sh uzerinden sifreli) ----------
    static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";

    static String newCode() {
        SecureRandom r = new SecureRandom();
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 12; i++) s.append(ALPHABET.charAt(r.nextInt(32)));
        return s.toString();
    }

    static String cleanCode(String s) {
        String c = s.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        return c.matches("[" + ALPHABET + "]{12}") ? c : "";
    }

    private static byte[] pbkdf2(String code, String salt, int bytes) throws Exception {
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(new PBEKeySpec(code.toCharArray(), salt.getBytes(StandardCharsets.UTF_8), 100000, bytes * 8)).getEncoded();
    }

    static String topic(String code) throws Exception {
        StringBuilder s = new StringBuilder("fb-");
        for (byte b : pbkdf2(code, "forge-topic", 16)) s.append(String.format("%02x", b & 0xff));
        return s.toString();
    }

    static String seal(String code, String text) throws Exception {
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(pbkdf2(code, "forge-key", 32), "AES"), new GCMParameterSpec(128, iv));
        byte[] data = c.doFinal(text.getBytes(StandardCharsets.UTF_8));
        byte[] all = Arrays.copyOf(iv, 12 + data.length);
        System.arraycopy(data, 0, all, 12, data.length);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(all);
    }

    static String unseal(String code, String sealed) throws Exception {
        byte[] all = Base64.getUrlDecoder().decode(sealed);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(pbkdf2(code, "forge-key", 32), "AES"), new GCMParameterSpec(128, all, 0, 12));
        return new String(c.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
    }
}
