import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

val localProperties =
  providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.map { text ->
    Properties().apply { load(text.reader()) }
  }

fun wayProperty(name: String): Provider<String> = providers.gradleProperty(name).orElse(localProperties.map { it.getProperty(name) ?: "" }).map { it.trim() }.filter { it.isNotEmpty() }

val serverUrl = wayProperty("way.serverUrl").getOrElse("https://way.posktop.duckdns.org")
val demo = wayProperty("way.demo").map(String::toBoolean).getOrElse(false)
val tmapAppKey = wayProperty("tmap.appKey").getOrElse("")

fun javaString(text: String): String = "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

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
    release {
      isMinifyEnabled = false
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
