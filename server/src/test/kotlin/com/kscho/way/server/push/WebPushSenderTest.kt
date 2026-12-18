package com.kscho.way.server.push

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 진짜 푸시 서비스(FCM 등) 대신 이 컴퓨터 안의 작은 HTTP 서버로 머리글과 본문을 본다. */
class WebPushSenderTest {
  class Received(val path: String, val headers: Map<String, String>, val body: ByteArray)

  private val received = CopyOnWriteArrayList<Received>()
  private val statusByPath = mutableMapOf<String, Int>()
  private val server =
    HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
      createContext("/") { ex ->
        val headers = ex.requestHeaders.entries.associate { it.key.lowercase() to it.value.first() }
        received += Received(ex.requestURI.path, headers, ex.requestBody.use { it.readBytes() })
        ex.sendResponseHeaders(statusByPath[ex.requestURI.path] ?: 201, -1)
        ex.close()
      }
      start()
    }
  private val origin = "http://127.0.0.1:${server.address.port}"
  private val keys = VapidConfig.generate()
  private val vapid = VapidConfig.from(keys.first, keys.second, "mailto:way@example.com")!!
  private val endpoints = PushEndpoints(allowLoopback = true)
  private var now = 1_800_000_000_000L
  private val sender = WebPushSender(vapid, endpoints, clock = { now })
  private val browser = FakeBrowser()

  @After
  fun stop() = server.stop(0)

  @Test
  fun postsEncryptedBody_withRfcHeaders() = runBlocking {
    val note = PassengerNote.arrivingSoon("https://way.example/p/abc")
    val outcome = sender.send(browser.subscription("$origin/push/1"), note.json().toByteArray(), note.kind.ttlSeconds, note.kind.urgency)

    assertEquals(WebPushSender.Outcome.DELIVERED, outcome)
    val request = received.single()
    assertEquals("/push/1", request.path)
    assertEquals("300", request.headers["ttl"])
    assertEquals("high", request.headers["urgency"])
    // Topic 은 푸시 서비스가 읽는다 — 링크 토큰이 아닌 고정 값
    assertEquals("status", request.headers["topic"])
    assertEquals("aes128gcm", request.headers["content-encoding"])
    assertEquals(note.json(), browser.decrypt(request.body))

    val authorization = request.headers["authorization"]!!
    assertTrue(authorization.startsWith("vapid t="))
    assertTrue(authorization.endsWith(", k=${keys.first}"))
    val token = authorization.removePrefix("vapid t=").substringBefore(", k=")
    assertTrue(Es256Jwt.verify(token, WebPushCrypto.publicKey(Base64Url.decode(keys.first)!!)))
    val claims = Json.parseToJsonElement(String(Base64Url.decode(token.split('.')[1])!!)).jsonObject
    assertEquals(origin, claims["aud"]!!.jsonPrimitive.content)
    assertTrue(claims["exp"]!!.jsonPrimitive.long <= now / 1000 + 24 * 3600)
  }

  @Test
  fun jwt_isReusedPerPushService_untilAnHourBeforeExpiry() = runBlocking {
    val sub = browser.subscription("$origin/push/1")
    sender.send(sub, "{}".toByteArray(), 60, Urgency.NORMAL)
    now += 10 * 3600 * 1000L
    sender.send(sub, "{}".toByteArray(), 60, Urgency.NORMAL)
    now += 2 * 3600 * 1000L
    sender.send(sub, "{}".toByteArray(), 60, Urgency.NORMAL)
    val tokens = received.map { it.headers["authorization"] }
    assertEquals(tokens[0], tokens[1])
    assertTrue(tokens[1] != tokens[2])
  }

  @Test
  fun goneSubscriptions_areRemoved_otherFailuresAreKept() = runBlocking {
    statusByPath["/push/gone"] = 410
    statusByPath["/push/missing"] = 404
    statusByPath["/push/busy"] = 429
    val job = SupervisorJob()
    val service = WebPushService(vapid, endpoints, sender, CoroutineScope(job + Dispatchers.IO))
    for (name in listOf("gone", "missing", "busy")) service.subscribe("t1", browser.subscription("$origin/push/$name"))

    service.send("t1", PassengerNote.arrived(60, "https://way.example/p/abc"))
    job.children.forEach { it.join() }

    assertEquals(3, received.size)
    assertEquals(listOf("$origin/push/busy"), service.subscriptions.of("t1").map { it.endpoint })
    assertEquals("""{"kind":"ARRIVED","title":"차량이 픽업 위치에 도착했어요","body":"1분 안에 탑승해 주세요.","url":"https://way.example/p/abc","tag":"way-pickup"}""", browser.decrypt(received.first().body))
  }

  @Test
  fun endpointOutsideTheAllowList_isNeverCalled() = runBlocking {
    val strict = WebPushSender(vapid, PushEndpoints(), clock = { now })
    assertEquals(WebPushSender.Outcome.GONE, strict.send(browser.subscription("$origin/push/1"), "{}".toByteArray(), 60, Urgency.HIGH))
    assertEquals(0, received.size)
  }
}
