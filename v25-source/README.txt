v25 = v24 + multi-part (分P) videos inside a 合集 (versionCode 129 -> 130, same bbll-release.keystore).

Bug (original BBLL 1.5.2): the player controller o5.e keeps the 合集 (field d, UgcSeriesModel) and the current
video's parts (field c, List<VideoPvModel>) but treats them as either/or. Whenever d != null the episode dialog,
next, previous and the "up next" hint use only the 合集, so for a 合集 whose videos each have many parts
(e.g. 《梦响年代》 1-15集 with 39 parts) only the first part of each video can be reached.

Fix: Patch25 helpers replace the one read of e.d that picks the branch at each site (returning null sends the
original code into its parts branch; X is set to the current part's index first):
- u.V (episode dialog, list button / menu-down): Patch25.dialog -> parts list when the video has >1 part.
- o5.e.m (next / auto-play) and A4.c (up-next hint): Patch25.next -> next part; after the last part, the next
  合集 video (X re-pointed at the current video's 合集 index by bvid/aid).
- s.onPrevious: Patch25.prev -> previous part; on the first part, the previous 合集 video.
- The 合集 branches of m() and onPrevious() called g() (play only), leaving c holding the old video's parts;
  they now call k() (same as picking a 合集 video in the dialog), which reloads the parts list.

Tested on tv31 emulator with BV1Q3Ukz1E46: dialog lists 1_001..; picking 1_004 plays it; NEXT goes to 1_005.
