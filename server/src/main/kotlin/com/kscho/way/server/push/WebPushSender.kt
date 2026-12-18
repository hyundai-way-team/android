package com.kscho.way.server.push

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.future.await
import kotlinx.coroutines.launch

/**
 * 구독 하나에 웹 푸시 하나를 보낸다(RFC 8030 + 8291 aes128gcm + 8292 VAPID). 리다이렉트는 따라가지 않는다.
 * 같은 알림 종류는 Topic 하나("status")로 묶어 아직 받지 못한 앞 알림을 바꿔 쓴다. Topic 은 푸시 서비스가 읽을 수 있어
 * 링크 토큰이 아닌 고정 값을 쓴다.
 */
class WebPushSender(
  private val vapid: VapidConfig,
  private val endpoints: PushEndpoints,
  private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build(),
  private val timeout: Duration = Duration.ofSeconds(5),
  private val clock: () -> Long = System::currentTimeMillis,
  private val log: (String) -> Unit = {},
) {
  enum class Outcome {
    DELIVERED,
    /** 404·410: 구독이 없어졌다. 지운다 */
    GONE,
    /** 그 밖의 실패. 이 알림은 버린다(다음 상태 알림이 곧 온다) */
    FAILED,
  }

  private class Jwt(val header: String, val expiresAtSeconds: Long)

  private val jwts = ConcurrentHashMap<String, Jwt>()
  private val lastLogged = AtomicLong(Long.MIN_VALUE)

  suspend fun send(subscription: PushSubscription, payload: ByteArray, ttlSeconds: Int, urgency: Urgency): Outcome {
    if (!endpoints.allows(subscription.endpoint)) return Outcome.GONE
    val body = WebPushCrypto.encrypt(payload, subscription.p256dh, subscription.auth)
    val request =
      HttpRequest.newBuilder(URI.create(subscription.endpoint))
        .timeout(timeout)
        .header("TTL", ttlSeconds.toString())
        .header("Urgency", urgency.header)
        .header("Topic", TOPIC)
        .header("Content-Encoding", "aes128gcm")
        .header("Content-Type", "application/octet-stream")
        .header("Authorization", authorization(subscription.endpoint))
        .POST(HttpRequest.BodyPublishers.ofByteArray(body))
        .build()
    val status =
      try {
        http.sendAsync(request, HttpResponse.BodyHandlers.discarding()).await().statusCode()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        warn("웹 푸시 연결 실패: ${e.javaClass.simpleName}")
        return Outcome.FAILED
      }
    return when (status) {
      in 200..299 -> Outcome.DELIVERED
      404,
      410 -> Outcome.GONE
      else -> {
        // 413 본문 큼, 429 너무 잦음(Retry-After), 400 VAPID·머리글 문제, 403 키 불일치. 주소는 적지 않는다(구독마다 비밀 경로)
        warn("웹 푸시 $status")
        Outcome.FAILED
      }
    }
  }

  /** 푸시 서비스(origin)마다 JWT 를 12시간짜리로 만들어 11시간 넘게 다시 쓴다(Safari 는 한 시간보다 자주 바꾸지 말라고 한다). */
  private fun authorization(endpoint: String): String {
    val audience = origin(endpoint)
    val now = clock() / 1000
    val cached = jwts[audience]
    if (cached != null && cached.expiresAtSeconds - now > REUSE_MARGIN_SECONDS) return cached.header
    val expires = now + JWT_LIFETIME_SECONDS
    return Jwt(vapid.authorization(audience, expires), expires).also { jwts[audience] = it }.header
  }

  private fun warn(message: String) {
    val now = clock()
    val last = lastLogged.get()
    if (last != Long.MIN_VALUE && now - last < 60_000) return
    if (lastLogged.compareAndSet(last, now)) log(message)
  }

  companion object {
    const val TOPIC = "status"
    const val JWT_LIFETIME_SECONDS = 12 * 60 * 60L
    const val REUSE_MARGIN_SECONDS = 60 * 60L

    fun origin(endpoint: String): String {
      val uri = URI(endpoint)
      val port = if (uri.port == -1) "" else ":${uri.port}"
      return "${uri.scheme}://${uri.host}$port"
    }
  }
}

/** 웹 푸시로 동승자에게 알린다. 구독은 메모리에, 보내기는 [scope] 에서(PickupHub 요청을 붙잡지 않게). */
class WebPushService(
  val vapid: VapidConfig,
  val endpoints: PushEndpoints,
  private val sender: WebPushSender,
  private val scope: CoroutineScope,
  val subscriptions: PushSubscriptions = PushSubscriptions(),
) : PassengerPush {
  fun subscribe(token: String, subscription: PushSubscription) = subscriptions.add(token, subscription)

  override fun send(token: String, note: PassengerNote) {
    val targets = subscriptions.of(token)
    if (targets.isEmpty()) return
    val payload = note.json().toByteArray(Charsets.UTF_8)
    for (target in targets) {
      scope.launch {
        if (sender.send(target, payload, note.kind.ttlSeconds, note.kind.urgency) == WebPushSender.Outcome.GONE) {
          subscriptions.remove(token, target.endpoint)
        }
      }
    }
  }

  override fun forget(token: String) = subscriptions.forget(token)
}
