package com.kscho.way.data.tmap

import com.kscho.way.domain.model.geo.LatLng
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * 실제 TMAP(또는 로컬 스텁)에 묻는 시험. CI 와 평소 `./gradlew test` 에서는 건너뛴다.
 * TMAP_LIVE=1 과 TMAP_APP_KEY 가 있어야 돌고, TMAP_BASE_URL 을 주면 그 주소(tools/tmap/stub_server.py 등)를 부른다.
 * 실제 TMAP 에 물으면 경로안내 3번, POI 검색 1번, 지오코딩 1번을 쓴다.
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

  private fun client(routeBody: RouteBodyEncoding = RouteBodyEncoding.DEFAULT): TmapClient {
    val url = baseUrl.ifBlank { TmapClient.DEFAULT_BASE_URL }
    return TmapClient(key, baseUrl = url, routeBody = routeBody, log = { println("[TMAP] $it") })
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
