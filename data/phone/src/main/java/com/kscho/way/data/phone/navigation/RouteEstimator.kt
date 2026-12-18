package com.kscho.way.data.phone.navigation

import com.kscho.way.data.navigation.PickupTrack
import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.RoutePreview
import kotlin.math.roundToInt

fun interface RouteEstimator {
  suspend fun estimate(from: LatLng, to: LatLng): RoutePreview?

  val refreshMillis: Long
    get() = PickupTrack.TRIP_REFRESH_MILLIS
}

class StraightLineRouteEstimator : RouteEstimator {
  override suspend fun estimate(from: LatLng, to: LatLng): RoutePreview {
    val meters = Geo.distanceMeters(from, to) * DETOUR
    return RoutePreview(meters.roundToInt(), (meters / METERS_PER_SECOND).roundToInt(), listOf(from, to))
  }

  companion object {
    const val DETOUR = 1.3
    const val METERS_PER_SECOND = 7.0
  }
}
