package com.kscho.way.data.response

import com.kscho.way.data.dto.LatLngDto
import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

@Serializable
data class CarRouteResponse(val meters: Int, val seconds: Int, val source: String) {
  companion object {
    const val TMAP = "tmap"
    const val OSRM = "osrm"
    const val ESTIMATE = "estimate"

    private const val DETOUR = 1.3
    private const val METERS_PER_SECOND = 7.0

    fun estimate(from: LatLngDto, to: LatLngDto): CarRouteResponse {
      val meters = Geo.distanceMeters(LatLng(from.lat, from.lng), LatLng(to.lat, to.lng)) * DETOUR
      return CarRouteResponse(meters.roundToInt(), (meters / METERS_PER_SECOND).roundToInt(), ESTIMATE)
    }
  }
}
