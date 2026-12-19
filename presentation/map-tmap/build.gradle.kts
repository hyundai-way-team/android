// TMAP 지도 SDK(TMap Vector Map SDK 3.8)로 WayMap 을 그리는 엔진. settings.gradle.kts 가 third_party/tmap 에 SDK 가 있을 때만 이 모듈을 넣는다.
plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.hilt)
  alias(libs.plugins.ksp)
}

android {
  namespace = "com.kscho.way.presentation.map.tmap"
  compileSdk = 36

  defaultConfig {
    minSdk = 28
    consumerProguardFiles("consumer-rules.pro")
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.hilt.android)
  ksp(libs.hilt.compiler)
  implementation(project(":presentation:map"))
  implementation(project(":presentation:component"))
  implementation(project(":domain"))

  // third_party/tmap 의 aar 두 개(settings.gradle.kts 의 폴더 저장소). vsm 쪽이 FlatBuffers 24.3.25 로 만든 클래스를 써서 SDK 예제 앱처럼 같이 넣는다
  implementation("com.skt.tmap:tmap-sdk@aar")
  implementation("com.skt.tmap:vsm-tmap-sdk@aar")
  implementation(libs.flatbuffers.java)
  // tmap-sdk 의 Theme.TMapLib 가 Theme.MaterialComponents 를 부모로 둔다. 앱은 Pleos TextToSpeech 를 거쳐 같은 판을 이미 받지만, 이 모듈만으로도 리소스가 이어지게 적는다
  implementation(libs.google.material)

  testImplementation(libs.junit)
}
