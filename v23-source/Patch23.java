package com.xx.blbl.network;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.F;

import com.xx.blbl.model.video.quality.VideoQuality;
import com.xx.blbl.ui.fragment.u;
import com.xx.blbl.ui.view.TabBarView;
import com.xx.blbl.ui.view.exoplayer.MyPlayerControlView;
import com.xx.blbl.ui.view.exoplayer.MyPlayerView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;

/**
 * v23 (versionCode 128) helpers. Smali only jumps here; see v23-source/README.txt.
 *
 *  1. clock(...)    player clock (top right) only while the control bar is on screen.
 *                   Replaces TextClock.setVisibility(VISIBLE) in r.onVisibilityChanged and
 *                   in o.onEvents (the "not playing" branch, which also fired on buffering /
 *                   ended and left the clock on top of the first danmaku row).
 *  2. recover/msg/toast   after CookiePatch's 4 retries fail, step down one quality and
 *                   retry again; only at the lowest quality show the final failure toast.
 *                   Retry progress goes to a small badge inside the player, not a Toast.
 *                   With showDebug on, messages stay the raw CookiePatch.userMsg() Toasts.
 *  3. sidebar(...)  left tab bar shows text labels (contentDescription) while it has focus.
 */
public final class Patch23 {
    private Patch23() {}

    // ------------------------------------------------------------------ 1. clock

    private static WeakReference<View> clockRef = new WeakReference<View>(null);
    private static WeakReference<u> clockFrag = new WeakReference<u>(null);
    private static boolean watching;

    private static final Runnable CLOCK_WATCH = new Runnable() {
        public void run() {
            watching = false;
            View c = clockRef.get();
            if (c == null || c.getVisibility() != View.VISIBLE || !c.isAttachedToWindow()) return;
            if (!controllerShown(clockFrag.get())) {
                c.setVisibility(View.GONE);
                return;
            }
            watching = c.postDelayed(this, 1000);
        }
    };

    static boolean controllerShown(u f) {
        if (f == null || f.r0 == null) return false;
        MyPlayerControlView ctl = MyPlayerView.access$getController$p(f.r0);
        if (ctl == null) return true; // no controller at all: keep old behaviour
        return ctl.getVisibility() == View.VISIBLE;
    }

    /** Replacement for {@code clock.setVisibility(vis)}. */
    public static void clock(View clock, int vis, u f) {
        if (clock == null) return;
        if (vis == View.VISIBLE && !controllerShown(f)) vis = View.GONE;
        clock.setVisibility(vis);
        if (vis == View.VISIBLE) {
            clockRef = new WeakReference<View>(clock);
            clockFrag = new WeakReference<u>(f);
            if (!watching) watching = clock.postDelayed(CLOCK_WATCH, 1000);
        }
    }

    // ------------------------------------------------------------------ 2. retry / downgrade

    private static WeakReference<u> frag = new WeakReference<u>(null);
    private static String downName;        // quality we stepped down to (for the badge text)
    private static boolean justDowngraded; // next msg() announces the step down
    private static boolean badgeMode;      // msg() decided the next toast() goes to the badge

    /** Replaces CookiePatch.recover(u, F) in o.onEvents (onPlayerError). */
    public static void recover(u f, F p) {
        frag = new WeakReference<u>(f);
        CookiePatch.recover(f, p);
        if (p == null || p.A0 == null || p.A0.f == null) return;
        if (CookiePatch.retrying) return; // CookiePatch is still inside its 4 retries

        VideoQuality next = lower(f);
        if (next == null) return; // already lowest: final failure message
        o5.e e = f.G0;
        int idx = e.H.indexOf(next);
        if (idx < 0) return;
        long pos = p.H();
        if (pos > 0) e.d0 = pos;
        e.z = idx;
        e.K = next;
        e.k0 = next;
        CookiePatch.cnt = 0;
        CookiePatch.rot = 0;
        CookiePatch.last = System.currentTimeMillis();
        CookiePatch.retrying = true;
        downName = next.getShowName();
        justDowngraded = true;
        e.g(); // fetch a new playurl at the lower quality
    }

    /** Highest available quality strictly below the current one, or null. */
    static VideoQuality lower(u f) {
        if (f == null || f.G0 == null) return null;
        o5.e e = f.G0;
        ArrayList list = e.H;
        if (list == null || e.K == null) return null;
        int cur = e.K.getCode();
        VideoQuality best = null;
        for (int i = 0; i < list.size(); i++) {
            Object o = list.get(i);
            if (!(o instanceof VideoQuality)) continue;
            VideoQuality q = (VideoQuality) o;
            if (q.getCode() < cur && (best == null || q.getCode() > best.getCode())) best = q;
        }
        return best;
    }

    static boolean debug(Context c) {
        try {
            return c.getSharedPreferences("BLBL", 0).getBoolean("showDebug", false);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Replaces CookiePatch.userMsg(Context, Throwable) in o.onEvents. */
    public static String msg(Context c, Throwable t) {
        badgeMode = false;
        if (debug(c)) return CookiePatch.userMsg(c, t); // raw exception info, unchanged
        if (CookiePatch.retrying) {
            badgeMode = true;
            if (justDowngraded) {
                justDowngraded = false;
                return "播放失败，已自动降为 " + downName + "，正在重新加载";
            }
            String s = "播放中断，正在重试 (" + CookiePatch.cnt + "/4)";
            return downName != null ? downName + " · " + s : s;
        }
        StringBuilder sb = new StringBuilder();
        u f = frag.get();
        o5.e e = f != null ? f.G0 : null;
        if (e != null && e.H != null && e.H.size() > 1 && e.K != null) {
            sb.append("播放失败：已降到最低画质（").append(e.K.getShowName())
              .append("）仍无法播放。请按返回后重新进入");
        } else {
            sb.append("播放失败，自动重试没有成功。请按返回后重新进入");
        }
        Throwable x = t;
        for (int i = 0; x != null && i < 8; i++, x = x.getCause()) {
            if (x instanceof HttpDataSource.InvalidResponseCodeException) {
                sb.append(" (错误码 ")
                  .append(((HttpDataSource.InvalidResponseCodeException) x).responseCode).append(")");
                break;
            }
        }
        return sb.toString();
    }

    /** Replaces m3.b.r(len, ctx, text) (the Toast) in o.onEvents. */
    public static void toast(int len, Context c, String s) {
        if (badgeMode) {
            badgeMode = false;
            if (showBadge(s)) return;
        } else {
            hideBadge();
        }
        m3.b.r(len, c, s);
    }

    private static TextView badge;
    private static long badgeAt;
    private static boolean badgeWatching;

    private static final Runnable HIDE = new Runnable() {
        public void run() { hideBadge(); }
    };

    private static final Runnable BADGE_WATCH = new Runnable() {
        public void run() {
            badgeWatching = false;
            TextView b = badge;
            if (b == null || b.getVisibility() != View.VISIBLE || !b.isAttachedToWindow()) return;
            u f = frag.get();
            F p = f != null ? f.s0 : null;
            if (p != null && p.A0 != null && p.A0.e == 3 && p.A0.f == null) { // READY again
                if (downName != null) {
                    b.setText("已自动降为 " + downName);
                    downName = null;
                    b.postDelayed(HIDE, 4000);
                } else {
                    hideBadge();
                }
                return;
            }
            if (System.currentTimeMillis() - badgeAt > 90000) { hideBadge(); return; }
            badgeWatching = b.postDelayed(this, 1000);
        }
    };

    static boolean showBadge(String s) {
        u f = frag.get();
        if (f == null || f.r0 == null) return false;
        ViewParent vp = f.r0.getParent();
        if (!(vp instanceof FrameLayout)) return false;
        FrameLayout root = (FrameLayout) vp;
        if (badge == null || badge.getParent() != root) {
            Context c = root.getContext();
            TextView b = new TextView(c);
            b.setTextSize(TypedValue.COMPLEX_UNIT_PX, 28f);
            b.setTextColor(0xFFFFFFFF);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setSingleLine(true);
            b.setIncludeFontPadding(false);
            b.setPadding(22, 12, 22, 12);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xB3000000);
            bg.setCornerRadius(12f);
            b.setBackground(bg);
            b.setFocusable(false);
            b.setClickable(false);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.START);
            lp.leftMargin = 30;
            lp.topMargin = 30;
            root.addView(b, lp);
            badge = b;
        }
        badge.removeCallbacks(HIDE);
        badge.setText(s);
        badge.setVisibility(View.VISIBLE);
        badgeAt = System.currentTimeMillis();
        if (!badgeWatching) badgeWatching = badge.postDelayed(BADGE_WATCH, 1000);
        return true;
    }

    static void hideBadge() {
        TextView b = badge;
        if (b != null) {
            b.removeCallbacks(HIDE);
            b.setVisibility(View.GONE);
        }
    }

    // ------------------------------------------------------------------ 3. sidebar labels

    /** Called at the end of TabBarView's constructor. */
    public static void sidebar(ViewGroup bar) {
        if (bar == null) return;
        bar.addOnAttachStateChangeListener(new Side(bar));
    }

    static final class Side implements View.OnAttachStateChangeListener,
            ViewTreeObserver.OnGlobalFocusChangeListener {
        final ViewGroup bar;
        FrameLayout panel;
        boolean shown;

        Side(ViewGroup bar) { this.bar = bar; }

        public void onViewAttachedToWindow(View v) {
            v.getViewTreeObserver().addOnGlobalFocusChangeListener(this);
        }

        public void onViewDetachedFromWindow(View v) {
            ViewTreeObserver o = v.getViewTreeObserver();
            if (o.isAlive()) o.removeOnGlobalFocusChangeListener(this);
            if (panel != null) panel.setVisibility(View.GONE);
            shown = false;
        }

        // Run after layout: at startup focus lands in the bar before it has a size/position.
        final Runnable update = new Runnable() {
            public void run() {
                try {
                    View f = bar.findFocus();
                    if (f == null) { hide(); return; }
                    if (bar.getWidth() == 0 || bar.getHeight() == 0) { bar.postDelayed(this, 50); return; }
                    show(f);
                } catch (Throwable ignored) {
                }
            }
        };

        public void onGlobalFocusChanged(View oldFocus, View newFocus) {
            bar.removeCallbacks(update);
            if (newFocus != null && inside(newFocus)) bar.post(update);
            else hide();
        }

        boolean inside(View v) {
            ViewParent p = v.getParent();
            while (p != null) {
                if (p == bar) return true;
                p = p instanceof View ? ((View) p).getParent() : null;
            }
            return false;
        }

        void collect(ViewGroup g, ArrayList<View> out) {
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c instanceof ViewGroup) collect((ViewGroup) c, out);
                else if (c.getContentDescription() != null && c.getVisibility() == View.VISIBLE) out.add(c);
            }
        }

        int bgColor(Context c) {
            try {
                int id = c.getResources().getIdentifier("backgroundColor", "attr", c.getPackageName());
                TypedValue tv = new TypedValue();
                if (id != 0 && c.getTheme().resolveAttribute(id, tv, true)
                        && tv.type >= TypedValue.TYPE_FIRST_COLOR_INT
                        && tv.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                    return tv.data | 0xFF000000;
                }
            } catch (Throwable ignored) {
            }
            return 0xFF1B1B1F;
        }

        void show(View focused) {
            View rv = bar.getRootView();
            View cv = rv != null ? rv.findViewById(0x01020002) : null; // android.R.id.content
            if (!(cv instanceof FrameLayout)) return;
            FrameLayout content = (FrameLayout) cv;
            Context ctx = bar.getContext();
            int bg = bgColor(ctx);
            boolean dark = (Color.red(bg) * 299 + Color.green(bg) * 587 + Color.blue(bg) * 114) / 1000 < 128;
            int primary = dark ? 0xFFFFFFFF : 0xFF000000;
            TabBarView tb = bar instanceof TabBarView ? (TabBarView) bar : null;
            int selColor = tb != null && tb.p != null ? tb.p.data : primary;
            int normColor = tb != null && tb.v != null ? tb.v.data : (dark ? 0xB3FFFFFF : 0xB3000000);

            int[] cxy = new int[2];
            content.getLocationInWindow(cxy);
            int[] bxy = new int[2];
            bar.getLocationInWindow(bxy);
            int left = bxy[0] - cxy[0] + bar.getWidth();

            if (panel == null || panel.getParent() != content) {
                if (panel != null && panel.getParent() instanceof ViewGroup) {
                    ((ViewGroup) panel.getParent()).removeView(panel);
                }
                panel = new FrameLayout(ctx);
                panel.setFocusable(false);
                panel.setClickable(false);
                int solid = bg & 0x00FFFFFF;
                panel.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                        new int[] {solid | 0xFA000000, solid | 0xF2000000, solid}));
                content.addView(panel, new FrameLayout.LayoutParams(290, ViewGroup.LayoutParams.MATCH_PARENT));
            }
            FrameLayout.LayoutParams plp = (FrameLayout.LayoutParams) panel.getLayoutParams();
            if (plp.leftMargin != left) {
                plp.leftMargin = left;
                panel.setLayoutParams(plp);
            }

            ArrayList<View> items = new ArrayList<View>();
            collect(bar, items);
            while (panel.getChildCount() > items.size()) panel.removeView(panel.getChildAt(panel.getChildCount() - 1));
            int[] xy = new int[2];
            for (int i = 0; i < items.size(); i++) {
                View it = items.get(i);
                TextView tv;
                if (i < panel.getChildCount()) {
                    tv = (TextView) panel.getChildAt(i);
                } else {
                    tv = new TextView(ctx);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, 30f);
                    tv.setSingleLine(true);
                    tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
                    tv.setFocusable(false);
                    tv.setImportantForAccessibility(2); // IMPORTANT_FOR_ACCESSIBILITY_NO
                    panel.addView(tv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 70));
                }
                it.getLocationInWindow(xy);
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) tv.getLayoutParams();
                int top = xy[1] - cxy[1];
                int h = it.getHeight() > 0 ? it.getHeight() : 70;
                if (lp.topMargin != top || lp.height != h || lp.leftMargin != 6) {
                    lp.topMargin = top;
                    lp.height = h;
                    lp.leftMargin = 6;
                    tv.setLayoutParams(lp);
                }
                tv.setText(it.getContentDescription());
                boolean foc = it == focused;
                tv.setTextColor(foc ? primary : (it.isSelected() ? selColor : normColor));
                tv.setTypeface(foc ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            }

            if (!shown) {
                shown = true;
                panel.animate().cancel();
                panel.setAlpha(0f);
                panel.setTranslationX(-16f);
                panel.setVisibility(View.VISIBLE);
                panel.animate().alpha(1f).translationX(0f).setDuration(140).start();
            }
        }

        void hide() {
            if (!shown || panel == null) return;
            shown = false;
            final FrameLayout p = panel;
            p.animate().cancel();
            p.animate().alpha(0f).setDuration(120).withEndAction(new Runnable() {
                public void run() { if (!shown) p.setVisibility(View.GONE); }
            }).start();
        }
    }
}
