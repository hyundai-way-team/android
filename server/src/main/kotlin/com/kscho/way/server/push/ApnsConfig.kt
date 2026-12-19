package com.kscho.way.server.push

import java.security.KeyFactory
import java.security.interfaces.ECPrivateKey
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * iPhone App Clip 알림(APNs) 서버 키. 앞의 환경 변수 셋이 다 있어야 켠다.
 * - WAY_APNS_TEAM_ID     유료 Apple Developer Program 팀 ID(대문자·숫자 10자리)
 * - WAY_APNS_KEY_ID      Certificates, Identifiers & Profiles > Keys 에서 만든 APNs 키의 ID(10자리)
 * - WAY_APNS_PRIVATE_KEY 그 키 파일(AuthKey_<키 ID>.p8) 내용. PEM 그대로든, 가운데 base64 를 한 줄로 이은 것이든 받는다
 * - WAY_APNS_TOPIC       알림을 받을 앱의 번들 ID. 없으면 App Clip([DEFAULT_TOPIC])
 * 키는 서버 env_file(apns.env)에만 둔다. 한 키로 개발(sandbox)·운영 APNs 둘 다 쓴다.
 */
class ApnsConfig private constructor(val teamId: String, val keyId: String, private val privateKey: ECPrivateKey, val topic: String) {
  /** 제공자 토큰(JWT). APNs 는 iat 가 한 시간 안인 것만 받는다. */
  fun providerToken(issuedAtSeconds: Long): String {
    val header = buildJsonObject {
      put("alg", "ES256")
      put("kid", keyId)
    }
    val claims = buildJsonObject {
      put("iss", teamId)
      put("iat", issuedAtSeconds)
    }
    return Es256Jwt.sign(header.toString(), claims.toString(), privateKey)
  }

  companion object {
    const val DEFAULT_TOPIC = "com.kscho.way.ios.Clip"
    private val ID = Regex("^[A-Z0-9]{10}$")
    private val BUNDLE_ID = Regex("^[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$")
    private val PEM_ARMOR = Regex("-----(BEGIN|END) [A-Z ]+-----")

    /** 셋 다 비었으면 null(APNs 끔). 하나라도 있는데 모자라거나 틀리면 IllegalArgumentException — 서버는 끈 채로 뜨고 이유를 적는다. */
    fun from(teamId: String?, keyId: String?, privateKey: String?, topic: String? = null): ApnsConfig? {
      val team = teamId?.trim().orEmpty()
      val kid = keyId?.trim().orEmpty()
      val key = privateKey?.trim().orEmpty()
      if (team.isEmpty() && kid.isEmpty() && key.isEmpty()) return null
      require(team.isNotEmpty() && kid.isNotEmpty() && key.isNotEmpty()) { "WAY_APNS_TEAM_ID·WAY_APNS_KEY_ID·WAY_APNS_PRIVATE_KEY 가 다 있어야 해요" }
      require(ID.matches(team)) { "WAY_APNS_TEAM_ID 는 대문자·숫자 10자리예요" }
      require(ID.matches(kid)) { "WAY_APNS_KEY_ID 는 대문자·숫자 10자리예요" }
      val bundle = topic?.trim().orEmpty().ifEmpty { DEFAULT_TOPIC }
      require(BUNDLE_ID.matches(bundle)) { "WAY_APNS_TOPIC 이 번들 ID 모양이 아니에요" }
      return ApnsConfig(team, kid, parseKey(key), bundle)
    }

    /** .p8 은 PKCS#8 로 싼 P-256 개인 키다. PEM 머리·꼬리, 줄바꿈, env 파일에 글자 그대로 들어간 '\n' 은 떼고 읽는다. */
    internal fun parseKey(text: String): ECPrivateKey {
      val body = text.replace("\\n", "\n").replace(PEM_ARMOR, "").filterNot(Char::isWhitespace)
      val der = runCatching { Base64.getDecoder().decode(body) }.getOrNull()
      require(der != null && der.isNotEmpty()) { "WAY_APNS_PRIVATE_KEY 가 base64 가 아니에요" }
      val key = runCatching { KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(der)) }.getOrNull()
      require(key is ECPrivateKey && key.params.curve.field.fieldSize == 256) { "WAY_APNS_PRIVATE_KEY 가 P-256 개인 키(.p8)가 아니에요" }
      return key
    }
  }
}
