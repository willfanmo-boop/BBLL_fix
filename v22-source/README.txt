v22 = v21 + two changes (versionCode 126 -> 127, same bbll-release.keystore, installs over v21)

1. Zone tabs: most-viewed videos of the last 7 days (was: newest uploads, mostly 0 views)
   - Patch22.java: fetches x/web-interface/newlist_rank (order=click) for each sub-zone in parallel, merges, 20 per page
   - smali/com/xx/blbl/ui/fragment/main/category/c.smali: every non-0 zone id -> Patch22.zoneHot(nm, rid, page, cb)
   - Falls back to the old newlist call if page 1 cannot be fetched
   - Note: ranking/v2?rid=N (N != 0) is frozen at 2025-04-02, do not use it

2. Video card focus: no solid pink fill; cover gets a white 5px border, card scales 1.06x and lifts
   - res/drawable/cell_video_background.xml, cell_video_cover_focus.xml, res/animator/cell_video_focus.xml
   - res/layout/cell_video.xml uses them (other lists still use cell_background)
