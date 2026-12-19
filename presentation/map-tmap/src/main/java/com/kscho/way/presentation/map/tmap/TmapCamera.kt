package com.kscho.way.presentation.map.tmap

import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * TMAP 지도의 레벨(정수 0~19)과 화면 px 의 관계. SDK 의 getMetersToPixel 처럼 레벨 0 에서 세계 둘레가 512px 이라고 본다.
 * 앱 안 지도(MapLibre)도 같은 512 를 쓰지만 소수 줌이고, TMAP 지도는 정수 레벨만 받아 같은 화면이 최대 반 레벨(약 1.4배) 크거나 작게 보인다.
 */
internal object TmapCamera {
  const val MIN_LEVEL = 0
  const val MAX_LEVEL = 19
  private const val EARTH_CIRCUMFERENCE_M = 40_075_016.686
  private const val WORLD_PX_AT_LEVEL_0 = 512.0

  /** [level] 에서 화면 px 하나가 몇 m 인지. 메르카토르라 위도가 높을수록 작다. */
  fun metersPerPx(level: Int, latitude: Double): Double =
    EARTH_CIRCUMFERENCE_M * cos(Math.toRadians(latitude)) / (WORLD_PX_AT_LEVEL_0 * 2.0.pow(level))

  /** px 하나가 [metersPerPx] m 에 가장 가까운 레벨 */
  fun levelFor(metersPerPx: Double, latitude: Double): Int {
    if (!(metersPerPx > 0.0) || metersPerPx.isInfinite()) return MAX_LEVEL
    val exact = ln(EARTH_CIRCUMFERENCE_M * cos(Math.toRadians(latitude)) / WORLD_PX_AT_LEVEL_0 / metersPerPx) / ln(2.0)
    return exact.roundToInt().coerceIn(MIN_LEVEL, MAX_LEVEL)
  }

  /**
   * 카메라 여백만큼 비켜 둔 지도 가운데. TMAP 지도에는 여백을 주는 API 가 없어서, [target] 이 여백을 뺀 칸의 가운데에 보이도록
   * 지도 가운데를 반대쪽으로 옮긴다. 여백은 화면 px, [metersPerPx] 는 지금 레벨의 값이다.
   */
  fun paddedCenter(target: LatLng, leftPx: Double, topPx: Double, rightPx: Double, bottomPx: Double, metersPerPx: Double): LatLng {
    if (leftPx == rightPx && topPx == bottomPx) return target
    return Geo.offset(target, east = -(leftPx - rightPx) / 2 * metersPerPx, north = (topPx - bottomPx) / 2 * metersPerPx)
  }
}
