package com.kscho.way.data.phone.navigation

import com.kscho.way.data.api.WayApi
import com.kscho.way.data.response.CarRouteResponse
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.RoutePreview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

class ServerRouteEstimator(
  private val ask: suspend (from: LatLng, to: LatLng) -> CarRouteResponse,
  private val fallback: RouteEstimator = StraightLineRouteEstimator(),
  private val timeoutMillis: Long = TIMEOUT_MILLIS,
) : RouteEstimator {
  constructor(api: WayApi) : this({ from, to -> api.carRoute(from.latitude, from.longitude, to.latitude, to.longitude) })

  override val refreshMillis: Long
    get() = REFRESH_MILLIS

  override suspend fun estimate(from: LatLng, to: LatLng): RoutePreview? {
    val answer =
      try {
        withTimeoutOrNull(timeoutMillis) { ask(from, to) }
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        null
      }
    if (answer != null && answer.meters >= 0 && answer.seconds >= 0) return RoutePreview(answer.meters, answer.seconds, listOf(from, to))
    return fallback.estimate(from, to)
  }

  companion object {
    const val REFRESH_MILLIS = 60_000L
    const val TIMEOUT_MILLIS = 8_000L
  }
}
