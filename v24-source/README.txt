v24 = v23 + tab-state fix after the app is recreated (versionCode 128 -> 129, same bbll-release.keystore).

Bug (original BBLL 1.5.2): after pressing TV Home, the system may kill the background process. On return,
MainActivity.onCreate restores tab0..tab5 with their saved hidden flags, then t(start) hides only U[V] (V==0)
and the "current tab" loop picks the first-added fragment (always home). A restored visible tab such as
search (tab5) stays on top while V and the sidebar say home.

Fix: Patch24.fixTabs(this) at :goto_b in onCreate (one invoke-static line). It picks the restored tab that
was visible (added && !hidden, topmost in getFragments), sets V + sidebar (TabBarView.a), and commits a
transaction that hides every other tab and shows it. Fresh launch: nothing restored -> no-op.
Obfuscated names used: Fragment x.z=mAdded, x.V=mHidden; BackStackRecord a.g=hide, a.j=show, a.d(false)=commit.

Tested on tv31 emulator with `adb shell am kill com.xx.blbl` while in background: search and zone tabs restore
correctly with matching sidebar; switching tabs afterwards works; Home->back without kill unchanged.
