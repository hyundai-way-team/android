package com.kscho.way.presentation.map

import com.kscho.way.presentation.map.MapEngineHealth.FailReason
import com.kscho.way.presentation.map.MapEngineHealth.State
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapEngineHealthTest {
  private val health = MapEngineHealth()

  @Test
  fun authFailure_switchesToTheAppMapForTheRestOfTheProcess() {
    val attempt = started()
    assertTrue(attempt.authFailed("ApiKey 인증에 실패 했습니다."))

    assertEquals(State.Failed(FailReason.AUTH_FAILED, "ApiKey 인증에 실패 했습니다."), health.state.value)
    assertTrue(health.failed)
    assertNull("실패한 뒤의 화면은 지도 뷰를 다시 만들지 않음", health.begin())
  }

  @Test
  fun notReadyInTime_fails() {
    val attempt = started()
    assertTrue(attempt.timedOut())

    assertEquals(State.Failed(FailReason.TIMED_OUT), health.state.value)
    assertNull(health.begin())
  }

  @Test
  fun sdkErrorWhileCreatingTheView_fails() {
    started().error("UnsatisfiedLinkError")

    assertEquals(State.Failed(FailReason.ERROR, "UnsatisfiedLinkError"), health.state.value)
  }

  @Test
  fun ready_keepsTheEngine_andTheTimerFiringLateDoesNotUndoIt() {
    val attempt = started()
    assertTrue(attempt.ready())
    assertFalse("준비된 뒤에 끝난 시간 재기는 버림", attempt.timedOut())
    assertFalse(attempt.authFailed("늦게 온 실패"))

    assertEquals(State.Ready, health.state.value)
    assertNotNull("다음 화면도 TMAP 지도를 만듦", health.begin())
  }

  @Test
  fun onlyTheFirstResultOfAViewCounts() {
    val attempt = started()
    attempt.timedOut()
    assertFalse(attempt.authFailed("시간이 지난 뒤 온 인증 실패"))

    assertEquals(State.Failed(FailReason.TIMED_OUT), health.state.value)
  }

  @Test
  fun leavingTheScreenBeforeAResult_isNotAFailure() {
    val attempt = started()
    attempt.cancel()
    assertTrue(attempt.settled)
    assertFalse(attempt.timedOut())
    assertFalse(attempt.authFailed("떠난 뒤 온 실패"))

    assertEquals(State.Unknown, health.state.value)
    assertNotNull(health.begin())
  }

  @Test
  fun aLaterViewFailing_afterAnEarlierOneWasReady_stillFails() {
    started().ready()
    val second = started()
    assertTrue(second.authFailed(null))

    assertEquals(State.Failed(FailReason.AUTH_FAILED, null), health.state.value)
    assertNull(health.begin())
  }

  @Test
  fun aViewReadyAfterAnotherFailed_doesNotBringTheEngineBack() {
    val first = started()
    val second = started()
    first.timedOut()
    assertFalse(second.ready())

    assertTrue(health.failed)
  }

  @Test
  fun callbacksFromManyThreads_settleOnce() {
    val pool = Executors.newFixedThreadPool(8)
    val attempt = started()
    val start = CountDownLatch(1)
    val changed = AtomicInteger()
    repeat(32) { i ->
      pool.execute {
        start.await()
        val did = if (i % 2 == 0) attempt.ready() else attempt.authFailed("실패 $i")
        if (did) changed.incrementAndGet()
      }
    }
    start.countDown()
    pool.shutdown()
    assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS))

    assertEquals(1, changed.get())
    assertTrue(health.state.value == State.Ready || health.state.value is State.Failed)
  }

  @Test
  fun defaultTimeout_isAFewSeconds() {
    assertEquals(8_000L, MapEngineHealth().readyTimeoutMillis)
  }

  private fun started(): MapEngineHealth.Attempt = checkNotNull(health.begin())
}
