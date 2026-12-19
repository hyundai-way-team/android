// app 과 auto 가 같이 쓰는 설정 읽기. 모듈의 build.gradle.kts 에서 이렇게 불러 쓴다.
//
//   apply(from = rootProject.file("gradle/way-properties.gradle.kts"))
//   val wayProperty: (String) -> Provider<String> by extra
//   val javaString: (String) -> String by extra
//
// 값은 -P<이름>, 환경 변수(아래 표에 있는 이름만), 저장소 맨 위 local.properties 순서로 찾고, 비어 있으면 없는 것으로 본다.
import java.util.Properties

val localProperties: Provider<Properties> =
  providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.map { text ->
    Properties().apply { load(text.reader()) }
  }

// CI 처럼 local.properties 가 없는 곳에서 환경 변수로 받는 값
val environmentNames = mapOf("tmap.appKey" to "TMAP_APP_KEY")

fun Provider<String>.nonBlank(): Provider<String> = map { it.trim() }.filter { it.isNotEmpty() }

val wayProperty: (String) -> Provider<String> = { name ->
  var value = providers.gradleProperty(name).nonBlank()
  environmentNames[name]?.let { value = value.orElse(providers.environmentVariable(it).nonBlank()) }
  value.orElse(localProperties.map { it.getProperty(name) ?: "" }.nonBlank())
}

// buildConfigField 에 넣을 자바 문자열 리터럴
val javaString: (String) -> String = { text -> "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"" }

extra["wayProperty"] = wayProperty
extra["javaString"] = javaString
