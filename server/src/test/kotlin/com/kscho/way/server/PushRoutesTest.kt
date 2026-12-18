package com.kscho.way.server

import com.kscho.way.data.dto.LatLngDto
import com.kscho.way.data.request.CompletePickupRequest
import com.kscho.way.data.request.CreatePickupRequest
import com.kscho.way.data.request.NotificationRequest
import com.kscho.way.data.request.NotificationType
import com.kscho.way.data.response.CreatePickupResponse
import com.kscho.way.server.push.FakeBrowser
import com.kscho.way.server.push.PushEndpoints
import com.kscho.way.server.push.VapidConfig
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 동승자 '도착 알림 받기'(웹 푸시) 경로. 푸시 서비스는 이 컴퓨터 안의 작은 HTTP 서버가 대신한다. */
class PushRoutesTest {
  private val keys = VapidConfig.generate()
  private val vapid = VapidConfig.from(keys.first, keys.second, "mailto:way@example.com")!!
  private val browser = FakeBrowser()

  private val pushed = CopyOnWriteArrayList<ByteArray>()
  private val pushService =
    HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
      createContext("/") { ex ->
        pushed += ex.requestBody.use { it.readBytes() }
        ex.sendResponseHeaders(201, -1)
        ex.close()
      }
      start()
    }
  private val endpoint = "http://127.0.0.1:${pushService.address.port}/push/1"

  @After
  fun stop() = pushService.stop(0)

  private val request =
    CreatePickupRequest(
      passengerName = "이서연",
      passengerCallName = "서연",
      placeName = "신촌 XX 빌라",
      pickupPoint = LatLngDto(37.5567, 126.942),
      pickupTitle = "신촌 XX 빌라 골목 입구 앞",
      pickupDetail = "신촌로 · 도로 북쪽(빌라 쪽) 인도",
      arrivalAtEpochMillis = 1_800_000_000_000,
      vehicleDescription = "흰색 아반떼",
      plateNumber = "12가 3456",
      driverName = "김도윤",
      driverCallName = "도윤",
    )

  private fun server(pushOn: Boolean = true, block: suspend ApplicationTestBuilder.(ServerDeps) -> Unit) = testApplication {
    val deps = createDeps("https://way.example", mapDir = null, vapid = if (pushOn) vapid else null, pushEndpoints = PushEndpoints(allowLoopback = true))
    application { wayModule(deps) }
    block(deps)
  }

  private suspend fun HttpClient.postJson(path: String, body: String) =
    post(path) {
      contentType(ContentType.Application.Json)
      setBody(body)
    }

  private suspend fun HttpClient.createPickup(): CreatePickupResponse =
    WayJson.decodeFromString(postJson("/api/pickups", WayJson.encodeToString(request)).bodyAsText())

  private fun CreatePickupResponse.token() = shareUrl.substringAfterLast("/p/")

  @Test
  fun pushOff_hidesKey_andRefusesSubscriptions() = server(pushOn = false) { _ ->
    val created = client.createPickup()
    assertEquals(HttpStatusCode.NotFound, client.get("/api/push/key").status)
    assertEquals(HttpStatusCode.NotFound, client.postJson("/api/p/${created.token()}/push", browser.subscribeJson(endpoint)).status)
  }

  @Test
  fun key_isTheVapidPublicKey() = server { _ ->
    val res = client.get("/api/push/key")
    assertEquals(HttpStatusCode.OK, res.status)
    assertEquals("""{"publicKey":"${keys.first}"}""", res.bodyAsText())
  }

  @Test
  fun subscribe_unknownLink404_badEndpoint400_endedLink410() = server { deps ->
    assertEquals(HttpStatusCode.NotFound, client.postJson("/api/p/nope/push", browser.subscribeJson(endpoint)).status)

    val created = client.createPickup()
    val token = created.token()
    assertEquals(HttpStatusCode.BadRequest, client.postJson("/api/p/$token/push", browser.subscribeJson("http://10.0.0.1/admin")).status)
    assertEquals(HttpStatusCode.BadRequest, client.postJson("/api/p/$token/push", browser.subscribeJson(endpoint).replace(Regex("\"p256dh\":\"[^\"]+\""), "\"p256dh\":\"AAAA\"")).status)
    val subscriptions = deps.push!!.subscriptions
    assertEquals(0, subscriptions.of(token).size)

    assertEquals(HttpStatusCode.NoContent, client.postJson("/api/p/$token/push", browser.subscribeJson(endpoint)).status)
    assertEquals(1, subscriptions.of(token).size)

    client.postJson("/api/pickups/${created.pickupId}/complete", WayJson.encodeToString(CompletePickupRequest(boarded = true, pickupLocationChanges = 0)))
    assertEquals(0, subscriptions.of(token).size)
    assertEquals(HttpStatusCode.Gone, client.postJson("/api/p/$token/push", browser.subscribeJson(endpoint)).status)
  }

  @Test
  fun arrivingSoon_reachesTheSubscribedBrowser_once() = server { _ ->
    val created = client.createPickup()
    client.postJson("/api/p/${created.token()}/push", browser.subscribeJson(endpoint))
    val soon = WayJson.encodeToString(NotificationRequest(NotificationType.ARRIVING_SOON, 1_800_000_000_000))
    client.postJson("/api/pickups/${created.pickupId}/notifications", soon)
    client.postJson("/api/pickups/${created.pickupId}/notifications", soon)

    val deadline = System.currentTimeMillis() + 5_000
    while (pushed.isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(20)
    Thread.sleep(200) // 두 번째가 나가지 않는지 잠깐 더 본다
    assertEquals(1, pushed.size)
    val note = browser.decrypt(pushed.single())
    assertTrue(note.contains("\"title\":\"곧 도착해요\""))
    assertTrue(note.contains("\"url\":\"${created.shareUrl}\""))
  }

  @Test
  fun serviceWorker_isServedFromTheRoot_asJavaScript() = server { _ ->
    val res = client.get("/sw.js")
    assertEquals(HttpStatusCode.OK, res.status)
    assertEquals("text/javascript", res.headers[HttpHeaders.ContentType]?.substringBefore(';'))
    assertEquals("no-cache", res.headers[HttpHeaders.CacheControl])
    assertTrue(res.bodyAsText().contains("addEventListener(\"push\""))
    assertEquals(HttpStatusCode.OK, client.get("/web/push.js").status)
  }
}
