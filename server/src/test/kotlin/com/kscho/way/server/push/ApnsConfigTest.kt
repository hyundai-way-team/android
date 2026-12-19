package com.kscho.way.server.push

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Apple 이 주는 .p8 과 같은 모양(PKCS#8 P-256)의 키를 시험 안에서 만든다. */
object ApnsTestKeys {
  fun pair(curve: String = "secp256r1"): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec(curve)) }.generateKeyPair()

  fun p8(pair: KeyPair): String {
    val lines = Base64.getEncoder().encodeToString(pair.private.encoded).chunked(64)
    return (listOf("-----BEGIN PRIVATE KEY-----") + lines + "-----END PRIVATE KEY-----").joinToString("\n")
  }

  fun config(pair: KeyPair = pair(), topic: String? = null): ApnsConfig = ApnsConfig.from("ABCDE12345", "KEY1234567", p8(pair), topic)!!
}

class ApnsConfigTest {
  private val pair = ApnsTestKeys.pair()
  private val pem = ApnsTestKeys.p8(pair)

  @Test
  fun nothingSet_isOff() {
    assertNull(ApnsConfig.from(null, null, null))
    assertNull(ApnsConfig.from(" ", "", null, "com.kscho.way.ios.Clip"))
  }

  @Test
  fun missingOrBadValues_areRefusedWithAReason() {
    assertThrows(IllegalArgumentException::class.java) { ApnsConfig.from("ABCDE12345", null, pem) }
    assertThrows(IllegalArgumentException::class.java) { ApnsConfig.from("abcde12345", "KEY1234567", pem) }
    assertThrows(IllegalArgumentException::class.java) { ApnsConfig.from("ABCDE12345", "KEY123", pem) }
    assertThrows(IllegalArgumentException::class.java) { ApnsConfig.from("ABCDE12345", "KEY1234567", "not a key") }
    assertThrows(IllegalArgumentException::class.java) { ApnsConfig.from("ABCDE12345", "KEY1234567", pem, "com.kscho/../x") }
    val p384 = ApnsTestKeys.p8(ApnsTestKeys.pair("secp384r1"))
    assertThrows(IllegalArgumentException::class.java) { ApnsConfig.from("ABCDE12345", "KEY1234567", p384) }
  }

  @Test
  fun keyIsRead_asPem_oneLineBase64_orEnvFileEscapedNewlines() {
    val oneLine = pem.lines().filterNot { it.startsWith("-----") }.joinToString("")
    val escaped = pem.replace("\n", "\\n")
    for (text in listOf(pem, oneLine, escaped, "  $pem\n")) {
      val config = ApnsConfig.from("ABCDE12345", "KEY1234567", text)!!
      assertTrue(Es256Jwt.verify(config.providerToken(1_800_000_000), pair.public))
    }
  }

  @Test
  fun topic_defaultsToTheAppClip() {
    assertEquals("com.kscho.way.ios.Clip", ApnsTestKeys.config(pair).topic)
    assertEquals("com.kscho.way.ios", ApnsTestKeys.config(pair, topic = "com.kscho.way.ios").topic)
  }

  @Test
  fun providerToken_carriesKeyIdTeamIdAndIssuedAt() {
    val token = ApnsTestKeys.config(pair).providerToken(1_800_000_000)
    val (header, claims) = token.split('.').take(2).map { Json.parseToJsonElement(String(Base64Url.decode(it)!!)).jsonObject }
    assertEquals("ES256", header["alg"]!!.jsonPrimitive.content)
    assertEquals("KEY1234567", header["kid"]!!.jsonPrimitive.content)
    assertEquals("ABCDE12345", claims["iss"]!!.jsonPrimitive.content)
    assertEquals(1_800_000_000L, claims["iat"]!!.jsonPrimitive.long)
    assertTrue(Es256Jwt.verify(token, pair.public))
  }
}
