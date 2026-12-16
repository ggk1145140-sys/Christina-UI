# Christina UI 1.0 · 编译与签名

- 工程入口：本目录的 `settings.gradle`，模块 `:app`。
- 工具链：JDK 17、Gradle 8.9、Android Gradle Plugin 8.7.3、Android SDK Platform 35。应用 `minSdk=31`（Android 12），`targetSdk=35`，应用 ID `studio.guoug.christina`，版本号 100 / 1.0。
- 界面使用原生 Android View / Canvas + Java 17；运行时没有第三方 Android 依赖、帐号或后端。使用原生实现是为了离线可重建，并保留公开系统组件及可访问的原生控件。

## Android Studio / Gradle

安装 Android SDK Platform 35 并选择 JDK 17，打开本项目根目录。首次同步需要下载 Gradle 发行包和 AGP；已有缓存可加 `--offline`。

```bash
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w studio.guoug.christina.test/studio.guoug.christina.ChristinaSmokeInstrumentation
```

调试包由 Android Gradle 插件使用本机调试证书签名。调试包不能覆盖不同证书签名的交付包。卸载旧包再安装会丢失本机内部数据，先用应用的主题导出备份。

## 无 Gradle 缓存时的本地签名构建

`tools/build-local.sh` 使用 Android SDK Build Tools 34.0.0（或由 `ANDROID_BUILD_TOOLS` 指定的兼容版本）中的 aapt2、D8、zipalign 和 apksigner。它不联网，不内置密钥或密码。

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_SDK_ROOT=/path/to/android-sdk
export CHRISTINA_KEYSTORE=/secure/location/release.p12
export CHRISTINA_KEY_ALIAS=christina
# 从自己的安全凭据管理器设置环境变量 CHRISTINA_KEYSTORE_PASS。
./tools/build-local.sh --with-test
```

生成 `build/local/Christina_UI_V1.0.apk`。带 `--with-test` 时另生成同证书的 `Christina_Smoke.apk`，它仅用于验证，不应交付给普通用户。Android 12 以上可验证本构建的 v3 签名。当前交付证书的 SHA-256 指纹为：

`ACAE263E263CB515A1E2773FB88765EB0CFD748389A78FD8ABAD9CBF55CE03BA`

未来若要直接覆盖安装，应用 ID 要保持一致、版本码递增，并使用同一签名证书或支持的正式签名轮换流程。签名密钥和密码未写入源码或公开打包。若由 GuouG Studio 自行接手发行，应先确定并离线备份自己的正式密钥；使用新的证书时不能直接覆盖这次的包。

运行 `apksigner verify --verbose --print-certs APK` 和 `zipalign -c 4 APK` 可自行核验证书与对齐。编译与签名通过不等于已完成 vivo 真机验收。
