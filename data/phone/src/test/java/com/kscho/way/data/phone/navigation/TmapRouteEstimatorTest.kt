package com.kscho.way.data.phone.navigation

import com.kscho.way.data.phone.location.PhoneLocationSource
import com.kscho.way.data.tmap.RouteDetail
import com.kscho.way.data.tmap.TmapFailure
import com.kscho.way.data.tmap.TmapResult
import com.kscho.way.data.tmap.TmapRoute
import com.kscho.way.data.tmap.TmapRoutes
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.NavEvent
import com.kscho.way.domain.model.route.RoutePreview
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TmapRouteEstimatorTest {
  private val car = LatLng(37.557213, 126.958694)
  private val pickup = LatLng(37.5567, 126.942)

  private class FakeRoutes(var answer: suspend () -> TmapResult<TmapRoute>) : TmapRoutes {
    val asked = mutableListOf<RouteDetail>()

    override suspend fun carRoute(from: LatLng, to: LatLng, detail: RouteDetail, searchOption: Int): TmapResult<TmapRoute> {
      asked += detail
      return answer()
    }

    override suspend fun pedestrianRoute(from: LatLng, to: LatLng, startName: String, endName: String): TmapResult<TmapRoute> =
      error("보행자 경로는 묻지 않아요")
  }

  private class CountingEstimator(private val answer: RoutePreview? = RoutePreview(3_000, 600, emptyList())) : RouteEstimator {
    var calls = 0

    override suspend fun estimate(from: LatLng, to: LatLng): RoutePreview? {
      calls++
      return answer
    }
  }

  private val totals = TmapRoute(2_100, 330, emptyList(), emptyList())

  @Test
  fun tmapAnswer_becomesTheRoutePreview_withoutAskingTheServer() = runTest {
    val routes = FakeRoutes { TmapResult.Found(totals) }
    val server = CountingEstimator()

    assertEquals(RoutePreview(2_100, 330, listOf(car, pickup), fromTmap = true), TmapRouteEstimator(routes, server).estimate(car, pickup))
    assertEquals(listOf(RouteDetail.TOTALS), routes.asked)
    assertEquals(0, server.calls)
  }

  @Test
  fun aTmapPath_isKeptWhenThereIsOne() = runTest {
    val path = listOf(car, LatLng(37.557, 126.95), pickup)
    val routes = FakeRoutes { TmapResult.Found(totals.copy(path = path)) }
    assertEquals(path, TmapRouteEstimator(routes, CountingEstimator(), detail = RouteDetail.FULL).estimate(car, pickup)?.path)
    assertEquals(listOf(RouteDetail.FULL), routes.asked)
  }

  @Test
  fun anyTmapFailure_asksTheServerNext() = runTest {
    val server = CountingEstimator()
    val answers =
      listOf<suspend () -> TmapResult<TmapRoute>>(
        { TmapResult.Unavailable(TmapFailure.QUOTA) },
        { TmapResult.Unavailable(TmapFailure.BAD_KEY) },
        { TmapResult.NoRoute },
        { TmapResult.Empty },
        { throw IOException("끊김") },
      )
    for (answer in answers) {
      assertEquals(RoutePreview(3_000, 600, emptyList()), TmapRouteEstimator(FakeRoutes(answer), server).estimate(car, pickup))
    }
    assertEquals(answers.size, server.calls)
  }

  @Test
  fun slowTmap_isNotWaitedForLongerThanTheTimeout() = runTest {
    val routes =
      FakeRoutes {
        delay(30_000)
        TmapResult.Found(totals)
      }
    val server = CountingEstimator()

    assertEquals(RoutePreview(3_000, 600, emptyList()), TmapRouteEstimator(routes, server).estimate(car, pickup))
    assertEquals(3_500L, testScheduler.currentTime)
    assertEquals(1, server.calls)
  }

  @Test
  fun chain_tmapThenServerThenStraightLine() = runTest {
    val chain = TmapRouteEstimator(FakeRoutes { TmapResult.Unavailable(TmapFailure.NETWORK) }, ServerRouteEstimator({ _, _ -> throw IOException("서버에 닿지 않음") }))
    assertEquals(StraightLineRouteEstimator().estimate(car, pickup), chain.estimate(car, pickup))
  }

  @Test
  fun wrap_withoutTmap_keepsTheFallback() {
    val server = ServerRouteEstimator({ _, _ -> error("묻지 않음") })
    assertSame(server, TmapRouteEstimator.wrap(server, null))
    assertTrue(TmapRouteEstimator.wrap(server, FakeRoutes { TmapResult.Empty }) is TmapRouteEstimator)
  }

  @Test
  fun whileDriving_tmapIsAskedEveryTwoMinutes_andScaledInBetween() = runTest {
    var calls = 0
    val routes =
      FakeRoutes {
        calls++
        TmapResult.Found(totals)
      }
    val location =
      object : PhoneLocationSource {
        override var last: LatLng? = car

        override suspend fun current(): LatLng? = car
      }
    val handoff =
      object : NavigationHandoff {
        override fun navigateTo(destination: LatLng, name: String) = true

        override fun openMaps() = true
      }
    val navigator = PhoneNavigator(location, TmapRouteEstimator(routes, CountingEstimator()), handoff, backgroundScope, clock = { testScheduler.currentTime })
    val events = mutableListOf<NavEvent>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { navigator.events.toList(events) }

    navigator.startGuidance(pickup, "픽업 위치", "")
    runCurrent()
    assertEquals(1, calls)
    assertEquals(2_100, (events.last() as NavEvent.Progress).remainingMeters)

    advanceTimeBy(117_001)
    assertEquals(1, calls)
    assertEquals(330, (events.last() as NavEvent.Progress).remainingSeconds)

    advanceTimeBy(3_000)
    assertEquals(2, calls)
    assertEquals(120_000L, TmapRouteEstimator(routes, CountingEstimator()).refreshMillis)
  }
}
