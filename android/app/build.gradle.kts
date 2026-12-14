import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.android")
  id("org.jetbrains.kotlin.plugin.compose")
}

val keystorePropertiesFile = rootProject.file("key.properties")
val keystoreProperties = Properties()
val hasKeystoreProperties = keystorePropertiesFile.exists()

if (hasKeystoreProperties) {
  keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
}

val hasReleaseKeystore = hasKeystoreProperties &&
  listOf("storeFile", "storePassword", "keyAlias", "keyPassword").all {
    !keystoreProperties.getProperty(it).isNullOrBlank()
  }

/*
 * RetroDX: Robolectric's Android libraries (a jar each SDK level the
 * tests run on: 35, which most ask for, and 36, the default), resolved by
 * Gradle like any dependency (retried, cached) and run offline: Robolectric
 * downloaded them from Maven Central at test time, 400 MB a run, and on CI
 * that download sometimes failed (#46). The versions are the ones
 * Robolectric 4.16 asks for: raise them with Robolectric (an offline run
 * names a missing one).
 */
val robolectricAndroid = listOf("15-robolectric-13954326-i7", "16-robolectric-13921718-i7")
val robolectricJars = tasks.register<Sync>("robolectricJars") {
  /* a configuration each: in one, Gradle would keep only the newest version */
  for (version in robolectricAndroid) {
    from(configurations.detachedConfiguration(dependencies.create("org.robolectric:android-all-instrumented:$version")).apply {
      isTransitive = false
    })
  }
  into(layout.buildDirectory.dir("robolectric"))
}

android {
  namespace = "com.rfandango.haku_x"
  compileSdk = 36
  buildToolsVersion = "36.1.0"
  ndkVersion = "29.0.14206865"

  defaultConfig {
    // RetroDX (the dual-screen fork, #77; hakuX DS before): an application id
    // of its own, so it installs beside hakuX with its own data, and never
    // takes hakuX's place. The code keeps upstream's package (namespace).
    applicationId = "io.github.iosue_iulianus.retrodx"
    minSdk = 28
    targetSdk = 36

    // RetroDX: the fork's release this source is (its tag dev-<N>), raised in the
    // commit a new release is tagged at. The one place for both: the updater
    // reads DS_RELEASE (ds/DsUpdates.kt), another app (RetroDS) reads the
    // version code, 100 + N (#94, ds/docs/handoff.md HO-12): above every build
    // before (9), so a release installs over them. ds/ci/release.sh reads N here.
    val dsRelease = 7
    versionCode = 100 + dsRelease
    versionName = "1.3.0-ds"
    buildConfigField("int", "DS_RELEASE", "$dsRelease")

    ndk {
      abiFilters += listOf("arm64-v8a")
    }
    // The native core (libhakuxcore.so, libSDL3.so) comes prebuilt in
    // src/main/jniLibs from native/ (tools/native/app-libs.sh); the app
    // builds no native code of its own.

  }

  // RetroDX: the second screen's page drawn on the host (Robolectric's
  // native graphics) for its screenshot tests and the PC harness's check
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        it.maxHeapSize = "2g"
        it.systemProperty("robolectric.graphicsMode", "NATIVE")
        /* Robolectric's Android libraries from Gradle, never downloaded at test time (#46) */
        it.dependsOn(robolectricJars)
        it.systemProperty("robolectric.offline", "true")
        it.systemProperty("robolectric.dependency.dir", robolectricJars.get().destinationDir.absolutePath)
        /* the regression suite's switches (ds/tools/check-nfl2k5.sh), passed through when set */
        for (key in listOf("ds.snapshots", "ds.fixtures", "ds.sequences", "ds.only", "ds.updateGolden", "ds.report", "ds.cases", "ds.out", "ds.disc",
            "ds.panelImage", "ds.panelCells", "ds.size", "ds.scheme")) {
          System.getProperty(key)?.let { v -> it.systemProperty(key, v) }
        }
      }
    }
  }

  signingConfigs {
    if (hasReleaseKeystore) {
      create("release") {
        storeFile = file(keystoreProperties.getProperty("storeFile"))
        storePassword = keystoreProperties.getProperty("storePassword")
        keyAlias = keystoreProperties.getProperty("keyAlias")
        keyPassword = keystoreProperties.getProperty("keyPassword")
      }
    }
  }

  buildTypes {
    debug {
      applicationIdSuffix = ".debug"
      resValue("string", "app_name", "RetroDX Debug")
      ndk {
        debugSymbolLevel = "NONE"
      }
      // A debuggable app is never compiled ahead of time: its Kotlin runs in
      // ART's interpreter until the JIT picks it up. Unshrunk (28 MB of dex),
      // the interpreter's method and field caches kept missing, and the
      // library stuttered on fast scrolls. R8 shrinks and optimizes it as in
      // release; names are kept (proguard-debug.pro).
      isMinifyEnabled = true
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro",
        "proguard-debug.pro"
      )
    }
    release {
      resValue("string", "app_name", "RetroDX")
      isMinifyEnabled = true
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro"
      )
      if (hasReleaseKeystore) {
        signingConfig = signingConfigs.getByName("release")
      }
    }
  }

  // RetroDX (#77): upstream's strings that name the app, with RetroDX's name
  // (src/ds/res); a build type's resources replace main's, which stay
  // upstream's for its merges.
  sourceSets {
    getByName("debug").res.srcDir("src/ds/res")
    getByName("release").res.srcDir("src/ds/res")
  }


  packaging {
    resources.excludes += setOf(
      "**/*.md",
      "META-INF/LICENSE*",
      "META-INF/NOTICE*"
    )
    jniLibs.useLegacyPackaging = true
    jniLibs.keepDebugSymbols += setOf("**/*.so")
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }

  buildFeatures {
    compose = true
    buildConfig = true    // BuildConfig.DEBUG: what only debug builds show (the hitch line)
  }

  // The repository's mods/ folder as assets/mods (syncModAssets below).
  sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/modAssets").get().asFile)
}

// The repository's mods/ folder (mods and cheats per game: mods/README.md),
// packed as the APK's assets/mods for the library's Mods & cheats; its
// README stays out.
val syncModAssets = tasks.register<Sync>("syncModAssets") {
  from(rootProject.file("../mods")) { exclude("README.md") }
  into(layout.buildDirectory.dir("generated/modAssets/mods"))
}
tasks.named("preBuild") { dependsOn(syncModAssets) }

dependencies {
  implementation("androidx.core:core-ktx:1.15.0")
  implementation("androidx.documentfile:documentfile:1.0.1")

  // The UI: Jetpack Compose with Material 3.
  implementation(platform("androidx.compose:compose-bom:2025.06.00"))
  implementation("androidx.compose.ui:ui")
  implementation("androidx.compose.ui:ui-tooling-preview")
  implementation("androidx.compose.material3:material3")
  implementation("androidx.compose.material:material-icons-core")
  implementation("androidx.activity:activity-compose:1.10.1")
  implementation("androidx.navigation:navigation-compose:2.9.0")
  implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
  implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
  debugImplementation("androidx.compose.ui:ui-tooling")

  // JVM unit tests (the hard disk image formats: data/hdd)
  testImplementation("junit:junit:4.13.2")
  // RetroDX: the page drawn on the host (screenshot tests, the PC harness's check)
  testImplementation("org.robolectric:robolectric:4.16")
}

kotlin {
  compilerOptions {
    jvmTarget.set(JvmTarget.JVM_21)
  }
}
