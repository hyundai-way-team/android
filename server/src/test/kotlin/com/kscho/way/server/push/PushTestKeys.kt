package com.kscho.way.server.push

import java.nio.ByteBuffer
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** 시험에서 브라우저(받는 쪽) 노릇: 구독 키를 만들고, 받은 aes128gcm 본문을 푼다. */
class FakeBrowser {
  private val pair = WebPushCrypto.newKeyPair()
  val publicKey: ByteArray = WebPushCrypto.rawPublic(pair.public as ECPublicKey)
  val privateKey: ByteArray = WebPushCrypto.rawPrivate(pair.private as ECPrivateKey)
  val auth: ByteArray = ByteArray(16) { (it * 7 + 3).toByte() }

  fun subscription(endpoint: String) = PushSubscription(endpoint, publicKey, auth)

  fun subscribeJson(endpoint: String) =
    """{"endpoint":"$endpoint","expirationTime":null,"keys":{"p256dh":"${Base64Url.encode(publicKey)}","auth":"${Base64Url.encode(auth)}"}}"""

  fun decrypt(body: ByteArray): String = String(decrypt(body, privateKey, publicKey, auth), Charsets.UTF_8)

  companion object {
    /** RFC 8291 의 받는 쪽 풀기. 머리글에서 salt·보낸 쪽 공개 키를 읽고 같은 값을 다시 만든다. */
    fun decrypt(body: ByteArray, uaPrivate: ByteArray, uaPublic: ByteArray, auth: ByteArray): ByteArray {
      val salt = body.copyOfRange(0, 16)
      val recordSize = ByteBuffer.wrap(body, 16, 4).int
      check(recordSize == WebPushCrypto.RECORD_SIZE)
      val idLength = body[20].toInt()
      val asPublic = body.copyOfRange(21, 21 + idLength)
      val ecdh =
        KeyAgreement.getInstance("ECDH").run {
          init(WebPushCrypto.privateKey(uaPrivate))
          doPhase(WebPushCrypto.publicKey(asPublic), true)
          generateSecret()
        }
      val ikm = WebPushCrypto.hkdf(auth, ecdh, WebPushCrypto.concat("WebPush: info\u0000".toByteArray(), uaPublic, asPublic), 32)
      val cek = WebPushCrypto.hkdf(salt, ikm, "Content-Encoding: aes128gcm\u0000".toByteArray(), 16)
      val nonce = WebPushCrypto.hkdf(salt, ikm, "Content-Encoding: nonce\u0000".toByteArray(), 12)
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(cek, "AES"), GCMParameterSpec(128, nonce))
      val padded = cipher.doFinal(body, 21 + idLength, body.size - 21 - idLength)
      val end = padded.indexOfLast { it != 0.toByte() }
      check(padded[end] == 2.toByte()) { "마지막 레코드 구분자(0x02)가 없어요" }
      return padded.copyOf(end)
    }
  }
}
