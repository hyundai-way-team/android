package com.kscho.way.server.route

import com.kscho.way.data.dto.LatLngDto
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.future.await
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** TMAP 자동차 경로 물음의 답. */
sealed interface TmapAnswer {
  data class Found(val meters: Int, val seconds: Int) : TmapAnswer

  /** 400(2902 지원하지 않는 구간, 1009 좌표 범위 등). 같은 물음을 다시 해도 답이 없다. */
  data object NoRoute : TmapAnswer

  /** 403(키)·429(무료량)·5xx·시간 초과·오늘 몫을 다 씀. 다음 대안(OSRM·직선 어림)으로 넘어간다. */
  data object Unavailable : TmapAnswer
}

/**
 * TMAP 자동차 경로 API(https://tmapapi.tmapmobility.com/webservice/docs/tmapRouteDoc.html)에 차 → 목적지 거리·시간만 묻는다(totalValue=2).
 * 키(appKey)는 서버 환경 변수 TMAP_APP_KEY 로만 받는다. 휴대폰에는 넣지 않아 하루 무료량을 이 서버 한곳에서 센다.
 * Free 요금제는 자동차 경로 하루 1,000건이다. 한국 날짜로 하루 [dailyLimit] 번까지만 부르고 429 를 받으면 그날은 그만 부른다.
 * 하루 몫은 하루에 고르게 채워지는 통([burst] 까지)에서 꺼내 쓴다. 누가 몇 분 만에 하루 몫을 다 쓰지 못하게 한다.
 * 오류는 1분에 한 번만 적는다(키·좌표는 적지 않는다).
 */
class TmapRouteClient(
  private val appKey: String,
  private val baseUrl: String = DEFAULT_BASE_URL,
  private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build(),
  private val timeout: Duration = Duration.ofSeconds(3),
  /** 하루(한국 날짜) 호출 상한. 무료량 1,000건보다 낮게 잡아 한도에 닿기 전에 대안으로 넘어간다. */
  private val dailyLimit: Int = DAILY_LIMIT,
  /** 한꺼번에 쓸 수 있는 최대 횟수. 통은 하루에 [dailyLimit] 번 꼴(900 이면 약 96초에 한 번)로 다시 찬다. */
  private val burst: Int = BURST,
  private val clock: () -> Long = System::currentTimeMillis,
  private val log: (String) -> Unit = {},
) {
  private enum class Refusal {
    DAY,
    BURST,
  }

  private val lastLogged = AtomicLong(Long.MIN_VALUE)
  private var day = -1L
  private var used = 0
  private var exhausted = false
  private var tokens = burst.toDouble()
  private var refilledAt = Long.MIN_VALUE

  suspend fun route(from: LatLngDto, to: LatLngDto): TmapAnswer {
    when (take()) {
      Refusal.DAY -> {
        warn("TMAP 자동차 경로 오늘 몫을 다 썼어요(상한 $dailyLimit 번 또는 429). 내일까지 OSRM·직선 어림으로 답해요")
        return TmapAnswer.Unavailable
      }
      Refusal.BURST -> {
        warn("TMAP 자동차 경로를 짧은 사이에 많이 불러 잠시 OSRM·직선 어림으로 답해요(하루 몫을 고르게 나눠 씀)")
        return TmapAnswer.Unavailable
      }
      null -> Unit
    }
    val request =
      HttpRequest.newBuilder(URI.create(baseUrl.trimEnd('/') + PATH))
        .timeout(timeout)
        .header("appKey", appKey)
        .header("Accept", "application/json")
        .header("Content-Type", "application/x-www-form-urlencoded")
        .POST(HttpRequest.BodyPublishers.ofString(form(from, to)))
        .build()
    val response =
      try {
        http.sendAsync(request, HttpResponse.BodyHandlers.ofString()).await()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        warn("TMAP 자동차 경로 연결 실패: ${e.javaClass.simpleName}")
        return TmapAnswer.Unavailable
      }
    val status = response.statusCode()
    if (status == 429) markExhausted()
    when {
      status == 403 -> warn("TMAP 자동차 경로 403. 앱 키와 TMAP 상품(Free) 구매를 확인해 주세요")
      status == 429 -> warn("TMAP 자동차 경로 429. 오늘 무료량을 다 썼어요")
      status >= 500 -> warn("TMAP 자동차 경로 $status")
    }
    return answerOf(status, response.body())
  }

  /** 오늘 부른 횟수(로그·확인용). */
  val usedToday: Int
    @Synchronized get() = if (day == today()) used else 0

  @Synchronized
  private fun take(): Refusal? {
    val now = clock()
    val d = today(now)
    if (d != day) {
      day = d
      used = 0
      exhausted = false
    }
    if (exhausted || used >= dailyLimit) return Refusal.DAY
    if (refilledAt != Long.MIN_VALUE) tokens = minOf(burst.toDouble(), tokens + (now - refilledAt).coerceAtLeast(0) * dailyLimit.toDouble() / DAY_MILLIS)
    refilledAt = now
    if (tokens < 1.0) return Refusal.BURST
    tokens -= 1.0
    used++
    return null
  }

  @Synchronized
  private fun markExhausted() {
    exhausted = true
  }

  private fun today(now: Long = clock()): Long = Math.floorDiv(now + KST_OFFSET_MILLIS, DAY_MILLIS)

  private fun warn(message: String) {
    val now = clock()
    val last = lastLogged.get()
    if ((last == Long.MIN_VALUE || now - last >= 60_000) && lastLogged.compareAndSet(last, now)) log(message)
  }

  companion object {
    const val DEFAULT_BASE_URL = "https://apis.openapi.sk.com"
    const val PATH = "/tmap/routes?version=1"
    const val DAILY_LIMIT = 900
    /** 차 한 대가 1분에 한 번 묻는 것을 한 시간쯤 받아 주는 양. */
    const val BURST = 60
    private const val KST_OFFSET_MILLIS = 9 * 3_600_000L
    private const val DAY_MILLIS = 86_400_000L
    private val json = Json { ignoreUnknownKeys = true }

    /** 요청 본문(form). X 가 경도, Y 가 위도다. searchOption 0 은 교통 최적, totalValue 2 는 경로선 없이 합계만. */
    fun form(from: LatLngDto, to: LatLngDto): String =
      listOf(
          "startX" to coordinate(from.lng),
          "startY" to coordinate(from.lat),
          "endX" to coordinate(to.lng),
          "endY" to coordinate(to.lat),
          "reqCoordType" to "WGS84GEO",
          "resCoordType" to "WGS84GEO",
          "searchOption" to "0",
          "totalValue" to "2",
        )
        .joinToString("&") { (k, v) -> "$k=$v" }

    /**
     * 상태 코드·본문 → 답. 문서의 오류 표: 출발지와 도착지가 같으면 204(본문 없음), 400 은 요청·좌표·지원하지 않는 구간,
     * 403 은 게이트웨이(키), 429 는 무료량, 500 계열은 서버 오류.
     */
    fun answerOf(status: Int, body: String): TmapAnswer =
      when {
        status == 204 -> TmapAnswer.Found(0, 0)
        status == 400 -> TmapAnswer.NoRoute
        status == 200 -> totals(body) ?: TmapAnswer.Unavailable
        else -> TmapAnswer.Unavailable
      }

    /** 합계는 pointType 이 "S" 인 feature 의 properties 에 있다. totalValue=2 응답에는 pointType 이 없어 첫 feature 를 본다. */
    fun totals(body: String): TmapAnswer.Found? {
      val features = runCatching { json.parseToJsonElement(body).jsonObject["features"]?.jsonArray }.getOrNull() ?: return null
      val properties = features.mapNotNull { runCatching { it.jsonObject["properties"]?.jsonObject }.getOrNull() }
      val summary = properties.firstOrNull { it.text("pointType") == "S" } ?: properties.firstOrNull() ?: return null
      val meters = summary.number("totalDistance") ?: return null
      val seconds = summary.number("totalTime") ?: return null
      if (meters < 0 || seconds < 0) return null
      return TmapAnswer.Found(meters.roundToInt(), seconds.roundToInt())
    }

    private fun JsonObject.text(key: String): String? = runCatching { get(key)?.jsonPrimitive?.contentOrNull }.getOrNull()

    private fun JsonObject.number(key: String): Double? = runCatching { get(key)?.jsonPrimitive?.doubleOrNull }.getOrNull()

    private fun coordinate(value: Double): String = String.format(Locale.ROOT, "%.7f", value)
  }
}
