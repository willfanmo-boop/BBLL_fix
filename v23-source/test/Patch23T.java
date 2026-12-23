package com.xx.blbl.network;

import java.util.ArrayList;
import java.util.List;

/** TEST BUILD ONLY - never shipped. Breaks every media URL until LIMIT player errors happened. */
public final class Patch23T {
    public static int LIMIT = 6;
    static int errors;

    public static void recover(com.xx.blbl.ui.fragment.u f, androidx.media3.exoplayer.F p) {
        if (p != null && p.A0 != null && p.A0.f != null) errors++;
        android.util.Log.i("P23T", "error#" + errors + " before cnt=" + CookiePatch.cnt + " K=" + (f.G0.K != null ? f.G0.K.getCode() : -1) + " H=" + f.G0.H);
        Patch23.recover(f, p);
        android.util.Log.i("P23T", "  after retrying=" + CookiePatch.retrying + " cnt=" + CookiePatch.cnt + " K=" + (f.G0.K != null ? f.G0.K.getCode() : -1));
    }

    public static ArrayList<String> playable(String base, List<String> backup) {
        ArrayList<String> out = Patch21.playable(base, backup);
        android.util.Log.i("P23T", "playable errors=" + errors + " n=" + (out == null ? -1 : out.size()) + " " + base);
        if (errors >= LIMIT) return out;
        ArrayList<String> bad = new ArrayList<String>();
        for (int i = 0; i < out.size(); i++) bad.add("https://upos-test-" + i + ".invalid/x.m4s");
        return bad;
    }
}
