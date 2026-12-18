package com.kscho.way.server

import com.kscho.way.data.dto.LatLngDto
import com.kscho.way.data.request.CreatePickupRequest
import com.kscho.way.data.response.CreatePickupResponse
import com.kscho.way.server.apple.AppleAppSite
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** iPhone 동승자 App Clip·앱 연결 파일(AASA)과 동승자 페이지 Smart App Banner. */
class AppleAppSiteTest {
  private val request =
    CreatePickupRequest(
      passengerName = "이서연",
      passengerCallName = "서연",
      pickupPoint = LatLngDto(37.5567, 126.942),
      pickupTitle = "신촌 XX 빌라 골목 입구 앞",
      pickupDetail = "신촌로",
      arrivalAtEpochMillis = 1_800_000_000_000,
      vehicleDescription = "흰색 아반떼",
      plateNumber = "12가 3456",
      driverName = "김도윤",
      driverCallName = "도윤",
    )

  private fun pageOf(apple: AppleAppSite, check: suspend (aasa: io.ktor.client.statement.HttpResponse, page: String) -> Unit) = testApplication {
    val deps = createDeps("https://way.example", mapDir = null, apple = apple)
    application { wayModule(deps) }
    val created: CreatePickupResponse =
      WayJson.decodeFromString(
        client
          .post("/api/pickups") {
            contentType(ContentType.Application.Json)
            setBody(WayJson.encodeToString(request))
          }
          .bodyAsText()
      )
    check(client.get("/.well-known/apple-app-site-association"), client.get("/p/${created.shareUrl.substringAfterLast("/p/")}").bodyAsText())
  }

  @Test
  fun unset_noAssociationFile_andNoBanner() = pageOf(AppleAppSite()) { aasa, page ->
    assertEquals(HttpStatusCode.NotFound, aasa.status)
    assertFalse(page.contains("apple-itunes-app"))
    assertFalse(page.contains("og:image"))
  }

  @Test
  fun set_servesAppClipsAndPassengerLinks_asJsonWithoutRedirect() =
    pageOf(AppleAppSite.from("ABCDE12345.com.kscho.way.ios.Clip", "ABCDE12345.com.kscho.way.ios", "6740000000", "com.kscho.way.ios.Clip", publicUrl = "https://way.example/")) { aasa, page ->
      assertEquals(HttpStatusCode.OK, aasa.status)
      assertEquals("application/json", aasa.headers[HttpHeaders.ContentType]?.substringBefore(';'))
      val json = Json.parseToJsonElement(aasa.bodyAsText()).jsonObject
      assertEquals(listOf("ABCDE12345.com.kscho.way.ios.Clip"), json["appclips"]!!.jsonObject["apps"]!!.jsonArray.map { it.jsonPrimitive.content })
      val detail = json["applinks"]!!.jsonObject["details"]!!.jsonArray.single().jsonObject
      assertEquals(listOf("ABCDE12345.com.kscho.way.ios"), detail["appIDs"]!!.jsonArray.map { it.jsonPrimitive.content })
      assertEquals("/p/*", detail["components"]!!.jsonArray.single().jsonObject["/"]!!.jsonPrimitive.content)

      assertTrue(page.contains("""<meta name="apple-itunes-app" content="app-id=6740000000, app-clip-bundle-id=com.kscho.way.ios.Clip, app-clip-display=card" />"""))
      assertTrue(page.indexOf("apple-itunes-app") < page.indexOf("</head>"))
      // 메시지 앱 미리보기 그림은 배너와 함께, 서버 주소 기준 절대 주소로
      assertTrue(page.contains("""<meta property="og:image" content="https://way.example/web/icons/og-way.png" />"""))
      assertTrue(page.indexOf("og:image") < page.indexOf("</head>"))
    }

  @Test
  fun previewImage_isServedAsPng() = testApplication {
    application { wayModule(createDeps("https://way.example", mapDir = null)) }
    val res = client.get(AppleAppSite.PREVIEW_IMAGE_PATH)
    assertEquals(HttpStatusCode.OK, res.status)
    assertEquals(ContentType.Image.PNG, res.contentType()?.withoutParameters())
  }

  @Test
  fun onlyTheAppClip_noApplinks_andBannerWithoutStoreId() = pageOf(AppleAppSite.from("ABCDE12345.com.kscho.way.ios.Clip", null, null, "com.kscho.way.ios.Clip")) { aasa, page ->
    val json = Json.parseToJsonElement(aasa.bodyAsText()).jsonObject
    assertEquals(setOf("appclips"), json.keys)
    assertTrue(page.contains("""content="app-clip-bundle-id=com.kscho.way.ios.Clip, app-clip-display=card""""))
    assertFalse(page.contains("og:image"))
  }

  @Test
  fun malformedValues_areDroppedAndLogged() {
    val logs = mutableListOf<String>()
    val site = AppleAppSite.from("com.kscho.way.ios.Clip, ABCDE12345.com.kscho.way.ios.Clip", " ", "id123", "<script>", publicUrl = "https://way.example/\"><script>", log = { logs += it })
    assertEquals(listOf("ABCDE12345.com.kscho.way.ios.Clip"), site.appClipIds)
    assertEquals(emptyList<String>(), site.appIds)
    assertEquals(null, site.appStoreId)
    assertEquals(null, site.bannerMeta())
    assertEquals(null, site.previewImageUrl)
    assertEquals(4, logs.size)
  }
}
