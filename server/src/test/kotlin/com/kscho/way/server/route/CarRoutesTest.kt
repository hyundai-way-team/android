package com.kscho.way.server.route

import com.kscho.way.data.dto.LatLngDto
import com.kscho.way.data.response.CarRouteResponse
import com.kscho.way.data.response.WalkRouteResponse
import com.kscho.way.server.RateGate
import com.kscho.way.server.walk.WalkAnswer
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** 휴대폰 앱의 차 길 거리·시간: TMAP → OSRM → 직선 어림, 그리고 60초 동안 같은 물음은 다시 묻지 않기. */
class CarRoutesTest {
  private val car = LatLngDto(37.5575, 126.9585)
  private val pickup = LatLngDto(37.5567, 126.942)
  private var now = 0L
  private var tmapAnswer: TmapAnswer = TmapAnswer.Found(1_700, 260)
  private var osrmAnswer: WalkAnswer = WalkAnswer.Found(WalkRouteResponse(listOf(car, pickup), 1_650, 240))
  private var tmapCalls = 0
  private var osrmCalls = 0

  private val tmap: suspend (LatLngDto, LatLngDto) -> TmapAnswer = { _, _ ->
    tmapCalls++
    tmapAnswer
  }
  private val osrm: suspend (LatLngDto, LatLngDto) -> WalkAnswer = { _, _ ->
    osrmCalls++
    osrmAnswer
  }

  private fun routes(withTmap: Boolean = true, osrmTimeoutMillis: Long = CarRoutes.OSRM_TIMEOUT_MILLIS) =
    CarRoutes(tmap = if (withTmap) tmap else null, osrm = osrm, clock = { now }, osrmTimeoutMillis = osrmTimeoutMillis)

  @Test
  fun tmapAnswers_first() = runTest {
    assertEquals(CarRouteResponse(1_700, 260, "tmap"), routes().route(car, pickup))
    assertEquals(0, osrmCalls)
  }

  @Test
  fun withoutTmap_orWhenItCannotAnswer_osrmAnswers() = runTest {
    assertEquals(CarRouteResponse(1_650, 240, "osrm"), routes(withTmap = false).route(car, pickup))

    for (answer in listOf(TmapAnswer.Unavailable, TmapAnswer.NoRoute)) {
      tmapAnswer = answer
      now += CarRoutes.CACHE_MILLIS
      assertEquals(CarRouteResponse(1_650, 240, "osrm"), routes().route(car, pickup))
    }
  }

  @Test
  fun whenNothingAnswers_itGuessesTheStraightLine() = runTest {
    tmapAnswer = TmapAnswer.Unavailable
    osrmAnswer = WalkAnswer.Unavailable
    assertEquals(CarRouteResponse.estimate(car, pickup), routes().route(car, pickup))
    assertEquals("estimate", CarRouteResponse.estimate(car, pickup).source)
  }

  @Test
  fun slowOsrm_isNotWaitedFor() = runTest {
    tmapAnswer = TmapAnswer.Unavailable
    val slow =
      CarRoutes(tmap = tmap, osrm = { _, _ -> delay(10_000).let { osrmAnswer } }, clock = { now }, osrmTimeoutMillis = 3_000)
    assertEquals("estimate", slow.route(car, pickup).source)
  }

  @Test
  fun slowTmap_isNotWaitedFor_andOsrmStillAnswers() = runTest {
    val slow =
      CarRoutes(tmap = { _, _ -> delay(10_000).let { tmapAnswer } }, osrm = osrm, clock = { now }, tmapTimeoutMillis = 3_500)
    assertEquals(CarRouteResponse(1_650, 240, "osrm"), slow.route(car, pickup))
    assertEquals(3_500, testScheduler.currentTime)
  }

  @Test
  fun outsideKorea_isGuessedWithoutAskingAnyone() = runTest {
    val routes = routes()
    val tokyo = LatLngDto(35.6812, 139.7671)
    val pyongyang = LatLngDto(39.0392, 125.7625)
    val jeju = LatLngDto(33.4996, 126.5312)
    val dokdo = LatLngDto(37.2426, 131.8669)

    assertEquals(CarRouteResponse.estimate(car, tokyo), routes.route(car, tokyo))
    assertEquals(CarRouteResponse.estimate(tokyo, pickup), routes.route(tokyo, pickup))
    assertEquals(CarRouteResponse.estimate(pyongyang, pickup), routes.route(pyongyang, pickup))
    assertEquals(0, tmapCalls + osrmCalls)

    routes.route(jeju, LatLngDto(33.51, 126.52))
    routes.route(LatLngDto(37.48, 130.9), dokdo)
    assertEquals(2, tmapCalls)
  }

  @Test
  fun publicOsrm_isAskedOnlySoOftenAcrossAllCallers() = runTest {
    tmapAnswer = TmapAnswer.Unavailable
    val routes = CarRoutes(tmap = tmap, osrm = osrm, clock = { now }, osrmGate = RateGate(2, 60_000) { now })
    assertEquals("osrm", routes.route(car, pickup).source)
    assertEquals("osrm", routes.route(LatLngDto(car.lat + 0.01, car.lng), pickup).source)
    assertEquals("estimate", routes.route(LatLngDto(car.lat + 0.02, car.lng), pickup).source)
    assertEquals(2, osrmCalls)
    assertEquals(3, tmapCalls)

    now += 60_000
    assertEquals("osrm", routes.route(LatLngDto(car.lat + 0.03, car.lng), pickup).source)
  }

  @Test
  fun throwingSources_fallThrough() = runTest {
    val broken = CarRoutes(tmap = { _, _ -> error("TMAP 고장") }, osrm = { _, _ -> error("OSRM 고장") }, clock = { now })
    assertEquals("estimate", broken.route(car, pickup).source)
  }

  @Test
  fun sameQuestionWithinAMinute_isAnsweredFromMemory_evenAFewMetersAway() = runTest {
    val routes = routes()
    routes.route(car, pickup)
    now += 30_000
    // 약 10m 움직였다. 같은 50m 칸 안이라 같은 물음으로 본다
    tmapAnswer = TmapAnswer.Found(9_999, 999)
    assertEquals(CarRouteResponse(1_700, 260, "tmap"), routes.route(LatLngDto(car.lat + 0.00009, car.lng), pickup))
    assertEquals(1, tmapCalls)

    now += 30_000
    assertEquals(CarRouteResponse(9_999, 999, "tmap"), routes.route(car, pickup))
    assertEquals(2, tmapCalls)
  }

  @Test
  fun differentPlaces_areAskedSeparately() = runTest {
    val routes = routes()
    routes.route(car, pickup)
    routes.route(LatLngDto(car.lat + 0.002, car.lng), pickup)
    routes.route(car, LatLngDto(pickup.lat, pickup.lng + 0.002))
    assertEquals(3, tmapCalls)
  }

  @Test
  fun withoutExternalCalls_itUsesMemoryOrTheGuessOnly() = runTest {
    val routes = routes()
    assertEquals(CarRouteResponse.estimate(car, pickup), routes.route(car, pickup, external = false))
    assertEquals(0, tmapCalls + osrmCalls)

    routes.route(car, pickup)
    assertEquals(CarRouteResponse(1_700, 260, "tmap"), routes.route(car, pickup, external = false))
    assertEquals(1, tmapCalls)
  }
}
