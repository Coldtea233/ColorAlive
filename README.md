# ColorAlive

**从息屏到桌面，让同一张照片连贯呈现**

ColorAlive 是面向 ColorOS 的 LSPosed 动态壁纸模块，基于 OpenAlive 的照片壁纸功能，将自选照片贯穿到息屏、锁屏和桌面。原项目见 [Maga-King/OpenAlive](https://github.com/Maga-King/OpenAlive)。

## 动态演示

<p align="center">
  <img src="docs/showcase/wallpaper-demo.gif" width="280" alt="真机演示：紫色启航球体在息屏、锁屏和桌面之间展开与收拢">
  <br>
  <strong>息屏 · 锁屏 · 桌面</strong><br>
  <sub>启航效果的真机转场</sub>
</p>

## 界面预览

### 壁纸库

<table align="center">
  <tr>
    <th>流光平铺 · COUI</th>
    <th>紧凑瀑布 · Material</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/showcase/library-carousel.jpg" width="228" alt="COUI 深色模式下横向陈列的壁纸卡片及底部反光"></td>
    <td align="center"><img src="docs/showcase/library-waterfall.jpg" width="228" alt="Material 亮色模式下三列排列的壁纸缩略图"></td>
  </tr>
</table>

### 编辑与设置

<table align="center">
  <tr>
    <th>三态编辑</th>
    <th>息屏位置</th>
    <th>外观设置</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/showcase/wallpaper-editor.jpg" width="160" alt="壁纸编辑页的三态预览、取样区域与模糊半径设置"></td>
    <td align="center"><img src="docs/showcase/aod-position.jpg" width="200" alt="拖动启航球体调整息屏位置，并通过中轴线居中吸附"></td>
    <td align="center"><img src="docs/showcase/settings.jpg" width="200" alt="显示模式、主题、界面风格、莫奈取色和各息屏样式的位置设置"></td>
  </tr>
</table>

## 功能

- 添加多套照片壁纸，并在应用内切换当前壁纸
- 按屏幕比例裁切、双指缩放、拖动、复位和重新裁切
- 流光平铺、紧凑瀑布和宽松瀑布三种主页陈列方式
- 息屏、锁屏和桌面三态预览
- 启航、留光、星月、轻启、山脉和银河等息屏效果
- 息屏效果位置预览与拖动调整，支持独立位置
- 启航支持息屏后持续旋转，默认在息屏后约 1 秒内缓动停转
- COUI 和 Material 界面风格，支持浅色、深色、跟随系统和 Monet 动态取色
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

1. 安装 ColorAlive（包名 `org.coloralive`），并授予 Root 权限。
2. 在 LSPosed 中启用 ColorAlive，勾选系统框架（`android`）、系统界面（`com.android.systemui`）和壁纸与个性化（`com.oplus.wallpapers`）。
3. 打开 ColorAlive，点右下角的「+」从相册添加照片，裁切后保存。
4. 点「设为系统壁纸」，在系统界面完成首次绑定。之后可以在 ColorAlive 内直接应用其他壁纸。

修改作用域后，可以在主页右上角重启 LSP 作用域。系统框架作用域的变化仍需要重启设备。

## 构建

项目固定使用以下工具链：

- Gradle Wrapper 9.6.0
- Android Gradle Plugin 9.4.1
- AGP 内置 Kotlin，Compose Compiler 2.4.20
- JDK 25
- Android SDK 37.1
- Build Tools 37.0.0
- NDK 29.0.14206865
- Rust 1.96.0

在 Windows 上请从纯 ASCII 路径构建，并确保 `JAVA_HOME`、`ANDROID_HOME` 和 Rust 工具链已配置。

```sh
rustup target add aarch64-linux-android
bash gradlew :app:testDebugUnitTest :app:assembleDebug
```

Windows 使用 `.\gradlew.bat` 执行同样的 Gradle 任务。Debug APK 位于：

```text
app/build/outputs/apk/debug/app-debug.apk
```

连接已开启 USB 或无线调试的设备后，可用 `:app:installDebug` 构建并安装调试包。签名构建和真机验收见 [BUILD.md](BUILD.md)。

## 项目结构

- `app/src/main/kotlin/org/coloralive/` Compose 页面、COUI-Kit UI、设置和壁纸库
- `app/java/org/coloralive/` WallpaperService、ColorOS Hook、Root/LSP 通信和数据层
- `app/assets/` 保留的照片渲染、遮罩和息屏预览资源
- `app/AndroidManifest.xml` 和 `app/res/` Android 清单、图标和预览资源
- `native/` Rust/GLES 照片壁纸渲染层
- `tests/` 原生渲染、ColorOS 状态和动画时序测试
- `tools/` 资源导入与验收辅助脚本

每套壁纸的原图、缩略图和独立配置保存在应用私有目录。壁纸服务通过本地状态通道读取当前激活 ID 和配置，应用内切换不需要再次打开系统选择器。

## 许可

项目代码使用 [MIT License](LICENSE)，并保留 OpenAlive 原项目的版权声明。第三方组件和资源来源见 [THIRD_PARTY.md](THIRD_PARTY.md)。
