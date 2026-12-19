package com.kscho.way.presentation.map

/** 앱을 켤 때 고른 지도와 그렇게 고른 까닭(로그에 적음). */
data class MapEngineChoice(val kind: Kind, val reason: String) {
  enum class Kind {
    /** 앱 안 오프라인 지도 */
    MAPLIBRE,

    /** TMAP 지도 SDK. 실행 중 인증에 실패하거나 준비가 늦으면 [MapEngineHealth] 가 앱 안 지도로 돌린다 */
    TMAP,
  }
}

/**
 * 앱을 켤 때 지도 엔진을 고른다. TMAP 지도는 세 가지가 모두 있을 때만 쓴다.
 * [sdkInBuild] 는 빌드가 TMAP 지도 SDK 를 넣었는지(BuildConfig), [engineBound] 는 그 엔진이 실제로 앱에 묶였는지(Hilt),
 * [appKey] 는 TMAP 앱 키다. 키는 로그에 남기지 않도록 까닭 문구에 넣지 않는다.
 */
fun chooseMapEngine(sdkInBuild: Boolean, engineBound: Boolean, appKey: String): MapEngineChoice =
  when {
    !sdkInBuild -> MapEngineChoice(MapEngineChoice.Kind.MAPLIBRE, "TMAP 지도 SDK 를 넣지 않은 빌드")
    !engineBound -> MapEngineChoice(MapEngineChoice.Kind.MAPLIBRE, "TMAP 지도 엔진이 앱에 묶이지 않음")
    appKey.isBlank() -> MapEngineChoice(MapEngineChoice.Kind.MAPLIBRE, "TMAP 앱 키가 비어 있음")
    else -> MapEngineChoice(MapEngineChoice.Kind.TMAP, "TMAP 지도 SDK 와 앱 키가 있음")
  }
