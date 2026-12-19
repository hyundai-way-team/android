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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 진짜 APNs 대신 이 컴퓨터 안의 작은 HTTP 서버로 경로·머리글·본문을 본다. */
class ApnsSenderTest {
  class Received(val path: String, val headers: Map<String, String>, val body: String)

  private val received = CopyOnWriteArrayList<Received>()
  /** 기기 토큰 → (상태, reason) */
  private val replies = mutableMapOf<String, Pair<Int, String?>>()
  private val server =
    HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
      createContext("/") { ex ->
        val headers = ex.requestHeaders.entries.associate { it.key.lowercase() to it.value.first() }
        received += Received(ex.requestURI.path, headers, ex.requestBody.use { String(it.readBytes()) })
        val (status, reason) = replies[ex.requestURI.path.substringAfterLast('/')] ?: (200 to null)
        val body = reason?.let { """{"reason":"$it"}""".toByteArray() }
        ex.sendResponseHeaders(status, body?.size?.toLong() ?: -1)
        body?.let { b -> ex.responseBody.use { it.write(b) } }
        ex.close()
      }
      start()
    }
  private val origin = "http://127.0.0.1:${server.address.port}"
  private val pair = ApnsTestKeys.pair()
  private val config = ApnsTestKeys.config(pair)
  private var now = 1_800_000_000_000L
  private val logs = CopyOnWriteArrayList<String>()
  private val sender = ApnsSender(config, origin = { env -> "$origin/${env.wire}" }, clock = { now }, log = { logs += it })

  private fun device(name: String, environment: ApnsEnvironment = ApnsEnvironment.PRODUCTION) = ApnsDevice(name.padEnd(64, '0'), environment)

  @After
  fun stop() = server.stop(0)

  @Test
  fun postsAnAlert_withApnsHeaders_andNoLinkInTheBody() = runBlocking {
    val note = PassengerNote.arrived(90, "https://way.example/p/secret-token")
    assertEquals(ApnsSender.Outcome.DELIVERED, sender.send(device("ab"), note))

    val request = received.single()
    assertEquals("/production/3/device/${"ab".padEnd(64, '0')}", request.path)
    assertEquals("alert", request.headers["apns-push-type"])
    assertEquals("com.kscho.way.ios.Clip", request.headers["apns-topic"])
    assertEquals("10", request.headers["apns-priority"])
    assertEquals((now / 1000 + 180).toString(), request.headers["apns-expiration"])
    assertEquals("way-pickup", request.headers["apns-collapse-id"])
    val authorization = request.headers["authorization"]!!
    assertTrue(authorization.startsWith("bearer "))
    assertTrue(Es256Jwt.verify(authorization.removePrefix("bearer "), pair.public))

    val body = Json.parseToJsonElement(request.body).jsonObject
    val alert = body["aps"]!!.jsonObject["alert"]!!.jsonObject
    assertEquals("차량이 픽업 위치에 도착했어요", alert["title"]!!.jsonPrimitive.content)
    assertEquals("1분 30초 안에 탑승해 주세요.", alert["body"]!!.jsonPrimitive.content)
    assertEquals("default", body["aps"]!!.jsonObject["sound"]!!.jsonPrimitive.content)
    assertEquals("ARRIVED", body["kind"]!!.jsonPrimitive.content)
    assertFalse(request.body.contains("secret-token"))
    assertFalse(request.body.contains("http"))
  }

  @Test
  fun etaChanges_goOutAtLowPriority_toTheSandboxForDevelopmentBuilds() = runBlocking {
    sender.send(device("cd", ApnsEnvironment.DEVELOPMENT), PassengerNote.etaChanged("12:10", "12:15", "https://way.example/p/x"))
    val request = received.single()
    assertTrue(request.path.startsWith("/development/3/device/"))
    assertEquals("5", request.headers["apns-priority"])
    assertEquals((now / 1000 + 300).toString(), request.headers["apns-expiration"])
  }

  @Test
  fun providerToken_isReusedFor50Minutes() = runBlocking {
    val note = PassengerNote.arrivingSoon("https://way.example/p/x")
    sender.send(device("a"), note)
    now += 49 * 60_000L
    sender.send(device("a"), note)
    now += 2 * 60_000L
    sender.send(device("a"), note)
    val tokens = received.map { it.headers["authorization"] }
    assertEquals(tokens[0], tokens[1])
    assertNotEquals(tokens[1], tokens[2])
  }

  @Test
  fun providerToken_survivesASmallClockStepBack_butNotALargeOne() = runBlocking {
    val note = PassengerNote.arrivingSoon("https://way.example/p/x")
    sender.send(device("a"), note)
    now -= 30_000L
    sender.send(device("a"), note)
    now -= 5 * 60_000L
    sender.send(device("a"), note)
    val tokens = received.map { it.headers["authorization"] }
    assertEquals(tokens[0], tokens[1])
    assertNotEquals(tokens[1], tokens[2])
  }

  @Test
  fun expiredProviderToken_isRenewedNextTime_butNotWithin20Minutes() = runBlocking {
    val note = PassengerNote.arrivingSoon("https://way.example/p/x")
    replies["e".padEnd(64, '0')] = 403 to "ExpiredProviderToken"
    sender.send(device("e"), note)
    now += 10 * 60_000L
    assertEquals(ApnsSender.Outcome.FAILED, sender.send(device("e"), note))
    now += 11 * 60_000L
    assertEquals(ApnsSender.Outcome.FAILED, sender.send(device("e"), note))
    sender.send(device("a"), note)
    val tokens = received.map { it.headers["authorization"] }
    assertEquals(tokens[0], tokens[1])
    assertEquals(tokens[1], tokens[2])
    assertNotEquals(tokens[2], tokens[3])
  }

  @Test
  fun unregisteredAndBadTokens_areGone_otherFailuresAreKept() = runBlocking {
    replies["gone".padEnd(64, '0')] = 410 to "Unregistered"
    replies["bad".padEnd(64, '0')] = 400 to "BadDeviceToken"
    replies["topic".padEnd(64, '0')] = 400 to "DeviceTokenNotForTopic"
    replies["busy".padEnd(64, '0')] = 429 to "TooManyRequests"
    replies["key".padEnd(64, '0')] = 403 to "InvalidProviderToken"
    val job = SupervisorJob()
    val service = ApnsService(config, sender, CoroutineScope(job + Dispatchers.IO), ApnsDevices(maxPerToken = 5))
    for (name in listOf("gone", "bad", "topic", "busy", "key")) service.register("t1", device(name))

    service.send("t1", PassengerNote.arrivingSoon("https://way.example/p/x"))
    job.children.forEach { it.join() }

    assertEquals(5, received.size)
    assertEquals(setOf("busy", "key").map { it.padEnd(64, '0') }.toSet(), service.devices.of("t1").map { it.token }.toSet())
    // 실패 로그는 1분에 한 번, 기기 토큰은 적지 않는다
    assertEquals(1, logs.size)
    assertTrue(logs.single().startsWith("APNs 4"))
    assertFalse(logs.single().contains("0000"))
  }

  @Test
  fun deviceTokenNotForTopic_isLogged_soAWrongTopicIsNoticed() = runBlocking {
    replies["topic".padEnd(64, '0')] = 400 to "DeviceTokenNotForTopic"
    assertEquals(ApnsSender.Outcome.GONE, sender.send(device("topic"), PassengerNote.arrivingSoon("https://way.example/p/x")))
    assertEquals(listOf("APNs 400 DeviceTokenNotForTopic"), logs)
  }

  @Test
  fun unreachableApns_isAFailure() = runBlocking {
    val down = ApnsSender(config, origin = { "http://127.0.0.1:1" }, clock = { now })
    assertEquals(ApnsSender.Outcome.FAILED, down.send(device("a"), PassengerNote.arrivingSoon("https://way.example/p/x")))
  }

  @Test
  fun reason_isReadFromTheErrorBody() {
    assertEquals("BadDeviceToken", ApnsSender.reasonOf("""{"reason":"BadDeviceToken"}"""))
    assertEquals(null, ApnsSender.reasonOf(""))
    assertEquals(null, ApnsSender.reasonOf("<html>"))
  }
}

class ApnsDevicesTest {
  private fun request(token: String, environment: String = "production") = ApnsRegisterRequest(token, environment)

  @Test
  fun deviceTokens_areHexOfASaneLength() {
    val token = "0123456789ABCDEF".repeat(4)
    assertEquals(ApnsDevice(token.lowercase(), ApnsEnvironment.PRODUCTION), ApnsDevice.of(request(" $token ")))
    assertEquals(ApnsEnvironment.DEVELOPMENT, ApnsDevice.of(request(token, "development")).environment)
    for (bad in listOf("", "abc", "zz".repeat(32), "a".repeat(65), "a".repeat(514), "${"a".repeat(64)}/../x")) {
      assertTrue(bad, runCatching { ApnsDevice.of(request(bad)) }.exceptionOrNull() is IllegalArgumentException)
    }
    assertTrue(runCatching { ApnsDevice.of(request(token, "sandbox")) }.exceptionOrNull() is IllegalArgumentException)
  }

  @Test
  fun sameDevice_isReplaced_andOnlyTheNewestThreeAreKept() {
    val devices = ApnsDevices()
    val a = ApnsDevice("a".repeat(64), ApnsEnvironment.DEVELOPMENT)
    devices.add("t", a)
    devices.add("t", a.copy(environment = ApnsEnvironment.PRODUCTION))
    assertEquals(listOf(a.copy(environment = ApnsEnvironment.PRODUCTION)), devices.of("t"))
    for (c in "bcd") devices.add("t", ApnsDevice("$c".repeat(64), ApnsEnvironment.PRODUCTION))
    assertEquals(listOf("b", "c", "d"), devices.of("t").map { it.token.take(1) })
    devices.remove("t", "c".repeat(64))
    assertEquals(listOf("b", "d"), devices.of("t").map { it.token.take(1) })
    devices.forget("t")
    assertEquals(emptyList<ApnsDevice>(), devices.of("t"))
  }
}
