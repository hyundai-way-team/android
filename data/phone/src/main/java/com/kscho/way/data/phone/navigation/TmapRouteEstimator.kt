package com.kscho.way.data.phone.navigation

import com.kscho.way.data.tmap.RouteDetail
import com.kscho.way.data.tmap.TmapHttp
import com.kscho.way.data.tmap.TmapRoutes
import com.kscho.way.data.tmap.valueOrNull
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.RoutePreview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 남은 거리와 시간을 TMAP 자동차 경로에 먼저 묻는다. [timeoutMillis] 안에 답하지 못하거나 TMAP 이 답하지 못하면
 * (키 오류, 하루 몫 소진, 길 없음, 연결 실패) [fallback](서버 `/api/routes/car`, 그다음 직선 어림)으로 넘어간다.
 *
 * Android Auto 차 화면과 휴대폰 화면에는 지도가 없어서 경로선 없이 합계만 묻는다([RouteDetail.TOTALS], 같은 경로안내 몫을 쓴다).
 * 가는 길에는 TMAP 이 답한 동안 [REFRESH_MILLIS] 에 한 번만 묻고, 그 사이에는 [PhoneNavigator] 가 다가간 만큼 줄여서 쓴다.
 * TMAP 이 답하지 못해 [fallback] 이 답한 동안은 [fallback] 의 사이(서버는 1분)로 묻는다. 키가 없을 때와 같다.
 */
class TmapRouteEstimator(
  private val routes: TmapRoutes,
  private val fallback: RouteEstimator,
  private val timeoutMillis: Long = TIMEOUT_MILLIS,
  private val detail: RouteDetail = RouteDetail.TOTALS,
) : RouteEstimator {
  /** 마지막 답이 TMAP 에서 왔는지. 다음에 물을 때까지의 사이를 정한다. */
  @Volatile private var lastFromTmap = false

  override val refreshMillis: Long
    get() = if (lastFromTmap) REFRESH_MILLIS else fallback.refreshMillis

  override suspend fun estimate(from: LatLng, to: LatLng): RoutePreview? {
    val route =
      try {
        withTimeoutOrNull(timeoutMillis) { routes.carRoute(from, to, detail) }?.valueOrNull()
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        null
      }
    lastFromTmap = route != null
    if (route != null) return RoutePreview(route.meters, route.seconds, route.path.takeIf { it.size >= 2 } ?: listOf(from, to), fromTmap = true)
    return fallback.estimate(from, to)
  }

  companion object {
    /** TMAP 이 답한 뒤 가는 길에 다시 묻는 사이. 경로안내 무료량(하루 1,000건)을 기기들이 나눠 쓴다. */
    const val REFRESH_MILLIS = 120_000L

    const val TIMEOUT_MILLIS = TmapHttp.CALL_TIMEOUT_MILLIS

    /** [routes] 가 없으면(키가 비었으면) [fallback] 을 그대로 쓴다. */
    fun wrap(fallback: RouteEstimator, routes: TmapRoutes?): RouteEstimator = if (routes == null) fallback else TmapRouteEstimator(routes, fallback)
  }
}
