package com.kscho.way.data.tmap

/**
 * 기기 하나가 쓰는 TMAP 몫(서버 TmapRouteClient 의 셈을 옮김). 한국 날짜로 하루 [daily] 번까지 부르고,
 * 하루에 고르게 채워지는 통([burst] 까지)에서 꺼내 쓴다. 무료량은 키 하나에 묶여 모든 기기가 나눠 쓰므로 기기 몫은 그보다 작게 잡는다.
 * 429 QUOTA_EXCEEDED 를 받으면 그날은 그만 부르고([exhaust]), 429 THROTTLED 를 받으면 잠시 쉰다([pause]).
 */
class TmapQuota(val daily: Int, val burst: Int, private val clock: () -> Long) {
  enum class Refusal {
    /** 오늘 몫을 다 썼거나 429 QUOTA_EXCEEDED. 한국 시각 자정에 풀린다. */
    DAY,

    /** 통이 비었거나 쉬는 중. */
    BURST,
  }

  private var day = Long.MIN_VALUE
  private var used = 0
  private var exhausted = false
  private var tokens = burst.toDouble()
  private var refilledAt = Long.MIN_VALUE
  private var pausedUntil = Long.MIN_VALUE

  init {
    require(daily > 0 && burst > 0) { "하루 몫과 통 크기는 1 이상이어야 해요" }
  }

  /**
   * 한 번 쓸 수 있으면 null 을 돌려주고 몫을 하나 줄인다. [reserve] 를 주면 통에 그만큼은 남겨 두고 꺼낸다.
   * 덜 급한 물음(핀을 맞출 때의 경로 미리 보기)이 급한 물음(가는 길의 새로 묻기와 다시 찾기) 몫까지 쓰지 않게 한다.
   */
  @Synchronized
  fun take(reserve: Int = 0): Refusal? {
    val now = clock()
    rollOver(now)
    if (exhausted || used >= daily) return Refusal.DAY
    if (now < pausedUntil) return Refusal.BURST
    if (refilledAt != Long.MIN_VALUE) tokens = minOf(burst.toDouble(), tokens + (now - refilledAt).coerceAtLeast(0) * daily.toDouble() / DAY_MILLIS)
    refilledAt = now
    if (tokens < 1.0 + reserve.coerceAtLeast(0)) return Refusal.BURST
    tokens -= 1.0
    used++
    return null
  }

  /** 429 QUOTA_EXCEEDED. 다음 한국 시각 자정까지 부르지 않는다. */
  @Synchronized
  fun exhaust() {
    rollOver(clock())
    exhausted = true
  }

  /** 429 THROTTLED. [millis] 동안 부르지 않는다. */
  @Synchronized
  fun pause(millis: Long) {
    pausedUntil = maxOf(pausedUntil, clock() + millis)
  }

  /** 오늘 부른 횟수. */
  val usedToday: Int
    @Synchronized get() = if (day == kstDay(clock())) used else 0

  private fun rollOver(now: Long) {
    val d = kstDay(now)
    if (d != day) {
      day = d
      used = 0
      exhausted = false
    }
  }

  companion object {
    private const val KST_OFFSET_MILLIS = 9 * 3_600_000L
    const val DAY_MILLIS = 86_400_000L

    /** 한국 날짜 번호. 자정(KST)에 바뀐다. */
    fun kstDay(millis: Long): Long = Math.floorDiv(millis + KST_OFFSET_MILLIS, DAY_MILLIS)
  }
}

/**
 * 기기 한 대의 하루 몫. 무료(Free) 요금제는 하루 경로안내 1,000건, POI 검색 20,000건, 지오코딩 20,000건을 키 하나로 나눠 쓴다.
 * 경로는 자동차와 보행자가 같은 통을 쓴다.
 */
data class TmapLimits(
  val routesPerDay: Int = 300,
  val routeBurst: Int = 30,
  val poisPerDay: Int = 2_000,
  val poiBurst: Int = 100,
  val addressesPerDay: Int = 2_000,
  val addressBurst: Int = 100,
)
