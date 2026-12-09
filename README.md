<p align="center">
<img width="1923" height="682" alt="image" src="https://github.com/user-attachments/assets/cc9cd80e-9d9d-4e04-80c3-3dbc8a6f0896" />
  ColorAlive 是一个为 ColorOS 移植 Flyme Alive 壁纸的LSPosed模块，基于
  <a href="https://github.com/Maga-King/OpenAlive">Maga-King/OpenAlive</a> 项目
</p>

<h2 align="center">动态演示</h2>

<p align="center">
  <img src="docs/showcase/wallpaper-demo.gif" width="280" alt="真·实机演示，由于c16并不能息屏录制视频，于是我选择古法拍摄">

## 界面预览

### 壁纸库

<table align="center">
  <tr>
    <th>流光平铺 · COUI</th>
    <th>紧凑瀑布 · Material</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/showcase/library-carousel.jpg" width="308" alt="界面风格:COUI · 主页显示模式: 流光瀑布 · 深色模式"></td>
    <td align="center"><img src="docs/showcase/library-waterfall.jpg" width="308" alt="界面风格:Material · 主页显示模式: 紧凑瀑布 · 浅色模式"></td>
  </tr>
</table>

### 编辑与设置

<table align="center">
  <tr>
    <th>三态编辑</th>
    <th>息屏位置</th>
    <th>模块设置</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/showcase/wallpaper-editor.jpg" width="240" alt="壁纸编辑页的三态预览、取样区域与模糊半径设置"></td>
    <td align="center"><img src="docs/showcase/aod-position.jpg" width="300" alt="拖动启航球体调整息屏位置，并通过中轴线居中吸附"></td>
    <td align="center"><img src="docs/showcase/settings.jpg" width="300" alt="显示模式、主题、界面风格、莫奈取色和各息屏样式的位置设置"></td>
  </tr>
</table>

<p align="center">
  <a href="https://github.com/Coldtea233/ColorAlive/releases">
    <img src="https://img.shields.io/github/v/release/Coldtea233/ColorAlive?label=Release" alt="ColorAlive Release">
  </a>
  <br>
  项目免费开源 如果你喜欢ColorAlive 还请帮忙点个Star🌟(◍•ᴗ•◍)ﾉ♡
</p>

## 特色功能
- 软件体积优化 600 MB ➨ 60 MB
- 更连贯的息屏⇋桌面动画
- 现在你能添加多个壁纸，秒切壁纸无需加载
- 更现代化的界面，支持ColorOS 17原生设计语言和Material Design设计语言，且均支持 Monet 动态取色
- 流光平铺、紧凑瀑布(3x3)和宽松瀑布(2x2)三种主页陈列方式
- 可选择息屏效果的采样区域与模糊半径
- 息屏、锁屏和桌面三态预览
- 支持调整息屏效果的位置，拖动调整，且支持为单个壁纸进行独立设置
- 为息屏旋转时的停止新增非线性动画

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

## Star 历史走向

<a href="https://star-history.com/#Coldtea233/ColorAlive&Date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=Coldtea233/ColorAlive&type=Date&theme=dark">
    <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/svg?repos=Coldtea233/ColorAlive&type=Date">
    <img alt="ColorAlive Star 历史走向" src="https://api.star-history.com/svg?repos=Coldtea233/ColorAlive&type=Date">
  </picture>
</a>
