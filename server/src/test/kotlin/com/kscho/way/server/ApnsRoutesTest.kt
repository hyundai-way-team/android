package com.kscho.way.server

import com.kscho.way.data.dto.LatLngDto
import com.kscho.way.data.request.ArrivalRequest
import com.kscho.way.data.request.CompletePickupRequest
import com.kscho.way.data.request.CreatePickupRequest
import com.kscho.way.data.request.NotificationRequest
import com.kscho.way.data.request.NotificationType
import com.kscho.way.data.response.CreatePickupResponse
import com.kscho.way.server.push.ApnsTestKeys
import com.kscho.way.server.push.FakeBrowser
import com.kscho.way.server.push.PushEndpoints
import com.kscho.way.server.push.VapidConfig
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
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

/** App Clip 기기 토큰 등록과 APNs 알림. APNs 와 푸시 서비스는 이 컴퓨터 안의 작은 HTTP 서버가 대신한다. */
class ApnsRoutesTest {
  class Sent(val path: String, val body: String)

  private val apnsSent = CopyOnWriteArrayList<Sent>()
  private val webPushed = CopyOnWriteArrayList<ByteArray>()
  private val fake =
    HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
      createContext("/apns") { ex ->
        apnsSent += Sent(ex.requestURI.path, ex.requestBody.use { String(it.readBytes()) })
        ex.sendResponseHeaders(200, -1)
        ex.close()
      }
      createContext("/push") { ex ->
        webPushed += ex.requestBody.use { it.readBytes() }
        ex.sendResponseHeaders(201, -1)
        ex.close()
      }
      start()
    }
  private val fakeOrigin = "http://127.0.0.1:${fake.address.port}"
  private val apns = ApnsTestKeys.config()
  private val vapidKeys = VapidConfig.generate()
  private val vapid = VapidConfig.from(vapidKeys.first, vapidKeys.second, "mailto:way@example.com")!!
  private val browser = FakeBrowser()
  private val deviceToken = "0a1b2c3d".repeat(8)

  @After
  fun stop() = fake.stop(0)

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

  private fun server(apnsOn: Boolean = true, webPushOn: Boolean = false, block: suspend ApplicationTestBuilder.(ServerDeps) -> Unit) = testApplication {
    val deps =
      createDeps(
        "https://way.example",
        mapDir = null,
        vapid = if (webPushOn) vapid else null,
        pushEndpoints = PushEndpoints(allowLoopback = true),
        apns = if (apnsOn) apns else null,
        apnsOrigin = { env -> "$fakeOrigin/apns/${env.wire}" },
      )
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

  private fun register(token: String = deviceToken, environment: String = "production") = """{"deviceToken":"$token","environment":"$environment"}"""

  private fun waitFor(count: () -> Int, expected: Int) {
    val deadline = System.currentTimeMillis() + 5_000
    while (count() < expected && System.currentTimeMillis() < deadline) Thread.sleep(20)
    Thread.sleep(200) // 더 나가지 않는지 잠깐 더 본다
  }

  @Test
  fun apnsOff_refusesDeviceTokens() = server(apnsOn = false) { deps ->
    val created = client.createPickup()
    assertEquals(HttpStatusCode.NotFound, client.postJson("/api/p/${created.token()}/apns", register()).status)
    assertEquals(null, deps.apns)
  }

  @Test
  fun register_unknownLink404_badToken400_endedLink410() = server { deps ->
    assertEquals(HttpStatusCode.NotFound, client.postJson("/api/p/nope/apns", register()).status)

    val created = client.createPickup()
    val token = created.token()
    assertEquals(HttpStatusCode.BadRequest, client.postJson("/api/p/$token/apns", register(token = "../../admin")).status)
    assertEquals(HttpStatusCode.BadRequest, client.postJson("/api/p/$token/apns", register(environment = "staging")).status)
    assertEquals(HttpStatusCode.BadRequest, client.postJson("/api/p/$token/apns", """{"deviceToken":"$deviceToken"}""").status)
    val devices = deps.apns!!.devices
    assertEquals(0, devices.of(token).size)

    assertEquals(HttpStatusCode.NoContent, client.postJson("/api/p/$token/apns", register()).status)
    assertEquals(HttpStatusCode.NoContent, client.postJson("/api/p/$token/apns", register()).status)
    assertEquals(1, devices.of(token).size)

    client.postJson("/api/pickups/${created.pickupId}/complete", WayJson.encodeToString(CompletePickupRequest(boarded = true, pickupLocationChanges = 0)))
    assertEquals(0, devices.of(token).size)
    assertEquals(HttpStatusCode.Gone, client.postJson("/api/p/$token/apns", register()).status)
  }

  @Test
  fun arrivingSoonAndArrival_reachTheRegisteredAppClip_once() = server { _ ->
    val created = client.createPickup()
    client.postJson("/api/p/${created.token()}/apns", register(environment = "development"))
    val soon = WayJson.encodeToString(NotificationRequest(NotificationType.ARRIVING_SOON, 1_800_000_000_000))
    client.postJson("/api/pickups/${created.pickupId}/notifications", soon)
    client.postJson("/api/pickups/${created.pickupId}/notifications", soon)
    waitFor({ apnsSent.size }, 1)
    client.postJson("/api/pickups/${created.pickupId}/arrival", WayJson.encodeToString(ArrivalRequest(1_800_000_000_000, 90)))
    waitFor({ apnsSent.size }, 2)

    assertEquals(2, apnsSent.size)
    assertEquals(listOf("/apns/development/3/device/$deviceToken"), apnsSent.map { it.path }.distinct())
    assertTrue(apnsSent[0].body.contains("\"title\":\"곧 도착해요\""))
    assertTrue(apnsSent[1].body.contains("\"body\":\"1분 30초 안에 탑승해 주세요.\""))
    assertTrue(apnsSent.none { it.body.contains(created.token()) })
  }

  @Test
  fun webPushAndApns_bothGetTheSameNote() = server(webPushOn = true) { _ ->
    val created = client.createPickup()
    client.postJson("/api/p/${created.token()}/apns", register())
    client.postJson("/api/p/${created.token()}/push", browser.subscribeJson("$fakeOrigin/push/1"))
    client.postJson("/api/pickups/${created.pickupId}/notifications", WayJson.encodeToString(NotificationRequest(NotificationType.ARRIVING_SOON, 1_800_000_000_000)))
    waitFor({ apnsSent.size + webPushed.size }, 2)

    assertEquals(1, apnsSent.size)
    assertEquals(1, webPushed.size)
    assertTrue(browser.decrypt(webPushed.single()).contains("\"title\":\"곧 도착해요\""))
  }
}
