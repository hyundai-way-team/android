package com.kscho.way.data.tmap.place

import com.kscho.way.data.tmap.TmapAddress
import com.kscho.way.data.tmap.TmapFailure
import com.kscho.way.data.tmap.TmapFixtures
import com.kscho.way.data.tmap.TmapParser
import com.kscho.way.data.tmap.TmapPlaces
import com.kscho.way.data.tmap.TmapPoi
import com.kscho.way.data.tmap.TmapResult
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.place.LocationDescription
import com.kscho.way.domain.model.place.Place
import com.kscho.way.domain.repository.place.PlaceRepository
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class TmapPlaceRepositoryTest {
  private class FakeTmap : TmapPlaces {
    var pois: TmapResult<List<TmapPoi>> = TmapResult.Empty
    var nationwide: TmapResult<List<TmapPoi>>? = null
    var address: TmapResult<TmapAddress> = TmapResult.Empty
    var crash: Exception? = null
    val searched = mutableListOf<Triple<String, LatLng?, Int>>()
    val described = mutableListOf<LatLng>()

    override suspend fun searchPois(keyword: String, center: LatLng?, count: Int): TmapResult<List<TmapPoi>> {
      searched += Triple(keyword, center, count)
      crash?.let { throw it }
      return if (center == null) nationwide ?: pois else pois
    }

    override suspend fun reverseGeocode(at: LatLng): TmapResult<TmapAddress> {
      described += at
      crash?.let { throw it }
      return address
    }
  }

  private class FakeOffline : PlaceRepository {
    var description = LocationDescription("스타벅스 연세대점 앞", "신촌로 · 도로 북쪽 인도")
    var broken: Exception? = null
    val searched = mutableListOf<String>()

    override suspend fun search(query: String): List<Place> {
      searched += query
      return listOf(OFFLINE_PLACE)
    }

    override suspend fun describe(location: LatLng): LocationDescription {
      broken?.let { throw it }
      return description
    }
  }

  private val tmap = FakeTmap()
  private val offline = FakeOffline()
  private var origin: LatLng? = HERE
  private val repo = TmapPlaceRepository(tmap, origin = { origin }, fallback = offline)

  private val station =
    TmapPoi(
      id = "1102539",
      name = "신촌역[2호선]",
      address = "서울 마포구 노고산동 57-1",
      roadAddress = "서울 마포구 신촌로 지하 90",
      front = LatLng(37.5552756, 126.9367251),
      center = LatLng(37.5550587, 126.9368346),
    )

  private val sinchonAddress =
    TmapAddress(
      full = "서울특별시 마포구 신촌동,서울특별시 마포구 노고산동 57-1,서울특별시 마포구 신촌로 지하 90",
      city = "서울특별시",
      district = "마포구",
      town = null,
      legalDong = "노고산동",
      ri = null,
      bunji = "57-1",
      roadName = "신촌로",
      buildingNumber = "지하 90",
      buildingName = "신촌역(2호선)",
    )

  private val notFound: List<TmapResult<Nothing>> =
    listOf(TmapResult.Empty, TmapResult.NoRoute) + TmapFailure.entries.map { TmapResult.Unavailable(it) }

  // 검색

  @Test
  fun search_turnsTmapPoisIntoPlaces_aroundTheOrigin() = runTest {
    val noFront = station.copy(id = "2", name = "입구 없음", front = null)
    tmap.pois = TmapResult.Found(listOf(station, noFront))

    val places = repo.search("신촌역")

    assertEquals(
      listOf(
        Place("tmap:1102539", "신촌역[2호선]", "서울 마포구 신촌로 지하 90", LatLng(37.5552756, 126.9367251)),
        Place("tmap:2", "입구 없음", "서울 마포구 신촌로 지하 90", LatLng(37.5550587, 126.9368346)),
      ),
      places,
    )
    assertEquals(listOf(Triple("신촌역", HERE, 8)), tmap.searched)
    assertTrue(offline.searched.isEmpty())
  }

  @Test
  fun search_listsTheRoadAddress_orTheLotAddressDownToTheNumber() = runTest {
    // 같은 동의 두 곳도 목록에서 가를 수 있어야 한다
    val parking = station.copy(id = "4", name = "노고산동 공영주차장", address = "서울 마포구 노고산동 31-10", roadAddress = null)
    val exit = station.copy(id = "5", name = "신촌역2번출구", address = "서울 마포구 노고산동 31", roadAddress = null)
    tmap.pois = TmapResult.Found(listOf(station, parking, exit))

    assertEquals(listOf("서울 마포구 신촌로 지하 90", "서울 마포구 노고산동 31-10", "서울 마포구 노고산동 31"), repo.search("신촌").map { it.address })
  }

  @Test
  fun search_fallsBackToTheOfflineIndex_onEveryAnswerButFound() = runTest {
    for (result in notFound) {
      tmap.pois = result
      offline.searched.clear()
      assertEquals("$result", listOf(OFFLINE_PLACE), repo.search("신촌역"))
      assertEquals("$result", listOf("신촌역"), offline.searched)
    }
    // 둘레에서 빈 답(Empty)일 때만 전국에서 한 번 더 묻는다
    assertEquals(notFound.size + 1, tmap.searched.size)
  }

  @Test
  fun search_withNothingNearby_asksNationwideOnce() = runTest {
    val far = station.copy(id = "3", name = "부산역", address = "부산 동구 초량동", roadAddress = null, front = LatLng(35.1152, 129.0422))
    tmap.pois = TmapResult.Empty
    tmap.nationwide = TmapResult.Found(listOf(far))

    assertEquals(listOf(Place("tmap:3", "부산역", "부산 동구 초량동", LatLng(35.1152, 129.0422))), repo.search("부산역"))
    assertEquals(listOf(Triple("부산역", HERE, 8), Triple("부산역", null, 8)), tmap.searched)
    assertTrue(offline.searched.isEmpty())
  }

  @Test
  fun search_whenTmapCannotAnswerNearby_doesNotAskNationwide() = runTest {
    tmap.pois = TmapResult.Unavailable(TmapFailure.QUOTA)
    tmap.nationwide = TmapResult.Found(listOf(station))

    assertEquals(listOf(OFFLINE_PLACE), repo.search("신촌역"))
    assertEquals(listOf(Triple("신촌역", HERE, 8)), tmap.searched)
  }

  @Test
  fun search_fallsBack_whenTmapThrows() = runTest {
    tmap.crash = IllegalStateException("뜻밖의 오류")
    assertEquals(listOf(OFFLINE_PLACE), repo.search("신촌역"))
  }

  @Test
  fun search_shorterThanTwoLetters_staysOffline() = runTest {
    tmap.pois = TmapResult.Found(listOf(station))

    assertEquals(listOf(OFFLINE_PLACE), repo.search("신"))
    assertEquals(listOf(OFFLINE_PLACE), repo.search(" 신 "))
    assertEquals(listOf(OFFLINE_PLACE), repo.search(""))
    assertTrue(tmap.searched.isEmpty())

    repo.search("신 촌")
    assertEquals(1, tmap.searched.size)
  }

  @Test
  fun search_withoutAnOrigin_orWhenItFails_searchesWithoutACentre() = runTest {
    tmap.pois = TmapResult.Found(listOf(station))
    origin = null
    repo.search("신촌역")
    val failing = TmapPlaceRepository(tmap, origin = { throw IOException("위치 없음") }, fallback = offline)
    failing.search("신촌역")

    assertEquals(listOf(null, null), tmap.searched.map { it.second })
  }

  // 설명

  @Test
  fun describe_keepsTheOfflineTitle_andUsesTheTmapAddressLine() = runTest {
    tmap.address = TmapResult.Found(sinchonAddress)

    val described = repo.describe(HERE)
    assertEquals(LocationDescription("스타벅스 연세대점 앞", "마포구 신촌로 지하 90 · 신촌역(2호선)", withoutTmap = offline.description), described)
    assertEquals(offline.description, described.durable)
    assertEquals(listOf(HERE), tmap.described)
  }

  @Test
  fun describe_whenTheIndexFindsNothing_takesTheTitleFromTmapToo() = runTest {
    val unnamed = LocationDescription(LocationDescription.UNNAMED_TITLE, "큰길에서 떨어진 곳 · 골목 안일 수 있어요")
    offline.description = unnamed

    tmap.address = TmapResult.Found(sinchonAddress)
    assertEquals(LocationDescription("신촌역(2호선) 앞", "마포구 신촌로 지하 90", withoutTmap = unnamed), repo.describe(HERE))

    tmap.address = TmapResult.Found(sinchonAddress.copy(buildingName = null))
    assertEquals(LocationDescription("신촌로 지하 90", "마포구 신촌로 지하 90", withoutTmap = unnamed), repo.describe(LatLng(37.0, 127.0)))

    tmap.address = TmapResult.Found(sinchonAddress.copy(buildingName = null, roadName = null, buildingNumber = null))
    assertEquals(LocationDescription("노고산동 57-1", "마포구 노고산동 57-1", withoutTmap = unnamed), repo.describe(LatLng(37.1, 127.0)))
    assertEquals(unnamed, repo.describe(LatLng(37.1, 127.0)).durable)
  }

  @Test
  fun describe_aRoadAddressFoundFarAway_isNotUsed_theLotIs() = runTest {
    tmap.address = TmapResult.Found(TmapParser.address(TmapFixtures.read("reverse-extended.json"))!!)

    // 412m 떨어진 한강빌딩·마포나루길로 부르면 동승자가 엉뚱한 곳으로 간다
    assertEquals(LocationDescription("스타벅스 연세대점 앞", "마포구 망원동 205-1", withoutTmap = offline.description), repo.describe(HERE))
    val unnamed = LocationDescription(LocationDescription.UNNAMED_TITLE, "큰길에서 떨어진 곳 · 골목 안일 수 있어요")
    offline.description = unnamed
    assertEquals(LocationDescription("망원동 205-1", "마포구 망원동 205-1", withoutTmap = unnamed), repo.describe(LatLng(37.0, 127.0)))
  }

  @Test
  fun describe_wording_dependsOnHowFarTheRoadAddressIs() = runTest {
    val unnamed = LocationDescription(LocationDescription.UNNAMED_TITLE, "큰길에서 떨어진 곳 · 골목 안일 수 있어요")
    offline.description = unnamed
    val near = LocationDescription("신촌역(2호선) 앞", "마포구 신촌로 지하 90", withoutTmap = unnamed)
    val far = LocationDescription("노고산동 57-1", "마포구 노고산동 57-1", withoutTmap = unnamed)
    assertEquals(30.0, TmapPlaceRepository.NEARBY_ADDRESS_METERS, 0.0)
    for ((distance, expected) in listOf(null to near, 12.5 to near, 30.0 to near, 30.1 to far, 412.0 to far)) {
      tmap.address = TmapResult.Found(sinchonAddress.copy(mappingDistance = distance))
      assertEquals("$distance", expected, repo.describe(HERE))
    }
    // 지번도 없으면 TMAP 에서 쓸 것이 없어 앱 안 색인 문구 그대로다
    tmap.address = TmapResult.Found(sinchonAddress.copy(legalDong = null, bunji = null, mappingDistance = 412.0))
    val described = repo.describe(HERE)
    assertEquals(unnamed, described)
    assertFalse(described.fromTmap)
  }

  @Test
  fun describe_withNothingUsableFromTmap_isTheOfflineDescription() = runTest {
    tmap.address = TmapResult.Found(TmapAddress(full = "", city = null, district = null, town = null, legalDong = null, ri = null, bunji = null, roadName = null, buildingNumber = null, buildingName = null))

    val described = repo.describe(HERE)
    assertEquals(offline.description, described)
    assertFalse(described.fromTmap)
  }

  @Test
  fun describe_keepsTheOfflineWording_onEveryAnswerButFound() = runTest {
    for (result in notFound) {
      tmap.address = result
      assertEquals("$result", offline.description, repo.describe(HERE))
    }
    tmap.crash = IllegalStateException("뜻밖의 오류")
    assertEquals(offline.description, repo.describe(HERE))
  }

  @Test
  fun describe_withABrokenIndex_usesTmapAlone_orFailsAsBefore() = runTest {
    offline.broken = IOException("색인 파일 없음")
    tmap.address = TmapResult.Found(sinchonAddress)
    val described = repo.describe(HERE)
    assertEquals(LocationDescription("신촌역(2호선) 앞", "마포구 신촌로 지하 90"), described.copy(withoutTmap = null))
    assertEquals(LocationDescription(LocationDescription.UNNAMED_TITLE, ""), described.durable)

    tmap.address = TmapResult.Unavailable(TmapFailure.NETWORK)
    try {
      repo.describe(HERE)
      fail("오프라인 오류가 그대로 나가야 해요")
    } catch (e: IOException) {
      assertEquals("색인 파일 없음", e.message)
    }
  }

  @Test
  fun wrap_withoutAClient_isTheOfflineRepository() {
    assertSame(offline, TmapPlaceRepository.wrap(offline, null) { HERE })
    assertTrue(TmapPlaceRepository.wrap(offline, tmap) { HERE } is TmapPlaceRepository)
  }

  private companion object {
    val HERE = LatLng(37.5567, 126.942)
    val OFFLINE_PLACE = Place("poi:1", "신촌역", "서울 마포구 노고산동", LatLng(37.555, 126.937))
  }
}
