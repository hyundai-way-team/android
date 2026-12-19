package com.kscho.way.data.tmap

import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** TMAP 클라이언트를 이 컴퓨터 안의 MockWebServer 로 시험한다. 키는 가짜("test-key")다. */
class TmapClientTest {
  private val server = MockWebServer().apply { start() }
  private val logs = mutableListOf<String>()
  private var now = Instant.parse("2027-01-01T03:00:00Z").toEpochMilli()

  private val car = LatLng(37.5646865, 126.9821773)
  private val pickup = LatLng(37.5659696, 126.9877854)
  private val sinchon = LatLng(37.5567, 126.942)

  private fun client(
    limits: TmapLimits = TmapLimits(),
    routeBody: RouteBodyEncoding = RouteBodyEncoding.DEFAULT,
    http: OkHttpClient = TmapHttp.client(),
    baseUrl: String = server.url("/").toString(),
  ) = TmapClient(KEY, http, baseUrl, clock = { now }, limits = limits, routeBody = routeBody, log = { logs += it })

  private fun answer(status: Int, fixture: String? = null) {
    val response = MockResponse().setResponseCode(status)
    if (fixture != null) response.setHeader("Content-Type", "application/json").setBody(TmapFixtures.read(fixture))
    server.enqueue(response)
  }

  private fun request(): RecordedRequest = server.takeRequest(1, TimeUnit.SECONDS)!!

  @After
  fun stop() {
    runCatching { server.shutdown() }
  }

  // 요청 모양

  @Test
  fun carRoute_postsJson_withTheKeyInAHeader() = runBlocking {
    answer(200, "car-route-full.json")

    val route = client().carRoute(car, pickup)

    assertEquals(2_536, (route as TmapResult.Found).value.meters)
    val request = request()
    assertEquals("POST", request.method)
    assertEquals("/tmap/routes?version=1", request.path)
    assertEquals(KEY, request.getHeader("appKey"))
    assertEquals("application/json", request.getHeader("Accept"))
    assertEquals("application/json", request.getHeader("Content-Type"))
    assertEquals(
      """{"startX":126.9821773,"startY":37.5646865,"endX":126.9877854,"endY":37.5659696,"reqCoordType":"WGS84GEO","resCoordType":"WGS84GEO","searchOption":0,"totalValue":1}""",
      request.body.readUtf8(),
    )
  }

  @Test
  fun carRoute_formEncoding_isTheServerBody() = runBlocking {
    answer(200, "car-route-total-only.json")

    client(routeBody = RouteBodyEncoding.FORM).carRoute(car, pickup, RouteDetail.TOTALS)

    val request = request()
    assertEquals("application/x-www-form-urlencoded", request.getHeader("Content-Type"))
    assertEquals(
      "startX=126.9821773&startY=37.5646865&endX=126.9877854&endY=37.5659696&reqCoordType=WGS84GEO&resCoordType=WGS84GEO&searchOption=0&totalValue=2",
      request.body.readUtf8(),
    )
  }

  @Test
  fun answers_areReadOnTheParseDispatcher_notOnTheCallersThread() = runBlocking {
    answer(200, "car-route-full.json")
    answer(200, "pois-sinchon.json")
    var dispatched = 0
    val parse =
      object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
          dispatched++
          Dispatchers.Default.dispatch(context, block)
        }
      }
    val tmap = TmapClient(KEY, TmapHttp.client(), server.url("/").toString(), clock = { now }, parseContext = parse)

    assertTrue(tmap.carRoute(car, pickup) is TmapResult.Found)
    assertEquals(1, dispatched)
    assertTrue(tmap.searchPois("신촌역", sinchon) is TmapResult.Found)
    assertEquals(2, dispatched)
  }

  @Test
  fun pedestrianRoute_sendsPercentEncodedNames() = runBlocking {
    answer(200, "pedestrian-route.json")

    val route = client().pedestrianRoute(sinchon, pickup, "신촌역 2번 출구", " ")

    assertEquals(1_052, (route as TmapResult.Found).value.meters)
    val request = request()
    assertEquals("/tmap/routes/pedestrian?version=1", request.path)
    val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
    assertEquals("%EC%8B%A0%EC%B4%8C%EC%97%AD%202%EB%B2%88%20%EC%B6%9C%EA%B5%AC", body["startName"]!!.toString().trim('"'))
    assertEquals("%EB%8F%84%EC%B0%A9", body["endName"]!!.toString().trim('"'))
    assertEquals("126.9420000", body["startX"].toString())
  }

  @Test
  fun searchPois_withACentre_asksByDistance_withinTheRadius() = runBlocking {
    answer(200, "pois-sinchon.json")

    val pois = client().searchPois("  신촌역 ", sinchon)

    assertEquals(3, (pois as TmapResult.Found).value.size)
    val request = request()
    assertEquals("GET", request.method)
    assertEquals(KEY, request.getHeader("appKey"))
    val url = request.requestUrl!!
    assertEquals("/tmap/pois", url.encodedPath)
    assertTrue(request.path!!.startsWith("/tmap/pois?version=1&searchKeyword=%EC%8B%A0%EC%B4%8C%EC%97%AD&"))
    assertEquals(
      mapOf(
        "version" to "1",
        "searchKeyword" to "신촌역",
        "searchType" to "all",
        "searchtypCd" to "R",
        "centerLat" to "37.5567000",
        "centerLon" to "126.9420000",
        "radius" to "10",
        "page" to "1",
        "count" to "8",
        "reqCoordType" to "WGS84GEO",
        "resCoordType" to "WGS84GEO",
      ),
      url.queryParameterNames.associateWith { url.queryParameter(it) },
    )
  }

  @Test
  fun searchPois_withoutACentre_leavesItOut_andBlankKeywordsAreNotSent() = runBlocking {
    answer(200, "pois-sinchon.json")
    val tmap = client()

    assertEquals(TmapResult.Empty, tmap.searchPois("   ", sinchon))
    tmap.searchPois("신촌역", null, count = 500)

    val url = request().requestUrl!!
    assertNull(url.queryParameter("centerLat"))
    assertNull(url.queryParameter("centerLon"))
    assertNull(url.queryParameter("radius"))
    assertEquals("A", url.queryParameter("searchtypCd"))
    assertEquals("150", url.queryParameter("count"))
    assertEquals(1, server.requestCount)
  }

  @Test
  fun searchPois_byAccuracy_stillSendsTheRadius() = runBlocking {
    answer(200, "pois-sinchon.json")

    TmapClient(KEY, TmapHttp.client(), server.url("/").toString(), clock = { now }, poiOrder = PoiSearchOrder.ACCURACY).searchPois("신촌역", sinchon)

    val url = request().requestUrl!!
    assertEquals("A", url.queryParameter("searchtypCd"))
    assertEquals("10", url.queryParameter("radius"))
    assertEquals("37.5567000", url.queryParameter("centerLat"))
  }

  @Test
  fun reverseGeocode_asksForA10() = runBlocking {
    answer(200, "reverse-sinchon.json")

    val address = client().reverseGeocode(LatLng(37.5552756, 126.9367251))

    assertEquals("마포구 신촌로 지하 90", (address as TmapResult.Found).value.roadAddress)
    val url = request().requestUrl!!
    assertEquals("/tmap/geo/reversegeocoding", url.encodedPath)
    assertEquals(
      mapOf("version" to "1", "lat" to "37.5552756", "lon" to "126.9367251", "coordType" to "WGS84GEO", "addressType" to "A10"),
      url.queryParameterNames.associateWith { url.queryParameter(it) },
    )
  }

  @Test
  fun aBaseUrlWithAPath_keepsThePath() = runBlocking {
    answer(204)
    client(baseUrl = server.url("/stub/").toString()).reverseGeocode(sinchon)
    assertEquals("/stub/tmap/geo/reversegeocoding", request().requestUrl!!.encodedPath)
  }

  @Test
  fun createOrNull_needsAKey_andFallsBackToTheRealHost() {
    assertNull(TmapClient.createOrNull(""))
    assertNull(TmapClient.createOrNull("   "))
    assertEquals("https://apis.openapi.sk.com/", TmapClient.createOrNull("k")!!.baseUrl)
    assertEquals("https://apis.openapi.sk.com/", TmapClient.createOrNull("k", baseUrl = "not a url")!!.baseUrl)
    assertEquals("http://10.0.2.2:8090/", TmapClient.createOrNull("k", baseUrl = " http://10.0.2.2:8090 ")!!.baseUrl)
  }

  @Test
  fun defaultHttp_waits2sToConnect_and3point5sInAll() {
    val http = TmapHttp.client()
    assertEquals(2_000, http.connectTimeoutMillis)
    assertEquals(3_500, http.callTimeoutMillis)
    assertEquals(3_500, TmapHttp.client(OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build()).callTimeoutMillis)
  }

  // 오류

  @Test
  fun noContent_isEmpty_forEveryApi() = runBlocking {
    repeat(4) { answer(204) }
    val tmap = client()
    assertEquals(TmapResult.Empty, tmap.carRoute(car, car))
    assertEquals(TmapResult.Empty, tmap.pedestrianRoute(car, pickup, "a", "b"))
    assertEquals(TmapResult.Empty, tmap.searchPois("없는곳", sinchon))
    assertEquals(TmapResult.Empty, tmap.reverseGeocode(LatLng(0.0, 0.0)))
  }

  @Test
  fun badRequest_onRoutesIsNoRoute_elsewhereBadRequest() = runBlocking {
    answer(400, "error-400-2902.json")
    answer(400, "error-400-1009.json")
    answer(400, "error-400-1009.json")
    answer(400, "error-400-1009.json")
    val tmap = client()

    assertEquals(TmapResult.NoRoute, tmap.carRoute(car, pickup))
    assertEquals(TmapResult.NoRoute, tmap.pedestrianRoute(car, pickup, "a", "b"))
    assertEquals(TmapResult.Unavailable(TmapFailure.BAD_REQUEST), tmap.searchPois("신촌", sinchon))
    assertEquals(TmapResult.Unavailable(TmapFailure.BAD_REQUEST), tmap.reverseGeocode(sinchon))
  }

  @Test
  fun routeRequestFormatErrors_areBadRequest_notNoRoute_andEveryRoute400IsLogged() = runBlocking {
    for (code in listOf("1100", "1101", "9401", "1006", "1007", "2902")) {
      server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"id":"400","category":"tmap","code":"$code","message":"-"}}"""))
    }
    val tmap = client()

    for (n in 0 until 5) {
      assertEquals(TmapResult.Unavailable(TmapFailure.BAD_REQUEST), tmap.carRoute(car, Geo.offset(pickup, east = n * 500.0, north = 0.0)))
    }
    assertEquals(TmapResult.NoRoute, tmap.pedestrianRoute(car, pickup, "a", "b"))
    assertEquals(listOf("1100", "1101", "9401", "1006", "1007", "2902"), logs.map { Regex("400\\((\\d+)\\)").find(it)!!.groupValues[1] })
    assertTrue(logs.first(), logs.first().contains("RouteBodyEncoding"))
    assertFalse(logs.last(), logs.last().contains("RouteBodyEncoding"))
  }

  @Test
  fun aRequestFormatError_isNotKept_soTheNextAskGoesOut() = runBlocking {
    server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"id":"400","category":"tmap","code":"1101"}}"""))
    answer(200, "car-route-full.json")
    val tmap = client()

    assertEquals(TmapResult.Unavailable(TmapFailure.BAD_REQUEST), tmap.carRoute(car, pickup))
    assertTrue(tmap.carRoute(car, pickup) is TmapResult.Found)
    assertEquals(2, server.requestCount)
  }

  @Test
  fun unauthorized_turnsTheClientOff_forEveryApi() = runBlocking {
    answer(401, "error-401-unauthorized.json")
    val tmap = client()

    assertEquals(TmapResult.Unavailable(TmapFailure.BAD_KEY), tmap.carRoute(car, pickup))
    assertEquals(TmapResult.Unavailable(TmapFailure.BAD_KEY), tmap.searchPois("신촌", sinchon))
    assertEquals(TmapResult.Unavailable(TmapFailure.BAD_KEY), tmap.reverseGeocode(sinchon))
    now += 3 * TmapQuota.DAY_MILLIS
    assertEquals(TmapResult.Unavailable(TmapFailure.BAD_KEY), tmap.carRoute(car, pickup))
    assertEquals(1, server.requestCount)
  }

  @Test
  fun forbidden_turnsTheClientOff() = runBlocking {
    answer(403, "error-403-invalid-key.json")
    val tmap = client()

    assertEquals(TmapResult.Unavailable(TmapFailure.BAD_KEY), tmap.reverseGeocode(sinchon))
    assertEquals(TmapResult.Unavailable(TmapFailure.BAD_KEY), tmap.pedestrianRoute(car, pickup, "a", "b"))
    assertEquals(1, server.requestCount)
    assertEquals(1, logs.size)
    assertTrue(logs.single().contains("403"))
    assertTrue(logs.single().contains("INVALID_API_KEY"))
  }

  @Test
  fun quotaExceeded_stopsThatApiUntilKoreanMidnight_only() = runBlocking {
    now = Instant.parse("2027-01-01T10:00:00Z").toEpochMilli() // 한국 시각 19시
    answer(429, "error-429-quota-exceeded.json")
    answer(200, "pois-sinchon.json")
    answer(200, "car-route-full.json")
    val tmap = client()

    assertEquals(TmapResult.Unavailable(TmapFailure.QUOTA), tmap.carRoute(car, pickup))
    assertEquals(TmapResult.Unavailable(TmapFailure.QUOTA), tmap.pedestrianRoute(car, pickup, "a", "b"))
    assertTrue(tmap.searchPois("신촌", sinchon) is TmapResult.Found)
    assertEquals(2, server.requestCount)

    now = Instant.parse("2027-01-01T15:00:00Z").toEpochMilli() // 한국 시각 다음 날 0시
    assertTrue(tmap.carRoute(car, pickup) is TmapResult.Found)
    assertEquals(3, server.requestCount)
  }

  @Test
  fun throttled_backsOffForTwoSeconds() = runBlocking {
    answer(429, "error-429-throttled.json")
    answer(200, "car-route-full.json")
    val tmap = client()

    assertEquals(TmapResult.Unavailable(TmapFailure.THROTTLED), tmap.carRoute(car, pickup))
    now += TmapClient.THROTTLE_PAUSE_MILLIS - 1
    assertEquals(TmapResult.Unavailable(TmapFailure.THROTTLED), tmap.carRoute(car, pickup))
    assertEquals(1, server.requestCount)

    now += 1
    assertTrue(tmap.carRoute(car, pickup) is TmapResult.Found)
    assertEquals(2, server.requestCount)
  }

  @Test
  fun tooManyRequests_withoutAKnownCode_isTreatedAsThrottled() = runBlocking {
    server.enqueue(MockResponse().setResponseCode(429).setBody("slow down"))
    assertEquals(TmapResult.Unavailable(TmapFailure.THROTTLED), client().searchPois("신촌", sinchon))
  }

  @Test
  fun serverErrors_otherClientErrors_andBrokenBodies() = runBlocking {
    server.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":{"id":"500","category":"tmap","code":"1005"}}"""))
    server.enqueue(MockResponse().setResponseCode(504).setBody("""{"error":{"id":"504","category":"gw","code":"INTEGRATION_FAILURE"}}"""))
    server.enqueue(MockResponse().setResponseCode(404))
    server.enqueue(MockResponse().setResponseCode(200).setBody("<html>busy</html>"))
    server.enqueue(MockResponse().setResponseCode(200).setBody("""{"searchPoiInfo":{"pois":{"poi":[]}}}"""))
    val tmap = client()

    assertEquals(TmapResult.Unavailable(TmapFailure.SERVER), tmap.carRoute(car, pickup))
    assertEquals(TmapResult.Unavailable(TmapFailure.SERVER), tmap.searchPois("a1", sinchon))
    assertEquals(TmapResult.Unavailable(TmapFailure.BAD_REQUEST), tmap.searchPois("a2", sinchon))
    assertEquals(TmapResult.Unavailable(TmapFailure.PARSE), tmap.reverseGeocode(sinchon))
    assertEquals(TmapResult.Empty, tmap.searchPois("a3", sinchon))
  }

  @Test
  fun routeTotalsTooLargeToTrust_areAParseFailure_andAreNotKept() = runBlocking {
    val absurd = """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{"totalDistance":1e19,"totalTime":300,"pointType":"S"}}]}"""
    server.enqueue(MockResponse().setResponseCode(200).setBody(absurd))
    answer(200, "car-route-full.json")
    val tmap = client()

    assertEquals(TmapResult.Unavailable(TmapFailure.PARSE), tmap.carRoute(car, pickup))
    assertEquals(2_536, (tmap.carRoute(car, pickup) as TmapResult.Found).value.meters)
    assertEquals(2, server.requestCount)
  }

  @Test
  fun slowAnswers_timeOut() = runBlocking {
    server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
    val quick = OkHttpClient.Builder().callTimeout(200, TimeUnit.MILLISECONDS).build()

    assertEquals(TmapResult.Unavailable(TmapFailure.TIMEOUT), client(http = quick).searchPois("신촌", sinchon))
  }

  @Test
  fun noServer_isANetworkFailure() = runBlocking {
    val gone = server.url("/").toString()
    server.shutdown()

    assertEquals(TmapResult.Unavailable(TmapFailure.NETWORK), client(baseUrl = gone).reverseGeocode(sinchon))
  }

  @Test
  fun cancelling_cancelsTheCall() = runBlocking {
    server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
    val tmap = client(http = OkHttpClient())

    val job = launch(Dispatchers.IO) { tmap.searchPois("신촌", sinchon) }
    withContext(Dispatchers.IO) { assertNotNull(server.takeRequest(2, TimeUnit.SECONDS)) }
    withTimeout(1_000) { job.cancelAndJoin() }
  }

  // 몫

  @Test
  fun deviceDailyLimit_stopsBeforeAsking() = runBlocking {
    repeat(2) { answer(200, "car-route-total-only.json") }
    val tmap = client(limits = TmapLimits(routesPerDay = 2))

    assertTrue(tmap.carRoute(car, pickup, RouteDetail.TOTALS) is TmapResult.Found)
    assertTrue(tmap.pedestrianRoute(car, pickup, "a", "b") is TmapResult.Found)
    assertEquals(TmapResult.Unavailable(TmapFailure.QUOTA), tmap.carRoute(pickup, car, RouteDetail.TOTALS))
    assertEquals(2, server.requestCount)
  }

  @Test
  fun deviceBurst_isThrottled() = runBlocking {
    repeat(2) { answer(200, "reverse-sinchon.json") }
    val tmap = client(limits = TmapLimits(addressBurst = 2))

    assertTrue(tmap.reverseGeocode(sinchon) is TmapResult.Found)
    assertTrue(tmap.reverseGeocode(car) is TmapResult.Found)
    assertEquals(TmapResult.Unavailable(TmapFailure.THROTTLED), tmap.reverseGeocode(pickup))
    assertEquals(2, server.requestCount)
  }

  @Test
  fun carRoute_withAReserve_leavesRouteTokensForGuidance_andCachedAnswersCostNothing() = runBlocking {
    repeat(3) { answer(200, "car-route-full.json") }
    val tmap = client(limits = TmapLimits(routeBurst = 3))

    assertTrue(tmap.carRoute(car, pickup, reserve = 2) is TmapResult.Found)
    assertTrue(tmap.carRoute(car, pickup, reserve = 2) is TmapResult.Found)
    assertEquals(TmapResult.Unavailable(TmapFailure.THROTTLED), tmap.carRoute(car, Geo.offset(pickup, east = 500.0, north = 0.0), reserve = 2))
    assertTrue(tmap.carRoute(car, Geo.offset(pickup, east = 500.0, north = 0.0)) is TmapResult.Found)
    assertEquals(2, server.requestCount)
  }

  @Test
  fun defaultLimits_followTheDecidedDeviceShares() {
    assertEquals(TmapLimits(300, 30, 2_000, 100, 2_000, 100), TmapLimits())
  }

  // 캐시

  @Test
  fun routes_areKeptFor60Seconds_onA50mGridAtTheCar() = runBlocking {
    repeat(2) { answer(200, "car-route-full.json") }
    val tmap = client()

    val first = tmap.carRoute(car, pickup)
    val nearby = Geo.offset(car, east = 5.0, north = 5.0)
    assertEquals(first, tmap.carRoute(nearby, pickup))
    now += TmapClient.ROUTE_CACHE_MILLIS - 1
    assertEquals(first, tmap.carRoute(car, pickup))
    assertEquals(1, server.requestCount)

    now += 1
    tmap.carRoute(car, pickup)
    assertEquals(2, server.requestCount)
  }

  @Test
  fun routes_toAMovedPickupPin_areAskedAgain_evenInsideTheOld50mCell() = runBlocking {
    repeat(3) { answer(200, "car-route-full.json") }
    val tmap = client()

    val first = tmap.carRoute(car, pickup)
    assertEquals("핀이 반 m 움직인 것은 같은 물음이에요", first, tmap.carRoute(car, LatLng(pickup.latitude + 0.000004, pickup.longitude - 0.000004)))
    assertEquals(1, server.requestCount)

    // 둘 다 옛 50m 칸 안이다. 기억한 길은 옛 핀에서 끝나서 새로 묻는다
    tmap.carRoute(car, LatLng(pickup.latitude - 0.0002, pickup.longitude))
    assertEquals("핀을 22m 옮기면 다시 물어요", 2, server.requestCount)
    tmap.carRoute(car, LatLng(pickup.latitude, pickup.longitude + 0.0001))
    assertEquals("핀을 9m 옮겨도 다시 물어요", 3, server.requestCount)
  }

  @Test
  fun routes_withAnotherSearchOption_areAskedAgain() = runBlocking {
    repeat(2) { answer(200, "car-route-full.json") }
    val tmap = client()

    tmap.carRoute(car, pickup)
    tmap.carRoute(car, pickup, searchOption = 10)
    assertEquals("추천 길과 최단 길은 다른 물음이에요", 2, server.requestCount)
    request()
    assertTrue(request().body.readUtf8().contains(""""searchOption":10"""))
    tmap.carRoute(car, pickup, searchOption = 10)
    assertEquals(2, server.requestCount)
  }

  @Test
  fun totals_comeFromACachedFullRoute() = runBlocking {
    answer(200, "car-route-full.json")
    val tmap = client()

    tmap.carRoute(car, pickup, RouteDetail.FULL)
    assertEquals(TmapResult.Found(TmapRoute(2_536, 787, emptyList(), emptyList())), tmap.carRoute(car, pickup, RouteDetail.TOTALS))
    assertEquals(1, server.requestCount)
  }

  @Test
  fun pois_areKeptFor10Minutes_byKeywordAndCentre() = runBlocking {
    repeat(3) { answer(200, "pois-sinchon.json") }
    val tmap = client()

    val first = tmap.searchPois("신촌역", sinchon)
    assertEquals(first, tmap.searchPois(" 신촌역  ", Geo.offset(sinchon, east = 100.0, north = 0.0)))
    now += TmapClient.PLACE_CACHE_MILLIS - 1
    assertEquals(first, tmap.searchPois("신촌역", sinchon))
    assertEquals(1, server.requestCount)

    tmap.searchPois("신촌역", Geo.offset(sinchon, east = 5_000.0, north = 0.0))
    assertEquals(2, server.requestCount)
    now += 1
    tmap.searchPois("신촌역", sinchon)
    assertEquals(3, server.requestCount)
  }

  @Test
  fun addresses_areKeptFor10Minutes_onA10mGrid() = runBlocking {
    repeat(2) { answer(200, "reverse-sinchon.json") }
    val tmap = client()

    val first = tmap.reverseGeocode(sinchon)
    assertEquals(first, tmap.reverseGeocode(Geo.offset(sinchon, east = 2.0, north = 2.0)))
    assertEquals(1, server.requestCount)
    now += TmapClient.PLACE_CACHE_MILLIS
    tmap.reverseGeocode(sinchon)
    assertEquals(2, server.requestCount)
  }

  @Test
  fun emptyAnswersAreKept_failuresAreNot() = runBlocking {
    answer(204)
    answer(500)
    answer(200, "pois-sinchon.json")
    val tmap = client()

    assertEquals(TmapResult.Empty, tmap.searchPois("없는곳", sinchon))
    assertEquals(TmapResult.Empty, tmap.searchPois("없는곳", sinchon))
    assertEquals(TmapResult.Unavailable(TmapFailure.SERVER), tmap.searchPois("신촌역", sinchon))
    assertTrue(tmap.searchPois("신촌역", sinchon) is TmapResult.Found)
    assertEquals(3, server.requestCount)
  }

  // 로그

  @Test
  fun theKey_isNeverLogged_andEachReasonOnlyOnceAMinute() = runBlocking {
    server.enqueue(MockResponse().setResponseCode(500))
    server.enqueue(MockResponse().setResponseCode(500))
    server.enqueue(MockResponse().setResponseCode(429).setBody(TmapFixtures.read("error-429-throttled.json")))
    server.enqueue(MockResponse().setResponseCode(200).setBody("not json"))
    server.enqueue(MockResponse().setResponseCode(400).setBody(TmapFixtures.read("error-400-1009.json")))
    server.enqueue(MockResponse().setResponseCode(429).setBody(TmapFixtures.read("error-429-quota-exceeded.json")))
    server.enqueue(MockResponse().setResponseCode(403).setBody(TmapFixtures.read("error-403-invalid-key.json")))
    val tmap = client()

    tmap.searchPois("a", sinchon)
    tmap.searchPois("b", sinchon)
    assertEquals(1, logs.size)
    tmap.searchPois("c", sinchon)
    now += 60_000
    tmap.searchPois("d", sinchon)
    tmap.searchPois("e", sinchon)
    tmap.reverseGeocode(sinchon)
    tmap.reverseGeocode(sinchon)
    tmap.carRoute(car, pickup)

    assertEquals(7, server.requestCount)
    // 500, 429 THROTTLED, 읽지 못한 본문, 400, 429 QUOTA_EXCEEDED, 오늘 몫 소진, 403. 두 번째 500 은 1분이 안 돼 적지 않는다
    assertEquals(7, logs.size)
    for (line in logs) {
      assertFalse(line, line.contains(KEY))
      assertFalse(line, line.contains("37.5"))
      assertFalse(line, line.contains("126.9"))
    }
  }

  @Test
  fun theLog_hidesTheKey_evenIfAMessageCarriesIt() {
    val lines = mutableListOf<String>()
    TmapLog(KEY, { now }, { lines += it }).warn("x", "appKey=$KEY 실패")
    assertEquals(listOf("appKey=*** 실패"), lines)
  }

  private companion object {
    const val KEY = "test-key"
  }
}
