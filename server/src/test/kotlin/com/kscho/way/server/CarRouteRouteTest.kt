package com.kscho.way.server

import com.kscho.way.data.response.CarRouteResponse
import com.kscho.way.server.route.TmapAnswer
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import org.junit.Assert.assertEquals
import org.junit.Test

/** GET /api/routes/car — 휴대폰 앱의 도착 예정 시간. TMAP 키는 서버에만 있다. */
class CarRouteRouteTest {
  private val path = "/api/routes/car?fromLat=37.557213&fromLng=126.958694&toLat=37.5567&toLng=126.942"

  @Test
  fun withTmap_answersFromTmap() = testApplication {
    var asked = 0
    val deps = createDeps("http://localhost:8080", null, tmapRoute = { _, _ -> asked++.let { TmapAnswer.Found(2_100, 330) } })
    application { wayModule(deps) }

    val res = client.get(path)

    assertEquals(HttpStatusCode.OK, res.status)
    assertEquals(CarRouteResponse(2_100, 330, "tmap"), WayJson.decodeFromString<CarRouteResponse>(res.bodyAsText()))
    assertEquals(1, asked)
  }

  @Test
  fun withoutTmapOrOsrm_answersWithTheStraightLineGuess() = testApplication {
    application { wayModule(createDeps("http://localhost:8080", null)) }

    val route = WayJson.decodeFromString<CarRouteResponse>(client.get(path).bodyAsText())

    assertEquals("estimate", route.source)
    assertEquals(1_914, route.meters)
    assertEquals(273, route.seconds)
  }

  @Test
  fun tooManyQuestionsFromOneAddress_stopUsingTmap() = testApplication {
    var asked = 0
    val deps =
      createDeps("http://localhost:8080", null, tmapRoute = { _, _ -> asked++.let { TmapAnswer.Found(2_100, 330) } }, routeGate = RateGate(1, 60_000))
    application { wayModule(deps) }

    client.get(path) { header("X-Forwarded-For", "203.0.113.7") }
    val other = WayJson.decodeFromString<CarRouteResponse>(client.get("/api/routes/car?fromLat=37.55&fromLng=126.95&toLat=37.5567&toLng=126.942") { header("X-Forwarded-For", "203.0.113.7") }.bodyAsText())

    assertEquals("estimate", other.source)
    assertEquals(1, asked)
  }

  @Test
  fun byDefault_oneAddressGetsTenOutsideAnswersAMinute() = testApplication {
    var asked = 0
    val deps = createDeps("http://localhost:8080", null, tmapRoute = { _, _ -> asked++.let { TmapAnswer.Found(2_100, 330) } })
    application { wayModule(deps) }

    val sources =
      (0..ROUTE_PER_IP_PER_MINUTE).map { i ->
        val res = client.get("/api/routes/car?fromLat=${37.50 + i * 0.01}&fromLng=126.95&toLat=37.5567&toLng=126.942") { header("X-Forwarded-For", "203.0.113.8") }
        WayJson.decodeFromString<CarRouteResponse>(res.bodyAsText()).source
      }

    assertEquals(10, ROUTE_PER_IP_PER_MINUTE)
    assertEquals(List(10) { "tmap" } + "estimate", sources)
    assertEquals(10, asked)
  }

  @Test
  fun outsideKorea_isGuessedWithoutTmap() = testApplication {
    var asked = 0
    application { wayModule(createDeps("http://localhost:8080", null, tmapRoute = { _, _ -> asked++.let { TmapAnswer.Found(2_100, 330) } })) }

    val route = WayJson.decodeFromString<CarRouteResponse>(client.get("/api/routes/car?fromLat=35.6812&fromLng=139.7671&toLat=37.5567&toLng=126.942").bodyAsText())

    assertEquals("estimate", route.source)
    assertEquals(0, asked)
  }

  @Test
  fun missingOrBrokenCoordinates_areBadRequests() = testApplication {
    application { wayModule(createDeps("http://localhost:8080", null)) }

    assertEquals(HttpStatusCode.BadRequest, client.get("/api/routes/car?fromLat=37.5&fromLng=127.0").status)
    assertEquals(HttpStatusCode.BadRequest, client.get("/api/routes/car?fromLat=97.5&fromLng=127.0&toLat=37.5&toLng=127.0").status)
    assertEquals(HttpStatusCode.BadRequest, client.get("/api/routes/car?fromLat=abc&fromLng=127.0&toLat=37.5&toLng=127.0").status)
  }
}
