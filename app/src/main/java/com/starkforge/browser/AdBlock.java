package com.starkforge.browser;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Alan adi tabanli reklam ve izleyici engelleyici. */
final class AdBlock {
    private static final Set<String> HOSTS = new HashSet<>(Arrays.asList(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com", "google-analytics.com",
            "googletagmanager.com", "googletagservices.com", "adservice.google.com", "adnxs.com", "adsrvr.org",
            "amazon-adsystem.com", "criteo.com", "criteo.net", "taboola.com", "outbrain.com", "pubmatic.com",
            "rubiconproject.com", "openx.net", "casalemedia.com", "smartadserver.com", "adform.net",
            "scorecardresearch.com", "quantserve.com", "hotjar.com", "mixpanel.com", "segment.io",
            "moatads.com", "serving-sys.com", "popads.net", "popcash.net", "propellerads.com",
            "adsterra.com", "mgid.com", "revcontent.com", "zedo.com", "yieldmo.com", "bidswitch.net",
            "sharethrough.com", "3lift.com", "indexww.com", "teads.tv", "appsflyer.com", "adjust.com",
            "admatic.com.tr", "connect.facebook.net", "an.yandex.ru", "mc.yandex.ru"));

    static boolean blocked(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.ROOT);
        while (h.contains(".")) {
            if (HOSTS.contains(h)) return true;
            h = h.substring(h.indexOf('.') + 1);
        }
        return false;
    }
}
