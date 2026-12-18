package com.kscho.way.domain.pickup

import com.kscho.way.domain.gateway.Navigator
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.NavEvent
import com.kscho.way.domain.model.route.RoutePreview
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertNull
import org.junit.Test

class PickupCoordinatorThreadTest {
  private class QuietNavigator : Navigator {
    override val events = MutableSharedFlow<NavEvent>(extraBufferCapacity = 1_024)

    override suspend fun currentLocation(): LatLng? = null

    override suspend fun preview(destination: LatLng, name: String) = RoutePreview(4_000, 12 * 60)

    override suspend fun startGuidance(destination: LatLng, name: String, address: String) = Unit

    override fun stopGuidance() = Unit

    override suspend fun handOver(destination: LatLng, name: String, address: String) = Unit

    override fun openNavi() = Unit
  }

  @Test
  fun cancelOnAnotherThread_whileEventsPourIn_neverBringsTheCanceledPickupBack() = runBlocking {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val navigator = QuietNavigator()
    val coordinator = PickupCoordinator(FakePickupRepository(), FakePickupHistory(), navigator, FakeBoardingSensor(), FakePassengerMessenger(), scope, tickMillis = 1)
    try {
      repeat(ROUNDS) { round ->
        val started = coordinator.start(Fixtures.plan())
        val progress = NavEvent.Progress(null, 10 * 60, 3_000, started.arrivalAtMillis)
        val pouring =
          scope.launch {
            while (isActive) {
              navigator.events.tryEmit(progress)
              yield()
            }
          }
        Thread.sleep(1)
        coordinator.cancel()
        pouring.cancelAndJoin()
        Thread.sleep(2)
        assertNull("$round 번째 취소 뒤 픽업이 되살아남", coordinator.state.value)
      }
    } finally {
      scope.cancel()
    }
  }

  private companion object {
    const val ROUNDS = 300
  }
}
