# MultiShell

在同一部 Android 手机上为个人、工作和测试账号分别保留登录状态。每个环境有独立的 WebView 配置、Cookie、网站存储和书签。

**Android 15 及以上 · Kotlin · Jetpack Compose · AndroidX WebKit**

**[下载 MultiShell v0.1.0 签名 APK（2.12 MiB）](https://github.com/Forever10kk/MultiShell/releases/download/v0.1.0/MultiShell-0.1.0.apk)** · [版本说明与 SHA-256 校验值](https://github.com/Forever10kk/MultiShell/releases/tag/v0.1.0)

<p align="center">
  <img src="docs/home.png" width="30%" alt="环境列表和快捷启动">
  <img src="docs/editor.png" width="30%" alt="设置环境图标、主页、UA 和网站权限">
  <img src="docs/check.png" width="30%" alt="离线检查 Cookie 和本地存储标记">
</p>

## 第一次使用

1. 打开「个人空间」或「工作空间」，也可以点「新建环境」。主页留空时显示本地起始页。
2. 在地址栏输入 HTTPS 网址，或输入关键词用必应搜索。点击星标可以把当前网址加入这个环境的书签。
3. 点击左上角方格或底部环境名称回到列表。切换时当前页面会关闭，网站的持久登录数据会保留，实际有效期由网站决定。
4. 在列表中点击环境右侧的「…」可以编辑、复制配置、自检、清除网站数据或删除环境。复制配置不会复制登录状态和书签。

## 检查隔离效果

在两个环境中分别打开「环境自检」，对比 **Cookie 标记** 和 **本地存储标记**。两组标记都应随环境而变。回到原环境再次打开，原来的两项标记应当保持不变。

自检页由应用在设备上提供，使用保留域名 `check.multishell.invalid`，不会将测试标记发送给服务器。自检需要 JavaScript。测试 Cookie 的过期时间为 365 天，本地存储标记保留到网站数据被清除。

## 配置和边界

- **浏览器特征**可选择系统 WebView 的手机标识、桌面标识或自定义 User-Agent。JavaScript 和第三方 Cookie 可以单独开关。第三方 Cookie 默认关闭，某些跨站登录需要手动开启。
- **隔离范围**覆盖各环境的 WebView 网站数据和应用内书签。不同环境共用设备和网络，IP、时区、语言、Canvas、WebGL 和硬件特征仍可能相同。修改 UA 不能保证网站将其识别为另一台设备。
- **网页兼容性**取决于系统 WebView。当前版本只打开 HTTPS 网页，一次浏览一个环境。暂不支持外部应用跳转、文件选择、下载管理、多标签和独立代理。部分登录服务会拒绝嵌入式 WebView。
- **本地数据**保存在应用私有目录，未提供云同步。书签保存完整网址，收藏时请留意网址中是否包含敏感参数。清除网站数据保留配置和书签，删除环境会同时移除它们。

## 构建

使用 JDK 17、Android SDK Platform 36 和 Build Tools 35.0.0。可用 Android Studio 打开项目，或配置 `ANDROID_HOME` 后从项目根目录运行随附的 Gradle Wrapper。

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest
./gradlew assembleRelease
```

在 Windows PowerShell 中将 `./gradlew` 换成 `.\gradlew.bat`。如 Windows 用户目录含中文且测试进程无法启动，可先把 `GRADLE_USER_HOME` 指向纯英文路径。

- 调试包生成在 `app/build/outputs/apk/debug/app-debug.apk`，包名带 `.debug` 后缀。
- 发布包生成在 `app/build/outputs/apk/release/app-release-unsigned.apk`，需使用自己的密钥签名后安装。签名密钥不随源码分发。
- 设备测试需要已连接的 Android 15+ 测试设备或模拟器。测试覆盖环境管理、地址替换、书签、Cookie、本地存储和自定义 UA。建议在专用测试设备上运行。

## 实现

启动页面前，应用检查 WebView 的多配置支持。缺少这项能力时会提示更新系统 WebView 并阻止打开网页。可以在首页右上角查看内核版本和兼容性。

每个环境都分配独立的 UUID。应用在新建 WebView 后立即调用 [WebViewCompat.setProfile](https://developer.android.com/reference/androidx/webkit/WebViewCompat#setProfile(android.webkit.WebView,java.lang.String))，改名时保留原标识。清除数据时会分配新标识。如果旧配置还在内存中，[ProfileStore.deleteProfile](https://developer.android.com/reference/androidx/webkit/ProfileStore#deleteProfile(java.lang.String)) 可能无法立即执行，应用会在下次进程启动时重试清理。

| 文件 | 职责 |
| --- | --- |
| [Profiles.kt](app/src/main/java/app/multishell/browser/Profiles.kt) | 环境、配置校验、书签和本地持久化 |
| [WebEngine.kt](app/src/main/java/app/multishell/browser/WebEngine.kt) | 绑定 WebView 配置、网站权限和数据清理 |
| [Browser.kt](app/src/main/java/app/multishell/browser/Browser.kt) | 地址栏、页面导航和 WebView 生命周期 |
| [check.html](app/src/main/assets/check.html) | 离线隔离自检和浏览器特征展示 |
