# Android 运行与兼容性记录

## 交付构建

- 发布配置：包名 `studio.guoug.christina`、版本 1.0、版本码 100、JDK 17、compileSdk / targetSdk 35、minSdk 31。签名与 ZIP 对齐验证通过。正式包未打包密钥。
- 正式包只包含获批的透明 2D 立绘、独立高分辨率壁纸角色、70 张透明动作帧（10 个状态）及四套主题背景；无旧 3D 帧、GLB 或 3D 开启标记。桌宠默认 96 dp，可调 66–168 dp。dp 是 Android 逻辑尺寸，截图像素与屏上实测尺寸因显示缩放而异。
- APK 静态检查通过：没有互联网权限、全盘文件、全量应用可见性、定位、麦克风或通讯录权限；实际声明了双前台悬浮服务、通知监听、原生壁纸和桌面小组件入口。
- Android 15/API 35 x86_64 软件模拟器已对集成候选包完成安装、主界面启动、截图及 Android instrumentation。26 项测试通过，覆盖四套主题读取、尺寸和路径校验、编辑器图片/进度条/白名单动作主题回读、旋转图层命中、启动器布局备份、SVG 防护和真实 RemoteViews 实例化。此轮功能测试不等于在 vivo 对最后一份 APK 的全量验收；真实通知、媒体、原生桌面及续航仍按实测范围分别标注。

## Android 16 官方 SDK 补充核实

来自官方 Android SDK 仓库的 `platform-36-ext19_r01.zip`（66,057,671 字节，仓库 SHA-1 `52e240c229cf2ad561ee262ebdfff266e180c585`）通过校验。以其 `android.jar` 对完整源码进行资源链接和 Java 编译通过；该操作没有把发布 targetSdk 提升到 36，也不是 API 36 模拟器或 OriginOS 的运行测试。

- 官方 API 36 SDK 证实 `NotificationManager.canPostPromotedNotifications()`、`Notification.FLAG_PROMOTED_ONGOING` 在公开 SDK。所下载平台的 `Notification.Builder` 公开桩没有同名推广 setter，故改用 [Google 明文记录的通知字段](https://developer.android.com/reference/android/app/Notification#EXTRA_REQUEST_PROMOTED_ONGOING) 请求资格，保留普通系统倒计时通知降级。
- 只有用户自建、正在计时且明确开启系统推广的通知才会请求 [Live Update](https://developer.android.com/develop/ui/views/notifications/live-update)。系统和 OEM 决定是否推广；未声称已经在 OriginOS 原子岛显示，也不会通过读取私有接口争取推广。
- 发布维持已经实际测试的 API 35 构建。提升 targetSdk 36 需另做 [Android 16 行为变更](https://developer.android.com/about/versions/16/behavior-changes-16) 回归，无需为当前可选通知能力贸然提档。

## 原生恢复途径

在「美化 → 灵动岛和桌宠」可以分别启动或关闭悬浮模块，也可从服务通知停止。撤销悬浮窗授权时，监听会移除窗口，不需要强杀应用。默认不选择 Christina Launcher，若用户主动选用了它，可在 Android 默认应用设置把主屏幕切换回原生桌面。锁屏保留系统原有认证。动态壁纸由 Android 预览与确认页应用，可在系统壁纸设置恢复。
