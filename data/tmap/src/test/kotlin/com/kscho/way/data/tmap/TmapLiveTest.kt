package com.kscho.way.data.tmap

import com.kscho.way.data.tmap.route.TmapRouteNavigator
import com.kscho.way.domain.gateway.Navigator
import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.NavEvent
import com.kscho.way.domain.model.route.RoutePreview
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * 실제 TMAP(또는 로컬 스텁)에 묻는 시험. CI 와 평소 `./gradlew test` 에서는 건너뛴다.
 * TMAP_LIVE=1 과 TMAP_APP_KEY 가 있어야 돌고, TMAP_BASE_URL 을 주면 그 주소(tools/tmap/stub_server.py 등)를 부른다.
 * 실제 TMAP 에 물으면 경로안내 4번, POI 검색 4번, 지오코딩 1번을 쓴다.
 *
 * ```
 * TMAP_LIVE=1 TMAP_APP_KEY=<키> ./gradlew :data:tmap:test --tests '*TmapLiveTest' --rerun
 * ```
 */
class TmapLiveTest {
  private val key = System.getenv("TMAP_APP_KEY").orEmpty().trim()
  private val baseUrl = System.getenv("TMAP_BASE_URL").orEmpty()

  private val cityHall = LatLng(37.5646865, 126.9821773)
  private val euljiro = LatLng(37.5659696, 126.9877854)
  private val sinchon = LatLng(37.5552756, 126.9367251)
  private val yonseiGate = LatLng(37.56441, 126.93866)

  @Before
  fun onlyWhenAsked() {
    assumeTrue("TMAP_LIVE=1 과 TMAP_APP_KEY 가 있을 때만 돌아요", System.getenv("TMAP_LIVE") == "1" && key.isNotEmpty())
  }

  private fun client(routeBody: RouteBodyEncoding = RouteBodyEncoding.DEFAULT, poiOrder: PoiSearchOrder = PoiSearchOrder.DEFAULT): TmapClient {
    val url = baseUrl.ifBlank { TmapClient.DEFAULT_BASE_URL }
    return TmapClient(key, baseUrl = url, routeBody = routeBody, log = { println("[TMAP] $it") }, poiOrder = poiOrder)
  }

  @Test
  fun carRoute_hasAPathAndTurns_withEachBodyEncoding() = runBlocking {
    for (encoding in RouteBodyEncoding.entries) {
      val result = client(encoding).carRoute(cityHall, euljiro)
      println("[TMAP] 자동차 경로 $encoding → ${result.summary()}")
      val route = (result as? TmapResult.Found)?.value
      if (encoding == RouteBodyEncoding.DEFAULT) {
        assertTrue("기본 본문($encoding)으로 경로를 받아야 해요: $result", route != null)
        assertTrue(route!!.meters > 0 && route.seconds > 0)
        assertTrue(route.path.size > 2)
        assertEquals(201, route.turns.last().turnType)
      }
    }
  }

  @Test
  fun routeNavigator_previewsTheTmapPath_andShowsTheFirstTurn() = runBlocking {
    val pleos =
      object : Navigator {
        override val events = MutableSharedFlow<NavEvent>(extraBufferCapacity = 8)

        override suspend fun currentLocation(): LatLng = cityHall

        override suspend fun preview(destination: LatLng, name: String): RoutePreview = error("TMAP 이 답해야 해요")

        override suspend fun startGuidance(destination: LatLng, name: String, address: String) = Unit

        override fun stopGuidance() = Unit

        override suspend fun handOver(destination: LatLng, name: String, address: String) = Unit
      }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    try {
      val navigator = TmapRouteNavigator(pleos, client(), scope)
      val preview = navigator.preview(euljiro, "을지로입구")
      println("[TMAP] 경로 미리 보기 → ${preview.distanceMeters}m ${preview.durationSeconds}초, 점 ${preview.path.size}개")
      assertTrue(preview.fromTmap && preview.path.size > 2)

      navigator.startGuidance(euljiro, "을지로입구", "")
      val turn = scope.async(start = CoroutineStart.UNDISPATCHED) { navigator.events.filterIsInstance<NavEvent.Turn>().first() }
      pleos.events.emit(NavEvent.Progress(cityHall, 0, 0, 0L))
      val first = withTimeout(5_000) { turn.await() }.instruction
      println("[TMAP] 첫 안내 → ${first.distanceMeters}m 앞 ${first.kind.label} ${first.road}")
      assertTrue(first.distanceMeters in 1..preview.distanceMeters)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun pedestrianRoute_hasAPath() = runBlocking {
    val result = client().pedestrianRoute(sinchon, yonseiGate, "신촌역", "연세대학교 정문")
    println("[TMAP] 보행자 경로 → ${result.summary()}")
    val route = (result as TmapResult.Found).value
    assertTrue(route.meters > 0 && route.path.size > 2)
  }

  @Test
  fun pois_findSinchonStation() = runBlocking {
    val result = client().searchPois("신촌역", sinchon)
    println("[TMAP] POI → ${result.summary()}")
    val pois = (result as TmapResult.Found).value
    assertTrue(pois.any { it.name.contains("신촌") })
    assertTrue(pois.all { it.location != null })
  }

  /**
   * 체인 이름은 전국에 많아서 반경을 빠뜨리면 먼 곳이 나온다. 기본 순서([PoiSearchOrder.DEFAULT])는 반경 안의 장소만 줘야 한다.
   * 다른 순서와 전국 검색의 결과도 찍어 두어, 실제 키로 어느 순서가 나은지 비교한다(POI 검색 3번).
   */
  @Test
  fun pois_aroundTheCentre_stayWithinTheRadius_forAChainName() = runBlocking {
    val reach = TmapClient.POI_RADIUS_KM * 1_000.0 * 1.1
    for (order in PoiSearchOrder.entries) {
      val result = client(poiOrder = order).searchPois("스타벅스", sinchon)
      val pois = (result as? TmapResult.Found)?.value.orEmpty()
      val farthest = pois.mapNotNull { it.location }.maxOfOrNull { Geo.distanceMeters(sinchon, it) } ?: 0.0
      println("[TMAP] POI 스타벅스 $order 반경 ${TmapClient.POI_RADIUS_KM}km → ${result.summary()}, 가장 먼 곳 ${farthest.toInt()}m")
      if (order == PoiSearchOrder.DEFAULT) {
        assertTrue("기본 순서($order)로 둘레의 장소를 받아야 해요: $result", pois.isNotEmpty())
        assertTrue("반경 밖 장소가 나왔어요: ${farthest.toInt()}m", farthest <= reach)
      }
    }
    println("[TMAP] POI 스타벅스 전국 정확도순 → ${client().searchPois("스타벅스", null).summary()}")
  }

  @Test
  fun reverseGeocode_givesAnAddressLine() = runBlocking {
    val result = client().reverseGeocode(sinchon)
    println("[TMAP] 주소 → ${result.summary()}")
    val address = (result as TmapResult.Found).value
    assertTrue(address.roadAddress != null || address.lotAddress != null)
  }

  private fun TmapResult<*>.summary(): String =
    when (this) {
      is TmapResult.Found -> {
        when (val v = value) {
          is TmapRoute -> "${v.meters}m ${v.seconds}초, 점 ${v.path.size}개, 안내 ${v.turns.size}개"
          is List<*> -> "${v.size}개: ${v.filterIsInstance<TmapPoi>().joinToString { it.name }}"
          is TmapAddress -> "${v.roadAddress} / ${v.lotAddress} / ${v.buildingName}"
          else -> v.toString()
        }
      }
      else -> toString()
    }
}
