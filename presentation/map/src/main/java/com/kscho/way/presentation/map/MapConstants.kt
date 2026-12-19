package com.kscho.way.presentation.map

internal const val STYLE_URI = "asset://map/style.json"
internal const val ATTRIBUTION = "© OpenMapTiles © OpenStreetMap contributors"
internal const val SRC_ZONES = "way-zones"
internal const val SRC_LINES = "way-lines"
internal const val SRC_PINS = "way-pins"

/** TMAP 경로와 TMAP 장소·이름을 함께 보일 때 [WayMap] 의 attribution 에 넣는 출처. */
const val TMAP_ATTRIBUTION = "경로·장소 TMAP"

/** TMAP 경로만 보일 때의 출처. */
const val TMAP_ROUTES_ATTRIBUTION = "경로 TMAP"

/** TMAP 장소나 TMAP 주소로 지은 이름만 보일 때의 출처. */
const val TMAP_PLACES_ATTRIBUTION = "장소 TMAP"

/**
 * 화면에 보이는 TMAP 데이터에 맞는 출처. [routes] 는 TMAP 경로선이나 그 경로로 셈한 길, [places] 는 TMAP 장소 검색에서 고른 장소나
 * TMAP 주소로 지은 핀 자리 이름이다. 둘 다 없으면 null 이라 지도 출처만 남는다.
 */
fun tmapAttribution(routes: Boolean, places: Boolean): String? =
  when {
    routes && places -> TMAP_ATTRIBUTION
    routes -> TMAP_ROUTES_ATTRIBUTION
    places -> TMAP_PLACES_ATTRIBUTION
    else -> null
  }

/**
 * 지도 그림의 출처([base]) 뒤에 데이터 출처를 " · " 로 잇는다. TMAP 지도는 SDK 가 지도 안에 로고를 그려 [base] 가 null 이고,
 * 그때는 데이터 출처만 남는다. 둘 다 없으면 빈 글자라 [WayMap] 이 출처 칸을 그리지 않는다.
 */
internal fun attributionText(data: String?, base: String? = ATTRIBUTION): String =
  listOfNotNull(base, data?.trim()?.ifEmpty { null }).joinToString(" · ")
