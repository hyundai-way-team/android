package com.kscho.way.server.push

import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature

/**
 * ES256 JWT(JWS). 서명은 JWS 가 바라는 R||S 64 바이트라 JDK 의 P1363 형식 서명을 그대로 쓴다.
 * 지금은 웹 푸시 VAPID 에, 나중엔 APNs 토큰에도 쓴다.
 */
object Es256Jwt {
  private const val ALGORITHM = "SHA256withECDSAinP1363Format"

  fun sign(headerJson: String, claimsJson: String, privateKey: PrivateKey): String {
    val input = Base64Url.encode(headerJson.toByteArray(Charsets.UTF_8)) + "." + Base64Url.encode(claimsJson.toByteArray(Charsets.UTF_8))
    val signature = Signature.getInstance(ALGORITHM).run {
      initSign(privateKey)
      update(input.toByteArray(Charsets.US_ASCII))
      sign()
    }
    return input + "." + Base64Url.encode(signature)
  }

  fun verify(token: String, publicKey: PublicKey): Boolean {
    val parts = token.split('.')
    if (parts.size != 3) return false
    val signature = Base64Url.decode(parts[2]) ?: return false
    if (signature.size != 64) return false
    return runCatching {
        Signature.getInstance(ALGORITHM).run {
          initVerify(publicKey)
          update("${parts[0]}.${parts[1]}".toByteArray(Charsets.US_ASCII))
          verify(signature)
        }
      }
      .getOrDefault(false)
  }
}
