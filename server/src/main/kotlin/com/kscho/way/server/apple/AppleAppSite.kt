package com.kscho.way.server.apple

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * iPhone 동승자용 App Clip·앱과 이 서버 도메인을 잇는 설정. 값이 없으면 모두 끈다(지금 기본).
 * - WAY_APPLE_APPCLIP_IDS       `<팀 ID>.<App Clip 번들 ID>` 쉼표로 여럿 → AASA `appclips.apps`
 * - WAY_APPLE_APP_IDS           `<팀 ID>.<앱 번들 ID>` → AASA `applinks`(동승자 링크 /p/… 를 앱이 연다. App Clip 을 쓰는 앱은 같은 링크를 받아야 한다)
 * - WAY_APPLE_APP_STORE_ID      App Store 앱 번호(숫자) → Smart App Banner `app-id`
 * - WAY_APPLE_APPCLIP_BUNDLE_ID App Clip 번들 ID → Smart App Banner `app-clip-bundle-id`
 * 배너를 넣을 때는 미리보기 그림(`og:image`, [PREVIEW_IMAGE_PATH])도 함께 넣는다. 메시지 앱은 두 태그를 보고 링크를 App Clip 카드로 띄운다.
 * https://developer.apple.com/documentation/appclip/associating-your-app-clip-with-your-website
 * https://developer.apple.com/documentation/appclip/supporting-invocations-from-your-website-and-the-messages-app
 */
class AppleAppSite(
  val appClipIds: List<String> = emptyList(),
  val appIds: List<String> = emptyList(),
  val appStoreId: String? = null,
  val appClipBundleId: String? = null,
  /** 절대 주소. 배너가 있을 때만 쓴다 */
  val previewImageUrl: String? = null,
) {
  val hasAssociation: Boolean
    get() = appClipIds.isNotEmpty() || appIds.isNotEmpty()

  /** `/.well-known/apple-app-site-association` 본문. 있는 것만 넣는다. */
  fun association(): JsonObject = buildJsonObject {
    if (appClipIds.isNotEmpty()) putJsonObject("appclips") { putJsonArray("apps") { appClipIds.forEach { add(it) } } }
    if (appIds.isNotEmpty()) {
      putJsonObject("applinks") {
        putJsonArray("details") {
          addJsonObject {
            putJsonArray("appIDs") { appIds.forEach { add(it) } }
            putJsonArray("components") {
              addJsonObject {
                put("/", PASSENGER_PATH)
                put("comment", "동승자 링크")
              }
            }
          }
        }
      }
    }
  }

  /** 동승자 페이지 `<head>` 에 넣을 Smart App Banner. 둘 다 없으면 null. */
  fun bannerMeta(): String? {
    val parts = buildList {
      appStoreId?.let { add("app-id=$it") }
      appClipBundleId?.let {
        add("app-clip-bundle-id=$it")
        add("app-clip-display=card")
      }
    }
    if (parts.isEmpty()) return null
    return """<meta name="apple-itunes-app" content="${parts.joinToString(", ")}" />"""
  }

  /** 배너가 있으면 미리보기 그림과 함께 `</head>` 바로 앞에 끼운다. */
  fun withBanner(html: String): String {
    val meta = bannerMeta() ?: return html
    val tags = listOfNotNull(meta, previewImageUrl?.let { """<meta property="og:image" content="$it" />""" })
    val at = html.indexOf("</head>")
    return if (at < 0) html else html.substring(0, at) + "  " + tags.joinToString("\n    ") + "\n  " + html.substring(at)
  }

  companion object {
    const val PASSENGER_PATH = "/p/*"
    /** 링크 미리보기 그림(1200x800). App Clip 카드 그림을 정하면 같은 그림으로 바꾼다 */
    const val PREVIEW_IMAGE_PATH = "/web/icons/og-way.png"
    private val APP_ID = Regex("^[A-Z0-9]{10}\\.[A-Za-z0-9][A-Za-z0-9.-]*$")
    private val BUNDLE_ID = Regex("^[A-Za-z0-9][A-Za-z0-9.-]*$")
    private val STORE_ID = Regex("^[0-9]{1,15}$")
    private val PUBLIC_URL = Regex("^https?://[^\\s\"'<>&]+$")

    /** 형식이 틀린 값은 빼고 [log] 에 적는다(값은 공개 정보라 적어도 된다). [publicUrl] 은 미리보기 그림 주소를 만든다. */
    fun from(
      appClipIds: String?,
      appIds: String?,
      appStoreId: String?,
      appClipBundleId: String?,
      publicUrl: String? = null,
      log: (String) -> Unit = {},
    ): AppleAppSite {
      fun ids(text: String?, name: String) =
        text.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.filter { id ->
          APP_ID.matches(id).also { if (!it) log("$name 의 '$id' 는 <팀 ID 10자>.<번들 ID> 모양이 아니라 뺐어요") }
        }
      fun single(text: String?, pattern: Regex, name: String) =
        text?.trim()?.takeIf { it.isNotEmpty() }?.let { value -> value.takeIf { pattern.matches(it) }.also { if (it == null) log("$name '$value' 모양이 틀려 뺐어요") } }
      return AppleAppSite(
        appClipIds = ids(appClipIds, "WAY_APPLE_APPCLIP_IDS"),
        appIds = ids(appIds, "WAY_APPLE_APP_IDS"),
        appStoreId = single(appStoreId, STORE_ID, "WAY_APPLE_APP_STORE_ID"),
        appClipBundleId = single(appClipBundleId, BUNDLE_ID, "WAY_APPLE_APPCLIP_BUNDLE_ID"),
        previewImageUrl = single(publicUrl, PUBLIC_URL, "WAY_PUBLIC_URL")?.trimEnd('/')?.plus(PREVIEW_IMAGE_PATH),
      )
    }
  }
}
