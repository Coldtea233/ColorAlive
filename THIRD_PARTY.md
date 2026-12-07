# 第三方项目与资源

「关于 → 引用内容」列出应用的上游、随包依赖和运行所需的外部接口。Android 依赖按 `releaseRuntimeClasspath` 同一上游合并，Rust 依赖以 `Cargo.lock` 为准。

| 项目 | 用途 | 许可 |
| --- | --- | --- |
| [OpenAlive](https://github.com/Maga-King/OpenAlive) | ColorAlive 的上游项目 | MIT |
| [COUI-Kit 0.0.1-alpha24 源码](https://github.com/ItosEO/COUI-Kit/tree/v0.0.1-alpha24) | UI 核心、Material 3 适配与图标库 | MPL-2.0（第三方部分另见[此版本的 `NOTICE`](https://github.com/ItosEO/COUI-Kit/blob/v0.0.1-alpha24/NOTICE)） |
| [AndroidX / Jetpack Compose](https://github.com/androidx/androidx) | Compose、Material 3、Material Icons Core、Activity、Lifecycle、Core 等组件 | Apache-2.0 |
| [Material Design Icons](https://github.com/google/material-design-icons) | Material 图标 | Apache-2.0 |
| [Kotlin Standard Library](https://github.com/JetBrains/kotlin) | Kotlin 运行库 | Apache-2.0 |
| [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines)、[kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) | 协程与序列化 | Apache-2.0 |
| [JetBrains Annotations](https://github.com/JetBrains/java-annotations)、[JSpecify](https://github.com/jspecify/jspecify) | 传递依赖中的注解 | Apache-2.0 |
| [Guava](https://github.com/google/guava) | `listenablefuture` 接口子模块 | Apache-2.0 |
| [MaterialKolor](https://github.com/jordond/MaterialKolor)、[Material Color Utilities](https://github.com/material-foundation/material-color-utilities) | COUI-Kit 使用的取色实现及其上游 | MIT、Apache-2.0 |
| [Poko](https://github.com/drewhamilton/Poko) | 取色库的传递依赖，使用注解子模块 | Apache-2.0 |
| [Skia](https://github.com/google/skia) | COUI-Kit `NOTICE` 声明的阴影几何代码 | BSD-3-Clause |
| [jni-sys](https://crates.io/crates/jni-sys/0.3.0) | Rust JNI 接口 | MIT OR Apache-2.0 |
| [webgl-noise](https://github.com/stegu/webgl-noise) | Ashima Arts 与 Stefan Gustavson 的 GLSL 噪声实现 | MIT |
| [Lucide](https://github.com/lucide-icons/lucide) | 状态、空白页和全选图标的路径来源 | ISC；上游注明源自 Feather 的路径适用 MIT |

[XposedBridge API 82](https://github.com/rovo89/XposedBridge)（Apache-2.0）仅用于编译，运行时由用户安装的 [LSPosed](https://github.com/LSPosed/LSPosed)（GPL-3.0）提供，不随 APK 分发。JUnit 4 和它依赖的 Hamcrest 只用于测试，也不随 APK 分发。

[OShin](https://github.com/suqi8/OShin)（AGPL-3.0）是「引用内容」页面的界面参考，未引入其代码、资源或依赖。截图里的 `suqi8/coui` 与本项目依赖的 `ItosEO/COUI-Kit` 是不同的库。

## 其他素材

部分效果素材来自魅族 22 FlymeOS 系统公共组件。

- `app/assets/shader/`、`native/shaders.rs` 和 `app/assets/masks/` 包含连贯动画使用的着色器和遮罩，原版权声明随源码保留。
- COUI-Kit 所含 ColorOS 系统图像和矢量图标按其上游 `NOTICE` 保留原权利；它们不适用 COUI-Kit 自有代码的 MPL-2.0。
- `docs/donate.png` 由原项目维护者提供。

上述素材保留原权利人的权利。项目 MIT 许可适用于本项目有权授权的自实现代码。
