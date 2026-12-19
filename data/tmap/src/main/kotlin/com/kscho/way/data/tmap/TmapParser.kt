package com.kscho.way.data.tmap

import com.kscho.way.domain.model.geo.LatLng
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * TMAP 응답 본문 읽기. TMAP 은 같은 숫자를 어떤 때는 숫자로, 어떤 때는 문자열("37.555")로 준다. 숫자 칸은 둘 다 받는다.
 * 모르는 칸은 넘기고, 읽을 수 없는 본문은 null 을 돌려준다(부르는 쪽이 [TmapFailure.PARSE] 로 바꾼다).
 */
internal object TmapParser {
  private val json = Json { ignoreUnknownKeys = true }

  /** 경로 합계로 받는 가장 큰 거리(5,000km 미만)와 시간(10일 미만). 넘으면 [route] 가 null 이다. */
  const val MAX_TOTAL_METERS = 5_000_000.0
  const val MAX_TOTAL_SECONDS = 864_000.0

  /** 경로를 안내하지 않는 turnType: 1~7 은 안내 없음, 200 은 출발지. */
  private val SILENT_TURNS = (1..7).toSet() + 200

  /**
   * 경로 GeoJSON. 합계는 pointType 이 "S"(자동차) 또는 "SP"(보행자)인 점에 있다. totalValue=2 답에는 pointType 이 없어 첫 feature 를 본다.
   * 경로선은 LineString 좌표 [x(경도), y(위도)] 를 차례로 이어 붙이고, 바로 앞과 같은 점은 뺀다.
   * 안내점의 도로 이름은 nextRoadName, name 순서로 보고, 둘 다 비었으면 바로 뒤 LineString 의 name(꺾어 들어갈 길)을 쓴다.
   */
  fun route(body: String): TmapRoute? {
    val features = parse(body)?.obj("features")?.let { it as? JsonArray } ?: return null
    val items = features.mapNotNull { it as? JsonObject }
    val properties = items.mapNotNull { it.obj("properties") as? JsonObject }
    val summary = properties.firstOrNull { it.text("pointType") in START_POINTS } ?: properties.firstOrNull() ?: return null
    val meters = summary.number("totalDistance") ?: return null
    val seconds = summary.number("totalTime") ?: return null
    // 무한대는 number 가 이미 뺀다. 지나치게 큰 합계도 읽기 실패로 보고 다음 방법으로 넘어간다(roundToInt 가 Int 끝값으로 잘라 엉뚱한 남은 시간을 내지 않게)
    if (meters < 0 || meters >= MAX_TOTAL_METERS || seconds < 0 || seconds >= MAX_TOTAL_SECONDS) return null

    val path = ArrayList<LatLng>()
    val turns = ArrayList<TmapTurn>()
    // 도로 이름이 비어 바로 뒤 LineString 의 이름을 기다리는 안내점
    var awaitingRoad = -1
    for (feature in items) {
      val geometry = feature.obj("geometry") as? JsonObject ?: continue
      val props = feature.obj("properties") as? JsonObject
      when (geometry.text("type")) {
        "LineString" -> {
          (geometry.obj("coordinates") as? JsonArray)?.forEach { point -> latLng(point)?.let { if (path.lastOrNull() != it) path += it } }
          if (awaitingRoad >= 0) props?.text("name")?.let { turns[awaitingRoad] = turns[awaitingRoad].copy(road = it) }
          awaitingRoad = -1
        }
        "Point" -> {
          awaitingRoad = -1
          val at = latLng(geometry.obj("coordinates")) ?: continue
          if (path.isEmpty()) path += at
          if (props == null) continue
          val turnType = props.number("turnType")?.roundToInt() ?: continue
          if (turnType in SILENT_TURNS) continue
          val road = props.text("nextRoadName") ?: props.text("name") ?: ""
          turns += TmapTurn(at, path.lastIndex, turnType, turnKindOf(turnType), props.text("description") ?: "", road)
          if (road.isEmpty()) awaitingRoad = turns.lastIndex
        }
      }
    }
    return TmapRoute(meters.roundToInt(), seconds.roundToInt(), path, turns)
  }

  /** POI 통합 검색 searchPoiInfo.pois.poi[]. 좌표가 없는 POI 는 빼고, 같은 id 는 처음 것만 둔다. */
  fun pois(body: String): List<TmapPoi>? {
    val info = parse(body)?.obj("searchPoiInfo") as? JsonObject ?: return null
    val list = (info.obj("pois") as? JsonObject)?.obj("poi")
    val items =
      when (list) {
        is JsonArray -> list.mapNotNull { it as? JsonObject }
        is JsonObject -> listOf(list)
        else -> emptyList()
      }
    return items.mapNotNull(::poi).distinctBy { it.id }
  }

  /** 역지오코딩 addressInfo. */
  fun address(body: String): TmapAddress? {
    val info = parse(body)?.obj("addressInfo") as? JsonObject ?: return null
    return TmapAddress(
      full = info.text("fullAddress") ?: "",
      city = info.text("city_do"),
      district = info.text("gu_gun"),
      town = info.text("eup_myun"),
      legalDong = info.text("legalDong"),
      ri = info.text("ri"),
      bunji = info.text("bunji"),
      roadName = info.text("roadName"),
      buildingNumber = info.text("buildingIndex"),
      buildingName = info.text("buildingName"),
      mappingDistance = info.number("mappingDistance"),
    )
  }

  /** 오류 본문 {"error":{id,category,code,message}}. 문서에 따라 error 없이 바로 오기도 해서 둘 다 본다. */
  fun error(body: String): TmapError? {
    val root = parse(body) as? JsonObject ?: return null
    val error = root.obj("error") as? JsonObject ?: root
    val code = error.text("code") ?: return null
    return TmapError(id = error.text("id"), category = error.text("category"), code = code)
  }

  private val START_POINTS = setOf("S", "SP")

  private fun poi(item: JsonObject): TmapPoi? {
    val id = item.text("id") ?: item.text("pkey") ?: return null
    val name = item.text("name") ?: return null
    val front = latLng(item.number("frontLat"), item.number("frontLon"))
    val center = latLng(item.number("noorLat"), item.number("noorLon"))
    if (front == null && center == null) return null
    val area = listOf("upperAddrName", "middleAddrName", "lowerAddrName", "detailAddrName").mapNotNull { item.text(it) }
    val address = (area + listOfNotNull(houseNumber(item.text("firstNo"), item.text("secondNo")))).joinToString(" ")
    return TmapPoi(id, name, address, roadAddress(item), front, center)
  }

  /** newAddressList 의 첫 도로명 주소. 없으면 시·도, 시·군·구 뒤에 roadName 과 건물 번호를 붙인다. */
  private fun roadAddress(item: JsonObject): String? {
    val listed = ((item.obj("newAddressList") as? JsonObject)?.obj("newAddress") as? JsonArray)?.firstOrNull() as? JsonObject
    listed?.text("fullAddressRoad")?.let { return it }
    val road = item.text("roadName") ?: return null
    val area = listOf("upperAddrName", "middleAddrName").mapNotNull { item.text(it) }
    return (area + listOfNotNull(road, houseNumber(item.text("firstBuildNo"), item.text("secondBuildNo")))).joinToString(" ")
  }

  /** 본번과 부번을 "57-1" 처럼 잇는다. 본번이 없거나 0 이면 null, 부번이 없거나 0 이면 본번만 쓴다. */
  private fun houseNumber(main: String?, sub: String?): String? {
    val first = main?.takeUnless { it == "0" } ?: return null
    val second = sub?.takeUnless { it == "0" } ?: return first
    return "$first-$second"
  }

  private fun latLng(point: JsonElement?): LatLng? {
    val xy = point as? JsonArray ?: return null
    if (xy.size < 2) return null
    return latLng(number(xy[1]), number(xy[0]))
  }

  /** 0 이나 범위 밖 좌표는 없는 것으로 본다. */
  private fun latLng(lat: Double?, lng: Double?): LatLng? {
    if (lat == null || lng == null) return null
    if (lat == 0.0 && lng == 0.0) return null
    if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
    return LatLng(lat, lng)
  }

  private fun parse(body: String): JsonElement? = runCatching { json.parseToJsonElement(body) }.getOrNull()

  private fun JsonElement.obj(key: String): JsonElement? = (this as? JsonObject)?.get(key)

  /** 문자열이든 숫자든 앞뒤 공백을 지운 내용. 비었거나 null 이면 null. */
  fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.takeUnless { it.isNullLiteral() }?.content?.trim()?.ifEmpty { null }

  /** 숫자나 숫자 문자열. */
  fun JsonObject.number(key: String): Double? = number(get(key))

  private fun number(element: JsonElement?): Double? =
    (element as? JsonPrimitive)?.takeUnless { it.isNullLiteral() }?.content?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() }

  private fun JsonPrimitive.isNullLiteral(): Boolean = this is JsonNull
}

/** TMAP 오류 본문. [code] 는 게이트웨이 오류면 "QUOTA_EXCEEDED" 같은 글자, TMAP 오류면 "2902" 같은 숫자다. */
internal data class TmapError(val id: String?, val category: String?, val code: String) {
  companion object {
    const val QUOTA_EXCEEDED = "QUOTA_EXCEEDED"
    const val THROTTLED = "THROTTLED"
  }
}
