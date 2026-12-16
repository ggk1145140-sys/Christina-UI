# 公开 Android 能力和兼容边界

- [MediaSessionManager](https://developer.android.com/reference/android/media/session/MediaSessionManager) 的其他应用会话读取要求已启用通知监听或受保护的权限。专辑封面、动作和导向以应用公开发布的数据为限。
- [Android 15 目标行为](https://developer.android.com/about/versions/15/behavior-changes-15) / [Android 16 目标行为](https://developer.android.com/about/versions/16/behavior-changes-16)：用系统 Insets 避免状态栏、挖孔和导航区；SDK 35 构建并不等于 Android 16 或 OriginOS 已验收。
- Android 15 软件模拟器适合验证应用进程、交互与基本系统组件，不适合推断真实耗电、高刷、原子岛碰撞及后台回收。
- 无权采样其他应用窗口时使用半透明渐变与边缘高光，不使用 MediaProjection 长期截屏。
