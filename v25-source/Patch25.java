package com.xx.blbl.network;

import com.xx.blbl.model.series.UgcEpisodeModel;
import com.xx.blbl.model.series.UgcSectionModel;
import com.xx.blbl.model.series.UgcSeriesModel;
import com.xx.blbl.model.video.VideoModel;
import com.xx.blbl.model.video.VideoPvModel;
import java.util.List;

/**
 * v25: multi-part (分P) videos inside a 合集 (ugc_season).
 * The original player (o5.e) treats the 合集 (field d) and the parts list (field c) as mutually exclusive:
 * whenever d != null the episode dialog, next, previous and the "up next" hint all use the 合集 only,
 * so only the first part of each 合集 video can ever be played.
 * Each hook replaces one read of e.d that decides which branch runs. Returning null sends the original
 * code into its parts (c) branch, which indexes c with e.X, so X is set to the current part's index first.
 */
public final class Patch25 {
    private static int partIndex(o5.e e) {
        List c = e.c;
        VideoModel b = e.b;
        if (c == null || b == null || c.size() < 2) return -1;
        long cid = b.getCid();
        for (int i = 0; i < c.size(); i++) {
            Object o = c.get(i);
            if (o instanceof VideoPvModel && ((VideoPvModel) o).getCid() == cid) return i;
        }
        return -1;
    }

    /** Point X at the current video inside the 合集 (matched by bvid, then aid), so 合集 next/prev is right. */
    private static void seasonIndex(o5.e e) {
        try {
            UgcSeriesModel d = e.d;
            VideoModel b = e.b;
            if (d == null || b == null) return;
            List sections = d.getSections();
            if (sections == null || sections.isEmpty()) return;
            List eps = ((UgcSectionModel) sections.get(0)).getEpisodes();
            if (eps == null) return;
            String bvid = b.getBvid();
            long aid = b.getAid();
            for (int i = 0; i < eps.size(); i++) {
                UgcEpisodeModel ep = (UgcEpisodeModel) eps.get(i);
                if ((bvid != null && bvid.length() > 0 && bvid.equals(ep.getBvid())) || (aid != 0 && aid == ep.getAid())) {
                    e.X = i;
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** Episode dialog: a multi-part video lists its parts instead of the 合集. */
    public static UgcSeriesModel dialog(o5.e e) {
        try {
            List c = e.c;
            if (c != null && c.size() > 1) return null;
        } catch (Throwable ignored) {
        }
        return e.d;
    }

    /** Next / up-next hint: next part first; after the last part, the next 合集 video. */
    public static UgcSeriesModel next(o5.e e) {
        try {
            int i = partIndex(e);
            if (i >= 0 && i + 1 < e.c.size()) {
                e.X = i;
                return null;
            }
            seasonIndex(e);
        } catch (Throwable ignored) {
        }
        return e.d;
    }

    /** Previous: previous part first; on the first part, the previous 合集 video. */
    public static UgcSeriesModel prev(o5.e e) {
        try {
            int i = partIndex(e);
            if (i > 0) {
                e.X = i;
                return null;
            }
            seasonIndex(e);
        } catch (Throwable ignored) {
        }
        return e.d;
    }
}
