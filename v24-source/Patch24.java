package com.xx.blbl.network;

import androidx.fragment.app.a;
import androidx.fragment.app.x;
import com.xx.blbl.ui.MainActivity;
import java.util.ArrayList;
import java.util.List;

/**
 * v24: fix tab state after the activity is recreated (process killed while in background).
 * The original onCreate restores all tab fragments (tab0..tab5) with their saved hidden flags, but then
 * only hides U[V] (V==0 on a fresh instance) and picks the "current tab" as the first-added fragment
 * (always home). A tab that was visible (e.g. search, tab5) stays shown on top while V/sidebar say home.
 * Called at the end of onCreate's restore block. At that point t(start)'s transaction is still pending,
 * so the fragments' hidden flags are still the restored ones: the visible restored tab is the one the
 * user was on. Make it current and hide every other tab.
 */
public final class Patch24 {
    public static void fixTabs(MainActivity act) {
        try {
            ArrayList U = act.U;
            if (U == null || U.isEmpty()) return;
            List all = act.k().c.p();
            int pick = -1;
            if (all != null) {
                for (int i = all.size() - 1; i >= 0 && pick < 0; i--) {
                    Object f = all.get(i);
                    int idx = U.indexOf(f);
                    if (idx < 0) continue;
                    x fx = (x) f;
                    if (fx.z && !fx.V) pick = idx;
                }
            }
            System.out.println("Patch24.fixTabs V=" + act.V + " pick=" + pick);
            if (pick < 0) return; // fresh start: nothing restored visible, keep default behaviour
            act.V = pick;
            if (act.S != null) act.S.a(pick);
            a tr = new a(act.k());
            for (int i = 0; i < U.size(); i++) {
                if (i != pick) tr.g((x) U.get(i));
            }
            tr.j((x) U.get(pick));
            tr.d(false);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }
}
