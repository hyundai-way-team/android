package com.kscho.way.data.phone.navigation

import com.kscho.way.data.navigation.PickupTrack
import com.kscho.way.data.phone.location.PhoneLocationSource
import com.kscho.way.domain.gateway.Navigator
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.NavEvent
import com.kscho.way.domain.model.route.RoutePreview
import java.util.concurrent.atomic.AtomicReference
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
        val trip = AtomicReference<PickupTrack.Trip?>(null)
        var askedAt = 0L
        var asking: Job? = null
        while (isActive) {
          var here = location.current()
          if (here != null && trip.get() == null) {
            val from: LatLng = here
            askedAt = clock()
            estimate(from, destination)?.let { trip.set(PickupTrack.Trip(it.distanceMeters, it.durationSeconds, from)) }
            if (clock() > askedAt) here = location.current() ?: here
          } else if (here != null && asking?.isActive != true && clock() - askedAt >= estimator.refreshMillis) {
            val from: LatLng = here
            askedAt = clock()
            asking = launch { estimate(from, destination)?.let { trip.set(PickupTrack.Trip(it.distanceMeters, it.durationSeconds, from)) } }
          }
          PickupTrack.progress(here, destination, trip.get(), clock())?.let { _events.tryEmit(it) }
          if (PickupTrack.arrived(here, destination)) {
            _events.tryEmit(NavEvent.Arrived(clock()))
            break
          }
          delay(PickupTrack.POLL_MILLIS)
        }
        asking?.cancel()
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
