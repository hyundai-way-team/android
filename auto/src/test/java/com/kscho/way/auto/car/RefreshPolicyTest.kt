package com.kscho.way.auto.car

import com.kscho.way.domain.pickup.PickupPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RefreshPolicyTest {
  private val policy = RefreshPolicy()
  private val driving = PickupCard(PickupPhase.DRIVING, "서연 님 픽업", listOf(PickupCard.Line("픽업 위치로 가는 중", "약 10분 · 09:10 도착 예정")), listOf(PickupAction.ARRIVED), PickupAction.CANCEL)

  @Test
  fun firstCard_isShownAtOnce() {
    assertEquals(0L, policy.waitMillis(null, driving, shownAtMillis = 0, nowMillis = 5))
  }

  @Test
  fun phaseChange_isShownAtOnce_evenRightAfterTheLastRedraw() {
    val waiting = driving.copy(phase = PickupPhase.WAITING)

    assertEquals(0L, policy.waitMillis(driving, waiting, shownAtMillis = 1_000, nowMillis = 1_001))
  }

  @Test
  fun sameCard_isNotRedrawn() {
    assertNull(policy.waitMillis(driving, driving.copy(), shownAtMillis = 0, nowMillis = 60_000))
  }

  @Test
  fun otherChanges_waitUntilTenSecondsAfterTheLastRedraw() {
    val later = driving.copy(lines = listOf(PickupCard.Line("픽업 위치로 가는 중", "약 9분 · 09:09 도착 예정")))

    assertEquals(7_000L, policy.waitMillis(driving, later, shownAtMillis = 1_000, nowMillis = 4_000))
    assertEquals(0L, policy.waitMillis(driving, later, shownAtMillis = 1_000, nowMillis = 12_000))
  }
}
