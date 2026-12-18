package com.kscho.way.data.phone.navigation

import com.kscho.way.data.navigation.PickupTrack
import com.kscho.way.data.phone.location.PhoneLocationSource
import com.kscho.way.domain.gateway.Navigator
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.NavEvent
import com.kscho.way.domain.model.route.RoutePreview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PhoneNavigator(
  private val location: PhoneLocationSource,
  private val estimator: RouteEstimator,
  private val handoff: NavigationHandoff,
  private val scope: CoroutineScope,
  private val clock: () -> Long = System::currentTimeMillis,
) : Navigator {
  private val _events = MutableSharedFlow<NavEvent>(extraBufferCapacity = 64)
  override val events: SharedFlow<NavEvent> = _events.asSharedFlow()

  private val straightLine = StraightLineRouteEstimator()
  private var tracking: Job? = null

  override suspend fun currentLocation(): LatLng? = location.current()

  override suspend fun preview(destination: LatLng, name: String): RoutePreview {
    val from = location.current() ?: return RoutePreview(0, 0, listOf(destination))
    return estimate(from, destination) ?: straightLine.estimate(from, destination)
  }

  override suspend fun startGuidance(destination: LatLng, name: String, address: String) {
    track(destination)
    handoff.navigateTo(destination, name)
  }

  override suspend fun handOver(destination: LatLng, name: String, address: String) {
    stopGuidance()
    handoff.navigateTo(destination, name)
  }

  override fun stopGuidance() {
    tracking?.cancel()
    tracking = null
  }

  override fun openNavi() {
    handoff.openMaps()
  }

  private fun track(destination: LatLng) {
    tracking?.cancel()
    tracking =
      scope.launch {
        var trip: PickupTrack.Trip? = null
        var tripAt = 0L
        while (isActive) {
          val here = location.current()
          if (here != null && (trip == null || clock() - tripAt >= PickupTrack.TRIP_REFRESH_MILLIS)) {
            estimate(here, destination)?.let {
              trip = PickupTrack.Trip(it.distanceMeters, it.durationSeconds, here)
              tripAt = clock()
            }
          }
          PickupTrack.progress(here, destination, trip, clock())?.let { _events.tryEmit(it) }
          if (PickupTrack.arrived(here, destination)) {
            _events.tryEmit(NavEvent.Arrived(clock()))
            break
          }
          delay(PickupTrack.POLL_MILLIS)
        }
      }
  }

  private suspend fun estimate(from: LatLng, to: LatLng): RoutePreview? =
    try {
      estimator.estimate(from, to)
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      null
    }
}
