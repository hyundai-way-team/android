package com.kscho.way.data.phone.navigation

import com.kscho.way.data.navigation.PickupTrack
import com.kscho.way.domain.model.geo.LatLng
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RouteEstimatorTest {
  private val pickup = LatLng(37.5, 127.0)
  private val far = LatLng(37.51, 127.0)

  @Test
  fun straightLine_matchesThePickupTrackGuess() = runTest {
    val route = StraightLineRouteEstimator().estimate(far, pickup)
    val track = PickupTrack.progress(far, pickup, trip = null, now = 0L)!!
    assertEquals(track.remainingMeters, route.distanceMeters)
    assertEquals(track.remainingSeconds, route.durationSeconds)
    assertEquals(listOf(far, pickup), route.path)
  }
}
