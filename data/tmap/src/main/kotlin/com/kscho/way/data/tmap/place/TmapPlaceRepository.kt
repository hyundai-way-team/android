package com.kscho.way.data.tmap.place

import com.kscho.way.data.tmap.TmapAddress
import com.kscho.way.data.tmap.TmapPlaces
import com.kscho.way.data.tmap.TmapPoi
import com.kscho.way.data.tmap.TmapResult
import com.kscho.way.data.tmap.valueOrNull
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.place.LocationDescription
import com.kscho.way.domain.model.place.Place
import com.kscho.way.domain.repository.place.PlaceRepository
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * TMAP 을 먼저 보는 장소 저장소. TMAP 이 답하지 못하면(빈 답, 몫 소진, 키 오류, 연결 실패, 시간 초과) [fallback](오프라인 색인)으로 답한다.
 *
 * - 검색: 공백을 뺀 [MIN_QUERY_LENGTH] 글자 이상일 때만 TMAP POI 를 [RESULT_COUNT] 개, [origin] 둘레
 *   ([com.kscho.way.data.tmap.TmapClient.POI_RADIUS_KM] km)에서 찾는다. 둘레에 맞는 곳이 없으면(먼 목적지 등) 전국에서 정확도순으로 한 번 더 찾는다.
 *   더 짧은 검색어는 몫을 아끼려고 오프라인 색인으로 찾는다. 목록의 주소는 도로명 주소, 없으면 번지까지 적은 지번 주소라서 같은 동의 장소도 가를 수 있다.
 * - 설명: 제목은 오프라인 문구("<장소> 앞", "<도로> 근처")를 그대로 두고, 둘째 줄을 TMAP 역지오코딩 주소로 바꾼다.
 *   오프라인 색인이 둘레에서 아무것도 찾지 못했을 때([LocationDescription.UNNAMED_TITLE])만 제목도 TMAP 주소로 바꾼다.
 *   TMAP 주소를 섞은 설명에는 오프라인 문구를 [LocationDescription.withoutTmap] 으로 같이 둔다. 지난 픽업 기록에는 그 문구만 남는다.
 *   TMAP 이 [NEARBY_ADDRESS_METERS] 넘게 떨어진 도로명 주소를 주면(점에 도로명 주소가 없을 때) 그 건물과 도로는 쓰지 않고 지번으로만 부른다.
 */
class TmapPlaceRepository(
  private val client: TmapPlaces,
  private val origin: suspend () -> LatLng?,
  private val fallback: PlaceRepository,
) : PlaceRepository {
  override suspend fun search(query: String): List<Place> {
    if (query.count { !it.isWhitespace() } < MIN_QUERY_LENGTH) return fallback.search(query)
    val center = attempt { origin() }.getOrNull()
    val near = pois(query, center)
    // 둘레에서 TMAP 이 답했는데 맞는 곳이 없을 때만 전국에서 묻는다. 몫 소진이나 연결 실패면 다시 묻지 않고 오프라인 색인으로 간다
    val found = if (center != null && near == TmapResult.Empty) pois(query, null) else near
    val places = found?.valueOrNull()?.mapNotNull(::placeOf).orEmpty()
    return places.ifEmpty { fallback.search(query) }
  }

  private suspend fun pois(query: String, center: LatLng?): TmapResult<List<TmapPoi>>? = attempt { client.searchPois(query, center, RESULT_COUNT) }.getOrNull()

  override suspend fun describe(location: LatLng): LocationDescription = coroutineScope {
    val tmap = async { attempt { client.reverseGeocode(location) }.getOrNull()?.valueOrNull() }
    val offline = attempt { fallback.describe(location) }
    val address = tmap.await()?.withoutFarRoad() ?: return@coroutineScope offline.getOrThrow()
    val known = offline.getOrNull()
    val withoutTmap = known ?: LocationDescription(LocationDescription.UNNAMED_TITLE, "")
    val mixed =
      if (known == null || known.title == LocationDescription.UNNAMED_TITLE) {
        val title = titleOf(address)
        LocationDescription(title ?: withoutTmap.title, detailOf(address, buildingInTitle = title != null && address.buildingName != null) ?: withoutTmap.detail)
      } else {
        LocationDescription(known.title, detailOf(address, buildingInTitle = false) ?: known.detail)
      }
    // TMAP 주소에서 쓸 것이 없어 오프라인 문구와 같으면 오프라인 설명 그대로다
    if (known != null && mixed == known) known else mixed.copy(withoutTmap = withoutTmap)
  }

  private fun placeOf(poi: TmapPoi): Place? {
    val at = poi.location ?: return null
    return Place(id = "$ID_PREFIX${poi.id}", name = poi.name, address = poi.roadAddress ?: poi.address, location = at)
  }

  /**
   * 도로명 주소가 점에서 [NEARBY_ADDRESS_METERS] 넘게 떨어졌으면 도로명, 건물 번호, 건물 이름과 [TmapAddress.full] 을 비운다.
   * 그 먼 건물 이름으로 부르면 동승자가 엉뚱한 곳으로 간다. 남는 것은 그 점의 지번 주소다.
   */
  private fun TmapAddress.withoutFarRoad(): TmapAddress =
    if ((mappingDistance ?: 0.0) <= NEARBY_ADDRESS_METERS) this else copy(full = "", roadName = null, buildingNumber = null, buildingName = null)

  /** "<건물> 앞", 없으면 "<도로> <건물번호>", 그것도 없으면 "<법정동> <지번>". */
  private fun titleOf(address: TmapAddress): String? {
    address.buildingName?.let { return "$it 앞" }
    address.roadName?.let { road -> return listOfNotNull(road, address.buildingNumber).joinToString(" ") }
    address.legalDong?.let { dong -> return listOfNotNull(dong, address.bunji).joinToString(" ") }
    return null
  }

  /** "마포구 신촌로 지하 90 · 신촌역(2호선)". 건물 이름이 이미 제목에 있으면 다시 쓰지 않는다. */
  private fun detailOf(address: TmapAddress, buildingInTitle: Boolean): String? {
    val line = address.roadAddress ?: address.lotAddress ?: address.full.substringAfterLast(',').trim().ifEmpty { null } ?: return null
    val building = address.buildingName?.takeUnless { buildingInTitle }
    return listOfNotNull(line, building).joinToString(" · ")
  }

  private suspend fun <T> attempt(block: suspend () -> T): Result<T> =
    try {
      Result.success(block())
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }

  companion object {
    const val MIN_QUERY_LENGTH = 2
    const val RESULT_COUNT = 8
    const val ID_PREFIX = Place.TMAP_ID_PREFIX

    /** 역지오코딩의 도로명 주소를 핀 자리 이름에 쓰는 가장 먼 거리(mappingDistance, m). */
    const val NEARBY_ADDRESS_METERS = 30.0

    /** [client] 가 없으면(키가 비었으면) [fallback] 을 그대로 돌려준다. */
    fun wrap(fallback: PlaceRepository, client: TmapPlaces?, origin: suspend () -> LatLng?): PlaceRepository =
      if (client == null) fallback else TmapPlaceRepository(client, origin, fallback)
  }
}
