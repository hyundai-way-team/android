plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

apply(from = rootProject.file("gradle/way-properties.gradle.kts"))

val wayProperty: (String) -> Provider<String> by extra
val javaString: (String) -> String by extra

val serverUrl = wayProperty("way.serverUrl").getOrElse("https://way.posktop.duckdns.org")
val demo = wayProperty("way.demo").map(String::toBoolean).getOrElse(false)
val tmapAppKey = wayProperty("tmap.appKey").getOrElse("")
// 디버그 빌드에서만 TMAP 대신 부를 주소(로컬 스텁 tools/tmap/stub_server.py). 릴리스는 늘 TMAP 이다
val tmapBaseUrl = wayProperty("tmap.baseUrl").getOrElse("")

android {
  namespace = "com.kscho.way.auto"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.kscho.way.auto"
    minSdk = 28
    targetSdk = 36
    versionCode = 1
    versionName = "1.0"
    buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
    buildConfigField("boolean", "DEMO", demo.toString())
    buildConfigField("String", "TMAP_APP_KEY", javaString(tmapAppKey))
  }

  buildTypes {
    debug {
      buildConfigField("String", "TMAP_BASE_URL", javaString(tmapBaseUrl))
    }
    release {
      isMinifyEnabled = false
      buildConfigField("String", "TMAP_BASE_URL", "\"\"")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  testOptions {
    unitTests.isIncludeAndroidResources = true
  }
}

kotlin {
  jvmToolchain(17)
}

abstract class PlaceIndexAsset : DefaultTask() {
  @get:InputFile
  @get:PathSensitive(PathSensitivity.NONE)
  abstract val index: RegularFileProperty

  @get:OutputDirectory
  abstract val outputDir: DirectoryProperty

  @TaskAction
  fun copy() {
    val places = outputDir.get().asFile.resolve("places")
    places.mkdirs()
    index.get().asFile.copyTo(places.resolve("way-places.dat"), overwrite = true)
  }
}

val placeIndexAsset =
  tasks.register<PlaceIndexAsset>("placeIndexAsset") {
    index.set(rootProject.layout.projectDirectory.file("app/src/main/assets/places/way-places.dat"))
  }

androidComponents {
  onVariants { variant -> variant.sources.assets?.addGeneratedSourceDirectory(placeIndexAsset, PlaceIndexAsset::outputDir) }
}

dependencies {
  implementation(project(":data:phone"))
  implementation(project(":data:tmap"))

  implementation(libs.androidx.car.app)
  implementation(libs.androidx.car.app.projected)

  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  debugImplementation(libs.androidx.compose.ui.tooling)

  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.okhttp)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.test.core)
  testImplementation(libs.androidx.car.app.testing)

  constraints {
    implementation(libs.kotlinx.serialization.core) {
      version { strictly(libs.versions.kotlinxSerialization.get()) }
    }
    implementation(libs.kotlinx.serialization.json) {
      version { strictly(libs.versions.kotlinxSerialization.get()) }
    }
  }
}
