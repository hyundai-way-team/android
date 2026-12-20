package com.kscho.way.domain.usecase.vehicle

import com.kscho.way.domain.gateway.Navigator
import com.kscho.way.domain.model.geo.LatLng
import javax.inject.Inject
import kotlinx.coroutines.delay

class GetCarLocationUseCase @Inject constructor(
  private val navigator: Navigator,
) {
  suspend operator fun invoke(): LatLng? = navigator.currentLocation()

  /**
   * 차 위치를 알 때까지 [retryMillis] 마다 다시 묻고, 알면 돌려준다. 내비 연결이 첫 물음보다 늦게 끝나거나 디버그 시연 주행을
   * 나중에 걸어도 위치가 오는 대로 지도를 그리게 한다. 한 번만 묻고 말면 그 화면의 지도 자리는 끝까지 빈 배경이다.
   */
  suspend fun await(retryMillis: Long = RETRY_MILLIS): LatLng {
    while (true) {
      runCatching { navigator.currentLocation() }.getOrNull()?.let { return it }
      delay(retryMillis)
    }
  }

  companion object {
    const val RETRY_MILLIS = 3_000L
  }
}
