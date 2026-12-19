package com.kscho.way.data.tmap

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TmapQuotaTest {
  private var now = Instant.parse("2027-01-01T03:00:00Z").toEpochMilli()

  @Test
  fun dailyLimit_refusesUntilTheNextKoreanDay() {
    val quota = TmapQuota(daily = 2, burst = 10, clock = { now })
    assertNull(quota.take())
    assertNull(quota.take())
    assertEquals(TmapQuota.Refusal.DAY, quota.take())
    assertEquals(2, quota.usedToday)

    now += TmapQuota.DAY_MILLIS
    assertNull(quota.take())
    assertEquals(1, quota.usedToday)
  }

  @Test
  fun reserve_leavesThatManyTokensInTheBucket_forOtherCallers() {
    val quota = TmapQuota(daily = 300, burst = 4, clock = { now })
    assertNull(quota.take(reserve = 2))
    assertNull(quota.take(reserve = 2))
    assertEquals(TmapQuota.Refusal.BURST, quota.take(reserve = 2))
    assertNull(quota.take())
    assertNull(quota.take())
    assertEquals(TmapQuota.Refusal.BURST, quota.take())
    assertEquals(4, quota.usedToday)
  }

  @Test
  fun theDay_turnsAtKoreanMidnight_notAtUtcMidnight() {
    // 2027-01-01 14:59:59Z 는 한국 시각 1월 1일 23:59:59 다
    now = Instant.parse("2027-01-01T14:59:59Z").toEpochMilli()
    val quota = TmapQuota(daily = 1, burst = 10, clock = { now })
    assertNull(quota.take())
    assertEquals(TmapQuota.Refusal.DAY, quota.take())

    now += 1_000
    assertNull(quota.take())

    // UTC 자정(한국 시각 오전 9시)은 날짜를 넘기지 않는다
    now = Instant.parse("2027-01-02T23:59:59Z").toEpochMilli()
    val other = TmapQuota(daily = 1, burst = 10, clock = { now })
    assertNull(other.take())
    now = Instant.parse("2027-01-03T00:00:01Z").toEpochMilli()
    assertEquals(TmapQuota.Refusal.DAY, other.take())
  }

  @Test
  fun burst_refillsEvenlyOverTheDay() {
    // 하루 864 번이면 100초에 하나씩 찬다
    val quota = TmapQuota(daily = 864, burst = 2, clock = { now })
    assertNull(quota.take())
    assertNull(quota.take())
    assertEquals(TmapQuota.Refusal.BURST, quota.take())

    now += 50_000
    assertEquals(TmapQuota.Refusal.BURST, quota.take())
    now += 50_000
    assertNull(quota.take())
    assertEquals(TmapQuota.Refusal.BURST, quota.take())

    // 오래 쉬어도 통 크기까지만 찬다
    now += 3_600_000
    assertNull(quota.take())
    assertNull(quota.take())
    assertEquals(TmapQuota.Refusal.BURST, quota.take())
    assertEquals(5, quota.usedToday)
  }

  @Test
  fun exhaust_holdsUntilKoreanMidnight() {
    now = Instant.parse("2027-01-01T10:00:00Z").toEpochMilli() // 한국 시각 19시
    val quota = TmapQuota(daily = 100, burst = 10, clock = { now })
    quota.exhaust()
    assertEquals(TmapQuota.Refusal.DAY, quota.take())
    now = Instant.parse("2027-01-01T14:59:00Z").toEpochMilli()
    assertEquals(TmapQuota.Refusal.DAY, quota.take())
    now = Instant.parse("2027-01-01T15:00:00Z").toEpochMilli()
    assertNull(quota.take())
  }

  @Test
  fun pause_refusesForAWhile() {
    val quota = TmapQuota(daily = 100, burst = 10, clock = { now })
    quota.pause(2_000)
    assertEquals(TmapQuota.Refusal.BURST, quota.take())
    now += 1_999
    assertEquals(TmapQuota.Refusal.BURST, quota.take())
    now += 1
    assertNull(quota.take())
    assertEquals(1, quota.usedToday)
  }
}
