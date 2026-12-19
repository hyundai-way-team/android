package com.kscho.way.data.tmap.route

import com.kscho.way.data.tmap.RouteDetail
import com.kscho.way.data.tmap.TmapFailure
import com.kscho.way.data.tmap.TmapResult
import com.kscho.way.data.tmap.TmapRoute
import com.kscho.way.data.tmap.TmapRoutes
import com.kscho.way.data.tmap.TmapTurn
import com.kscho.way.data.tmap.turnKindOf
import com.kscho.way.domain.gateway.Navigator
import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.NavEvent
import com.kscho.way.domain.model.route.RoutePreview
import com.kscho.way.domain.model.route.TurnInstruction
import com.kscho.way.domain.model.route.TurnKind
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TmapRouteNavigatorTest {
  // 차에서 북쪽 300m → 동쪽 200m → 북쪽 100m 에 픽업 위치
  private val car = LatLng(37.5, 127.0)
  private val corner = Geo.offset(car, east = 0.0, north = 300.0)
  private val bend = Geo.offset(corner, east = 200.0, north = 0.0)
  private val pickup = Geo.offset(bend, east = 0.0, north = 100.0)
  private val path = listOf(car, corner, bend, pickup)
  private val tmapRoute =
    TmapRoute(
      meters = 600,
      seconds = 120,
      path = path,
      turns =
        listOf(
          TmapTurn(corner, 1, 13, turnKindOf(13), "우회전", "세종대로"),
          TmapTurn(bend, 2, 12, turnKindOf(12), "좌회전", "을지로"),
          TmapTurn(pickup, 3, 201, turnKindOf(201), "도착", ""),
        ),
    )

  /** Pleos 내비 자리. preview 는 requestTrip 의 답이고, 진행은 시험이 [events] 로 낸다. */
  private class FakeBase : Navigator {
    override val events = MutableSharedFlow<NavEvent>(extraBufferCapacity = 64)
    var location: LatLng? = null
    var answer = RoutePreview(5_000, 900, emptyList())
    var broken: Exception? = null
    var previews = 0
    val guided = mutableListOf<LatLng>()
    var failGuidance: Exception? = null
    var stopped = 0
    var handedOver = 0
    var naviOpened = 0

    override suspend fun currentLocation(): LatLng? = location

    override suspend fun preview(destination: LatLng, name: String): RoutePreview {
      previews++
      broken?.let { throw it }
      return answer
    }

    override suspend fun startGuidance(destination: LatLng, name: String, address: String) {
      failGuidance?.let { throw it }
      guided += destination
    }

    override fun stopGuidance() {
      stopped++
    }

    override suspend fun handOver(destination: LatLng, name: String, address: String) {
      handedOver++
    }

    override fun openNavi() {
      naviOpened++
    }
  }

  private class FakeRoutes(private val clock: () -> Long) : TmapRoutes {
    var answer: (LatLng) -> TmapResult<TmapRoute> = { TmapResult.Unavailable(TmapFailure.NETWORK) }
    var delayMillis = 0L
    val asked = mutableListOf<Triple<LatLng, LatLng, RouteDetail>>()
    val askedAt = mutableListOf<Long>()
    val reserves = mutableListOf<Int>()

    override suspend fun carRoute(from: LatLng, to: LatLng, detail: RouteDetail, searchOption: Int, reserve: Int): TmapResult<TmapRoute> {
      asked += Triple(from, to, detail)
      askedAt += clock()
      reserves += reserve
      if (delayMillis > 0) delay(delayMillis)
      return answer(from)
    }

    override suspend fun pedestrianRoute(from: LatLng, to: LatLng, startName: String, endName: String): TmapResult<TmapRoute> =
      error("보행자 경로는 묻지 않아요")
  }

  private val base = FakeBase().apply { location = car }

  private fun TestScope.routes() = FakeRoutes { testScheduler.currentTime }

  private fun TestScope.navigator(routes: TmapRoutes) = TmapRouteNavigator(base, routes, backgroundScope, clock = { testScheduler.currentTime })

  private fun TestScope.eventsOf(navigator: Navigator): MutableList<NavEvent> {
    val events = mutableListOf<NavEvent>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { navigator.events.toList(events) }
    return events
  }

  /** Pleos 내비가 3초마다 내는 진행. 남은 시간은 일부러 TMAP 과 다른 값(999초)으로 둔다. */
  private fun TestScope.report(at: LatLng?) {
    base.events.tryEmit(NavEvent.Progress(at, 999, 9_999, testScheduler.currentTime + 999_000L))
    runCurrent()
  }

  private fun alongPath(meters: Double) = Geo.pointAlong(path, meters)

  @Test
  fun wrap_withoutTmap_isTheBaseNavigator() = runTest {
    assertSame(base, TmapRouteNavigator.wrap(base, null, backgroundScope))
  }

  @Test
  fun preview_takesPathDistanceAndTimeFromTmap() = runTest {
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }

    assertEquals(RoutePreview(600, 120, path, fromTmap = true), navigator(routes).preview(pickup, "픽업 위치"))
    assertEquals(listOf(Triple(car, pickup, RouteDetail.FULL)), routes.asked)
  }

  @Test
  fun preview_whenTmapCannotAnswer_usesTheBaseAnswer_thenTheStraightLine() = runTest {
    val routes = routes()
    val navigator = navigator(routes)

    for (failure in listOf(TmapResult.Unavailable(TmapFailure.QUOTA), TmapResult.NoRoute, TmapResult.Empty)) {
      routes.answer = { failure }
      assertEquals(base.answer, navigator.preview(pickup, "픽업 위치"))
    }
    routes.answer = { TmapResult.Found(tmapRoute.copy(path = emptyList(), turns = emptyList())) }
    assertEquals(base.answer, navigator.preview(pickup, "픽업 위치"))
    routes.answer = { throw IOException("끊김") }
    assertEquals(base.answer, navigator.preview(pickup, "픽업 위치"))

    base.broken = IllegalStateException("내비에 연결하지 못했어요")
    val guess = navigator.preview(pickup, "픽업 위치")
    val meters = Geo.distanceMeters(car, pickup) * 1.3
    assertEquals(RoutePreview(meters.roundToInt(), (meters / 7.0).roundToInt(), listOf(car, pickup)), guess)
    assertFalse(guess.fromTmap)
  }

  @Test
  fun preview_withoutACarLocation_doesNotAskTmap() = runTest {
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }
    base.location = null

    assertEquals(base.answer, navigator(routes).preview(pickup, "픽업 위치"))
    assertTrue(routes.asked.isEmpty())

    base.broken = IllegalStateException("내비에 연결하지 못했어요")
    try {
      navigator(routes).preview(pickup, "픽업 위치")
      fail("어림할 출발지가 없으면 내비의 실패를 그대로 알려야 해요")
    } catch (e: IllegalStateException) {
      assertEquals("내비에 연결하지 못했어요", e.message)
    }
  }

  @Test
  fun preview_waitsForTmapNoLongerThanTheTimeout() = runTest {
    val routes = routes().apply {
      answer = { TmapResult.Found(tmapRoute) }
      delayMillis = 30_000
    }

    assertEquals(base.answer, navigator(routes).preview(pickup, "픽업 위치"))
    assertEquals(TmapRouteNavigator.TIMEOUT_MILLIS, testScheduler.currentTime)
    assertEquals(1, base.previews)
  }

  @Test
  fun guidance_afterATmapPreview_scalesTheTmapEtaAlongThePath_andEmitsTheNextTurn() = runTest {
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }
    val navigator = navigator(routes)
    val events = eventsOf(navigator)
    navigator.preview(pickup, "픽업 위치")
    navigator.startGuidance(pickup, "픽업 위치", "주소")
    assertEquals(listOf(pickup), base.guided)

    val here = alongPath(150.0)
    report(here)

    assertEquals(
      listOf(NavEvent.Rerouted(path, fromTmap = true), NavEvent.Progress(here, 90, 450, 90_000L), NavEvent.Turn(TurnInstruction(TurnKind.RIGHT, 150, "세종대로"))),
      events,
    )
    assertEquals(1, routes.asked.size)

    events.clear()
    advanceTimeBy(3_000)
    report(alongPath(520.0))
    assertEquals(NavEvent.Turn(TurnInstruction(TurnKind.STRAIGHT, 80, "을지로")), events.last())
  }

  @Test
  fun guidance_withoutATmapRoute_passesTheBaseProgressThrough_andAsksAgainOnlyAfterTwoMinutes() = runTest {
    val routes = routes()
    val navigator = navigator(routes)
    val events = eventsOf(navigator)
    navigator.startGuidance(pickup, "픽업 위치", "주소")

    report(car)
    assertEquals(listOf(NavEvent.Progress(car, 999, 9_999, 999_000L)), events)
    assertEquals(1, routes.asked.size)

    repeat(39) {
      advanceTimeBy(3_000)
      report(car)
    }
    assertEquals(1, routes.asked.size)
    assertTrue(events.all { it is NavEvent.Progress && it.remainingSeconds == 999 })

    routes.answer = { TmapResult.Found(tmapRoute) }
    advanceTimeBy(3_000)
    report(car)
    assertEquals(listOf(0L, TmapRouteNavigator.REFRESH_MILLIS), routes.askedAt)
    val now = testScheduler.currentTime
    assertEquals(
      listOf(
        NavEvent.Progress(car, 999, 9_999, now + 999_000L),
        NavEvent.Rerouted(path, fromTmap = true),
        NavEvent.Progress(car, 120, 600, now + 120_000L),
        NavEvent.Turn(TurnInstruction(TurnKind.RIGHT, 300, "세종대로")),
      ),
      events.takeLast(4),
    )
  }

  @Test
  fun guidance_startedLongAfterThePreview_asksTmapAgain() = runTest {
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }
    val navigator = navigator(routes)
    val events = eventsOf(navigator)
    navigator.preview(pickup, "픽업 위치")
    advanceTimeBy(TmapRouteNavigator.REFRESH_MILLIS)
    navigator.startGuidance(pickup, "픽업 위치", "주소")

    report(car)
    assertEquals(2, routes.asked.size)
    assertTrue(NavEvent.Rerouted(path, fromTmap = true) in events)
  }

  @Test
  fun guidance_startedLongAfterThePreview_keepsTheTmapEta_untilTheNewAnswer() = runTest {
    // D-04 에서 TMAP 으로 미리 본 뒤 목적지를 고르느라 2분 넘게 지나 출발한다
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }
    val navigator = navigator(routes)
    val events = eventsOf(navigator)
    navigator.preview(pickup, "픽업 위치")
    advanceTimeBy(3 * 60_000L)
    routes.delayMillis = 1_000
    navigator.startGuidance(pickup, "픽업 위치", "주소")

    report(car)
    // 첫 진행부터 미리 본 TMAP 경로로 줄인 값이다. Pleos 의 999초는 나오지 않는다
    val first = events.filterIsInstance<NavEvent.Progress>().single()
    assertEquals(120, first.remainingSeconds)
    assertEquals(2, routes.asked.size)

    advanceTimeBy(1_000)
    runCurrent()
    assertTrue(events.filterIsInstance<NavEvent.Progress>().none { it.remainingSeconds == 999 })
    assertEquals(listOf(0L, 3 * 60_000L), routes.askedAt)
  }

  @Test
  fun guidance_forAnotherPoint_doesNotUseThePreviewedRoute() = runTest {
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }
    val navigator = navigator(routes)
    val events = eventsOf(navigator)
    navigator.preview(pickup, "픽업 위치")
    routes.answer = { TmapResult.Unavailable(TmapFailure.NETWORK) }
    navigator.startGuidance(Geo.offset(pickup, east = 50.0, north = 0.0), "다른 자리", "주소")

    report(car)
    assertEquals(listOf(NavEvent.Progress(car, 999, 9_999, 999_000L)), events)
  }

  @Test
  fun aMissedPathChange_comesAgainWithTheNextProgress() = runTest {
    // 출발 뒤 첫 TMAP 답의 경로선을 받는 쪽이 놓친다(PickupCoordinator 는 픽업을 서버에 만들기 전에 온 일을 버린다)
    val newPath = listOf(car, Geo.offset(car, east = 0.0, north = 200.0), pickup)
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute.copy(path = newPath)) } }
    val navigator = navigator(routes)
    navigator.startGuidance(pickup, "픽업 위치", "주소")
    report(car)
    assertEquals(1, routes.asked.size)

    val events = eventsOf(navigator)
    advanceTimeBy(3_000)
    report(car)
    assertEquals(NavEvent.Rerouted(newPath, fromTmap = true), events.first())
    assertTrue(events[1] is NavEvent.Progress)
    assertEquals(1, routes.asked.size)
  }

  @Test
  fun reroutes_refusedByTheQuota_doNotCountTowardsTheLimit() = runTest {
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }
    val navigator = navigator(routes)
    navigator.preview(pickup, "픽업 위치")
    // 기기 경로 몫이 비어 다시 찾기가 TMAP 에 닿지 못하다가 200초 뒤에 풀린다
    routes.answer = { if (testScheduler.currentTime < 200_000L) TmapResult.Unavailable(TmapFailure.THROTTLED) else TmapResult.Found(tmapRoute) }
    navigator.startGuidance(pickup, "픽업 위치", "주소")

    val detour = Geo.offset(car, east = 100.0, north = 100.0)
    while (testScheduler.currentTime <= 420_000L) {
      report(detour)
      advanceTimeBy(3_000)
    }

    // 몫 때문에 묻지 못한 30초마다의 다시 찾기 여섯 번은 세지 않아서, 몫이 풀린 뒤 다섯 번을 다 쓴다
    assertEquals(listOf(0L, 30_000L, 60_000L, 90_000L, 120_000L, 150_000L, 180_000L), routes.askedAt.filter { it < 200_000L })
    // 다섯 번을 다 쓴 뒤로는 2분마다 새로 묻기만(330초 다음은 450초)
    assertEquals(listOf(210_000L, 240_000L, 270_000L, 300_000L, 330_000L), routes.askedAt.filter { it >= 200_000L })
  }

  @Test
  fun previews_leaveRouteQuotaForGuidance_guidanceDoesNot() = runTest {
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }
    val navigator = navigator(routes)
    navigator.preview(pickup, "픽업 위치")
    advanceTimeBy(TmapRouteNavigator.REFRESH_MILLIS)
    navigator.startGuidance(pickup, "픽업 위치", "주소")
    report(car)

    assertEquals(listOf(TmapRouteNavigator.GUIDANCE_RESERVE, 0), routes.reserves)
  }

  @Test
  fun guidance_refreshesTmapAtMostEveryTwoMinutes() = runTest {
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }
    val navigator = navigator(routes)
    navigator.preview(pickup, "픽업 위치")
    navigator.startGuidance(pickup, "픽업 위치", "주소")

    var driven = 0.0
    while (testScheduler.currentTime < 6 * 60_000L) {
      report(alongPath(driven))
      advanceTimeBy(3_000)
      driven = (driven + 1.0).coerceAtMost(500.0)
    }
    assertEquals(listOf(0L, 120_000L, 240_000L), routes.askedAt)
  }

  @Test
  fun shortDetour_underThirtySeconds_doesNotReroute() = runTest {
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }
    val navigator = navigator(routes)
    navigator.preview(pickup, "픽업 위치")
    navigator.startGuidance(pickup, "픽업 위치", "주소")

    val detour = Geo.offset(car, east = 100.0, north = 100.0)
    repeat(9) {
      report(detour)
      advanceTimeBy(3_000)
    }
    report(alongPath(150.0))
    advanceTimeBy(3_000)
    report(alongPath(160.0))
    assertEquals(1, routes.asked.size)
  }

  @Test
  fun offRouteForThirtySeconds_reroutes_atMostFiveTimesPerPickup() = runTest {
    // TMAP 이 늘 같은 길을 줘서 차는 계속 벗어나 있다
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }
    val navigator = navigator(routes)
    val events = eventsOf(navigator)
    navigator.preview(pickup, "픽업 위치")
    navigator.startGuidance(pickup, "픽업 위치", "주소")

    val detour = Geo.offset(car, east = 100.0, north = 100.0)
    while (testScheduler.currentTime <= 300_000L) {
      report(detour)
      advanceTimeBy(3_000)
    }

    // 미리 보기, 30초마다 다시 찾기 다섯 번, 그 뒤로는 2분마다 새로 묻기만
    assertEquals(listOf(0L, 30_000L, 60_000L, 90_000L, 120_000L, 150_000L, 270_000L), routes.askedAt)
    assertTrue(events.filterIsInstance<NavEvent.Rerouted>().all { it.path == path && it.fromTmap })
    assertTrue(routes.asked.drop(1).all { it.first == detour && it.second == pickup })
  }

  @Test
  fun reroute_isCountedPerPickup() = runTest {
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }
    val navigator = navigator(routes)
    val detour = Geo.offset(car, east = 100.0, north = 100.0)
    navigator.preview(pickup, "픽업 위치")
    navigator.startGuidance(pickup, "픽업 위치", "주소")
    while (testScheduler.currentTime <= 160_000L) {
      report(detour)
      advanceTimeBy(3_000)
    }
    assertEquals(6, routes.asked.size)

    navigator.stopGuidance()
    navigator.startGuidance(pickup, "픽업 위치", "주소")
    report(detour)
    val start = testScheduler.currentTime
    while (testScheduler.currentTime <= start + 31_000L) {
      advanceTimeBy(3_000)
      report(detour)
    }
    // 새 픽업은 처음 경로 물음 하나와 다시 찾기 하나
    assertEquals(8, routes.asked.size)
  }

  @Test
  fun stopGuidance_andHandOver_stopRewriting_andReachTheBase() = runTest {
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }
    val navigator = navigator(routes)
    val events = eventsOf(navigator)
    navigator.preview(pickup, "픽업 위치")
    navigator.startGuidance(pickup, "픽업 위치", "주소")
    navigator.stopGuidance()
    assertEquals(1, base.stopped)

    report(alongPath(150.0))
    assertEquals(listOf(NavEvent.Progress(alongPath(150.0), 999, 9_999, 999_000L)), events)

    navigator.startGuidance(pickup, "픽업 위치", "주소")
    navigator.handOver(pickup, "목적지", "주소")
    assertEquals(1, base.handedOver)
    events.clear()
    report(alongPath(150.0))
    assertEquals(1, events.size)
    navigator.openNavi()
    assertEquals(1, base.naviOpened)
  }

  @Test
  fun otherEvents_passThroughUnchanged() = runTest {
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }
    val navigator = navigator(routes)
    val events = eventsOf(navigator)
    navigator.preview(pickup, "픽업 위치")
    navigator.startGuidance(pickup, "픽업 위치", "주소")

    report(null)
    base.events.tryEmit(NavEvent.Arrived(42L))
    runCurrent()
    assertEquals(listOf(NavEvent.Progress(null, 999, 9_999, 999_000L), NavEvent.Arrived(42L)), events)
  }

  @Test
  fun startGuidance_whenTheBaseFails_rethrows_andDoesNotTrack() = runTest {
    val routes = routes().apply { answer = { TmapResult.Found(tmapRoute) } }
    val navigator = navigator(routes)
    val events = eventsOf(navigator)
    navigator.preview(pickup, "픽업 위치")
    base.failGuidance = IllegalStateException("내비에 연결하지 못했어요")

    try {
      navigator.startGuidance(pickup, "픽업 위치", "주소")
      fail("내비 실패를 알려야 해요")
    } catch (e: IllegalStateException) {
      assertEquals("내비에 연결하지 못했어요", e.message)
    }
    report(alongPath(150.0))
    assertEquals(listOf(NavEvent.Progress(alongPath(150.0), 999, 9_999, 999_000L)), events)
  }
}
