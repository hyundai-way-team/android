package com.kscho.way.server.push

import java.security.interfaces.ECPublicKey
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VapidConfigTest {
  private val keys = VapidConfig.generate()

  private fun parts(token: String) = token.split('.').map { String(Base64Url.decode(it)!!) }

  @Test
  fun es256_signatureIsRawRS_andVerifies() {
    val pair = WebPushCrypto.newKeyPair()
    val token = Es256Jwt.sign(VapidConfig.HEADER, """{"aud":"https://fcm.googleapis.com"}""", pair.private)
    assertEquals(64, Base64Url.decode(token.split('.')[2])!!.size)
    assertTrue(Es256Jwt.verify(token, pair.public))
    assertFalse(Es256Jwt.verify(token, WebPushCrypto.newKeyPair().public))
    assertFalse(Es256Jwt.verify(token.replaceAfterLast('.', "AAAA"), pair.public))
  }

  @Test
  fun vapidToken_hasAudienceExpiryAndSubject() {
    val vapid = VapidConfig.from(keys.first, keys.second, "mailto:way@example.com")!!
    val now = 1_800_000_000L
    val auth = vapid.authorization("https://fcm.googleapis.com", now + 12 * 3600)
    val token = auth.removePrefix("vapid t=").substringBefore(", k=")
    assertEquals("vapid t=$token, k=${keys.first}", auth)
    val (header, claims) = parts(token)
    assertEquals("""{"typ":"JWT","alg":"ES256"}""", header)
    val json = Json.parseToJsonElement(claims).jsonObject
    assertEquals("https://fcm.googleapis.com", json["aud"]!!.jsonPrimitive.content)
    assertEquals("mailto:way@example.com", json["sub"]!!.jsonPrimitive.content)
    assertTrue(json["exp"]!!.jsonPrimitive.long <= now + 24 * 3600)
    assertTrue(Es256Jwt.verify(token, WebPushCrypto.publicKey(Base64Url.decode(keys.first)!!) as ECPublicKey))
  }

  @Test
  fun missingKeys_turnPushOff_butHalfSetIsAnError() {
    assertNull(VapidConfig.from(null, null, null))
    assertNull(VapidConfig.from(" ", "", null))
    assertThrows(IllegalArgumentException::class.java) { VapidConfig.from(keys.first, null, "mailto:a@b.c") }
    assertThrows(IllegalArgumentException::class.java) { VapidConfig.from(keys.first, keys.second, "way@example.com") }
    assertThrows(IllegalArgumentException::class.java) { VapidConfig.from("abc", keys.second, "mailto:a@b.c") }
    // 다른 키 쌍의 개인 키
    assertThrows(IllegalArgumentException::class.java) { VapidConfig.from(keys.first, VapidConfig.generate().second, "https://way.example") }
  }
}
