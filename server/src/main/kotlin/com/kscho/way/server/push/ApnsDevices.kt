package com.kscho.way.server.push

import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.Serializable

/** App Clip 이 보내는 기기 토큰. environment 는 그 빌드의 aps-environment(development·production). */
@Serializable data class ApnsRegisterRequest(val deviceToken: String, val environment: String)

/** 개발 빌드(Xcode)의 토큰은 sandbox 로만, TestFlight·App Store 빌드의 토큰은 운영 APNs 로만 간다. */
enum class ApnsEnvironment(val wire: String, val origin: String) {
  DEVELOPMENT("development", "https://api.sandbox.push.apple.com"),
  PRODUCTION("production", "https://api.push.apple.com");

  companion object {
    fun of(wire: String): ApnsEnvironment? = entries.firstOrNull { it.wire == wire }
  }
}

/** 기기 하나. 같은 토큰이면 같은 기기다. 토큰은 16진수만 받아 요청 경로(/3/device/<토큰>)에 그대로 넣는다. */
data class ApnsDevice(val token: String, val environment: ApnsEnvironment) {
  companion object {
    /** Apple 은 토큰 길이를 정해 두지 않는다(지금 기기 32 바이트, 시뮬레이터는 더 길다). */
    const val MIN_HEX = 32
    const val MAX_HEX = 512
    private val HEX = Regex("^[0-9a-f]+$")

    /** 틀린 토큰·환경은 IllegalArgumentException(→ 400). */
    fun of(request: ApnsRegisterRequest): ApnsDevice {
      val token = request.deviceToken.trim().lowercase()
      require(token.length in MIN_HEX..MAX_HEX && token.length % 2 == 0 && HEX.matches(token)) { "deviceToken 이 APNs 기기 토큰(16진수)이 아니에요" }
      val environment = requireNotNull(ApnsEnvironment.of(request.environment.trim())) { "environment 는 development 나 production 이에요" }
      return ApnsDevice(token, environment)
    }
  }
}

/** 링크 토큰마다 기기 몇 대. 메모리에만 둔다 — 서버를 다시 켜면 App Clip 이 다음에 열릴 때 다시 보낸다. */
class ApnsDevices(private val maxPerToken: Int = MAX_PER_TOKEN) {
  private val byToken = ConcurrentHashMap<String, List<ApnsDevice>>()

  /** 같은 기기 토큰은 새 환경으로 바꾸고, 넘치면 오래된 것부터 뺀다. */
  fun add(token: String, device: ApnsDevice) {
    byToken.compute(token) { _, list -> (list.orEmpty().filter { it.token != device.token } + device).takeLast(maxPerToken) }
  }

  fun of(token: String): List<ApnsDevice> = byToken[token].orEmpty()

  fun remove(token: String, deviceToken: String) {
    byToken.computeIfPresent(token) { _, list -> list.filter { it.token != deviceToken }.ifEmpty { null } }
  }

  fun forget(token: String) {
    byToken.remove(token)
  }

  companion object {
    const val MAX_PER_TOKEN = 3
  }
}
