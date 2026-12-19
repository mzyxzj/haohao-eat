# 好好吃饭 · 饮食规划

> 规划明天的早餐、午餐、晚餐和零食；第二天吃完勾选「完美完成」，没完成记一句原因；顺便记记体重。

一个奶油手账风的小应用：单文件网页（HTML/CSS/JS 全部内联，离线可用），同时打包成 Android App（Capacitor），并提供 PWA 版本可安装到安卓主屏。

## 三种用法

| 方式 | 说明 |
| --- | --- |
| **网页版** | 打开 GitHub Pages 链接即可：`https://<你的用户名>.github.io/haohao-eat/` |
| **安装到安卓主屏（PWA）** | 用 Chrome 打开网页版 → 右上角菜单 →「安装应用 / 添加到主屏幕」，桌面会出现图标，独立窗口、离线可用 |
| **安卓 APK** | 在 [Releases](../../releases) 或 Actions 的 `haohao-eat-apk` 产物里下载 APK，允许「安装未知来源应用」后安装（Android 7.0+） |

## 功能

- **规划四餐**：早餐 / 午餐 / 晚餐 / 零食四张卡片，可打字添加，每餐可加多条；添加时可选「规划内」（基础饮食，吃其他东西前先吃掉）或「规划外」（计划外额外吃的），两种常吃预设都完全来自历史记录——按类型分别统计打勾「完美完成」的食物，显示吃过的次数
- **完美完成**：点左侧圆圈即完成；点「没完成」展开原因输入（附「太忙了 / 不饿 / 临时换餐…」快捷原因）
- **进度**：顶部显示「规划内完成」（`完成/总数`）、进度条和四枚餐次印章（整餐做完点亮，放纵餐显示金色印章）；新增「总饮食」统计当天实际吃掉的规划内 + 规划外条目数；全部完成落彩带
- **体重记录**：记录日期 + 体重，自动算较上次差值，画出最近 14 次趋势曲线，可设目标体重
- **一周家庭饮食计划（与日计划联动）**：顶部「日计划 / 周计划」可随时切换视图。周计划按具体日期读取和修改和日计划同一份数据：日计划里加了吃的，周计划对应日期格子立刻出现；周计划里编辑，日计划也同步变。周计划每格点开可分别修改「规划内」和「规划外」饮食，点右上角星星可把那一餐设为放纵餐，当天会标成「放纵日」，该餐不用吃规划内（规划内条目自动隐藏且不计入完成度，取消星标恢复）；点左边日期块可跳到那一天的日计划。支持切换周、恢复示例、自定义标题。可一键「导出高清图片」（2560×3080 PNG）：网页版下载或长按保存，安卓 App 内可直接保存到相册或通过系统分享面板发给家庭群。周计划与每日记录存在一起，备份 / 导入 / 更新都会一并保留
- **鼓励小可爱**：手绘风煎蛋、饭团、小碗、草莓、体重秤图标；每完成一条随机弹鼓励语；连续多天全部完成显示连续天数
- **默认停在明天**：晚上规划明天；如果今天已有计划，则打开时默认显示今天，方便对照勾选
- **旧数据自动迁移**：从 v1.5.0 及更早版本升级时，原来的每日记录保留为「规划内」，旧周计划的模板食谱按日期并入对应日计划，放纵餐星标也按日期迁移
- **数据本地保存**：浏览器 localStorage，不上传服务器；「数据备份」卡片支持导出（保存为 .json 文件或复制文本）和导入（选择文件或粘贴文本），换手机、清缓存前备一份就行
- **检查更新**：页脚有「检查更新」按钮。网页版 / PWA 会对比线上的 `version.json`，有新版本自动清缓存并刷新；安卓 App 会查询 GitHub 最新的 Release，发现新版本时弹出更新说明，点「立即下载更新」直接在应用内显示下载进度，下载完成后自动调起系统安装界面（首次需要允许「安装未知应用」），不用跳浏览器，数据也不会丢

## 目录结构

```
www/                    网页版（也是 Capacitor 的 webDir）
  index.html            应用本体（单文件，含内联字体与图标）
  version.json          线上版本号（「检查更新」用它判断有没有新版）
  manifest.webmanifest  PWA 清单
  sw.js                 Service Worker（离线缓存）
  icons/                PWA 图标
android/                Capacitor 生成的 Android 原生工程（appId: com.haohaoeat.app）
design/                 图标源文件（SVG）与导出的大图
.github/workflows/
  build-apk.yml         推送 main / 打 v* 标签时自动构建 APK
  pages.yml             推送 main 时把 www/ 部署到 GitHub Pages
capacitor.config.json
package.json
```

## 开发

```bash
npm install
npm run serve      # 本地预览网页版：http://localhost:8080
npm run sync       # 把 www/ 同步进 android 工程
```

改完 `www/` 里的页面后 `git push`，Actions 会自动：部署 Pages + 生成新的 APK 产物。
打一个 `v1.0.0` 这样的 tag，会把 APK 发布到 Releases。

### 发版（应用内更新依赖它）

三处版本号要保持一致：

1. `www/index.html` 里的 `APP_VERSION` 与页脚按钮上的 `v1.x.x`
2. `www/version.json` 的 `"version"`（网页版据此判断是否有新版）
3. `package.json` 的 `version`、`android/app/build.gradle` 的 `versionName` / `versionCode`

然后提交、打 tag（如 `v1.1.0`）并推送，等 Actions 构建完成，Release 里的 APK 就是新版本。

## 界面预览

![好好吃饭 预览](design/preview.png)

## 说明

- 数据只存在当前设备（浏览器 localStorage / App 本地存储）里，换设备请用「导出备份 / 导入备份」。
- APK 使用仓库内固定的签名密钥（`android/app/haohao-release.jks`）签名，每个版本的签名都一致，新版本可以直接覆盖安装。**注意**：v1.3.0 及更早的 APK 用的是随机 debug 签名，从那些版本升级到 v1.4.0 需要先卸载旧版再装一次（数据请先用「导出备份」保存，装好后再导入）；从 v1.4.0 起之后的版本都可以直接覆盖安装。
- 应用内下载安装的实现在 `android/app/src/main/java/com/haohaoeat/app/ApkUpdaterPlugin.java`（Capacitor 本地插件 `ApkUpdater`），安装包下载到应用专属目录 `Android/data/com.haohaoeat.app/files/Download/`，通过 FileProvider 交给系统安装器。
- 周计划高清图的「保存到相册 / 分享给家人」实现在 `android/app/src/main/java/com/haohaoeat/app/ImageExportPlugin.java`（Capacitor 本地插件 `ImageExport`）：Android 10+ 通过 MediaStore 存入 `Pictures/好好吃饭`，分享通过 FileProvider + 系统分享面板，无需额外权限。
