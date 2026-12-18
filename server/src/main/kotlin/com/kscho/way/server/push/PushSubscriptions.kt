package com.kscho.way.server.push

import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.Serializable

/** 브라우저 `PushSubscription.toJSON()` 모양({endpoint, expirationTime, keys{p256dh, auth}}). 모르는 칸은 버린다. */
@Serializable data class PushSubscribeRequest(val endpoint: String, val keys: PushKeys)

@Serializable data class PushKeys(val p256dh: String, val auth: String)

/** 브라우저 하나의 푸시 구독. 같은 endpoint 면 같은 구독이다. */
class PushSubscription(val endpoint: String, val p256dh: ByteArray, val auth: ByteArray) {
  override fun equals(other: Any?) = other is PushSubscription && other.endpoint == endpoint

  override fun hashCode() = endpoint.hashCode()

  companion object {
    /** 틀린 구독은 IllegalArgumentException(→ 400). endpoint 는 [endpoints] 허용 목록에 있어야 한다. */
    fun of(request: PushSubscribeRequest, endpoints: PushEndpoints): PushSubscription {
      require(endpoints.allows(request.endpoint)) { "받지 않는 푸시 서비스 주소예요" }
      val p256dh = Base64Url.decode(request.keys.p256dh)
      require(p256dh != null && WebPushCrypto.isPublicKey(p256dh)) { "p256dh 가 P-256 공개 키가 아니에요" }
      val auth = Base64Url.decode(request.keys.auth)
      require(auth != null && auth.size == 16) { "auth 가 16 바이트가 아니에요" }
      return PushSubscription(request.endpoint, p256dh, auth)
    }
  }
}

/**
 * 서버가 POST 할 푸시 서비스 주소 허용 목록. endpoint 는 로그인 없는 동승자 웹이 보내므로, 아무 주소나 받으면
 * 서버가 내부망이나 남의 서버에 요청을 보내게 된다(SSRF). 큰 브라우저의 푸시 서비스만, https 기본 포트로만 받는다.
 * 브라우저가 주는 모양(소문자 호스트, 포트 없음)만 받는다. 대문자나 `:443` 이 붙으면 VAPID `aud`(WebPushSender.origin)가
 * 푸시 서비스의 출처와 달라져 거절당한다.
 * [allowLoopback] 은 시험에서 이 컴퓨터 안의 가짜 푸시 서비스를 쓰려고 둔다.
 */
class PushEndpoints(private val allowLoopback: Boolean = false) {
  fun allows(endpoint: String): Boolean {
    if (endpoint.length > MAX_LENGTH) return false
    val uri = runCatching { URI(endpoint) }.getOrNull() ?: return false
    val host = uri.host ?: return false
    if (uri.rawUserInfo != null || uri.rawPath.isNullOrEmpty()) return false
    if (allowLoopback && (host == "127.0.0.1" || host == "localhost") && uri.scheme in setOf("http", "https")) return true
    if (uri.scheme != "https" || uri.port != -1 || host != host.lowercase()) return false
    return host in HOSTS || SUFFIXES.any { host.endsWith(it) && host.length > it.length }
  }

  companion object {
    const val MAX_LENGTH = 1_024
    /** Chrome·삼성 인터넷·Opera(FCM) */
    val HOSTS = setOf("fcm.googleapis.com")
    /** Firefox(updates.push.services.mozilla.com) · Edge(wns2-*.notify.windows.com) · Safari(web.push.apple.com) */
    val SUFFIXES = listOf(".push.services.mozilla.com", ".notify.windows.com", ".push.apple.com")
  }
}

/** 링크 토큰마다 구독 몇 개(휴대폰·태블릿·PC). 메모리에만 둔다 — 서버를 다시 켜면 웹이 다시 보낸다. */
class PushSubscriptions(private val maxPerToken: Int = MAX_PER_TOKEN) {
  private val byToken = ConcurrentHashMap<String, List<PushSubscription>>()

  /** 같은 endpoint 는 새 키로 바꾸고, 넘치면 오래된 것부터 뺀다. */
  fun add(token: String, subscription: PushSubscription) {
    byToken.compute(token) { _, list -> (list.orEmpty().filter { it != subscription } + subscription).takeLast(maxPerToken) }
  }

  fun of(token: String): List<PushSubscription> = byToken[token].orEmpty()

  fun remove(token: String, endpoint: String) {
    byToken.computeIfPresent(token) { _, list -> list.filter { it.endpoint != endpoint }.ifEmpty { null } }
  }

  fun forget(token: String) {
    byToken.remove(token)
  }

  /** 구독이 있는 링크 수(확인용). */
  val tokens: Int
    get() = byToken.size

  companion object {
    const val MAX_PER_TOKEN = 3
  }
}
