# ColorAlive

ColorAlive 是面向 ColorOS 的 LSPosed 动态壁纸模块，将自选照片贯穿到息屏、锁屏和桌面。

项目地址：[Coldtea233/ColorAlive](https://github.com/Coldtea233/ColorAlive)

## 功能

- 添加多套照片壁纸，并在应用内切换当前壁纸
- 按屏幕比例裁切、双指缩放、拖动、复位和重新裁切
- 流光平铺、紧凑瀑布和宽松瀑布三种主页陈列方式
- 息屏、锁屏和桌面三态预览
- 启航、留光、星月、轻启、山脉和银河等息屏效果
- 息屏效果位置预览与拖动调整，支持独立位置
- 息屏后持续旋转开关与 1 秒缓动停转
- COUI-Kit 组件、背景模糊、主题模式和 Monet 动态取色
- LSP、ROOT、系统壁纸绑定状态显示
- ColorOS 17 连贯息屏动画与系统界面 Hook

## 运行环境

- Android 12 及以上
- arm64-v8a
- ColorOS 17 为主要适配目标
- Root
- LSPosed
- 系统全景息屏能力

ColorAlive 依赖 ColorOS 的系统壁纸、SystemUI 和息屏接口。其他 Android 系统可能只能使用照片壁纸和基础预览。

## LSPosed 配置

安装后在 LSPosed 中启用 ColorAlive，作用域至少包含：

- 系统框架
- 系统界面
- 壁纸与个性化（`com.oplus.wallpapers`）

首次使用时，从系统动态壁纸选择器将 ColorAlive 应用到桌面或桌面与锁屏。完成首次绑定后，可直接在 ColorAlive 内切换已保存的壁纸。

修改作用域后，可以在主页右上角重启 LSP 作用域。系统框架作用域的变化仍需要重启设备。

## 构建

项目固定使用以下工具链：

- Gradle Wrapper 9.6.0
- Android Gradle Plugin 9.4.1
- Kotlin 2.4.20
- Compose Compiler 2.4.20
- JDK 25
- Android SDK 37.1
- Build Tools 37.0.0
- NDK 29.0.14206865
- Rust 1.96.0

在 Windows 上请从纯 ASCII 路径构建，并确保 `JAVA_HOME`、`ANDROID_HOME` 和 Rust 工具链已配置。

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Debug APK 位于：

```text
app/build/outputs/apk/debug/app-debug.apk
```

正式签名构建需要设置 `OPENALIVE_KEYSTORE`、`OPENALIVE_STORE_PASSWORD` 和 `OPENALIVE_KEY_ALIAS`。

```powershell
.\gradlew.bat :app:assembleRelease
```

本地工作区可以使用 `debug-local.ps1` 完成编译、安装、启动应用和日志抓取。该脚本按设备环境生成，不随仓库提交。

## 项目结构

- `app/src/main/kotlin/org/coloralive/` Compose 页面、COUI-Kit UI、设置和壁纸库
- `app/java/org/coloralive/` WallpaperService、ColorOS Hook、Root/LSP 通信和数据层
- `app/assets/` 保留的照片渲染、遮罩和息屏预览资源
- `app/res/` Android 清单、图标、壁纸服务和预览资源
- `native/` Rust/GLES 照片壁纸渲染层
- `tests/` 原生渲染、ColorOS 状态和动画时序测试
- `tools/` 资源导入与验收辅助脚本

每套壁纸的原图、缩略图和独立配置保存在应用私有目录。壁纸服务通过本地状态通道读取当前激活 ID 和配置，应用内切换不需要再次打开系统选择器。

## 许可

ColorAlive 自实现代码使用 MIT License。COUI-Kit、Jetpack Compose、AndroidX、Xposed API 和随项目保留的第三方资源遵循各自上游许可，详见 [THIRD_PARTY.md](THIRD_PARTY.md)。
