package com.kscho.way.server.push

import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 웹 푸시 서버 키(VAPID, RFC 8292). 환경 변수 셋이 다 있어야 푸시를 켠다.
 * - WAY_VAPID_PUBLIC_KEY  base64url, 압축하지 않은 P-256 점 65 바이트(브라우저 applicationServerKey 와 같은 값)
 * - WAY_VAPID_PRIVATE_KEY base64url, 32 바이트 d
 * - WAY_VAPID_SUBJECT     푸시 서비스가 연락할 곳. mailto: 나 https: 주소
 * 키 쌍은 `server vapid-keys` 로 만든다([generate]). 개인 키는 서버 env_file(push.env)에만 둔다.
 */
class VapidConfig private constructor(val publicKey: ByteArray, private val privateKey: ECPrivateKey, val subject: String) {
  val publicKeyText: String = Base64Url.encode(publicKey)

  /** 푸시 서비스 주소의 origin(aud) 에 쓰는 JWT. [expiresAtSeconds] 는 지금부터 24시간 안이어야 한다. */
  fun token(audience: String, expiresAtSeconds: Long): String {
    val claims = buildJsonObject {
      put("aud", audience)
      put("exp", expiresAtSeconds)
      put("sub", subject)
    }
    return Es256Jwt.sign(HEADER, claims.toString(), privateKey)
  }

  /** `Authorization: vapid t=…, k=…` */
  fun authorization(audience: String, expiresAtSeconds: Long): String = "vapid t=${token(audience, expiresAtSeconds)}, k=$publicKeyText"

  companion object {
    const val HEADER = """{"typ":"JWT","alg":"ES256"}"""

    /**
     * 셋 다 비었으면 null(푸시 끔). 하나라도 있는데 모자라거나 틀리면 IllegalArgumentException — 서버는 끈 채로 뜨고 이유를 적는다.
     * 개인 키로 서명한 것을 공개 키로 풀어 보아 두 키가 한 쌍인지도 본다.
     */
    fun from(publicKey: String?, privateKey: String?, subject: String?): VapidConfig? {
      val pub = publicKey?.trim().orEmpty()
      val priv = privateKey?.trim().orEmpty()
      val sub = subject?.trim().orEmpty()
      if (pub.isEmpty() && priv.isEmpty() && sub.isEmpty()) return null
      require(pub.isNotEmpty() && priv.isNotEmpty() && sub.isNotEmpty()) { "WAY_VAPID_PUBLIC_KEY·WAY_VAPID_PRIVATE_KEY·WAY_VAPID_SUBJECT 가 다 있어야 해요" }
      require(sub.startsWith("mailto:") || sub.startsWith("https://")) { "WAY_VAPID_SUBJECT 는 mailto: 나 https: 주소여야 해요" }
      val pubBytes = Base64Url.decode(pub)
      require(pubBytes != null && WebPushCrypto.isPublicKey(pubBytes)) { "WAY_VAPID_PUBLIC_KEY 가 P-256 공개 키(65 바이트)가 아니에요" }
      val privBytes = Base64Url.decode(priv)
      require(privBytes != null && privBytes.size == 32) { "WAY_VAPID_PRIVATE_KEY 가 32 바이트가 아니에요" }
      val key = WebPushCrypto.privateKey(privBytes)
      val probe = Es256Jwt.sign(HEADER, "{}", key)
      require(Es256Jwt.verify(probe, WebPushCrypto.publicKey(pubBytes))) { "WAY_VAPID_PUBLIC_KEY 와 WAY_VAPID_PRIVATE_KEY 가 한 쌍이 아니에요" }
      return VapidConfig(pubBytes, key, sub)
    }

    /** 새 키 쌍(base64url 공개 키, base64url 개인 키). */
    fun generate(): Pair<String, String> {
      val pair = WebPushCrypto.newKeyPair()
      return Base64Url.encode(WebPushCrypto.rawPublic(pair.public as ECPublicKey)) to Base64Url.encode(WebPushCrypto.rawPrivate(pair.private as ECPrivateKey))
    }
  }
}
