package com.xx.blbl.network;

import android.os.Handler;
import android.os.Looper;
import com.xx.blbl.model.user.OwnerModel;
import com.xx.blbl.model.video.VideoModel;
import com.xx.blbl.model.video.VideoStatModel;
import com.xx.blbl.network.response.BaseResponse;
import com.xx.blbl.network.response.ListDataModel;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * v22: zone tabs show the most-viewed videos of the last 7 days instead of the newest uploads.
 *
 * x/web-interface/newlist (the old source) is sorted by upload time, so it is mostly 0-view videos.
 * x/web-interface/ranking/v2?rid=N for N != 0 is frozen at 2025-04-02 (old zone system retired).
 * x/web-interface/newlist_rank is current and sorted by views, but takes one sub-zone per call, so a
 * main zone is served by fetching its sub-zones in parallel and merging them, 20 items per page.
 */
public final class Patch22 {
    private Patch22() {}

    static final int PAGE = 20;
    static final int DAYS = 7;
    static final String UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15";

    /** Old main-zone tid -> sub-zone tids accepted by newlist_rank. */
    static final HashMap<Integer, int[]> SUBS = new HashMap<>();
    static {
        SUBS.put(1, new int[] {24, 25, 47, 210, 86, 253, 27});
        SUBS.put(3, new int[] {28, 31, 30, 59, 193, 29, 130, 243, 244});
        SUBS.put(129, new int[] {20, 154, 156, 198, 199, 200});
        SUBS.put(4, new int[] {17, 171, 172, 65, 173, 121, 136, 19});
        SUBS.put(36, new int[] {201, 124, 228, 207, 208, 209, 229, 122});
        SUBS.put(188, new int[] {95, 230, 231, 232, 233});
        SUBS.put(234, new int[] {235, 249, 164, 236, 237, 238});
        SUBS.put(223, new int[] {245, 246, 247, 248, 240, 227, 176});
        SUBS.put(160, new int[] {138, 250, 251, 239, 161, 162, 21});
        SUBS.put(211, new int[] {76, 212, 213, 214, 215});
        SUBS.put(217, new int[] {218, 219, 220, 221, 222, 75});
        SUBS.put(119, new int[] {22, 26, 126, 216, 127});
        SUBS.put(155, new int[] {157, 252, 158, 159});
        SUBS.put(5, new int[] {71, 241, 242, 137});
        SUBS.put(181, new int[] {182, 183, 85, 184});
        SUBS.put(177, new int[] {37, 178, 179, 180});
        SUBS.put(23, new int[] {147, 145, 146, 83});
        SUBS.put(11, new int[] {185, 187});
    }

    static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** Per-zone paging state. Only touched from POOL tasks, serialised by the lock. */
    static final class Zone {
        final int rid;
        final int[] subs;
        final int[] nextPage;
        final boolean[] done;
        final ArrayList<VideoModel> buffer = new ArrayList<>();
        final HashSet<String> seen = new HashSet<>();
        int servedPage;
        String from, to;

        Zone(int rid, int[] subs) {
            this.rid = rid;
            this.subs = subs;
            this.nextPage = new int[subs.length];
            this.done = new boolean[subs.length];
        }

        void reset() {
            for (int i = 0; i < subs.length; i++) { nextPage[i] = 1; done[i] = false; }
            buffer.clear();
            seen.clear();
            servedPage = 0;
            SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd", Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
            long now = System.currentTimeMillis();
            to = f.format(new Date(now));
            from = f.format(new Date(now - DAYS * 86400000L));
        }

        boolean exhausted() {
            for (boolean d : done) if (!d) return false;
            return true;
        }
    }

    static final HashMap<Integer, Zone> ZONES = new HashMap<>();

    /**
     * Replacement for NetworkManager.getRegionNewList(rid, page, 20, cb) on zone tabs.
     * Falls back to the original call for unknown zones or when the first page cannot be fetched.
     */
    public static void zoneHot(final NetworkManager nm, final int rid, final int page, final NetResultCallback cb) {
        final int[] subs = SUBS.get(rid);
        if (subs == null) { nm.getRegionNewList(rid, page, PAGE, cb); return; }
        POOL.execute(new Runnable() {
            @Override public void run() {
                ArrayList<VideoModel> out;
                boolean failed;
                synchronized (ZONES) {
                    Zone z = ZONES.get(rid);
                    if (z == null) { z = new Zone(rid, subs); ZONES.put(rid, z); }
                    if (page <= 1 || page != z.servedPage + 1) z.reset();
                    failed = !fill(z, nm);
                    int n = Math.min(PAGE, z.buffer.size());
                    out = new ArrayList<>(z.buffer.subList(0, n));
                    z.buffer.subList(0, n).clear();
                    z.servedPage = page;
                }
                if (failed && out.isEmpty() && page <= 1) {
                    MAIN.post(new Runnable() { @Override public void run() { nm.getRegionNewList(rid, page, PAGE, cb); } });
                    return;
                }
                final BaseResponse resp = new BaseResponse();
                resp.setCode(0);
                resp.setMessage("0");
                ListDataModel data = new ListDataModel();
                data.setList(out);
                data.setNo_more(out.size() < PAGE);
                resp.setData(data);
                MAIN.post(new Runnable() { @Override public void run() { cb.onResponse(resp); } });
            }
        });
    }

    /** Fetches sub-zone pages until the buffer holds a full page or every sub-zone is exhausted. */
    static boolean fill(final Zone z, final NetworkManager nm) {
        boolean anyOk = false;
        int rounds = 0;
        while (z.buffer.size() < PAGE && !z.exhausted() && rounds++ < 4) {
            final int n = z.subs.length;
            @SuppressWarnings("unchecked")
            final ArrayList<VideoModel>[] got = new ArrayList[n];
            final CountDownLatch latch = new CountDownLatch(n);
            ExecutorService io = Executors.newFixedThreadPool(Math.min(n, 4));
            for (int i = 0; i < n; i++) {
                final int k = i;
                if (z.done[k]) { latch.countDown(); continue; }
                io.execute(new Runnable() {
                    @Override public void run() {
                        try { got[k] = fetch(z.subs[k], z.nextPage[k], z.from, z.to, ua(nm)); }
                        catch (Throwable t) { got[k] = null; }
                        finally { latch.countDown(); }
                    }
                });
            }
            try { latch.await(); } catch (InterruptedException ignored) {}
            io.shutdown();

            ArrayList<VideoModel> round = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                if (z.done[i]) continue;
                if (got[i] == null) { z.done[i] = true; continue; } // network/API error: drop this sub-zone
                anyOk = true;
                z.nextPage[i]++;
                if (got[i].size() < PAGE) z.done[i] = true;
                for (VideoModel v : got[i]) {
                    String b = v.getBvid();
                    if (b != null && z.seen.add(b)) round.add(v);
                }
            }
            Collections.sort(round, BY_VIEWS);
            z.buffer.addAll(round);
        }
        return anyOk || !z.buffer.isEmpty();
    }

    static long views(VideoModel v) {
        VideoStatModel s = v.getStat();
        return s == null ? 0 : s.getView();
    }

    static final Comparator<VideoModel> BY_VIEWS = new Comparator<VideoModel>() {
        @Override public int compare(VideoModel a, VideoModel b) {
            long l = views(a), r = views(b);
            return l < r ? 1 : (l > r ? -1 : 0);
        }
    };

    static String ua(NetworkManager nm) {
        try {
            String u = nm.getCurrentUA();
            if (u != null && !u.trim().isEmpty()) return u;
        } catch (Throwable ignored) {}
        return UA;
    }

    static ArrayList<VideoModel> fetch(int cate, int page, String from, String to, String ua) throws Exception {
        String u = "https://api.bilibili.com/x/web-interface/newlist_rank?main_ver=v3&search_type=video"
            + "&view_type=hot_rank&copy_right=-1&new_web_tag=1&order=click"
            + "&cate_id=" + cate + "&page=" + page + "&pagesize=" + PAGE
            + "&time_from=" + from + "&time_to=" + to;
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(10000);
        c.setRequestProperty("User-Agent", ua);
        c.setRequestProperty("Referer", "https://www.bilibili.com/");
        try {
            if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            for (int r; (r = in.read(buf)) > 0; ) bo.write(buf, 0, r);
            in.close();
            JSONObject root = new JSONObject(bo.toString("UTF-8"));
            if (root.optInt("code") != 0) throw new Exception("code " + root.optInt("code"));
            ArrayList<VideoModel> list = new ArrayList<>();
            JSONObject data = root.optJSONObject("data");
            JSONArray arr = data == null ? null : data.optJSONArray("result");
            if (arr == null) return list;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                VideoModel v = toVideo(o);
                if (v != null) list.add(v);
            }
            return list;
        } finally {
            c.disconnect();
        }
    }

    static VideoModel toVideo(JSONObject o) {
        String bvid = o.optString("bvid");
        if (bvid == null || bvid.isEmpty()) return null;
        long aid = o.optLong("id");
        long views = parseLong(o.optString("play"));
        VideoModel v = new VideoModel();
        v.setAid(aid);
        v.setId(aid);
        v.setBvid(bvid);
        v.setTitle(stripTags(o.optString("title")));
        v.setDesc(o.optString("description"));
        String pic = o.optString("pic");
        if (pic != null && pic.startsWith("//")) pic = "https:" + pic;
        v.setPic(pic);
        v.setDuration(parseDuration(o.optString("duration")));
        long sd = o.optLong("senddate");
        v.setPubdate(sd > 0 ? sd : 0);
        OwnerModel ow = new OwnerModel();
        ow.setMid(o.optString("mid"));
        ow.setName(o.optString("author"));
        v.setOwner(ow);
        VideoStatModel st = new VideoStatModel();
        st.setAid(aid);
        st.setView(views);
        st.setDanmaku(o.optLong("video_review"));
        st.setFavorite(o.optLong("favorites"));
        v.setStat(st);
        return v;
    }

    static long parseLong(String s) {
        try { return s == null ? 0 : Long.parseLong(s.trim()); } catch (Exception e) { return 0; }
    }

    /** "197" or "3:17" or "1:02:03" -> seconds. */
    static long parseDuration(String s) {
        if (s == null || s.isEmpty()) return 0;
        long t = 0;
        for (String p : s.split(":")) t = t * 60 + parseLong(p);
        return t;
    }

    static String stripTags(String s) {
        if (s == null) return "";
        return s.replaceAll("<[^>]+>", "").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'");
    }
}
