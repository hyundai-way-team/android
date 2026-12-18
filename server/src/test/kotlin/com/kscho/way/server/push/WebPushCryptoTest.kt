package com.kscho.way.server.push

import java.security.KeyPair
import javax.crypto.KeyAgreement
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** RFC 8291 부록 A(https://www.rfc-editor.org/rfc/rfc8291#appendix-A)의 값으로 본다. */
class WebPushCryptoTest {
  private fun b(text: String) = Base64Url.decode(text)!!

  private val plaintext = b("V2hlbiBJIGdyb3cgdXAsIEkgd2FudCB0byBiZSBhIHdhdGVybWVsb24")
  private val asPublic = b("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8")
  private val asPrivate = b("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw")
  private val uaPublic = b("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4")
  private val uaPrivate = b("q1dXpw3UpT5VOmu_cf_v6ih07Aems3njxI-JWgLcM94")
  private val salt = b("DGv6ra1nlYgDCS1FRnbzlw")
  private val auth = b("BTBZMqHH6r4Tts7J_aSIgg")
  private val asKeyPair = KeyPair(WebPushCrypto.publicKey(asPublic), WebPushCrypto.privateKey(asPrivate))

  @Test
  fun rfc8291_bodyMatchesByteForByte() {
    val body = WebPushCrypto.encrypt(plaintext, uaPublic, auth, salt = salt, asKeyPair = asKeyPair)
    assertEquals(
      "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN",
      Base64Url.encode(body),
    )
  }

  @Test
  fun rfc8291_intermediateValues() {
    val ecdh =
      KeyAgreement.getInstance("ECDH").run {
        init(asKeyPair.private)
        doPhase(WebPushCrypto.publicKey(uaPublic), true)
        generateSecret()
      }
    assertEquals("kyrL1jIIOHEzg3sM2ZWRHDRB62YACZhhSlknJ672kSs", Base64Url.encode(ecdh))
    val ikm = WebPushCrypto.hkdf(auth, ecdh, WebPushCrypto.concat("WebPush: info\u0000".toByteArray(), uaPublic, asPublic), 32)
    assertEquals("oIhVW04MRdy2XN9CiKLxTg", Base64Url.encode(WebPushCrypto.hkdf(salt, ikm, "Content-Encoding: aes128gcm\u0000".toByteArray(), 16)))
    assertEquals("4h_95klXJ5E_qnoN", Base64Url.encode(WebPushCrypto.hkdf(salt, ikm, "Content-Encoding: nonce\u0000".toByteArray(), 12)))
    // 키를 다시 꺼내도 같은 바이트
    assertArrayEquals(asPublic, WebPushCrypto.rawPublic(asKeyPair.public as java.security.interfaces.ECPublicKey))
    assertArrayEquals(asPrivate, WebPushCrypto.rawPrivate(asKeyPair.private as java.security.interfaces.ECPrivateKey))
  }

  @Test
  fun rfc8291_receiverDecryptsWithItsPrivateKey() {
    val body = WebPushCrypto.encrypt(plaintext, uaPublic, auth, salt = salt, asKeyPair = asKeyPair)
    assertEquals("When I grow up, I want to be a watermelon", String(FakeBrowser.decrypt(body, uaPrivate, uaPublic, auth)))
  }

  @Test
  fun freshKeysAndSalt_eachTime_andStillDecrypts() {
    val browser = FakeBrowser()
    val message = """{"title":"곧 도착해요"}""".toByteArray()
    val first = WebPushCrypto.encrypt(message, browser.publicKey, browser.auth)
    val second = WebPushCrypto.encrypt(message, browser.publicKey, browser.auth)
    assertNotEquals(Base64Url.encode(first), Base64Url.encode(second))
    // 머리글 86 + 본문 + 구분자 1 + 태그 16
    assertEquals(86 + message.size + 17, first.size)
    assertEquals("""{"title":"곧 도착해요"}""", browser.decrypt(first))
    assertEquals("""{"title":"곧 도착해요"}""", browser.decrypt(second))
  }

  @Test
  fun rejectsKeysOffTheCurve_andTooLargeBodies() {
    assertTrue(WebPushCrypto.isPublicKey(uaPublic))
    val moved = uaPublic.copyOf().also { it[64] = (it[64] + 1).toByte() }
    assertFalse(WebPushCrypto.isPublicKey(moved))
    assertFalse(WebPushCrypto.isPublicKey(uaPublic.copyOf(64)))
    assertFalse(WebPushCrypto.isPublicKey(ByteArray(65)))
    assertThrows(IllegalArgumentException::class.java) { WebPushCrypto.encrypt(plaintext, moved, auth) }
    assertThrows(IllegalArgumentException::class.java) { WebPushCrypto.encrypt(ByteArray(WebPushCrypto.MAX_PLAINTEXT + 1), uaPublic, auth) }
    // 가장 큰 본문도 푸시 서비스가 꼭 받아야 하는 4096 바이트 안
    assertEquals(4096, WebPushCrypto.encrypt(ByteArray(WebPushCrypto.MAX_PLAINTEXT), uaPublic, auth).size)
  }
}
