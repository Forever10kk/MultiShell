# MultiShell

在 Android 15 及以上设备上为工作、个人和测试账号建立独立浏览环境。每个环境独立保存设备配置、手动书签、Cookie、缓存和网站数据。**0.10.0 在退出环境或重启应用后保留浏览数据**，再次进入同一环境可继续使用原有登录状态。可在环境菜单中手动清除网站数据。环境内支持新建、切换和关闭标签页。

**轻量版**提供 7 个设备模板和 24 项本机自检，支持在应用内下载并直接使用 16 个内核版本。主 APK 不含 Chromium 或 Gecko。内核只保存在 MultiShell 私有目录中，不会打开系统安装器，也无需授予「安装未知应用」权限。

[下载 MultiShell 0.10.0 轻量 APK](https://github.com/Forever10kk/MultiShell/releases/download/v0.10.0/MultiShell-0.10.0.apk) · [更新说明与 SHA-256](https://github.com/Forever10kk/MultiShell/releases/tag/v0.10.0) · [历史版本](https://github.com/Forever10kk/MultiShell/releases)

0.10.0 包含数据保留和多标签页修改。旧版本已经清除的数据无法恢复。

<p align="center">
  <img src="docs/home.png" width="30%" alt="环境首页">
  <img src="docs/engines.png" width="30%" alt="内核下载和版本选择">
  <img src="docs/editor.png" width="30%" alt="环境的内核、系统和 UA">
</p>

## 在应用内下载和切换内核

1. 安装或覆盖升级轻量版。默认使用支持独立配置的系统 WebView。
2. 从首页打开「内核管理」，或在「新建环境 / 编辑环境 → 基本设置」选择内核类型，再点「下载内核」。Firefox 可按大版本号搜索。
3. 选择版本，点「下载」，等待校验和解压完成。显示「已就绪」后即可使用。如果从环境设置进入，点「使用此版本」，再保存环境。从首页进入时点「完成」，然后在所需环境中选择该版本。
4. 离线时可点「从本地导入 ZIP」，选择页面显示的同名文件，无需解压。大多数手机使用 `arm64-v8a`，请以管理页显示的架构为准。Chromium 158 和 Gecko 161、162 在 [0.3.0 资源区](https://github.com/Forever10kk/MultiShell/releases/tag/engines-0.3.0)，其余版本在 [0.4.0 资源区](https://github.com/Forever10kk/MultiShell/releases/tag/engines-0.4.0)。
5. 「移除内核」只删除对应版本的程序文件，保留环境配置和书签。下载、导入和移除时请留在管理页。

**从 0.5.0 至 0.9.0 升级到 0.10.0** 可使用同一签名覆盖安装。环境设置、手动书签和下载的内核可以继续使用。0.9.0 使用临时会话存储，无法将旧会话可靠对应回原环境；升级后需要重新登录，之后的数据会持续保留。保留了 [Android 17 首次导航闪退的修复](docs/android17-renderer.md)。

**从 0.4.0 或更早版本升级**会保留主应用中的环境和书签。原先单独安装的内核无法直接复用，需重新下载或导入原 ZIP。升级不会卸载单独安装的组件或清除其数据。

## 选择 User-Agent

在「新建环境 / 编辑环境 → 基本设置 → User-Agent」中，点品牌或输入机型名、型号代码进行搜索。例如选择「三星」后输入 `SM-S938B`，即可选中 Galaxy S25 Ultra。点「通用」可以选择自动匹配、手机或桌面模式、Windows、macOS、Linux、iPhone、iPad，以及旧环境保存的自定义值。

机型库包含 13 个品牌的 212 款 Android 手机。名称和型号参考 [Google Play 支持的设备清单](https://storage.googleapis.com/play_public/supported_devices.html)，每款选用一个型号和示例 Android 版本。不同销售地区的型号可能不同。UA 中的浏览器版本会随内核变化。

新建环境会预选未被已有环境使用的手机型号，机型用尽后回到自动匹配。可手动选择其他机型或系统。复制配置和编辑旧环境会保留原选择。选用相同内核、系统和 UA 时，编辑器会提示设备特征可能重复。选择手机只改变系统和 UA，选择设备模板则同时调整分辨率与硬件参数。

<p align="center">
  <img src="docs/ua-catalog.png" width="30%" alt="按品牌选择 User-Agent">
  <img src="docs/ua-filter.png" width="30%" alt="筛选小米手机">
  <img src="docs/ua-check.png" width="30%" alt="Chromium 152 读取选定的手机型号">
</p>

## 可用内核

| 网页内核 | 可选版本 | 说明 |
| --- | --- | --- |
| 系统 WebView | 由 Android 提供 | 无需下载，需支持独立 Profile |
| Chromium | 158.0.8127.108、158.0.8127.18、156.0.8078.96、154.0.8037.98、152.0.7977.82 | Cefrium 独立 Chromium 内核，不依赖手机预装 Chrome |
| Firefox · Gecko | 152.0 至 162.0，每个大版本均可选 | 使用 Mozilla GeckoView |

Chromium 是 Google Chrome 所用的开源浏览器项目。这里下载的是基于 Chromium 的内核包，未包含 Google Chrome 应用或其专有功能。版本列表仅包含已为 MultiShell 构建的版本，不接受任意第三方 APK。

Chromium 152 和 154 也支持多个环境轮流使用同一版本。每个环境使用独立的持久目录和适配器绑定信息。这两个版本的第三方 Cookie 由内核管理，部分网页设置在加载结束后生效。

## 配置特征和验证结果

1. 长按环境打开菜单，进入「编辑环境 → 设备特征」。选择 Pixel、Galaxy、iPhone、iPad、Windows、macOS 或 Linux 模板，联动系统、UA、CSS 屏幕尺寸、线程数、内存、触控点和像素比。模板使用可编辑的示例值，不改变实际硬件。可单独修改任一参数。
2. 在「地区显示」选择地区模板，同时指定网页语言与时区。定位保持原设置。选择预设城市后也可点击「使用此城市的语言和时区」。没有通过外网查询 IP 或申请手机定位权限。
3. 在「隐私图形」设置 WebRTC、WebGL、JavaScript、第三方 Cookie、Local Storage 和 IndexedDB。WebGL 选择「选择厂商和渲染器」后可分别设置两项。「设备特征」下方可控制网页脚本读取的 DNT、Canvas 像素与导出接口、离线音频和媒体设备列表。限制存储访问不会主动删除旧数据，部分网站可能无法正常登录。
4. 点右上角「特征摘要」预览当前选择。点「保存并自检」直接打开当前内核，或从首页点环境右侧的盾牌。所选版本尚未就绪时可下载或导入，完成后点「继续自检」。
5. 自检页显示目标和网页实测值。点「有目标」仅看有对照值的项目，点「需检查」查看不一致或无法读取目标的项目。未指定目标的读数只供参考。选用设备预设时，UA 对比设备标识片段。屏幕尺寸与页面视口分开显示。自检结果不能证明每个网站看到的值都相同。

<p align="center">
  <img src="docs/device.png" width="30%" alt="设备特征和模板">
  <img src="docs/summary.png" width="30%" alt="特征摘要">
  <img src="docs/check.png" width="30%" alt="环境自检及逐项比对">
</p>

[查看 0.6.0 的 16 个内核自检记录](docs/engine-checks-0.6.0.png)。测试设备为 Android 15 x86_64 模拟器，采用 Pixel 9 模板，每个版本共对照 11 个目标。其他设备、模板和内核功能需单独验证。

## 独立数据与自检

[查看 0.9.0 的同内核交叉测试、强制结束复测和网页实测值](docs/isolation-0.9.0.md)。这是旧版退出清理行为的历史记录，不代表当前源码的数据保留行为。

在同一环境中打开「环境自检」并点「重新检测」，Cookie、Local Storage 和 IndexedDB 的三个随机标记应保持不变。退出到列表后再进入同一环境，或重启应用后重新进入，三个标记仍应不变。其他环境应有自己的标记；手动清除网站数据后，该环境的三个标记都应更新。若读取到其他环境的标记，自检会显示不一致。检测在本机完成，无需联网。

- 返回环境列表或切换环境会关闭当前页面并保留网站数据。返回浏览器起始页、切到后台和锁屏也不会清除数据。应用或内核运行进程被终止后，再次进入同一环境会复用原存储，但不自动恢复上次页面。各内核版本分别保存数据，切换版本后再切回可继续使用原数据。网站自身的登录过期规则仍然生效。
- 「清除网站数据」清除该环境所有内核版本的数据，保留环境配置和书签；「删除环境」同时删除配置和书签。启动时仅清理已删除或重置环境的遗留数据。
- 书签属于原环境，切换内核后仍可使用。复制配置不复制书签或网站数据。书签和手动填写的主页会保留完整网址，请留意敏感参数。
- 主页留空显示起始页。地址栏可打开 HTTPS 网址或用必应搜索。点星标收藏，点左上角方格返回。一次只浏览一个环境。同一网站账号可能同步服务器上的历史记录。手动清理只影响本机数据，无法删除网站保存的记录。

<p align="center">
  <img src="docs/templates.png" width="30%" alt="设备模板列表">
  <img src="docs/region.png" width="30%" alt="语言、时区、位置与分辨率">
  <img src="docs/privacy.png" width="30%" alt="WebRTC 与 WebGL 设置">
</p>

## 界面语言和 WebGL

「地区显示」里的网页语言和界面语言共用一份列表。按语言名或地区代码搜索，如 `ja-JP`，也可以选择「自定义」填写语言标签。新环境默认跟随网页语言，网页语言留空时跟随应用。可以单独设置界面语言，例如用中文界面测试法语网页。首页和编辑器的语言仍由首页开关控制。

浏览器控件和自检页内置简体中文、繁体中文、英语、日语、韩语、法语、德语、西班牙语、俄语、葡萄牙语、意大利语、阿拉伯语、土耳其语、越南语、印尼语和泰语。选择尚未翻译的语言时，编辑器会提示界面将使用英文，网页语言保持原设置。

在「隐私图形 → WebGL」选择「选择厂商和渲染器」，点击「厂商」选择 8 家厂商之一，再从该厂商的型号中选择「渲染器」。共 85 个型号，较长的列表可以搜索。更换厂商后自动选中第一款型号。旧环境自定义的值会保留到手动替换。修改的仅是网页可读的 WebGL 标识，绘图仍使用设备上的 GPU。

<p align="center">
  <img src="docs/languages.png" width="30%" alt="界面语言列表">
  <img src="docs/gpu-vendors.png" width="30%" alt="厂商列表">
  <img src="docs/gpu-renderers.png" width="30%" alt="NVIDIA 渲染器列表">
</p>

## 其他配置

| 选项 | 内容 |
| --- | --- |
| 操作系统 | 设备默认、Windows、macOS、Linux、Android、iOS。改变网页看到的标识和布局，手机仍运行 Android |
| 地区与显示 | 网页语言、跟随网页或独立的界面语言、可搜索的时区、禁止定位或预设城市和自定义经纬度、预设和自定义 CSS 分辨率 |
| 隐私与图形 | WebRTC 默认、仅中继或禁用，WebGL 默认、仅 WebGL 1、禁用或自定义厂商和渲染器，JavaScript 和第三方 Cookie 开关 |

首页可切换中英文。环境内的界面语言控制该环境的浏览器控件和自检页。网页可能按账号或网络地区选择内容语言。分辨率以 CSS 像素设置。网页默认铺满手机窗口，点击位置直接对应显示位置。设定分辨率后，网页可读取所选屏幕尺寸。在浏览器右上角的「… → 预览设定分辨率」中可切到等比例预览，再点「适应手机窗口」恢复。实际视口可能受内核取整和页面缩放影响。

特征设置主要作用于网页 JavaScript。DNT 设置只修改脚本读数。隐藏媒体列表不会授予摄像头或麦克风权限。限制 Canvas 读取和离线音频可能影响图片编辑或音频处理。Gecko 通过内置扩展异步应用设置，早期脚本、后台线程和网络请求可能读取到原始值。选择模拟位置后网页可读取填写的坐标，应用不需要真实 GPS。WebRTC 仅中继需要网站支持 TURN。设置不会改变真实 IP 和物理显卡。部分服务会限制嵌入式浏览器登录。暂未提供独立代理、通用文件下载和文件选择。

环境内通过浏览菜单的「新标签页」打开页面，点击地址栏右侧的标签数量切换或关闭标签页。同一环境的标签页共用该环境的网站数据，切换时保留页面和历史。关闭最后一个标签页会回到空白起始页；退出环境会关闭标签页，但保留网站数据。标签页列表暂不跨进程恢复。

网页点击产生的新窗口会打开为标签页。Chromium 152 / 154 的旧接口只提供目标网址，因此这两个版本通过新标签页重新访问 HTTPS 目标，无法保留弹窗的 `window.opener` 或表单 POST；较新 Chromium、系统 WebView 和 Gecko 会接收原始新窗口。

## 构建和源码

主应用构建时从 Mozilla 仓库提取 GeckoView 152 接口作为编译依赖，主 APK 不打包 GeckoView 运行库。使用 JDK 25、Android SDK Platform 37.2、Build Tools 37.0.0 和 NDK 28.2.13676358。在项目根目录配置好 `ANDROID_HOME` 后执行以下命令。Windows PowerShell 请将 `./gradlew` 换为 `.\gradlew.bat`。

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest
./gradlew assembleRelease
./gradlew -Pengine=c158108 -Pabi=arm64-v8a assembleRelease
```

`engine` 可选 `base`、`c158108`、`c15818`、`c15696`、`c15498`、`c15282` 和 `g152` 至 `g162`。`abi` 可选 `arm64-v8a` 和 `x86_64`。不同构建共用输出路径 `app/build/outputs/apk/release/app-release-unsigned.apk`，下一次构建前请另存。使用同一密钥签名主应用和各版本的内核包，密钥不随源码分发。主程序使用 0.10.0，内核资源复用 0.3.0 和 0.4.0 的签名组件。自行发行需调整 [下载地址和文件名](app/src/standard/java/app/multishell/browser/Engines.kt)。内核包以 `MultiShell-0.3.0-Gecko-162.0-arm64-v8a.apk` 等名称另存，使用 [组件打包脚本](tools/pack-engine.ps1) 生成资源 ZIP。签名后、构建主程序前，按打包脚本输出更新[内核摘要表](app/src/standard/assets/engine-sha256.txt)。表中为 ZIP 内 engine.apk 的 SHA-256、两个空格和 ZIP 文件名。打包或重签内核后都要重新核对。主程序只分发轻量 APK。调试包使用不同包名，无法加载正式发布的内核包。

- [系统 WebView](app/src/main/java/app/multishell/browser/WebEngine.kt) 使用固定数据根目录，按环境的稳定 UUID 绑定独立 Profile，关闭页面时写入 Cookie。[内核管理](app/src/standard/java/app/multishell/browser/Engines.kt) 校验包名、版本、签名和架构。[内核存储](app/src/standard/java/app/multishell/browser/EngineStorage.kt) 比对主 APK 中的 SHA-256，写入只读文件，解压完成后一次性启用该版本。
- [运行进程](app/src/standard/java/app/multishell/host/EngineFactory.kt) 按环境 UUID 与内核版本分开持久存储数据。每次打开环境只加载一个版本，退出浏览时结束该进程并保留数据目录。显式重开环境时仅重置进程启动标记。[Chromium 渲染服务](app/src/standard/java/app/multishell/host/RendererService.kt) 使用 Android 隔离进程和只读文件描述符。主 APK 仅包含所需的加载代码。
- [会话资源](app/src/standard/java/app/multishell/browser/SessionResources.kt) 让已下载的旧组件加载新版自检页和配置脚本。Gecko 在启用模拟时会同时使用当前版本的资源包。资源保存在对应环境的私有目录，每次打开环境时更新，关闭时保留。已签名的引擎文件保持原样。
- [Chromium 版本适配](app/src/chromium/java/app/multishell/browser/OptionalEngine.kt) 使用 [Cefrium](https://cefrium.com/releases/) 的 libre 组件。[旧版适配](app/src/legacy/java/app/multishell/browser/OptionalEngine.kt) 单独绑定环境。上游 [0.8.9](https://codeberg.org/cefrium/cef-android/src/tag/v0.8.9)、[0.9.4](https://codeberg.org/cefrium/cef-android/src/tag/v0.9.4)、[0.21.0](https://codeberg.org/cefrium/cef-android/src/tag/v0.21.0)、[0.24.0](https://codeberg.org/cefrium/cef-android/src/tag/v0.24.0)、[0.23.0](https://codeberg.org/cefrium/cef-android/src/tag/v0.23.0) 源码、[LGPL 与 GPL](app/src/chromium/licenses)、[第三方许可](app/src/chromium/notices) 可供查阅。可通过替换 Gradle 依赖并重新构建、签名整套应用使用修改后的库。
- [Firefox 版本适配](app/src/extended/java/app/multishell/browser/OptionalEngine.kt) 使用 Mozilla GeckoView，遵循 [MPL 2.0](https://www.mozilla.org/MPL/2.0/) 和上游第三方许可。各版本的完整构建号见 [构建配置](app/build.gradle)。

### GeckoView 对应源码

下列构建号和源码链接来自每个 Mozilla 发布包的 Maven POM。

- [162.0.20261218144139](https://hg.mozilla.org/releases/mozilla-release/rev/b9752a64d66f3a56ba7c6ae2811da23650f41a50)
- [161.0.20261130185826](https://hg.mozilla.org/releases/mozilla-release/rev/7a5e357cc05ed44e67d9b67ab2b68a53af1df835)
- [160.0.20261116130455](https://hg.mozilla.org/releases/mozilla-release/rev/b1145b0710192f716be5f59f5b2dfeed650d5294)
- [159.0.20261102144711](https://hg.mozilla.org/releases/mozilla-release/rev/7b34a03a910d0385299f4a9f27aa585a786862d8)
- [158.0.20261021001945](https://hg.mozilla.org/releases/mozilla-release/rev/e4ce606692cd81e6898547e2edd7c552fefcbb04)
- [157.0.20261005135250](https://hg.mozilla.org/releases/mozilla-release/rev/737ec77d798755890b062aab541a90d6c75afd19)
- [156.0.20260921121718](https://hg.mozilla.org/releases/mozilla-release/rev/6f2c158dfc7e9693f880fad2510ceb51a158c069)
- [155.0.20260903215306](https://hg.mozilla.org/releases/mozilla-release/rev/5fdfd0092780e85643e2cddc0e1b590c8b9ef860)
- [154.0.20260824154132](https://hg.mozilla.org/releases/mozilla-release/rev/8b532c2140db30c193436254a61ce964e7d2a121)
- [153.0.20260810162159](https://hg.mozilla.org/releases/mozilla-release/rev/54be19de0e08edff0b797e55fd935dd3978b0a6d)
- [152.0.20260713164047](https://hg.mozilla.org/releases/mozilla-release/rev/68dfbca029f49cab85d965451998997141758306)
