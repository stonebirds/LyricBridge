# LyricBridge

面向 ESP32-S3 音乐屏的 Android 伴侣 App。读取第三方播放器的歌曲与播放进度，匹配歌词，通过 BLE 或局域网 Wi-Fi 同步到屏幕，并逐步支持主题、双向控制及小智 AI 联动。

## 从这里继续开发

**先阅读 [项目方案与交接记录](docs/PROJECT_HANDOVER.md) 和 [协作规则](AGENTS.md)。**

交接记录包含已确认需求、播放器测试反馈、硬件配置、V0.1 范围、版本路线、技术边界和下一步。每次开发都需要维护它。

## 当前状态

- Android 已实现媒体会话读取、本地 LRC 导入、LRCLIB 在线歌词和珊瑚橙屏幕预览。
- Android 已加入扫码、附近 BLE 搜索、局域网搜索及手动地址。Wi-Fi 配对握手已实现，设备端真实扫码与配对待实机验证。
- [V0.1 实施计划](docs/task/2026-11/v0.1-implementation.md) 跟踪 BLE 短码、歌词上屏和小智界面切换。
- 外部 App 的兼容测试结果不代表 LyricBridge 已完成相应功能。
- 小智固件源码与完整硬件交接资料尚未纳入本仓库。

## 换电脑使用

```sh
git clone https://github.com/stonebirds/LyricBridge.git
cd LyricBridge
```

1. 使用 Android Studio 打开克隆后的工程。
2. 使用兼容当前 AGP 的 JDK 17，并安装 Android SDK 36。
3. 根据本机 SDK 位置生成 local.properties，完成 Gradle 同步。
4. 阅读交接记录后继续；固件开发需要另行获取完整的小智源码与自定义改动。

Android 最低版本为 8.0（API 26），包名为 `com.leefly.lyricbridge`。JVM 编译目标当前为 11，与运行 Gradle 所用的 JDK 17 是不同配置。

不要复制或提交本机 local.properties、构建缓存、凭据和签名文件。
