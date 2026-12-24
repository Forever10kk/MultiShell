# MultiShell

Android 15 及以上的多环境浏览器。个人、工作和测试账号可以分开使用，每个环境有独立的网站数据、书签和浏览器设置。

**[下载轻量安装包 v0.2.0](https://github.com/Forever10kk/MultiShell/releases/download/v0.2.0/MultiShell-0.2.0.apk)** · [全部安装包与校验值](https://github.com/Forever10kk/MultiShell/releases/tag/v0.2.0)

<p align="center">
  <img src="docs/home.png" width="30%" alt="多环境首页">
  <img src="docs/engines.png" width="30%" alt="应用内下载 Gecko">
  <img src="docs/editor.png" width="30%" alt="设置浏览器内核和操作系统">
</p>

## 下载与切换内核

1. 安装轻量版。它不捆绑浏览器内核，直接使用手机上支持多配置的 Chromium 系统 WebView。原有用户可以直接覆盖安装，请保留应用数据。
2. 在首页右上角打开「内核管理」，点「下载 Gecko 内核」。应用会从本项目 GitHub Release 下载适合当前 CPU 的扩展版，约 100 MB。保持在下载页直至完成。
3. 应用核验包名、版本、签名和对应架构的 Gecko 库。按 Android 提示允许本次安装，返回应用点「确认安装」，再确认更新。可在完成后撤销该安装权限。**先保存正在编辑的设置**，安装会重启应用。
4. 重新打开 MultiShell，点环境右侧「… → 编辑环境 → 基本设置 → 浏览器内核」，选 Chromium 或 Firefox · Gecko 后保存。新建环境时也可以选择。安装一次就能供多个环境使用。

扩展版是同包名、同签名的完整 APK，保留已保存的环境和书签。两个内核分别保存网站数据，首次切换可能需要重新登录，切回时可以继续使用原内核保留的数据。使用 GitHub 手动安装时，大部分新款手机用 `arm64-v8a`，对应架构的模拟器用 `x86_64`。

Android 的 [WebView 提供程序](https://chromium.googlesource.com/chromium/src/+/HEAD/android_webview/docs/webview-providers.md) 由系统管理。此版本无法在应用内单独下载或指定 Google Chrome 版本，切换环境也不会更改系统 WebView。可下载的内核为 Mozilla GeckoView。

## 每个环境的设置

| 位置 | 可选内容 |
| --- | --- |
| 基本设置 | 名称、图标、主页、浏览器内核、手机和桌面模式、自定义 User-Agent |
| 操作系统 | 设备默认、Windows、macOS、Linux、Android、iOS。调整网页看到的平台标识和布局，手机仍运行 Android |
| 地区与显示 | 网页语言、界面语言、可搜索的时区、禁止定位或使用预设城市和自定义经纬度、预设和自定义 CSS 分辨率 |
| 隐私与图形 | WebRTC 默认、仅中继或禁用，WebGL 默认、仅 WebGL 1、禁用或自定义厂商和渲染器文本，JavaScript 与第三方 Cookie 开关 |

首页右上角可切换中文和英文。环境中的「界面语言」只控制该环境的浏览器控件和自检页。网页可能按账号或网络地区选择内容语言。分辨率以 CSS 像素设置，网页按比例缩放到手机窗口。受内核的像素密度取整和页面缩放影响，自检中的「页面视口」与「屏幕尺寸」可能略有差异。

<p align="center">
  <img src="docs/region.png" width="30%" alt="地区和显示选项">
  <img src="docs/privacy.png" width="30%" alt="WebRTC 与 WebGL 选项">
  <img src="docs/check.png" width="30%" alt="环境自检">
</p>

## 检查环境隔离

分别在两个环境中打开「环境自检」，比较 Cookie 和本地存储标记。两组标记应随环境而变。重新进入原环境和原内核时应能看到之前的标记。自检需要 JavaScript，WebView 使用应用拦截的保留域名，Gecko 使用仅监听本机回环地址的临时服务。自检页无需外网，不会上传标记。

- 主页留空时显示起始页。地址栏可打开 HTTPS 网址或通过必应搜索。点星标收藏，点左上角方格返回列表。一次只打开一个环境，返回列表会关闭当前页面。登录状态的有效期由网站决定。
- 复制环境只复制设置。清除网站数据会替换存储标识并保留配置和书签，删除环境会同时移除配置和书签。数据保存在本地，未提供云同步。书签会保存完整网址。
- 网页层的模拟依赖 JavaScript。Gecko 通过内置扩展异步应用设置，部分页面早期脚本和后台线程可能读到原始值。选择模拟位置后，网页可读取所填坐标，应用不需要访问真实 GPS。WebRTC 仅中继需要网站支持 TURN。
- 选项不会更改设备 IP、真实显卡或手机系统设置，也不能保证所有网站都读到同样的特征。部分站点限制嵌入式浏览器登录。暂未提供多标签、独立代理、通用文件下载和文件选择。

## 本地构建

使用 JDK 17、Android SDK Platform 37.2 和 Build Tools 35.0.0。配置 `ANDROID_HOME` 后在项目根目录执行。Windows PowerShell 请将 `./gradlew` 换为 `.\gradlew.bat`。如用户目录含中文且测试进程无法启动，可将 `GRADLE_USER_HOME` 设为纯英文路径。

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest
./gradlew assembleRelease
./gradlew -Pgecko=arm64-v8a assembleRelease
./gradlew -Pgecko=x86_64 assembleRelease
```

调试包带 `.debug` 后缀。三种发布构建共用输出路径 `app/build/outputs/apk/release/app-release-unsigned.apk`，请在下一次构建前另存并用同一密钥签名。签名密钥不随源码分发。自行发行时需修改 [下载地址](app/src/main/java/app/multishell/browser/Engines.kt)，按 `MultiShell-版本号-Gecko-架构.apk` 命名扩展版。自签名安装包会拒绝签名不同的官方更新。

[WebView](app/src/main/java/app/multishell/browser/WebEngine.kt) 在首次加载前绑定 [独立 Profile](https://developer.android.com/reference/androidx/webkit/WebViewCompat#setProfile(android.webkit.WebView,java.lang.String))。[Gecko](app/src/extended/java/app/multishell/browser/OptionalEngine.kt) 用 [GeckoSessionSettings](https://mozilla.github.io/geckoview/javadoc/mozilla-central/org/mozilla/geckoview/GeckoSessionSettings.html) 的 contextId 分隔会话数据。设备测试需要专用 Android 15+ 设备或模拟器。

扩展版含 Mozilla GeckoView 162.0.20261218144139，使用 [MPL 2.0](https://www.mozilla.org/MPL/2.0/) 和上游所列的第三方许可。可查阅 [Mozilla 源码版本](https://hg.mozilla.org/releases/mozilla-release/rev/b9752a64d66f3a56ba7c6ae2811da23650f41a50) 和 [GeckoView 源码包](https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview/162.0.20261218144139/geckoview-162.0.20261218144139-sources.jar)。
