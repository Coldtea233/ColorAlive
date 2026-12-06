# 构建与验收

## 工具链

- Gradle Wrapper 9.6.0，AGP 9.4.1，AGP 内置 Kotlin，Compose 编译器插件 2.4.20。
- 使用 JDK 25 运行 Gradle，应用 Java 字节码目标为 17。
- Android SDK Platform 37.1，Build Tools 37.0.0，NDK 29.0.14206865。应用 `minSdk = 31`、`targetSdk = 35`，只打包 `arm64-v8a`。
- Rust 1.96.0，由 `rust-toolchain.toml` 固定。安装 `aarch64-linux-android` 目标。
- COUI-Kit 固定使用 Maven Central 的 `io.github.itoseo:coui:0.0.1-alpha24`。Xposed API 82 仅在编译期使用。

Windows 请从纯 ASCII 路径构建。设置 `JAVA_HOME`、`ANDROID_HOME`，并将 `cargo` 加入 `PATH`。

```sh
rustup target add aarch64-linux-android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Windows 使用 `gradlew.bat`。APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

正式签名从 `OPENALIVE_KEYSTORE`、`OPENALIVE_STORE_PASSWORD` 和 `OPENALIVE_KEY_ALIAS`（默认 `development`）读取。ColorAlive 使用独立包名 `org.coloralive`，首次安装需要启用相应的 LSPosed 模块并重新选择动态壁纸。

```sh
./gradlew :app:assembleRelease
```

## 模块与数据

`app/src/main/kotlin/` 是 Compose 界面。Gradle 直接使用现有 `app/java/`、`app/assets/`、`app/res/` 和 `app/AndroidManifest.xml`。`native/` 通过 Cargo 和 Gradle 生成 `libalive_clean.so`。

SQLite 保存条目配置和当前版本。原图、裁切图、缩略图保存在应用私有目录。旧版支持的 `scene` 配置在数据库创建时迁移。应用切换后经 `SceneProvider` 通知已运行的壁纸服务与 SystemUI，重新创建表面时读取持久化状态。

## 真机验收

1. 从图库添加两张照片。分别编辑与复位裁切，重启应用后检查独立配置。
2. 首次进入系统选择器取消，确认没有改变激活项。再次设置桌面与锁屏，之后在图库连续应用不同条目，确认无需再次打开选择器。
3. 杀掉应用进程、重启 SystemUI 或重启设备，检查实际壁纸和三态预览。避免在仅绑定桌面的设备上将锁屏误报为已绑定。
4. 在 ColorOS 17 分别验证普通唤醒、息屏指纹解锁和快速反复熄屏。检查调整「启航」位置只影响息屏镜头，打开停转开关后不再持续提交旋转帧。
5. 用 `apksigner verify` 验证签名，检查 APK 仅含 ColorAlive 壁纸服务、保留的动态资源和 arm64 渲染库。
