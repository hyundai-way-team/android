package com.kscho.way.server.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PushSubscriptionsTest {
  private val endpoints = PushEndpoints()
  private val browser = FakeBrowser()

  @Test
  fun onlyKnownPushServices_overHttps() {
    assertTrue(endpoints.allows("https://fcm.googleapis.com/fcm/send/abc:def"))
    assertTrue(endpoints.allows("https://updates.push.services.mozilla.com/wpush/v2/gAAA"))
    assertTrue(endpoints.allows("https://wns2-par02p.notify.windows.com/w/?token=BQYA"))
    assertTrue(endpoints.allows("https://web.push.apple.com/QGuQyavXutnMH"))

    assertFalse(endpoints.allows("http://fcm.googleapis.com/fcm/send/abc"))
    assertFalse(endpoints.allows("https://fcm.googleapis.com:8443/fcm/send/abc"))
    // 브라우저가 주지 않는 모양. 받으면 VAPID aud 가 푸시 서비스 출처와 달라진다
    assertFalse(endpoints.allows("https://fcm.googleapis.com:443/fcm/send/abc"))
    assertFalse(endpoints.allows("https://FCM.googleapis.com/fcm/send/abc"))
    assertFalse(endpoints.allows("https://Web.Push.Apple.com/QGuQyavXutnMH"))
    assertFalse(endpoints.allows("https://user@fcm.googleapis.com/fcm/send/abc"))
    assertFalse(endpoints.allows("https://evil.example/fcm/send/abc"))
    assertFalse(endpoints.allows("https://push.apple.com.evil.example/x"))
    assertFalse(endpoints.allows("https://evilpush.apple.com/x"))
    assertFalse(endpoints.allows("https://169.254.169.254/latest/meta-data"))
    assertFalse(endpoints.allows("http://127.0.0.1:8080/api/dev/sms"))
    assertFalse(endpoints.allows("not a url"))
    assertFalse(endpoints.allows("https://fcm.googleapis.com/" + "a".repeat(PushEndpoints.MAX_LENGTH)))
    // 시험용 가짜 푸시 서비스만 이 컴퓨터 주소를 연다
    assertTrue(PushEndpoints(allowLoopback = true).allows("http://127.0.0.1:8080/push/1"))
  }

  @Test
  fun subscriptionFromBrowserJson_isChecked() {
    val good = PushSubscribeRequest("https://fcm.googleapis.com/fcm/send/1", PushKeys(Base64Url.encode(browser.publicKey), Base64Url.encode(browser.auth)))
    val sub = PushSubscription.of(good, endpoints)
    assertEquals(good.endpoint, sub.endpoint)

    assertThrows(IllegalArgumentException::class.java) { PushSubscription.of(good.copy(endpoint = "https://evil.example/x"), endpoints) }
    assertThrows(IllegalArgumentException::class.java) { PushSubscription.of(good.copy(keys = good.keys.copy(p256dh = "AAAA")), endpoints) }
    assertThrows(IllegalArgumentException::class.java) { PushSubscription.of(good.copy(keys = good.keys.copy(auth = Base64Url.encode(ByteArray(8)))), endpoints) }
    assertThrows(IllegalArgumentException::class.java) { PushSubscription.of(good.copy(keys = good.keys.copy(auth = "%%%")), endpoints) }
  }

  @Test
  fun atMostThreePerLink_sameEndpointReplaces_andForgetClears() {
    val subs = PushSubscriptions()
    repeat(4) { subs.add("t1", browser.subscription("https://fcm.googleapis.com/fcm/send/$it")) }
    assertEquals(listOf("1", "2", "3"), subs.of("t1").map { it.endpoint.substringAfterLast('/') })

    subs.add("t1", browser.subscription("https://fcm.googleapis.com/fcm/send/1"))
    assertEquals(listOf("2", "3", "1"), subs.of("t1").map { it.endpoint.substringAfterLast('/') })

    subs.add("t2", browser.subscription("https://fcm.googleapis.com/fcm/send/9"))
    subs.remove("t1", "https://fcm.googleapis.com/fcm/send/2")
    assertEquals(2, subs.of("t1").size)
    subs.forget("t1")
    assertEquals(emptyList<PushSubscription>(), subs.of("t1"))
    assertEquals(1, subs.tokens)
    subs.remove("t2", "https://fcm.googleapis.com/fcm/send/9")
    assertEquals(0, subs.tokens)
  }
}
