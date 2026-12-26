# MultiShell 0.9.0 环境隔离测试

在 Android 17（API 37）x86_64 模拟器上，使用同一内核、同一来源交替进入两个环境。共 76 次进入。每类存储均记录到 76 个不同的随机标记。重开时没有读到上次的测试记录。

| 内核 | 每轮顺序 | 轮数 | 进入次数 |
| --- | --- | ---: | ---: |
| 系统 WebView 145.0.7632.218 | A → B → A → B | 3 | 12 |
| Chromium 152.0.7977.82、154.0.8037.98、156.0.8078.96、158.0.8127.18、158.0.8127.108 | A → B → A → B | 每版 1 轮 | 20 |
| Firefox · Gecko 152.0 至 162.0 | A → B → A → B | 每版 1 轮 | 44 |

## 复现与检查

1. 打开环境 A 的自检，记下 Cookie、Local Storage、IndexedDB 三项标记。点「重新检测」时，同次浏览的标记应不变。
2. 返回环境列表，用同一内核打开 B。检查标记和配置。保持 B 打开，强制停止应用。
3. 重启应用，进入 A。确认 A 读不到 B 的数据，也读不到第一次打开 A 写入的数据。退出 A 后再次进入 B。
4. 比较四次的实际读数和标记。切换环境后不应出现其他环境的历史条目。

第一版清理代码只轮换 WebView 的 Profile 并删除旧 Profile。在 B 被强制停止后，重开的 A 曾读到 B 的 Local Storage 和 IndexedDB。两次的额外测试值都是 `cd207d76`，但 Cookie 不同。随后在初始化 WebView 前为每个进程选择新目录，在进程内再按每次进入分配 Profile。上述表格中的系统 WebView 结果来自修复后的三轮复测。

## 同一内核下的网页读数

以下是 Chromium 154 的实测值。设备模板配合地区、定位、WebRTC 和 WebGL 选项使用。各版本均核对了 15 项差异，包括下表列出的 13 项、navigator.languages 和 UTC 偏移量。

| 网页读数 | 环境 A | 环境 B |
| --- | --- | --- |
| User-Agent 设备段 | Android 15 · Pixel 9 | X11 · Linux x86_64 |
| navigator.platform | Linux armv8l | Linux x86_64 |
| CPU 线程数 | 8 | 4 |
| 设备内存 | 8 GB | 4 GB |
| 最大触控点 | 5 | 0 |
| 设备像素比 | 2.625 | 1 |
| 网页语言 | ja-JP | de-DE |
| 时区 | Asia/Tokyo | Europe/Berlin |
| 网页定位 | 35.68, 139.69 | 52.52, 13.4 |
| 屏幕尺寸 | 412 × 915 | 1366 × 768 |
| WebRTC | 禁用或不可用 | 仅中继 |
| 图形厂商 | Qualcomm | ARM |
| 渲染器 | Adreno (TM) 750 | Mali-G715 |

## 实测标记节选

| 内核 | 操作 | Cookie | Local Storage | IndexedDB |
| --- | --- | --- | --- | --- |
| Chromium 154 | A 首次 | 61F0CC3F-BA2B | 16A8B6FA-1330 | CBF4D9C8-3D22 |
| Chromium 154 | B 首次 | D64009E3-9D0E | 9D4EE5E1-4435 | 3415AA27-8A2B |
| Chromium 154 | A 重开 | 899B7070-BD80 | CFA7F1BF-B7C7 | 611A0503-4A8C |
| Chromium 154 | B 重开 | 28769D39-DE50 | E3FF2732-8FD1 | CDDDD5F4-73EA |
| 系统 WebView | A 首次 | FEE64843-D7AC | 69145ABC-E316 | 34B2F3EB-599A |
| 系统 WebView | B 首次 | D869EA16-A6C0 | 29FF6FEE-D80B | C8ACAE99-B429 |
| 系统 WebView | A 重开 | 5D9C885E-0191 | 19CD9780-E94D | 4A69DFB6-F8D8 |
| 系统 WebView | B 重开 | CDDD9226-CE1C | DDAC61C9-73C5 | B72194DC-5246 |

## 轻量版手动复核

以下是另一次使用 Chromium 154 的复测，从左到右为首次打开 A、进入 B、在 B 中强制停止应用后重新进入 A。第一张截图后给 A 的自检页加了书签。B 中的星标为空，重新进入 A 后星标仍在，三项存储标记都已改变。

<p align="center">
  <img src="visit-a.png" width="30%" alt="首次进入 A 的存储标记">
  <img src="visit-b.png" width="30%" alt="B 有自己的存储标记且未收藏此页">
  <img src="visit-a-reopened.png" width="30%" alt="重新进入 A 时保留星标并重建存储">
</p>

## 测试范围

- 使用带本地测试页的测试构建和已签名的原版内核组件。测试页实际调用浏览器接口，额外写入合成数据，再从渲染画面读取结果。测试工具没有放入正式 APK。
- 每一轮中，WebView 均使用同一保留域名。独立内核使用同一回环主机和端口，仅请求路径发生变化。每次首次加载检查 history.length 为 1、history.state 为空、sessionStorage 中没有上次的记录。测试另外写入一条 IndexedDB 记录和本地存储值，核对新会话无法读到旧值。
- 没有使用真实账号，也没有在小米 14 真机上测试。网站可以在服务器端按账号同步记录。网页自检无法证明网站看到的全部特征均不同，设备 IP、部分硬件特征和同一内核的版本号仍可能相同。
