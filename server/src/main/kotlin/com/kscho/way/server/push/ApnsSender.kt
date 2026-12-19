package com.kscho.way.server.push

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.future.await
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * App Clip 기기 하나에 APNs 알림 하나를 보낸다(HTTP/2, 토큰 인증). 리다이렉트는 따라가지 않는다.
 * 본문은 Apple 이 읽을 수 있어 링크 토큰·주소는 넣지 않는다(App Clip 이 마지막 링크를 기억한다, PassengerNote.apnsJson).
 * apns-collapse-id 를 하나(way-pickup)로 둬 새 알림이 앞 알림을 바꿔 쓴다.
 */
class ApnsSender(
  private val config: ApnsConfig,
  private val http: HttpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_2).connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build(),
  /** 시험만 이 컴퓨터 안의 가짜 APNs 로 바꾼다 */
  private val origin: (ApnsEnvironment) -> String = ApnsEnvironment::origin,
  private val timeout: Duration = Duration.ofSeconds(5),
  private val clock: () -> Long = System::currentTimeMillis,
  private val log: (String) -> Unit = {},
) {
  enum class Outcome {
    DELIVERED,
    /** 410, 400 BadDeviceToken·DeviceTokenNotForTopic: 이 기기로는 다시 못 보낸다. 지운다 */
    GONE,
    /** 그 밖의 실패. 이 알림은 버린다(다음 상태 알림이 곧 온다) */
    FAILED,
  }

  private class Jwt(val value: String, val issuedAtSeconds: Long)

  @Volatile private var jwt: Jwt? = null
  private val lastLogged = AtomicLong(Long.MIN_VALUE)

  suspend fun send(device: ApnsDevice, note: PassengerNote): Outcome {
    val token = providerToken()
    val nowSeconds = clock() / 1000
    val request =
      HttpRequest.newBuilder(URI.create("${origin(device.environment)}/3/device/${device.token}"))
        .timeout(timeout)
        .header("authorization", "bearer ${token.value}")
        .header("apns-push-type", "alert")
        .header("apns-topic", config.topic)
        .header("apns-priority", if (note.kind.urgency == Urgency.HIGH) "10" else "5")
        .header("apns-expiration", (nowSeconds + note.kind.ttlSeconds).toString())
        .header("apns-collapse-id", PassengerNote.TAG)
        .header("content-type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(note.apnsJson()))
        .build()
    val response =
      try {
        http.sendAsync(request, HttpResponse.BodyHandlers.ofString()).await()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        warn("APNs 연결 실패: ${e.javaClass.simpleName}")
        return Outcome.FAILED
      }
    val status = response.statusCode()
    val reason = reasonOf(response.body())
    return when {
      status == 200 -> Outcome.DELIVERED
      status == 410 -> Outcome.GONE
      status == 400 && reason in GONE_REASONS -> {
        // 기기가 없어졌을 수도 있지만 WAY_APNS_TOPIC 이나 앱이 알린 환경이 틀려도 이렇게 답한다. 기기 토큰은 적지 않는다
        warn("APNs $status $reason")
        Outcome.GONE
      }
      else -> {
        // 403 키·팀 ID 문제, 400 BadTopic·TopicDisallowed 설정 문제, 429 너무 잦음. 기기 토큰은 적지 않는다
        if (status == 403 && reason == "ExpiredProviderToken") expire(token)
        warn("APNs $status ${reason.orEmpty()}".trimEnd())
        Outcome.FAILED
      }
    }
  }

  /**
   * 토큰은 20분보다 자주 바꾸지 말고 60분 안에는 바꾸라고 한다. 50분 쓰고 새로 만든다.
   * 시계는 잠근 안에서 읽어 동시에 보내는 알림들이 토큰을 둘 만들지 않게 하고, 시계가 조금 뒤로 가도 그대로 쓴다.
   */
  @Synchronized
  private fun providerToken(): Jwt {
    val nowSeconds = clock() / 1000
    val cached = jwt
    if (cached != null && nowSeconds - cached.issuedAtSeconds in -CLOCK_SLACK_SECONDS until REUSE_SECONDS) return cached
    return Jwt(config.providerToken(nowSeconds), nowSeconds).also { jwt = it }
  }

  /** APNs 가 오래됐다고 하면 다음에 새로 만든다. 20분이 안 됐으면 시계 문제라 그대로 둔다(자주 바꾸면 429). */
  @Synchronized
  private fun expire(used: Jwt) {
    if (jwt === used && clock() / 1000 - used.issuedAtSeconds >= MIN_REFRESH_SECONDS) jwt = null
  }

  private fun warn(message: String) {
    val now = clock()
    val last = lastLogged.get()
    if (last != Long.MIN_VALUE && now - last < 60_000) return
    if (lastLogged.compareAndSet(last, now)) log(message)
  }

  companion object {
    const val REUSE_SECONDS = 50 * 60L
    const val MIN_REFRESH_SECONDS = 20 * 60L
    const val CLOCK_SLACK_SECONDS = 60L
    val GONE_REASONS = setOf("BadDeviceToken", "DeviceTokenNotForTopic")

    /** 실패하면 본문이 {"reason":"…"}. */
    fun reasonOf(body: String?): String? =
      body?.takeIf { it.isNotBlank() }?.let { runCatching { Json.parseToJsonElement(it).jsonObject["reason"]?.jsonPrimitive?.content }.getOrNull() }
  }
}

/** APNs 로 App Clip 에 알린다. 기기 토큰은 메모리에, 보내기는 [scope] 에서(PickupHub 요청을 붙잡지 않게). */
class ApnsService(val config: ApnsConfig, private val sender: ApnsSender, private val scope: CoroutineScope, val devices: ApnsDevices = ApnsDevices()) : PassengerPush {
  fun register(token: String, device: ApnsDevice) = devices.add(token, device)

  override fun send(token: String, note: PassengerNote) {
    for (device in devices.of(token)) {
      scope.launch {
        if (sender.send(device, note) == ApnsSender.Outcome.GONE) devices.remove(token, device.token)
      }
    }
  }

  override fun forget(token: String) = devices.forget(token)
}
