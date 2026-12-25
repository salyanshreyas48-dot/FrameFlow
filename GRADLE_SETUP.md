# FrameFlow Gradle Setup Notes

FrameFlow is an offline-only Android video editor built with **Jetpack Compose BOM** and **AndroidX Media3** (with zero cloud, account, or AI SDK dependencies).

## 1. Version Catalog (`gradle/libs.versions.toml`)

```toml
[versions]
composeBom = "2026.06.01"
media3 = "1.11.1"
roomRuntime = "2.7.0"
roomKtx = "2.7.0"
roomCompiler = "2.7.0"

[libraries]
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-media3-common = { group = "androidx.media3", name = "media3-common", version.ref = "media3" }
androidx-media3-exoplayer = { group = "androidx.media3", name = "media3-exoplayer", version.ref = "media3" }
androidx-media3-transformer = { group = "androidx.media3", name = "media3-transformer", version.ref = "media3" }
androidx-media3-effect = { group = "androidx.media3", name = "media3-effect", version.ref = "media3" }
androidx-media3-ui-compose = { group = "androidx.media3", name = "media3-ui-compose", version.ref = "media3" }
```

## 2. Module Configuration (`app/build.gradle.kts`)

- **Java 11+ & Compose Compiler**: Media3 1.11.x and Compose BOM require `compileOptions` targeting Java 11 (or higher) and `alias(libs.plugins.kotlin.compose)` with `buildFeatures { compose = true }`.
- **Compose BOM**: Using `implementation(platform(libs.androidx.compose.bom))` guarantees compatible versions across `ui`, `ui-graphics`, `material3`, `material-icons-extended`, and `ui-tooling`.
- **AndroidX Media3 Modules**:
  - `media3-common`: Shared `MediaItem`, `Player`, `Effects`, and timeline metadata types.
  - `media3-exoplayer`: Low-latency preview playback (`ExoPlayer` / `CompositionPlayer` pipelines).
  - `media3-transformer`: Offline hardware-accelerated transcoding, trimming, cropping, and composition export (`Transformer`, `Composition`, `EditedMediaItem`).
  - `media3-effect`: Frame-accurate OpenGL effects (`Crop`, `ScaleAndRotateTransformation`, custom `GlEffect`).
  - `media3-ui-compose`: Native Compose `PlayerSurface` and `ContentFrame` primitives (avoiding `AndroidView` + `PlayerView`). If you later adopt Media3's prebuilt M3 playback controls, switch `media3-ui-compose` to `media3-ui-compose-material3`.
- **Room + KSP**: Uses `ksp(libs.androidx.room.compiler)` and `ksp(libs.moshi.kotlin.codegen)` for fast annotation processing of local timeline entities and JSON snapshot serialization.
