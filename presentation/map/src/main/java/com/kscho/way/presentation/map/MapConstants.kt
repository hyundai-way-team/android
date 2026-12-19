package com.kscho.way.presentation.map

internal const val STYLE_URI = "asset://map/style.json"
internal const val ATTRIBUTION = "© OpenMapTiles © OpenStreetMap contributors"
internal const val SRC_ZONES = "way-zones"
internal const val SRC_LINES = "way-lines"
internal const val SRC_PINS = "way-pins"

/** TMAP 경로나 장소를 지도에 그릴 때 [WayMap] 의 attribution 에 넣는 출처. */
const val TMAP_ATTRIBUTION = "경로·장소 TMAP"

/** 지도 출처 뒤에 데이터 출처를 " · " 로 잇는다. */
internal fun attributionText(data: String?): String = listOfNotNull(ATTRIBUTION, data?.trim()?.ifEmpty { null }).joinToString(" · ")
