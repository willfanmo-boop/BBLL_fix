v23 = v22 + the v23-TODO items (versionCode 127 -> 128, same bbll-release.keystore, installs over v22)

All logic is in Patch23.java (com.xx.blbl.network.Patch23, in smali_classes2). Smali edits are only call
redirects; exact changes are in v22-to-v23.diff.

1. Player clock no longer sits on top of the first danmaku row
   - Clock shows ONLY while the control bar is on screen (paused + bar hidden -> no clock).
   - Root cause: the TextClock in fragment_video_player.xml was visible by default and only got hidden once
     playback actually started; the "not playing" branch of o.onEvents also re-showed it on buffering /
     ended / error without the control bar. Now: layout default visibility=gone, and both
     setVisibility(VISIBLE) sites (r.onVisibilityChanged, o.onEvents) go through Patch23.clock(), which
     checks the controller view is VISIBLE and re-checks every 1 s while shown.
   - 24-hour format "HH:mm" (player clock and home-screen clock).

2. Auto quality step-down after retries fail
   - o.onEvents: CookiePatch.recover -> Patch23.recover, CookiePatch.userMsg -> Patch23.msg,
     m3.b.r (Toast) -> Patch23.toast.
   - CookiePatch still does the 4 retries. When they are used up, Patch23 picks the highest quality in the
     player's quality list (o5.e.H, same list as the quality menu: 720P and up) that is below the current
     one, sets z/K/k0/d0 like the menu does (u.T) and reloads (o5.e.g()), with a fresh 4 retries.
   - Only when the lowest menu quality also fails: final Toast
     "播放失败：已降到最低画质（720P）仍无法播放。请按返回后重新进入 (错误码 N)".
   - Retry progress is a small badge at the top left of the player instead of a Toast:
     "播放中断，正在重试 (n/4)" -> "播放失败，已自动降为 720P，正在重新加载" -> "720P · 播放中断，正在重试 (1/4)"
     -> after recovery "已自动降为 720P" for 4 s. The badge hides when the player is READY again.
   - showDebug on: messages are CookiePatch.userMsg (raw exception) Toasts exactly as before; step-down
     still happens.

3. Small items
   - Zone tab bar: android:requiresFadingEdge="horizontal" + fadingEdgeLength px120 on the TabLayout
     (fragment_category.xml). Fades only on the side that has more tabs.
   - Left sidebar: while focus is inside TabBarView, a label panel (搜索/首页/分区/动态/直播/我的/用户/设置,
     taken from each button's contentDescription) is overlaid to the right of the icons; the content is not
     pushed. Hook: Patch23.sidebar(this) at the end of TabBarView's constructor.
   - Video card UP row: confirmed still off by 8 px in v22 (1-line title 83 px tall, 2-line 91 px).
     cell_video.xml title now has a fixed height px96 (gravity top, maxLines 2, minLines removed).

Testing (emulator tv31): test/Patch23T.java is a TEST-ONLY helper (not in BBLL-1.5.2-v23.apk). It replaced
every media URL with an unresolvable host until N real player errors had happened (N=6: 4 fails at 1080P,
step down to 720P, recovers; N=99: never recovers -> final toast). Note onEvents fires twice per failure
(second time with the error already cleared); CookiePatch/Patch23 ignore that second call.
An HTTP proxy cannot simulate CDN failure: OkHttp falls back to a direct connection.
