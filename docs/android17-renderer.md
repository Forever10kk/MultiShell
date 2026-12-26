# Android 17 上的 Chromium 首次导航回归测试

用签名的轻量版和应用内的 Chromium 组件测试。调试版的包名不同，常规界面测试使用系统 WebView，无法覆盖这个问题。

## 操作步骤

1. 在 Android 17（API 37）测试设备上安装 v0.8.0。下载或导入 Chromium 154.0.8037.98，给一个专用测试环境选用该版本。
2. 从空白页点顶部地址栏，输入 `example.com`，只按一次软键盘的「前往」。检查网页正文是否可见，是否意外返回列表。
3. 从环境列表直接点该环境的「环境自检」，全程不使用键盘。检查自检页能否显示实际内核版本和检测结果。
4. 用同一签名的新版轻量 APK 覆盖安装，保留原环境和已下载的内核。重复上面两步，再从空白页输入搜索词，按一次「前往」，确认搜索结果可见。
5. 切换到 Chromium 152.0.7977.82，重复网址和自检两项。用 Android 15 和 16 分别验证旧系统上的自检。

## 判断结果

v0.8.0 在 Android 17 上使用 Chromium 154 时，以上两条入口均可触发运行进程崩溃。日志中可见 `Chrome_ProcessLauncherThread` 报 `NameNotFoundException`，缺少的组件为 `org.chromium.content.app.NativeOnlySandboxedProcessService0`。

从 v0.8.1 起，Android 17 及以上的 Chromium 152 和 154 使用主应用已注册的隔离渲染服务。用 `adb logcat -v time ShellRuntime:I AndroidRuntime:E "*:S"` 检查本次启动的输出。应看到对应内核的 `Loading c15498` 或 `Loading c15282`，随后出现 `Bound isolated renderer`。还需确认页面完成渲染，且没有新的运行进程崩溃。

| x86_64 模拟器 | 轻量版 | Chromium | 实测结果 |
| --- | --- | --- | --- |
| Android 17 | 0.8.0 | 154 | 网址和自检均触发崩溃 |
| Android 17 | 0.8.1 | 154 | 网址、搜索和自检通过 |
| Android 17 | 0.8.1 | 152 | 网址和自检通过 |
| Android 16 | 0.8.1 | 152 | 自检通过 |
| Android 15 | 0.8.1 | 154 | 自检通过 |
