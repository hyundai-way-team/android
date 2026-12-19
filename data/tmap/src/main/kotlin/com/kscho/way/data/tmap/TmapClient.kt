package com.kscho.way.data.tmap

import com.kscho.way.domain.model.geo.LatLng
import java.io.IOException
import java.io.InterruptedIOException
import java.util.Locale
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** 장소 검색과 역지오코딩. [TmapClient] 가 구현하고, 시험에서는 가짜로 바꾼다. */
interface TmapPlaces {
  /** [center] 가 있으면 그 둘레 [TmapClient.POI_RADIUS_KM] km 안에서, 없으면 전국에서 정확도순으로 찾는다. */
  suspend fun searchPois(keyword: String, center: LatLng?, count: Int = TmapClient.POI_COUNT): TmapResult<List<TmapPoi>>

  suspend fun reverseGeocode(at: LatLng): TmapResult<TmapAddress>
}

/** 자동차·보행자 경로. 둘은 같은 경로안내 몫을 쓴다. */
interface TmapRoutes {
  /** [reserve] 를 주면 경로 몫 통에 그만큼은 남겨 두고 묻는다([TmapQuota.take]). 캐시에 있는 답은 몫을 쓰지 않는다. */
  suspend fun carRoute(from: LatLng, to: LatLng, detail: RouteDetail = RouteDetail.FULL, searchOption: Int = 0, reserve: Int = 0): TmapResult<TmapRoute>

  suspend fun pedestrianRoute(from: LatLng, to: LatLng, startName: String, endName: String): TmapResult<TmapRoute>
}

/**
 * TMAP REST 클라이언트(SK open API). 모든 요청에 appKey 헤더와 Accept: application/json 을 싣고, 좌표는 WGS84GEO 로 주고받는다.
 *
 * - 몫: 기기 하나가 하루에 쓸 횟수를 API 묶음(경로, POI, 주소)마다 [TmapLimits] 로 센다.
 * - 캐시: 메모리에만 둔다. 경로는 출발지 약 50m 칸, 도착지 약 5m 칸, searchOption 으로 60초, POI 는 검색어와 0.01° 칸으로 10분,
 *   주소는 약 10m 칸으로 10분. 도착지 칸이 작은 것은 핀을 옮기면 옛 핀에서 끝나는 길을 다시 쓰지 않고 새로 묻게 하려는 것이다.
 * - 오류: 401·403 이면 이 실행이 끝날 때까지 부르지 않고, 429 QUOTA_EXCEEDED 면 그 묶음을 한국 시각 자정까지,
 *   429 THROTTLED 면 2초 쉰다. 경로 400 은 [TmapResult.NoRoute] 지만 요청 모양 오류([REQUEST_FORMAT_CODES])는 [TmapFailure.BAD_REQUEST] 이고,
 *   5xx·연결·시간 초과는 [TmapResult.Unavailable] 이다.
 * - 로그: 까닭마다 1분에 한 번만 적고 키와 좌표는 적지 않는다.
 * - 스레드: 답 본문(경로는 100KB 를 넘기도 한다)은 [parseContext] 에서 읽는다. 화면(Main)에서 불러도 화면 스레드에서 JSON 을 풀지 않는다.
 */
class TmapClient(
  private val appKey: String,
  private val http: OkHttpClient = TmapHttp.client(),
  baseUrl: String = DEFAULT_BASE_URL,
  private val clock: () -> Long = System::currentTimeMillis,
  limits: TmapLimits = TmapLimits(),
  private val routeBody: RouteBodyEncoding = RouteBodyEncoding.DEFAULT,
  log: (String) -> Unit = {},
  private val parseContext: CoroutineContext = Dispatchers.Default,
  private val poiOrder: PoiSearchOrder = PoiSearchOrder.DEFAULT,
) : TmapPlaces, TmapRoutes {
  private enum class Api(val label: String) {
    ROUTES("경로"),
    POIS("장소 검색"),
    ADDRESSES("주소"),
  }

  private data class Cell(val lat: Long, val lng: Long)

  private data class RouteKey(val pedestrian: Boolean, val from: Cell, val to: Cell, val detail: RouteDetail, val searchOption: Int)

  private data class PoiKey(val keyword: String, val center: Cell?, val count: Int)

  private val base: HttpUrl = baseUrl.toHttpUrl()

  /** 실제로 부르는 주소. 릴리스 빌드에서는 늘 [DEFAULT_BASE_URL] 이다. */
  val baseUrl: String
    get() = base.toString()
  private val log = TmapLog(appKey, clock, log)

  @Volatile private var keyRejected = false

  private val quotas =
    mapOf(
      Api.ROUTES to TmapQuota(limits.routesPerDay, limits.routeBurst, clock),
      Api.POIS to TmapQuota(limits.poisPerDay, limits.poiBurst, clock),
      Api.ADDRESSES to TmapQuota(limits.addressesPerDay, limits.addressBurst, clock),
    )

  private val routes = TtlCache<RouteKey, TmapResult<TmapRoute>>(ROUTE_CACHE_MILLIS, clock = clock)
  private val pois = TtlCache<PoiKey, TmapResult<List<TmapPoi>>>(PLACE_CACHE_MILLIS, clock = clock)
  private val addresses = TtlCache<Cell, TmapResult<TmapAddress>>(PLACE_CACHE_MILLIS, clock = clock)

  init {
    require(appKey.isNotBlank()) { "TMAP 앱 키가 비었어요" }
  }

  override suspend fun carRoute(from: LatLng, to: LatLng, detail: RouteDetail, searchOption: Int, reserve: Int): TmapResult<TmapRoute> {
    val key = RouteKey(false, from.cell(ROUTE_ORIGIN_CELL), to.cell(ROUTE_DESTINATION_CELL), detail, searchOption)
    routes[key]?.let { return it }
    // 경로선까지 받은 답에는 합계도 있어서 합계만 물을 때 그대로 쓴다
    if (detail == RouteDetail.TOTALS) routes[key.copy(detail = RouteDetail.FULL)]?.let { return it.totalsOnly() }
    val fields =
      endpoints(from, to) +
        listOf(
          RouteField("reqCoordType", COORD_TYPE),
          RouteField("resCoordType", COORD_TYPE),
          RouteField.number("searchOption", searchOption),
          RouteField.number("totalValue", detail.totalValue),
        )
    return ask(Api.ROUTES, post(CAR_ROUTE_PATH, fields), onBadRequest = TmapResult.NoRoute, reserve = reserve) { body -> TmapParser.route(body)?.let { TmapResult.Found(it) } }
      .also { if (it.cacheable) routes[key] = it }
  }

  override suspend fun pedestrianRoute(from: LatLng, to: LatLng, startName: String, endName: String): TmapResult<TmapRoute> {
    val key = RouteKey(true, from.cell(ROUTE_ORIGIN_CELL), to.cell(ROUTE_DESTINATION_CELL), RouteDetail.FULL, 0)
    routes[key]?.let { return it }
    val fields =
      endpoints(from, to) +
        listOf(
          RouteField("startName", percentEncode(startName.trim().ifEmpty { "출발" })),
          RouteField("endName", percentEncode(endName.trim().ifEmpty { "도착" })),
          RouteField("reqCoordType", COORD_TYPE),
          RouteField("resCoordType", COORD_TYPE),
          RouteField.number("searchOption", 0),
        )
    return ask(Api.ROUTES, post(PEDESTRIAN_ROUTE_PATH, fields), onBadRequest = TmapResult.NoRoute) { body -> TmapParser.route(body)?.let { TmapResult.Found(it) } }
      .also { if (it.cacheable) routes[key] = it }
  }

  override suspend fun searchPois(keyword: String, center: LatLng?, count: Int): TmapResult<List<TmapPoi>> {
    val text = keyword.trim().split(WHITESPACE).filter { it.isNotEmpty() }.joinToString(" ")
    if (text.isEmpty()) return TmapResult.Empty
    val size = count.coerceIn(1, MAX_POI_COUNT)
    val key = PoiKey(text.lowercase(Locale.ROOT), center?.cell(POI_CELL), size)
    pois[key]?.let { return it }
    val query = buildList {
      add("searchKeyword" to text)
      add("searchType" to "all")
      add("searchtypCd" to if (center != null) poiOrder.code else PoiSearchOrder.ACCURACY.code)
      if (center != null) {
        add("centerLat" to coordinate(center.latitude))
        add("centerLon" to coordinate(center.longitude))
        add("radius" to POI_RADIUS_KM.toString())
      }
      add("page" to "1")
      add("count" to size.toString())
      add("reqCoordType" to COORD_TYPE)
      add("resCoordType" to COORD_TYPE)
    }
    return ask(Api.POIS, get(POI_PATH, query), onBadRequest = TmapResult.Unavailable(TmapFailure.BAD_REQUEST)) { body ->
        TmapParser.pois(body)?.let { if (it.isEmpty()) TmapResult.Empty else TmapResult.Found(it) }
      }
      .also { if (it.cacheable) pois[key] = it }
  }

  override suspend fun reverseGeocode(at: LatLng): TmapResult<TmapAddress> {
    val key = at.cell(ADDRESS_CELL)
    addresses[key]?.let { return it }
    val query =
      listOf(
        "lat" to coordinate(at.latitude),
        "lon" to coordinate(at.longitude),
        "coordType" to COORD_TYPE,
        "addressType" to "A10",
      )
    return ask(Api.ADDRESSES, get(REVERSE_GEOCODE_PATH, query), onBadRequest = TmapResult.Unavailable(TmapFailure.BAD_REQUEST)) { body ->
        TmapParser.address(body)?.let { if (it.full.isEmpty() && it.roadAddress == null && it.lotAddress == null) TmapResult.Empty else TmapResult.Found(it) }
      }
      .also { if (it.cacheable) addresses[key] = it }
  }

  private suspend fun <T> ask(api: Api, request: Request, onBadRequest: TmapResult<T>, reserve: Int = 0, read: (String) -> TmapResult<T>?): TmapResult<T> {
    if (keyRejected) return TmapResult.Unavailable(TmapFailure.BAD_KEY)
    val quota = quota(api)
    when (quota.take(reserve)) {
      TmapQuota.Refusal.DAY -> {
        log.warn("${api.name}-day", "TMAP ${api.label} 오늘 몫(${quota.daily}번)을 다 썼거나 무료량이 끝났어요. 한국 시각 자정까지 다른 방법으로 답해요")
        return TmapResult.Unavailable(TmapFailure.QUOTA)
      }
      TmapQuota.Refusal.BURST -> {
        log.warn("${api.name}-burst", "TMAP ${api.label}을(를) 짧은 사이에 많이 불러 잠시 다른 방법으로 답해요")
        return TmapResult.Unavailable(TmapFailure.THROTTLED)
      }
      null -> Unit
    }
    val reply =
      try {
        http.newCall(request).reply()
      } catch (e: CancellationException) {
        throw e
      } catch (e: InterruptedIOException) {
        log.warn("${api.name}-timeout", "TMAP ${api.label} 시간 초과(${e.javaClass.simpleName})")
        return TmapResult.Unavailable(TmapFailure.TIMEOUT)
      } catch (e: IOException) {
        log.warn("${api.name}-network", "TMAP ${api.label} 연결 실패(${e.javaClass.simpleName})")
        return TmapResult.Unavailable(TmapFailure.NETWORK)
      }
    return withContext(parseContext) { answer(api, quota, reply, onBadRequest, read) }
  }

  private fun <T> answer(api: Api, quota: TmapQuota, reply: HttpReply, onBadRequest: TmapResult<T>, read: (String) -> TmapResult<T>?): TmapResult<T> {
    val status = reply.status
    return when {
      status == 200 ->
        read(reply.body)
          ?: run {
            log.warn("${api.name}-parse", "TMAP ${api.label} 답을 읽지 못했어요")
            TmapResult.Unavailable(TmapFailure.PARSE)
          }
      status == 204 -> TmapResult.Empty
      status == 400 -> {
        val code = codeOf(reply)
        // 요청 모양 오류는 길이 없는 것이 아니라 이 앱이 보낸 물음이 틀린 것이라 따로 알린다(경로 본문 JSON·form 등)
        if (code in REQUEST_FORMAT_CODES) {
          log.warn("${api.name}-400-$code", "TMAP ${api.label} 400($code). 요청 모양이 맞지 않아요. 경로 본문 방식(RouteBodyEncoding)과 칸을 확인해 주세요")
          TmapResult.Unavailable(TmapFailure.BAD_REQUEST)
        } else {
          log.warn("${api.name}-400-$code", "TMAP ${api.label} 400($code)${if (onBadRequest == TmapResult.NoRoute) ". 길이 없다고 봐요" else ""}")
          onBadRequest
        }
      }
      status == 401 || status == 403 -> {
        keyRejected = true
        log.warn("key", "TMAP $status(${codeOf(reply)}). 앱 키와 TMAP 상품(Free) 구매를 확인해 주세요. 앱을 다시 켤 때까지 TMAP 을 부르지 않아요")
        TmapResult.Unavailable(TmapFailure.BAD_KEY)
      }
      status == 429 && codeOf(reply) == TmapError.QUOTA_EXCEEDED -> {
        quota.exhaust()
        log.warn("${api.name}-quota", "TMAP ${api.label} 429 QUOTA_EXCEEDED. 무료량을 다 써서 한국 시각 자정까지 부르지 않아요")
        TmapResult.Unavailable(TmapFailure.QUOTA)
      }
      status == 429 -> {
        quota.pause(THROTTLE_PAUSE_MILLIS)
        log.warn("${api.name}-throttled", "TMAP ${api.label} 429(${codeOf(reply)}). 잠시 쉬어요")
        TmapResult.Unavailable(TmapFailure.THROTTLED)
      }
      status in 400..499 -> {
        log.warn("${api.name}-$status", "TMAP ${api.label} $status(${codeOf(reply)})")
        TmapResult.Unavailable(TmapFailure.BAD_REQUEST)
      }
      else -> {
        log.warn("${api.name}-server", "TMAP ${api.label} $status")
        TmapResult.Unavailable(TmapFailure.SERVER)
      }
    }
  }

  private fun quota(api: Api): TmapQuota = quotas.getValue(api)

  private fun codeOf(reply: HttpReply): String = TmapParser.error(reply.body)?.code ?: "-"

  private fun get(path: String, query: List<Pair<String, String>>): Request =
    Request.Builder().url(url(path, query)).header(APP_KEY_HEADER, appKey).header("Accept", JSON_TYPE).get().build()

  private fun post(path: String, fields: List<RouteField>): Request =
    Request.Builder().url(url(path, emptyList())).header(APP_KEY_HEADER, appKey).header("Accept", JSON_TYPE).post(routeBody.encode(fields)).build()

  private fun url(path: String, query: List<Pair<String, String>>): HttpUrl =
    base.newBuilder().addPathSegments(path).addQueryParameter("version", "1").apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.build()

  /** X 가 경도, Y 가 위도다. */
  private fun endpoints(from: LatLng, to: LatLng) =
    listOf(
      RouteField.coordinate("startX", from.longitude),
      RouteField.coordinate("startY", from.latitude),
      RouteField.coordinate("endX", to.longitude),
      RouteField.coordinate("endY", to.latitude),
    )

  private val TmapResult<*>.cacheable: Boolean
    get() = this is TmapResult.Found || this == TmapResult.Empty || this == TmapResult.NoRoute

  private fun TmapResult<TmapRoute>.totalsOnly(): TmapResult<TmapRoute> =
    if (this is TmapResult.Found) TmapResult.Found(value.copy(path = emptyList(), turns = emptyList())) else this

  private fun LatLng.cell(step: Double) = Cell(Math.round(latitude / step), Math.round(longitude / step))

  companion object {
    const val DEFAULT_BASE_URL = "https://apis.openapi.sk.com"
    const val POI_COUNT = 8

    /** 검색 중심 둘레에서 찾는 반경(km). TMAP 은 1~33 을 받고 0 은 전국이다. */
    const val POI_RADIUS_KM = 10
    const val MAX_POI_COUNT = 150
    const val ROUTE_CACHE_MILLIS = 60_000L
    const val PLACE_CACHE_MILLIS = 10 * 60_000L
    const val THROTTLE_PAUSE_MILLIS = 2_000L

    internal const val CAR_ROUTE_PATH = "tmap/routes"
    internal const val PEDESTRIAN_ROUTE_PATH = "tmap/routes/pedestrian"
    internal const val POI_PATH = "tmap/pois"
    internal const val REVERSE_GEOCODE_PATH = "tmap/geo/reversegeocoding"

    private const val APP_KEY_HEADER = "appKey"
    private const val JSON_TYPE = "application/json"
    private const val COORD_TYPE = "WGS84GEO"

    /** 경로 출발지(차) 칸. 약 50m(위도 0.0005°). 달리는 차가 조금 움직여도 같은 답을 쓴다. */
    private const val ROUTE_ORIGIN_CELL = 0.0005

    /** 경로 도착지(핀) 칸. 약 5m(위도 0.00005°). 핀을 몇 m 넘게 옮기면 새로 묻는다. */
    private const val ROUTE_DESTINATION_CELL = 0.00005

    /** 약 1km(0.01°). 검색 중심이 조금 움직여도 같은 답을 쓴다. */
    private const val POI_CELL = 0.01

    /** 약 10m(0.0001°). */
    private const val ADDRESS_CELL = 0.0001

    private val WHITESPACE = Regex("\\s+")

    /**
     * 400 가운데 요청 모양이 틀렸다는 코드(1100 요청 데이터, 1101 JSON 본문, 9401 필수 칸 없음, 1006 좌표 모양, 1007 좌표계).
     * 경로에서도 [TmapResult.NoRoute] 가 아니라 [TmapFailure.BAD_REQUEST] 로 돌려준다. 1009(좌표 범위)·2902·3002 같은 코드는 길이 없는 것으로 본다.
     */
    internal val REQUEST_FORMAT_CODES = setOf("1100", "1101", "9401", "1006", "1007")

    /**
     * 키가 비었으면 null 이다. 그때 앱은 TMAP 을 부르지 않고 지금까지의 방법(오프라인 색인, 서버, 직선 어림)만 쓴다.
     * [baseUrl] 은 디버그 빌드에서 로컬 스텁(tools/tmap/stub_server.py)을 볼 때만 준다. 비었거나 http(s) 주소가 아니면 TMAP 주소를 쓴다.
     */
    fun createOrNull(appKey: String, baseUrl: String = "", http: OkHttpClient = TmapHttp.client(), log: (String) -> Unit = {}): TmapClient? {
      val key = appKey.trim()
      if (key.isEmpty()) return null
      val override = baseUrl.trim().takeIf { it.isNotEmpty() && it.toHttpUrlOrNull() != null }
      if (override != null) log("TMAP 대신 $override 를 불러요(디버그 빌드)")
      return TmapClient(key, http, override ?: DEFAULT_BASE_URL, log = log)
    }

    internal fun coordinate(value: Double): String = String.format(Locale.ROOT, "%.7f", value)

    /** RFC 3986 퍼센트 인코딩. 보행자 경로의 startName·endName 은 문서대로 인코딩한 글자를 값으로 싣는다. */
    internal fun percentEncode(text: String): String {
      val out = StringBuilder()
      for (byte in text.toByteArray(Charsets.UTF_8)) {
        val c = byte.toInt() and 0xFF
        val unreserved = c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code || c == '-'.code || c == '.'.code || c == '_'.code || c == '~'.code
        if (unreserved) out.append(c.toChar()) else out.append('%').append(HEX[c shr 4]).append(HEX[c and 0xF])
      }
      return out.toString()
    }

    private const val HEX = "0123456789ABCDEF"
  }
}
