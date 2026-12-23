package com.xx.blbl.network;

import com.xx.blbl.model.video.VideoModel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/** v21 patch helpers: player request headers, CDN URL ordering, list de-dup. */
public final class Patch21 {
    private Patch21() {}

    static final String DEFAULT_UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_12_6) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/12.0.3 Safari/605.1.15 BBLL/1.5.3";

    /**
     * Mirrors that accept any upos-signed /upgcxcode/ URL (verified from a Canadian IP, 2026-12).
     * cosov is the fast overseas node; the rest are mainland nodes without a per-URL request limit.
     */
    static final String[] MIRRORS = {
        "upos-sz-mirrorcosov.bilivideo.com",
        "upos-sz-mirror08c.bilivideo.com",
        "upos-sz-estgcos.bilivideo.com",
        "upos-sz-mirrorcos.bilivideo.com",
        "upos-sz-mirrorhw.bilivideo.com",
    };

    /** Headers for the video/audio CDN requests: same UA as the API client that fetched playurl. */
    public static HashMap<String, String> playerHeaders(String bvid) {
        HashMap<String, String> h = new HashMap<>();
        String ua = null;
        try {
            NetworkManager nm = CookiePatch.nm;
            if (nm != null) ua = nm.getCurrentUA();
        } catch (Throwable ignored) {}
        if (ua == null || ua.trim().isEmpty()) ua = DEFAULT_UA;
        h.put("User-Agent", ua);
        String ref = "https://www.bilibili.com/";
        if (bvid != null && !bvid.isEmpty()) {
            ref = "https://www.bilibili.com/video/" + (bvid.startsWith("BV") ? bvid : "BV" + bvid) + "/";
        }
        h.put("Referer", ref);
        h.put("Origin", "https://www.bilibili.com");
        // mirrorcosov answers 567 to requests without Range; ExoPlayer overrides this for seeks.
        h.put("Range", "bytes=0-");
        return h;
    }

    static String host(String u) {
        if (u == null) return "";
        int s = u.indexOf("://");
        if (s < 0) return "";
        s += 3;
        int e = s;
        while (e < u.length() && "/?#".indexOf(u.charAt(e)) < 0) e++;
        return u.substring(s, e).toLowerCase();
    }

    static String path(String u) {
        int s = u.indexOf("://");
        if (s < 0) return "";
        int p = u.indexOf('/', s + 3);
        return p < 0 ? "" : u.substring(p);
    }

    /**
     * 0 = upos on bilivideo.com, 1 = other CDN, 2 = akamai (403s open-ended ranges, which ExoPlayer
     * always sends), 3 = known-bad overseas, 4 = PCDN / P2P.
     */
    static int score(String u) {
        String h = host(u);
        if (h.isEmpty()) return 9;
        boolean hasPort = h.indexOf(':') >= 0;
        boolean ipHost = h.matches("[0-9.:]+");
        if (h.contains("mcdn.bilivideo.") || h.contains("szbdyd.com") || hasPort || ipHost
                || u.contains("/v1/resource/")) return 4;
        if (h.contains("aliov") || h.contains("hwov")) return 3;
        if (h.startsWith("upos-") && h.endsWith(".bilivideo.com")) return 0;
        if (h.endsWith(".akamaized.net")) return 2;
        return 1;
    }

    /** Ordered, de-duplicated list of candidate URLs; retries walk this list via CookiePatch.rotate. */
    public static ArrayList<String> playable(String base, List<String> backup) {
        ArrayList<String> all = new ArrayList<>();
        if (base != null && !base.isEmpty()) all.add(base);
        if (backup != null) for (String b : backup) if (b != null && !b.isEmpty() && !all.contains(b)) all.add(b);

        ArrayList<String> out = new ArrayList<>();
        HashSet<String> hosts = new HashSet<>();
        for (String u : all) if (score(u) == 0) { out.add(u); hosts.add(host(u)); }

        // Synthesize alternates on mirrors that accept the same signature.
        String tpl = null;
        for (int pass = 0; pass < 2 && tpl == null; pass++) {
            for (String u : all) {
                int sc = score(u);
                if (pass == 0 ? sc != 0 : sc > 3) continue;
                if (host(u).startsWith("upos-") && path(u).startsWith("/upgcxcode/")) { tpl = u; break; }
            }
        }
        if (tpl != null) {
            String th = host(tpl);
            int hs = tpl.indexOf(th, tpl.indexOf("://")); // host is lowercase; URLs from API are lowercase too
            if (hs > 0) {
                for (String m : MIRRORS) {
                    if (hosts.contains(m)) continue;
                    out.add(tpl.substring(0, hs) + m + tpl.substring(hs + th.length()));
                    hosts.add(m);
                }
            }
        }
        for (int s = 1; s <= 9; s++)
            for (String u : all) if (score(u) == s && !out.contains(u)) out.add(u);
        return out;
    }

    /** Returns items from incoming whose bvid is not already shown. */
    public static ArrayList<Object> dedupe(List<?> existing, List<?> incoming) {
        HashSet<String> seen = new HashSet<>();
        if (existing != null) for (Object o : existing) {
            if (o instanceof VideoModel) { String b = ((VideoModel) o).getBvid(); if (b != null) seen.add(b); }
        }
        ArrayList<Object> out = new ArrayList<>();
        if (incoming == null) return out;
        for (Object o : incoming) {
            if (o instanceof VideoModel) {
                String b = ((VideoModel) o).getBvid();
                if (b != null && !seen.add(b)) continue;
            }
            out.add(o);
        }
        return out;
    }
}
