package com.kscho.way.data.phone.navigation

import com.kscho.way.data.api.WayNetwork
import com.kscho.way.data.response.CarRouteResponse
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.RoutePreview
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test

class ServerRouteEstimatorTest {
  private val car = LatLng(37.557213, 126.958694)
  private val pickup = LatLng(37.5567, 126.942)

  @Test
  fun serverAnswer_becomesTheRoutePreview() = runTest {
    val estimator = ServerRouteEstimator({ _, _ -> CarRouteResponse(2_100, 330, CarRouteResponse.TMAP) })
    assertEquals(RoutePreview(2_100, 330, listOf(car, pickup)), estimator.estimate(car, pickup))
  }

  @Test
  fun anyFailure_fallsBackToTheStraightLine() = runTest {
    val guess = StraightLineRouteEstimator().estimate(car, pickup)
    assertEquals(guess, ServerRouteEstimator({ _, _ -> throw IOException("서버에 닿지 않음") }).estimate(car, pickup))
    assertEquals(guess, ServerRouteEstimator({ _, _ -> CarRouteResponse(-1, 10, CarRouteResponse.TMAP) }).estimate(car, pickup))
  }

  @Test
  fun slowServer_isNotWaitedForLongerThanTheTimeout() = runTest {
    val estimator =
      ServerRouteEstimator({ _, _ ->
        delay(30_000)
        CarRouteResponse(2_100, 330, CarRouteResponse.TMAP)
      })
    assertEquals(StraightLineRouteEstimator().estimate(car, pickup), estimator.estimate(car, pickup))
    assertEquals(ServerRouteEstimator.TIMEOUT_MILLIS, testScheduler.currentTime)
  }

  @Test
  fun asksOncePerMinuteWhileDriving() {
    assertEquals(60_000L, ServerRouteEstimator({ _, _ -> error("묻지 않음") }).refreshMillis)
    assertEquals(15_000L, StraightLineRouteEstimator().refreshMillis)
  }

  @Test
  fun overHttp_callsRoutesCar_withLatLngQueries() = runBlocking {
    val server = MockWebServer()
    server.enqueue(MockResponse().setBody("""{"meters":2100,"seconds":330,"source":"osrm"}""").setHeader("Content-Type", "application/json"))
    server.enqueue(MockResponse().setResponseCode(503))
    server.start()
    try {
      val estimator = ServerRouteEstimator(WayNetwork.api(server.url("/").toString()))

      assertEquals(RoutePreview(2_100, 330, listOf(car, pickup)), estimator.estimate(car, pickup))
      val request = server.takeRequest(1, TimeUnit.SECONDS)!!
      assertEquals("GET", request.method)
      assertEquals("/api/routes/car?fromLat=37.557213&fromLng=126.958694&toLat=37.5567&toLng=126.942", request.path)

      assertEquals(StraightLineRouteEstimator().estimate(car, pickup), estimator.estimate(car, pickup))
    } finally {
      server.shutdown()
    }
  }
}
