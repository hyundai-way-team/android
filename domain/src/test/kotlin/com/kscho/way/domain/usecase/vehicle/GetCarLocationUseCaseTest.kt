package com.kscho.way.domain.usecase.vehicle

import com.kscho.way.domain.gateway.Navigator
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.pickup.FakeNavigator
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GetCarLocationUseCaseTest {
  private val sinchon = LatLng(37.5552, 126.9368)

  /** 차 위치를 [answers] 차례로 준다. 다 쓰면 마지막 것을 계속 준다. null 은 모름, 예외는 내비 오류다 */
  private class ScriptedNavigator(private val answers: List<Any?>) : Navigator by FakeNavigator() {
    var asked = 0

    override suspend fun currentLocation(): LatLng? {
      val answer = answers[minOf(asked++, answers.lastIndex)]
      if (answer is Exception) throw answer
      return answer as LatLng?
    }
  }

  @Test
  fun `위치를 알면 바로 돌려준다`() = runTest {
    val navigator = ScriptedNavigator(listOf(sinchon))

    assertEquals(sinchon, GetCarLocationUseCase(navigator).await())
    assertEquals(1, navigator.asked)
    assertEquals(0L, currentTime)
  }

  @Test
  fun `내비가 늦게 붙으면 위치가 올 때까지 다시 묻는다`() = runTest {
    val navigator = ScriptedNavigator(listOf(null, IllegalStateException("service has not started yet"), sinchon))

    val here = GetCarLocationUseCase(navigator).await(retryMillis = 1_000)

    assertEquals(sinchon, here)
    assertEquals(3, navigator.asked)
    assertEquals(2_000L, currentTime)
  }

  @Test
  fun `위치를 모르는 동안은 끝나지 않고 기다린다`() = runTest {
    val navigator = ScriptedNavigator(listOf(null))

    val waiting = async { GetCarLocationUseCase(navigator).await(retryMillis = 1_000) }
    advanceTimeBy(10_500)
    runCurrent()

    assertFalse(waiting.isCompleted)
    assertEquals(11, navigator.asked)
    waiting.cancel()
    assertTrue(waiting.isCancelled)
  }
}
