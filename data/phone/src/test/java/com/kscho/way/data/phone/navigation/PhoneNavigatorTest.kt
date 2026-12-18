package com.kscho.way.data.phone.navigation

import com.kscho.way.data.phone.location.PhoneLocationSource
import com.kscho.way.data.response.CarRouteResponse
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.NavEvent
import com.kscho.way.domain.model.route.RoutePreview
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneNavigatorTest {
  private val pickup = LatLng(37.5, 127.0)
  private val far = LatLng(37.51, 127.0)
  private val half = LatLng(37.505, 127.0)
  private val near = LatLng(37.5002, 127.0)
  private val restaurant = LatLng(37.5620, 126.9250)

  private class FakeLocation(vararg fixes: LatLng?) : PhoneLocationSource {
    private val queue = ArrayDeque(fixes.toList())
    override var last: LatLng? = null
    var asked = 0

    override suspend fun current(): LatLng? {
      asked++
      val next = if (queue.size > 1) queue.removeFirst() else queue.firstOrNull()
      if (next != null) last = next
      return next
    }
  }

  private class FakeHandoff : NavigationHandoff {
    val navigated = mutableListOf<Pair<LatLng, String>>()
    var mapsOpened = 0

    override fun navigateTo(destination: LatLng, name: String): Boolean {
      navigated += destination to name
      return true
    }

    override fun openMaps(): Boolean {
      mapsOpened++
      return true
    }
  }

  private class CountingEstimator(private val answer: suspend (LatLng, LatLng) -> RoutePreview? = { from, to -> StraightLineRouteEstimator().estimate(from, to) }) : RouteEstimator {
    var calls = 0

    override suspend fun estimate(from: LatLng, to: LatLng): RoutePreview? {
      calls++
      return answer(from, to)
    }
  }

  private val handoff = FakeHandoff()

  private fun TestScope.navigator(location: PhoneLocationSource, estimator: RouteEstimator = CountingEstimator()) =
    PhoneNavigator(location, estimator, handoff, backgroundScope, clock = { testScheduler.currentTime })

  private fun TestScope.eventsOf(navigator: PhoneNavigator): MutableList<NavEvent> {
    val events = mutableListOf<NavEvent>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { navigator.events.toList(events) }
    return events
  }

  @Test
  fun startGuidance_onlyTracks_andReportsProgressEveryThreeSeconds() = runTest {
    val navigator = navigator(FakeLocation(far))
    val events = eventsOf(navigator)

    navigator.startGuidance(pickup, "신촌 XX 빌라 골목 입구 앞", "서울 서대문구")
    assertTrue(handoff.navigated.isEmpty())
    runCurrent()

    val first = events.single() as NavEvent.Progress
    assertEquals(far, first.location)
    assertNear(1_447, first.remainingMeters, 3)
    assertNear(207, first.remainingSeconds, 1)
    assertEquals(first.remainingSeconds * 1_000L, first.arrivalAtMillis)

    advanceTimeBy(3_001)
    assertEquals(2, events.size)
  }

  @Test
  fun trip_isAskedAtStartThenEveryFifteenSeconds() = runTest {
    val estimator = CountingEstimator()
    val navigator = navigator(FakeLocation(far, half), estimator)
    val events = eventsOf(navigator)
    navigator.startGuidance(pickup, "픽업 위치", "")
    runCurrent()
    assertEquals(1, estimator.calls)

    advanceTimeBy(12_001)
    assertEquals(1, estimator.calls)
    val atHalf = events.last() as NavEvent.Progress
    assertNear(723, atHalf.remainingMeters, 3)

    advanceTimeBy(3_000)
    assertEquals(2, estimator.calls)
  }

  @Test
  fun serverEstimate_isAskedOncePerMinute_andScaledInBetween() = runTest {
    var calls = 0
    val estimator =
      ServerRouteEstimator({ _, _ ->
        calls++
        CarRouteResponse(2_000, 300, CarRouteResponse.TMAP)
      })
    val navigator = navigator(FakeLocation(far, far, far, far, half), estimator)
    val events = eventsOf(navigator)
    navigator.startGuidance(pickup, "픽업 위치", "")
    runCurrent()
    assertEquals(1, calls)
    assertEquals(2_000, (events.last() as NavEvent.Progress).remainingMeters)

    advanceTimeBy(57_001)
    assertEquals(1, calls)
    assertNear(1_000, (events.last() as NavEvent.Progress).remainingMeters, 5)

    advanceTimeBy(3_000)
    assertEquals(2, calls)
  }

  @Test
  fun aSlowFirstAnswer_isWaitedFor_thenTheNewestFixIsUsed() = runTest {
    val estimator = CountingEstimator { from, to -> delay(5_000).let { RoutePreview(2_000, 300, listOf(from, to)) } }
    val navigator = navigator(FakeLocation(far, half), estimator)
    val events = eventsOf(navigator)
    navigator.startGuidance(pickup, "픽업 위치", "")
    runCurrent()
    assertTrue(events.isEmpty())

    advanceTimeBy(5_001)
    val first = events.single() as NavEvent.Progress
    assertEquals(half, first.location)
    assertNear(1_000, first.remainingMeters, 5)
  }

  @Test
  fun aSlowRefresh_doesNotStopProgressOrArrival() = runTest {
    val estimator = CountingEstimator { from, to ->
      if (from != far) delay(8_000)
      StraightLineRouteEstimator().estimate(from, to)
    }
    val navigator = navigator(FakeLocation(far, far, far, far, far, half, half, near), estimator)
    val events = eventsOf(navigator)
    navigator.startGuidance(pickup, "픽업 위치", "")
    runCurrent()

    advanceTimeBy(18_001)
    assertEquals(2, estimator.calls)
    assertEquals(half, (events.last() as NavEvent.Progress).location)
    assertEquals(7, events.size)

    advanceTimeBy(3_000)
    assertEquals(NavEvent.Arrived(21_000L), events.last())
  }

  @Test
  fun arrival_isToldOnceWithinThirtyFiveMeters_andPollingStops() = runTest {
    val location = FakeLocation(far, near)
    val navigator = navigator(location)
    val events = eventsOf(navigator)
    navigator.startGuidance(pickup, "픽업 위치", "")
    runCurrent()
    advanceTimeBy(3_001)

    assertEquals(NavEvent.Arrived(3_000L), events.last())
    assertEquals(2, location.asked)
    advanceTimeBy(30_000)
    assertEquals(2, location.asked)
    assertEquals(1, events.count { it is NavEvent.Arrived })
  }

  @Test
  fun withoutAnyFix_nothingIsReported() = runTest {
    val navigator = navigator(FakeLocation(null))
    val events = eventsOf(navigator)
    navigator.startGuidance(pickup, "픽업 위치", "")
    advanceTimeBy(10_000)
    assertTrue(events.isEmpty())
  }

  @Test
  fun stopGuidance_stopsPolling() = runTest {
    val location = FakeLocation(far)
    val navigator = navigator(location)
    navigator.startGuidance(pickup, "픽업 위치", "")
    runCurrent()
    navigator.stopGuidance()
    advanceTimeBy(10_000)
    assertEquals(1, location.asked)
  }

  @Test
  fun handOver_stopsTracking_andHandsTheDestinationOver() = runTest {
    val location = FakeLocation(far)
    val navigator = navigator(location)
    navigator.startGuidance(pickup, "픽업 위치", "")
    runCurrent()

    navigator.handOver(restaurant, "연남동 00 식당", "서울 마포구 연남동")
    advanceTimeBy(10_000)
    assertEquals(restaurant to "연남동 00 식당", handoff.navigated.last())
    assertEquals(1, location.asked)
  }

  @Test
  fun preview_usesTheEstimator_andFallsBackToAStraightLine() = runTest {
    val told = navigator(FakeLocation(far), CountingEstimator { _, _ -> RoutePreview(5_000, 600) })
    assertEquals(RoutePreview(5_000, 600), told.preview(pickup, "픽업 위치"))

    val broken = navigator(FakeLocation(far), CountingEstimator { _, _ -> throw IOException("길 찾기 서버 없음") })
    val guess = broken.preview(pickup, "픽업 위치")
    assertNear(1_447, guess.distanceMeters, 3)
    assertEquals(listOf(far, pickup), guess.path)
  }

  @Test
  fun preview_withoutLocation_isEmpty() = runTest {
    assertEquals(RoutePreview(0, 0, listOf(pickup)), navigator(FakeLocation(null)).preview(pickup, "픽업 위치"))
  }

  @Test
  fun openNavi_opensTheMapsApp() = runTest {
    navigator(FakeLocation(far)).openNavi()
    assertEquals(1, handoff.mapsOpened)
  }

  private fun assertNear(expected: Int, actual: Int, tolerance: Int) = assertTrue("$actual ≈ $expected", kotlin.math.abs(expected - actual) <= tolerance)
}
