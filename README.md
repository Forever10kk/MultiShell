# MultiShell

在 Android 15 及以上设备上为工作、个人和测试账号建立独立浏览环境。环境分别保留登录状态和书签，可以指定实际的内核版本、系统标识和网页显示设置。

**0.4.0 支持 16 个独立内核版本**，另可使用系统 WebView。轻量 APK 不含独立内核。可在应用内按版本下载，也可导入本地 ZIP。原有 4 个内核组件可继续使用。

**[下载 MultiShell v0.4.0 轻量版](https://github.com/Forever10kk/MultiShell/releases/download/v0.4.0/MultiShell-0.4.0.apk)** · [发布说明与校验值](https://github.com/Forever10kk/MultiShell/releases/tag/v0.4.0)

<p align="center">
  <img src="docs/home.png" width="30%" alt="环境首页">
  <img src="docs/engines.png" width="30%" alt="内核下载和版本选择">
  <img src="docs/editor.png" width="30%" alt="环境的内核、系统和 UA">
</p>

## 在应用内选择和安装内核

1. 安装轻量版。已有用户可以直接覆盖升级，保留已保存的环境和书签。轻量版不捆绑浏览器内核，默认使用支持多配置的系统 WebView。
2. 在首页右上角打开「内核管理」，选择内核类型和版本。Firefox 可按大版本号搜索。
   - 点「下载」即可获取匹配当前设备架构的组件。新增的 12 个版本位于 [0.4.0 内核资源区](https://github.com/Forever10kk/MultiShell/releases/tag/engines-0.4.0)，原有的 Chromium 158 两个版本和 Gecko 161、162 仍位于 [0.3.0 内核资源区](https://github.com/Forever10kk/MultiShell/releases/tag/engines-0.3.0)。
   - 若需离线安装，将对应架构的 ZIP 复制到手机，点「从本地导入 ZIP」，选中页面上显示的文件名，无需解压。大多数手机使用 `arm64-v8a`，请以管理页显示的架构为准。
   - 请保持在当前页面直至操作完成。应用会校验包名、签名、组件版本和架构对应的内核库。
3. 按 Android 提示允许 MultiShell 安装应用，返回后点「确认安装」。完成后可以撤销安装权限。每个版本是独立安装包，没有单独的桌面图标。多个版本可以同时保留。
4. 在「新建环境」或「… → 编辑环境 → 基本设置」选择内核和版本，保存即可使用。在环境中选择未安装的版本也能进入内核管理页。
5. **User-Agent 无需手填**。默认自动匹配，也可从列表选择 Windows、macOS、Linux、Pixel、Galaxy、iPhone 或 iPad。选择设备预设时会同步更新系统。修改操作系统后 UA 回到自动匹配。旧环境中有效的自定义值可以继续使用。

| 网页内核 | 可选版本 | 说明 |
| --- | --- | --- |
| 系统 WebView | 由 Android 提供 | 无需下载，需支持独立 Profile |
| Chromium | 158.0.8127.108、158.0.8127.18、156.0.8078.96、154.0.8037.98、152.0.7977.82 | Cefrium 独立 Chromium 内核，不依赖手机预装 Chrome |
| Firefox · Gecko | 152.0 至 162.0，每个大版本均可选 | 使用 Mozilla GeckoView |

Chromium 是 Google Chrome 所用的开源浏览器项目。这里下载的是基于 Chromium 的内核包，未包含 Google Chrome 应用或其专有功能。版本列表仅包含已为 MultiShell 构建的版本，不接受任意第三方 APK。**旧版本可能缺少安全修复，仅供兼容性测试**。使用账号时请优先选择及时更新的内核。

Chromium 152 和 154 的旧版 SDK 仅有单一存储空间。**这两个版本各自只允许一个环境使用**，其他环境不能读取其数据。仅切换版本不会解除绑定。需要重新分配时，可在原环境清除网站数据，或只卸载相应内核组件。清除原环境会同时清除其在其他版本中的网站数据。旧版的第三方 Cookie 由内核管理，部分网页设置在加载结束后生效。需要同版本多环境时请选择 Chromium 156 以上或 Gecko。

## 独立数据与自检

在两个环境中打开「环境自检」，比较 Cookie 和本地存储标记。两组标记应随环境而变。重新进入同一环境、同一内核版本时，原有标记应保持不变。WebView 使用应用拦截的保留域名，独立内核使用仅监听本机回环地址的自检服务。自检需要 JavaScript，无需联网。

- 各版本拥有自己的存储空间，切换到首次使用的版本需要重新登录。书签属于环境，切换内核后仍可使用。v0.2.0 内置 Gecko 的网站数据不会自动迁入独立内核包。WebView 继续使用原环境标识。
- 环境管理支持编辑、复制配置、清除数据、删除。复制不带登录状态和书签。清除会更换存储标识并请求各已安装内核清理旧数据。卸载某个版本的内核包会移除其所有环境的网站数据。若要移除全部本地数据，也请卸载独立内核包。
- 主页留空显示起始页。地址栏可打开 HTTPS 网址或用必应搜索。点星标收藏，点左上角方格返回。一次只浏览一个环境，登录有效期由网站决定。书签保存完整网址，请留意敏感参数。没有云同步。

<p align="center">
  <img src="docs/ua.png" width="30%" alt="User-Agent 设备预设">
  <img src="docs/region.png" width="30%" alt="语言、时区、位置与分辨率">
  <img src="docs/privacy.png" width="30%" alt="WebRTC 与 WebGL 设置">
</p>

## 其他配置

| 选项 | 内容 |
| --- | --- |
| 操作系统 | 设备默认、Windows、macOS、Linux、Android、iOS。改变网页看到的标识和布局，手机仍运行 Android |
| 地区与显示 | 网页语言、中文或英文界面、可搜索的时区、禁止定位或预设城市和自定义经纬度、预设和自定义 CSS 分辨率 |
| 隐私与图形 | WebRTC 默认、仅中继或禁用，WebGL 默认、仅 WebGL 1、禁用或自定义厂商和渲染器，JavaScript 和第三方 Cookie 开关 |

首页可切换中英文。环境内的界面语言控制该环境的浏览器控件和自检页。网页可能按账号或网络地区选择内容语言。分辨率以 CSS 像素设置。网页默认铺满手机窗口，点击位置直接对应显示位置。设定分辨率后，网页可读取所选屏幕尺寸。在浏览器右上角的「… → 预览设定分辨率」中可切到等比例预览，再点「适应手机窗口」恢复。实际视口可能受内核取整和页面缩放影响。

页面模拟依赖 JavaScript。Gecko 通过内置扩展异步应用设置，早期脚本、后台线程和网络请求可能读取到原始值。选择模拟位置后网页可读取填写的坐标，应用不需要真实 GPS。WebRTC 仅中继需要网站支持 TURN。设置不会改变真实 IP 和物理显卡。部分服务会限制嵌入式浏览器登录。暂未提供多标签、独立代理、通用文件下载和文件选择。

## 构建和源码

使用 JDK 25、Android SDK Platform 37.2 和 Build Tools 37.0.0。在项目根目录配置好 `ANDROID_HOME` 后执行以下命令。Windows PowerShell 请将 `./gradlew` 换为 `.\gradlew.bat`。

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest
./gradlew assembleRelease
./gradlew -Pengine=c158108 -Pabi=arm64-v8a assembleRelease
```

`engine` 可选 `base`、`c158108`、`c15818`、`c15696`、`c15498`、`c15282` 和 `g152` 至 `g162`。`abi` 可选 `arm64-v8a` 和 `x86_64`。不同构建共用输出路径 `app/build/outputs/apk/release/app-release-unsigned.apk`，下一次构建前请另存。使用同一密钥签名主应用和各版本的内核包，密钥不随源码分发。主应用和新增组件使用 0.4.0，原有四个组件继续使用 0.3.0。自行发行需调整 [下载地址和文件名](app/src/standard/java/app/multishell/browser/Engines.kt)。内核包以 `MultiShell-0.3.0-Gecko-162.0-arm64-v8a.apk` 等名称另存，使用 [组件打包脚本](tools/pack-engine.ps1) 生成资源 ZIP。资源只包含独立组件和校验信息，主程序发布页只分发轻量 APK。调试包使用不同包名，无法加载正式发布的内核包。

- [系统 WebView](app/src/main/java/app/multishell/browser/WebEngine.kt) 在加载前绑定独立 Profile。[独立内核入口](app/src/pack/java/app/multishell/browser/EngineActivity.kt) 通过签名权限限制调用。不同版本使用不同包名，支持多环境的版本在内核包内通过独立配置标识分开存储。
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
