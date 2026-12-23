# BBLL_fix

这是 BBLL 1.5.2（包名 `com.xx.blbl`）的修改版。BBLL 是一个第三方 B 站 Android TV 客户端。这里的修改主要针对**在海外（加拿大）的电视上使用**：修了播放失败和 CDN 的问题，修了分区内容，调整了一些界面，也修了原版的 bug。

我在海信电视（Android TV）上日常使用。

## 下载安装

到 [Releases](https://github.com/willfanmo-boop/BBLL_fix/releases) 下载最新的 `BBLL-1.5.2-v24.apk`，用 U 盘或 adb 装到电视上：

```sh
adb connect <电视IP>:5555
adb install -r BBLL-1.5.2-v24.apk
```

- v21 及以后的版本都用同一个签名，可以直接覆盖安装，登录状态和设置都会保留。
- 如果电视上装的是原版或 v20，签名不一样，要**先卸载**再装。

## 版本记录

| 版本 | versionCode | 改动 |
|---|---|---|
| **v24** | 129 | 修复：按电视主页键离开、再回到应用后，画面停在搜索页，但侧边栏和应用内部状态还是「首页」 |
| v23 | 128 | 播放器时钟不再挡弹幕；播放失败后自动降画质；重试进度改成角标；侧边栏显示文字；分区标签栏渐隐；视频卡片对齐 |
| v22 | 127 | 分区改为显示近 7 天最热视频；视频卡片的焦点样式 |
| v21 | 126 | 播放请求头和 CDN 节点排序（修复海外 403 和播放失败）；列表去重 |

### v24：回到应用后页面状态错乱

**现象**：在搜索页按电视的主页键，过一会儿再回到 BBLL，画面还是搜索页，但侧边栏高亮的是「首页」。之后按键操作是按首页来处理的。

**原因**（原版就有的 bug）：电视内存紧张时，系统会在后台结束 BBLL。回来时应用会重建，并按之前的状态恢复各个标签页。`MainActivity.onCreate` 这时有两个问题：

1. 它只隐藏了「当前标签」变量 `V` 指向的那一页（重建后 `V` 是 0，也就是首页），没有隐藏恢复出来的搜索页。结果首页和搜索页同时显示，搜索页压在上面。
2. 它判断当前标签时，选的是最早添加的那个页面，也就是首页。所以侧边栏和 `V` 都指向首页。

**修复**：`Patch24.fixTabs` 在恢复流程的最后执行。它找出重建前真正在显示的那一页，把它设为当前标签，同步侧边栏，并隐藏其他所有标签页。正常冷启动时不会进入这段逻辑，行为不变。

### v23

- **播放器时钟**：只在呼出控制栏时显示，不再压在第一行弹幕上；改为 24 小时制。
- **自动降画质**：自动重试 4 次仍然失败时，降一档画质再重试一轮。降到菜单里最低的画质（720P）还不行，才提示最终失败。
- **重试提示**：重试进度显示在播放器左上角的小角标里，不再弹 Toast。
- **其他界面**：
  - 焦点进入左侧边栏时显示文字。
  - 分区标签栏右侧加渐隐，提示后面还有标签。
  - 视频卡片标题固定为两行高，UP 主那一行上下对齐。

### v22

- **分区排序**：分区页改用 `x/web-interface/newlist_rank`（按播放量排序），并行请求各个子分区，再合并。原来显示的是最新上传的视频，大多是 0 播放。
- **焦点样式**：视频卡片获得焦点时，封面加白框并放大 1.06 倍，取代原来的粉色底。

### v21

- **请求头**：播放请求带上和 API 一致的 User-Agent 和 Referer。
- **CDN 节点**：按海外实测结果重新排序：`mirrorcosov` 优先，其次是不限次数的国内节点；避开 akamai 和 `mirroraliov`，这两个会返回 403。
- **列表去重**：去掉列表里重复的视频。

## 源码结构

```
v21-source/  Patch21.java                    CDN 和请求头
v22-source/  Patch22.java + res/             分区热门、卡片焦点样式
v23-source/  Patch23.java + res/ + diff      播放器、降画质、界面小改动
             test/Patch23T.java              仅用于测试，不在正式 APK 里
v24-source/  Patch24.java + stub/ + diff     标签页恢复修复
```

每个目录的 `README.txt` 写了这一版改了哪些 smali，以及混淆后的类名、字段名分别对应什么。

## 构建方法

修改方式：复杂逻辑都用 Java 写在一个 helper 类里（`com.xx.blbl.network.PatchNN`），smali 只改调用跳转，尽量少动。

1. `apktool d` 解包上一个版本的 APK，把 `apktool.yml` 里的 `versionCode` 加 1。
2. 编译 helper 类。依赖的应用类和 AndroidX 类用 `stub/` 里的空壳代替（本机不需要 android.jar）。

   ```sh
   javac --release 8 -d stubout $(find stub -name '*.java')
   javac --release 8 -cp stubout -d out PatchNN.java
   d8 --min-api 21 --release --no-desugaring --output dex out/com/xx/blbl/network/PatchNN.class
   (cd dex && zip p.zip classes.dex) && apktool d -r -o smo dex/p.zip
   ```
3. 把 `smo/smali/.../PatchNN.smali` 复制到 `smali_classes2/com/xx/blbl/network/`，再按 diff 修改调用处。
4. 打包签名：

   ```sh
   apktool b -o unsigned.apk .
   zipalign -f -p 4 unsigned.apk aligned.apk
   apksigner sign --ks <你的keystore> --out BBLL.apk aligned.apk
   ```

注意：
- 签名 keystore 没有放在仓库里。你自己构建的 APK 和 Releases 里的签名不同，不能覆盖安装。
- macOS 文件系统不区分大小写。`apktool` 遇到只差大小写的类名（比如 `a` 和 `A`）时，会把其中一个写成 `a.1.smali`。找类的时候以文件里的 `.class` 行为准。

## 海外 CDN 实测记录（加拿大，2026-12）

- `upos-sz-mirrorcosov`：最快（约 90 Mbit/s）。不带 Range 头时返回 567。同一个签名 URL 请求太多次后可能返回 403，重新获取 playurl 就恢复。
- `upos-hz-mirrorakam`（akamai）：只要是不封顶的 Range 请求就返回 403，不能用于 ExoPlayer。
- upos 的签名不绑定域名：同一个 URL 换到 `mirror08c`、`estgcos`、`mirrorcos`、`mirrorhw` 都能用。`mirroraliov` 一直返回 403。
- `x/web-interface/ranking/v2?rid=N`（N ≠ 0）的数据停在 2025-04-02，不要用。
- B 站接口不带 `buvid3` 和 `buvid4` cookie 时，很容易返回 -352。

## 声明

仅供个人学习和自用。BBLL 的版权归原作者所有，B 站内容的版权归 B 站和各位 UP 主所有。
