package com.kscho.way.server.route

import com.kscho.way.data.dto.LatLngDto
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TMAP 자동차 경로 클라이언트. 진짜 서버 대신 이 컴퓨터 안의 작은 HTTP 서버로 시험한다.
 * 응답 본보기(test/resources/tmap): route-full 은 문서 예시(2536m · 787초)를 줄인 것, route-total-only 는 totalValue=2 응답 모양,
 * error-403 은 2026-12-18 에 잘못된 키로 받은 실제 본문, error-400 은 문서 오류 표의 2902 코드를 같은 오류 모양에 넣은 것이다.
 */
class TmapRouteClientTest {
  private class Seen(val method: String, val path: String, val appKey: String?, val contentType: String?, val body: String)

  private val seen = mutableListOf<Seen>()
  private var status = 200
  private var body = fixture("route-total-only.json")
  private var delayMillis = 0L
  private val server =
    HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
      createContext("/") { ex ->
        val request = ex.requestBody.use { String(it.readBytes(), Charsets.UTF_8) }
        seen += Seen(ex.requestMethod, ex.requestURI.toString(), ex.requestHeaders.getFirst("appKey"), ex.requestHeaders.getFirst("Content-Type"), request)
        if (delayMillis > 0) Thread.sleep(delayMillis)
        val bytes = body.toByteArray()
        if (status == 204) {
          ex.sendResponseHeaders(204, -1)
          ex.close()
        } else {
          ex.sendResponseHeaders(status, bytes.size.toLong())
          ex.responseBody.use { it.write(bytes) }
        }
      }
      start()
    }
  private val baseUrl = "http://127.0.0.1:${server.address.port}"
  private val logs = mutableListOf<String>()
  private var now = 1_800_000_000_000L

  private fun client(dailyLimit: Int = TmapRouteClient.DAILY_LIMIT, burst: Int = TmapRouteClient.BURST, timeout: Duration = Duration.ofSeconds(3)) =
    TmapRouteClient("test-key", baseUrl = baseUrl, timeout = timeout, dailyLimit = dailyLimit, burst = burst, clock = { now }, log = { logs += it })

  private val car = LatLngDto(37.5646865, 126.9821773)
  private val pickup = LatLngDto(37.5659696, 126.9877854)

  @After
  fun stop() = server.stop(0)

  @Test
  fun asksWithFormBody_lngAsX_andTheKeyInAHeader() = runTest {
    assertEquals(TmapAnswer.Found(2_536, 787), client().route(car, pickup))

    val request = seen.single()
    assertEquals("POST", request.method)
    assertEquals("/tmap/routes?version=1", request.path)
    assertEquals("test-key", request.appKey)
    assertEquals("application/x-www-form-urlencoded", request.contentType)
    assertEquals(
      "startX=126.9821773&startY=37.5646865&endX=126.9877854&endY=37.5659696&reqCoordType=WGS84GEO&resCoordType=WGS84GEO&searchOption=0&totalValue=2",
      request.body,
    )
  }

  @Test
  fun fullGeoJson_readsTotalsFromTheStartPoint() = runTest {
    body = fixture("route-full.json")
    assertEquals(TmapAnswer.Found(2_536, 787), client().route(car, pickup))
  }

  @Test
  fun totals_preferPointTypeS_overTheFirstFeature() {
    val body =
      """{"features":[{"properties":{"distance":32,"time":8}},{"properties":{"totalDistance":"1200","totalTime":300.4,"pointType":"S"}}]}"""
    assertEquals(TmapAnswer.Found(1_200, 300), TmapRouteClient.totals(body))
    assertEquals(null, TmapRouteClient.totals("""{"features":[]}"""))
    assertEquals(null, TmapRouteClient.totals("<html>busy</html>"))
  }

  @Test
  fun sameStartAndEnd_204_meansArrived() = runTest {
    status = 204
    body = ""
    assertEquals(TmapAnswer.Found(0, 0), client().route(pickup, pickup))
  }

  @Test
  fun badRequest_isNoRoute() = runTest {
    status = 400
    body = fixture("error-400-2902.json")
    assertEquals(TmapAnswer.NoRoute, client().route(car, pickup))
    assertTrue(logs.isEmpty())
  }

  @Test
  fun invalidKey_isUnavailable_andLoggedWithoutTheKey() = runTest {
    status = 403
    body = fixture("error-403-invalid-key.json")
    val tmap = client()
    assertEquals(TmapAnswer.Unavailable, tmap.route(car, pickup))
    assertEquals(TmapAnswer.Unavailable, tmap.route(car, pickup))

    assertEquals(1, logs.size)
    assertTrue(logs.single().contains("403"))
    assertFalse(logs.single().contains("test-key"))
  }

  @Test
  fun serverErrorsAndBrokenBodies_areUnavailable() = runTest {
    status = 500
    body = """{"error":{"id":"500","category":"tmap","code":"2901"}}"""
    assertEquals(TmapAnswer.Unavailable, client().route(car, pickup))
    status = 200
    body = "<html>busy</html>"
    assertEquals(TmapAnswer.Unavailable, client().route(car, pickup))
  }

  @Test
  fun timeout_isUnavailable() = runTest {
    delayMillis = 1_500
    assertEquals(TmapAnswer.Unavailable, client(timeout = Duration.ofMillis(200)).route(car, pickup))
  }

  @Test
  fun dailyLimit_stopsAskingBeforeTheFreeQuota_untilTheNextKoreanDay() = runTest {
    val tmap = client(dailyLimit = 2)
    repeat(2) { assertTrue(tmap.route(car, pickup) is TmapAnswer.Found) }
    assertEquals(TmapAnswer.Unavailable, tmap.route(car, pickup))
    assertEquals(2, seen.size)
    assertEquals(2, tmap.usedToday)

    now += 24 * 3_600_000L
    assertTrue(tmap.route(car, pickup) is TmapAnswer.Found)
    assertEquals(3, seen.size)
  }

  @Test
  fun theDay_turnsAtKoreanMidnight_notAtUtcMidnight() = runTest {
    // 2027-01-01 14:59:59Z 는 한국 시각 1월 1일 23:59:59 다
    now = Instant.parse("2027-01-01T14:59:59Z").toEpochMilli()
    val tmap = client(dailyLimit = 1)
    assertTrue(tmap.route(car, pickup) is TmapAnswer.Found)
    assertEquals(TmapAnswer.Unavailable, tmap.route(car, pickup))

    // 한국 1월 2일 00:00
    now = Instant.parse("2027-01-01T15:00:00Z").toEpochMilli()
    assertTrue(tmap.route(car, pickup) is TmapAnswer.Found)
    assertEquals(TmapAnswer.Unavailable, tmap.route(car, pickup))

    // UTC 로는 날이 바뀌었지만 한국은 아직 1월 2일 09:00
    now = Instant.parse("2027-01-02T00:00:01Z").toEpochMilli()
    assertEquals(TmapAnswer.Unavailable, tmap.route(car, pickup))
    now = Instant.parse("2027-01-02T14:59:59Z").toEpochMilli()
    assertEquals(TmapAnswer.Unavailable, tmap.route(car, pickup))
    assertEquals(2, seen.size)

    now = Instant.parse("2027-01-02T15:00:00Z").toEpochMilli()
    assertTrue(tmap.route(car, pickup) is TmapAnswer.Found)
    assertEquals(3, seen.size)
  }

  @Test
  fun aBurst_cannotUseUpTheDay_theQuotaRefillsEvenlyThroughTheDay() = runTest {
    // 하루 240번이면 6분에 한 번씩 찬다
    val tmap = client(dailyLimit = 240, burst = 3)
    repeat(3) { assertTrue(tmap.route(car, pickup) is TmapAnswer.Found) }
    assertEquals(TmapAnswer.Unavailable, tmap.route(car, pickup))
    assertEquals(3, seen.size)
    assertEquals(1, logs.size)

    now += 5 * 60_000L
    assertEquals(TmapAnswer.Unavailable, tmap.route(car, pickup))
    now += 61_000L
    assertTrue(tmap.route(car, pickup) is TmapAnswer.Found)
    assertEquals(TmapAnswer.Unavailable, tmap.route(car, pickup))
    assertEquals(4, seen.size)

    // 오래 쉬어도 한꺼번에는 burst 만큼만
    now += 24 * 3_600_000L
    repeat(3) { assertTrue(tmap.route(car, pickup) is TmapAnswer.Found) }
    assertEquals(TmapAnswer.Unavailable, tmap.route(car, pickup))
  }

  @Test
  fun tooManyRequests_stopsForTheRestOfTheDay() = runTest {
    val tmap = client()
    status = 429
    body = """{"error":{"id":"429","category":"gw","code":"QUOTA_EXCEEDED"}}"""
    assertEquals(TmapAnswer.Unavailable, tmap.route(car, pickup))
    status = 200
    body = fixture("route-total-only.json")
    assertEquals(TmapAnswer.Unavailable, tmap.route(car, pickup))
    assertEquals(1, seen.size)

    now += 24 * 3_600_000L
    assertEquals(TmapAnswer.Found(2_536, 787), tmap.route(car, pickup))
  }

  private fun fixture(name: String): String =
    requireNotNull(javaClass.classLoader.getResource("tmap/$name")) { "tmap/$name 이 없어요" }.readText()
}
