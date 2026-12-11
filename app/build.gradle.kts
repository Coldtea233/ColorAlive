import org.gradle.process.ExecOperations
import javax.inject.Inject

plugins {
    id("com.android.application") version "9.4.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.20"
}

android {
    namespace = "org.coloralive"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    ndkVersion = "29.0.14206865"
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "org.coloralive"
        minSdk = 31
        targetSdk = 35
        versionCode = 76
        versionName = "1.1.6 r1"
        ndk { abiFilters += "arm64-v8a" }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets.named("main") {
        manifest.srcFile("AndroidManifest.xml")
        java.setSrcDirs(listOf("java"))
        res.setSrcDirs(listOf("res"))
        assets.setSrcDirs(listOf("assets"))
    }
    packaging { jniLibs.useLegacyPackaging = true }
    val releaseKey = providers.environmentVariable("OPENALIVE_KEYSTORE").orNull
    if (releaseKey != null) {
        signingConfigs.create("production") {
            storeFile = rootProject.file(releaseKey)
            storePassword = providers.environmentVariable("OPENALIVE_STORE_PASSWORD").orNull
            keyPassword = storePassword
            keyAlias = providers.environmentVariable("OPENALIVE_KEY_ALIAS").orElse("development").get()
        }
        buildTypes.named("release") { signingConfig = signingConfigs.getByName("production") }
    }
}

abstract class CargoWallpaper @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val nativeSource: DirectoryProperty
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val cargoFiles: ConfigurableFileCollection
    @get:Internal abstract val projectRoot: DirectoryProperty
    @get:Internal abstract val ndkRoot: DirectoryProperty
    @get:LocalState abstract val cargoTarget: DirectoryProperty
    @get:OutputDirectory abstract val jniOutput: DirectoryProperty

    @TaskAction fun build() {
        val os = System.getProperty("os.name").lowercase()
        val host = when {
            os.contains("windows") -> "windows-x86_64"
            os.contains("mac") -> "darwin-x86_64"
            else -> "linux-x86_64"
        }
        val suffix = if (host.startsWith("windows")) ".cmd" else ""
        val linker = ndkRoot.file("toolchains/llvm/prebuilt/$host/bin/aarch64-linux-android31-clang$suffix").get().asFile
        check(linker.isFile) { "Install NDK 29.0.14206865: $linker" }
        exec.exec {
            workingDir(projectRoot.get().asFile)
            environment("CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER", linker.absolutePath)
            environment("CARGO_TARGET_DIR", cargoTarget.get().asFile.absolutePath)
            commandLine("cargo", "build", "--locked", "--release", "--target", "aarch64-linux-android")
        }
        val output = jniOutput.file("arm64-v8a/libalive_clean.so").get().asFile
        output.parentFile.mkdirs()
        cargoTarget.file("aarch64-linux-android/release/libalive_clean.so").get().asFile.copyTo(output, overwrite = true)
    }
}

val cargoWallpaper = tasks.register<CargoWallpaper>("cargoWallpaper") {
    projectRoot.set(rootProject.layout.projectDirectory)
    nativeSource.set(rootProject.layout.projectDirectory.dir("native"))
    cargoFiles.from(rootProject.files("Cargo.toml", "Cargo.lock", "rust-toolchain.toml", ".cargo/config.toml"))
    ndkRoot.set(androidComponents.sdkComponents.ndkDirectory)
    cargoTarget.set(layout.buildDirectory.dir("cargo"))
    jniOutput.set(layout.buildDirectory.dir("generated/jniLibs/openalive"))
}
androidComponents.onVariants { variant ->
    variant.sources.jniLibs?.addGeneratedSourceDirectory(cargoWallpaper, CargoWallpaper::jniOutput)
}

dependencies {
    implementation("io.github.itoseo:coui:0.0.1-alpha24")
    implementation("io.github.itoseo:coui-material3:0.0.1-alpha24")
    implementation("io.github.itoseo:coui-icons:0.0.1-alpha24")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    compileOnly("de.robv.android.xposed:api:82")
    testImplementation("junit:junit:4.13.2")
}
