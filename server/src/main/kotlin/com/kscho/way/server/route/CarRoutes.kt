package com.kscho.way.server.route

import com.kscho.way.data.dto.LatLngDto
import com.kscho.way.data.response.CarRouteResponse
import com.kscho.way.server.RateGate
import com.kscho.way.server.walk.WalkAnswer
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 휴대폰 앱(Android Auto·iPhone)이 묻는 차 → 목적지 거리·시간(GET /api/routes/car).
 * TMAP(키가 있고 오늘 몫이 남았을 때) → 공개 OSRM 차 길 → 직선거리 1.3배를 초속 7m 로 어림, 순서로 답한다.
 * 같은 물음(약 50m 칸으로 반올림한 출발·도착)은 [cacheMillis] 동안 다시 묻지 않는다. 휴대폰은 주행 중 60초에 한 번 묻는다.
 * 인증 없는 경로라 한국 밖 좌표는 바깥에 묻지 않고, 공개 OSRM 은 이 경로 전체에서 [osrmGate] 만큼만 부른다.
 */
class CarRoutes(
  private val tmap: (suspend (LatLngDto, LatLngDto) -> TmapAnswer)?,
  private val osrm: (suspend (LatLngDto, LatLngDto) -> WalkAnswer)?,
  private val clock: () -> Long = System::currentTimeMillis,
  private val cacheMillis: Long = CACHE_MILLIS,
  /** TMAP·공개 OSRM 은 각각 이만큼만 기다린다. 합쳐도 휴대폰이 기다리는 8초보다 짧다. */
  private val tmapTimeoutMillis: Long = TMAP_TIMEOUT_MILLIS,
  private val osrmTimeoutMillis: Long = OSRM_TIMEOUT_MILLIS,
  /** 공개 OSRM(FOSSGIS)을 이 경로 전체에서 부르는 횟수. 동승자 웹의 차 길도 같은 서버와 User-Agent 를 쓴다. */
  private val osrmGate: RateGate = RateGate(OSRM_PER_MINUTE, 60_000, clock),
) {
  private data class Key(val fromLat: Long, val fromLng: Long, val toLat: Long, val toLng: Long)

  private class Entry(val answer: CarRouteResponse, val atMillis: Long)

  private val cache = HashMap<Key, Entry>()

  /** [external] 이 false 면(접속 IP 가 너무 자주 물음) 기억해 둔 답이나 직선 어림만 준다. TMAP·OSRM 은 부르지 않는다. */
  suspend fun route(from: LatLngDto, to: LatLngDto, external: Boolean = true): CarRouteResponse {
    if (!inKorea(from) || !inKorea(to)) return CarRouteResponse.estimate(from, to)
    val key = keyOf(from, to)
    cached(key)?.let { return it }
    if (!external) return CarRouteResponse.estimate(from, to)
    val answer = ask(from, to)
    remember(key, answer)
    return answer
  }

  private suspend fun ask(from: LatLngDto, to: LatLngDto): CarRouteResponse {
    val byTmap = tmap?.let { call { withTimeoutOrNull(tmapTimeoutMillis) { it(from, to) } } }
    if (byTmap is TmapAnswer.Found) return CarRouteResponse(byTmap.meters, byTmap.seconds, CarRouteResponse.TMAP)
    val byOsrm = osrm?.takeIf { osrmGate.allow(OSRM_KEY) }?.let { call { withTimeoutOrNull(osrmTimeoutMillis) { it(from, to) } } }
    if (byOsrm is WalkAnswer.Found) return CarRouteResponse(byOsrm.route.meters, byOsrm.route.seconds, CarRouteResponse.OSRM)
    return CarRouteResponse.estimate(from, to)
  }

  private suspend fun <T> call(block: suspend () -> T): T? =
    try {
      block()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      null
    }

  @Synchronized
  private fun cached(key: Key): CarRouteResponse? {
    val entry = cache[key] ?: return null
    if (clock() - entry.atMillis < cacheMillis) return entry.answer
    cache.remove(key)
    return null
  }

  @Synchronized
  private fun remember(key: Key, answer: CarRouteResponse) {
    val now = clock()
    if (cache.size >= MAX_ENTRIES) cache.entries.removeIf { now - it.value.atMillis >= cacheMillis }
    if (cache.size >= MAX_ENTRIES) cache.clear()
    cache[key] = Entry(answer, now)
  }

  companion object {
    const val CACHE_MILLIS = 60_000L
    const val TMAP_TIMEOUT_MILLIS = 3_500L
    const val OSRM_TIMEOUT_MILLIS = 3_000L
    /** 공개 OSRM 사용 정책(가벼운 사용)에 맞춰 1초에 한 번 꼴. */
    const val OSRM_PER_MINUTE = 60
    private const val OSRM_KEY = "osrm"

    /** 남한과 둘레 섬(마라도·백령도·울릉도·독도)을 넉넉히 덮는 상자. 밖이면 TMAP 은 400 이고 공개 OSRM 에 물을 까닭도 없다. */
    private val KOREA_LAT = 33.0..39.0
    private val KOREA_LNG = 124.0..132.0

    fun inKorea(point: LatLngDto): Boolean = point.lat in KOREA_LAT && point.lng in KOREA_LNG
    /** 위도 0.0005도는 약 55m, 서울에서 경도 0.0005도는 약 44m. */
    const val GRID_DEGREES = 0.0005
    private const val MAX_ENTRIES = 5_000

    private fun cell(value: Double): Long = (value / GRID_DEGREES).roundToLong()

    private fun keyOf(from: LatLngDto, to: LatLngDto) = Key(cell(from.lat), cell(from.lng), cell(to.lat), cell(to.lng))
  }
}
