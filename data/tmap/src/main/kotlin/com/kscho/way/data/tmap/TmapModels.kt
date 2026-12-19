package com.kscho.way.data.tmap

import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.TurnKind

/** 경로 물음의 totalValue. [FULL] 은 경로선과 안내점까지, [TOTALS] 는 거리와 시간만 받는다. 둘 다 같은 경로안내 몫을 쓴다. */
enum class RouteDetail(val totalValue: Int) {
  FULL(1),
  TOTALS(2),
}

/** TMAP 경로. [path] 와 [turns] 는 [RouteDetail.FULL] 로 물었을 때만 찬다. */
data class TmapRoute(val meters: Int, val seconds: Int, val path: List<LatLng>, val turns: List<TmapTurn>)

/** 경로 위 안내점. [pathIndex] 는 [TmapRoute.path] 에서 이 점에 닿는 꼭짓점의 번호다. */
data class TmapTurn(val location: LatLng, val pathIndex: Int, val turnType: Int, val kind: TurnKind, val description: String, val road: String)

/**
 * TMAP 장소(POI). [address] 는 "서울 마포구 노고산동 57-1" 처럼 시·도, 시·군·구, 읍·면·동(과 detailAddrName), 지번(firstNo-secondNo)을
 * 띄어 쓴 지번 주소이고, [roadAddress] 는 "서울 마포구 신촌로 지하 90" 같은 도로명 주소다.
 * [front] 는 차가 닿는 입구, [center] 는 건물 가운데 좌표다.
 */
data class TmapPoi(val id: String, val name: String, val address: String, val roadAddress: String?, val front: LatLng?, val center: LatLng?) {
  val location: LatLng?
    get() = front ?: center
}

/**
 * 역지오코딩(addressType=A10) 답. 빈 칸은 null 이다.
 * [mappingDistance] 는 도로명 주소가 그 점에서 떨어진 거리(m)다. 점에 도로명 주소가 없으면 TMAP 이 1km 안에서 가까운 도로명 주소를 찾아 주고
 * 그 거리를 적는다(newAddressExtend 기본값 Y). 그때 도로명, 건물 번호, 건물 이름, [full] 의 마지막 도로명 주소는 그 먼 건물의 것이다.
 */
data class TmapAddress(
  val full: String,
  val city: String?,
  val district: String?,
  val town: String?,
  val legalDong: String?,
  val ri: String?,
  val bunji: String?,
  val roadName: String?,
  val buildingNumber: String?,
  val buildingName: String?,
  val mappingDistance: Double? = null,
) {
  /** "마포구 신촌로 지하 90". 도로명이 없으면 null. */
  val roadAddress: String?
    get() = roadName?.let { join(district, it, buildingNumber) }

  /** "마포구 노고산동 57-1". 법정동이 없으면 null. */
  val lotAddress: String?
    get() = legalDong?.let { join(district, town, it, ri, bunji) }

  private fun join(vararg parts: String?): String = parts.filterNot { it.isNullOrBlank() }.joinToString(" ")
}

/** turnType → 화면의 회전 종류. 16·19 는 8시·4시 방향(크게 꺾음), 17·18 은 10시·2시 방향(비스듬히)이다. */
fun turnKindOf(turnType: Int): TurnKind =
  when (turnType) {
    11 -> TurnKind.STRAIGHT
    12,
    16 -> TurnKind.LEFT
    17 -> TurnKind.KEEP_LEFT
    13,
    19 -> TurnKind.RIGHT
    18 -> TurnKind.KEEP_RIGHT
    14 -> TurnKind.U_TURN
    else -> TurnKind.OTHER
  }
