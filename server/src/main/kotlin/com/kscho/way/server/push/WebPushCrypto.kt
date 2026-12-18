package com.kscho.way.server.push

import java.math.BigInteger
import java.nio.ByteBuffer
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECFieldFp
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPrivateKeySpec
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 웹 푸시 본문 암호화(RFC 8291, Content-Encoding: aes128gcm). JDK 만 쓴다(BouncyCastle 없음).
 * 보낼 때마다 새 P-256 키 쌍과 salt 를 만든다. 시험은 RFC 8291 부록 A 값을 넣어 같은 바이트가 나오는지 본다.
 */
object WebPushCrypto {
  /** 레코드 크기. 본문 하나를 레코드 하나에 담는다. */
  const val RECORD_SIZE = 4096
  /** 푸시 서비스가 꼭 받아야 하는 본문 4096 바이트에서 머리글(86)과 태그(16)·구분자(1)를 뺀 만큼. */
  const val MAX_PLAINTEXT = 4096 - 86 - 17

  private val random = SecureRandom()
  private val curve: ECParameterSpec by lazy {
    AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }.getParameterSpec(ECParameterSpec::class.java)
  }

  fun encrypt(
    plaintext: ByteArray,
    uaPublic: ByteArray,
    authSecret: ByteArray,
    salt: ByteArray = ByteArray(16).also(random::nextBytes),
    asKeyPair: KeyPair = newKeyPair(),
  ): ByteArray {
    require(plaintext.size <= MAX_PLAINTEXT) { "푸시 본문이 너무 커요(${plaintext.size} 바이트)" }
    require(salt.size == 16) { "salt 는 16 바이트예요" }
    val asPublic = rawPublic(asKeyPair.public as ECPublicKey)
    val ecdh =
      KeyAgreement.getInstance("ECDH").run {
        init(asKeyPair.private)
        doPhase(publicKey(uaPublic), true)
        generateSecret()
      }
    val ikm = hkdf(authSecret, ecdh, concat(ascii("WebPush: info\u0000"), uaPublic, asPublic), 32)
    val cek = hkdf(salt, ikm, ascii("Content-Encoding: aes128gcm\u0000"), 16)
    val nonce = hkdf(salt, ikm, ascii("Content-Encoding: nonce\u0000"), 12)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(cek, "AES"), GCMParameterSpec(128, nonce))
    // 마지막이자 하나뿐인 레코드라 구분자 0x02 를 붙인다
    val ciphertext = cipher.doFinal(concat(plaintext, byteArrayOf(2)))
    val header = concat(salt, ByteBuffer.allocate(4).putInt(RECORD_SIZE).array(), byteArrayOf(asPublic.size.toByte()), asPublic)
    return concat(header, ciphertext)
  }

  fun newKeyPair(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), random) }.generateKeyPair()

  /** 압축하지 않은 점(0x04 || X || Y, 65 바이트). 곡선 위의 점이 아니면 받지 않는다. */
  fun publicKey(raw: ByteArray): ECPublicKey {
    require(isPublicKey(raw)) { "P-256 공개 키가 아니에요" }
    val point = ECPoint(BigInteger(1, raw.copyOfRange(1, 33)), BigInteger(1, raw.copyOfRange(33, 65)))
    return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(point, curve)) as ECPublicKey
  }

  fun privateKey(d: ByteArray): ECPrivateKey {
    require(d.size == 32) { "P-256 개인 키는 32 바이트예요" }
    val s = BigInteger(1, d)
    require(s.signum() > 0 && s < curve.order) { "P-256 개인 키 범위를 벗어났어요" }
    return KeyFactory.getInstance("EC").generatePrivate(ECPrivateKeySpec(s, curve)) as ECPrivateKey
  }

  /** 브라우저가 준 p256dh 를 미리 거른다. 곡선 밖의 점은 보낼 때 ECDH 에서야 실패하므로 여기서 y² = x³ + ax + b 를 본다. */
  fun isPublicKey(raw: ByteArray): Boolean {
    if (raw.size != 65 || raw[0] != 4.toByte()) return false
    val p = (curve.curve.field as ECFieldFp).p
    val x = BigInteger(1, raw.copyOfRange(1, 33))
    val y = BigInteger(1, raw.copyOfRange(33, 65))
    if (x >= p || y >= p) return false
    val right = x.pow(3).add(curve.curve.a.multiply(x)).add(curve.curve.b).mod(p)
    return y.pow(2).mod(p) == right
  }

  fun rawPublic(key: ECPublicKey): ByteArray = concat(byteArrayOf(4), fixed32(key.w.affineX), fixed32(key.w.affineY))

  fun rawPrivate(key: ECPrivateKey): ByteArray = fixed32(key.s)

  internal fun hkdf(salt: ByteArray, ikm: ByteArray, info: ByteArray, length: Int): ByteArray {
    val prk = hmac(salt, ikm)
    return hmac(prk, info, byteArrayOf(1)).copyOf(length)
  }

  private fun hmac(key: ByteArray, vararg parts: ByteArray): ByteArray {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(key, "HmacSHA256"))
    parts.forEach(mac::update)
    return mac.doFinal()
  }

  private fun fixed32(n: BigInteger): ByteArray {
    val bytes = n.toByteArray()
    return when {
      bytes.size == 32 -> bytes
      bytes.size > 32 -> bytes.copyOfRange(bytes.size - 32, bytes.size)
      else -> ByteArray(32 - bytes.size) + bytes
    }
  }

  private fun ascii(text: String) = text.toByteArray(Charsets.US_ASCII)

  internal fun concat(vararg parts: ByteArray): ByteArray {
    val out = ByteBuffer.allocate(parts.sumOf { it.size })
    parts.forEach { out.put(it) }
    return out.array()
  }
}

/** base64url(패딩 없음). 웹 푸시 키·JWT 가 모두 이 모양이다. */
object Base64Url {
  fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

  /** 끝의 = 는 있어도 없어도 받는다. 못 읽으면 null. */
  fun decode(text: String): ByteArray? = runCatching { Base64.getUrlDecoder().decode(text.trim().trimEnd('=')) }.getOrNull()
}
