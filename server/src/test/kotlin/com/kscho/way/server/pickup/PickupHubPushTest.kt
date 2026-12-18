package com.kscho.way.server.pickup

import com.kscho.way.data.dto.LatLngDto
import com.kscho.way.data.fake.FakeWorld
import com.kscho.way.data.request.ArrivalRequest
import com.kscho.way.data.request.CompletePickupRequest
import com.kscho.way.data.request.CreatePickupRequest
import com.kscho.way.data.request.NotificationRequest
import com.kscho.way.data.request.NotificationType
import com.kscho.way.server.push.PassengerNote
import com.kscho.way.server.push.PassengerPush
import com.kscho.way.server.sms.OutboxTextLog
import java.time.LocalDateTime
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Test

/** 동승자 알림(웹 푸시)은 상태가 실제로 바뀐 호출에서 한 번만 나간다. */
class PickupHubPushTest {
  private class RecordingPush : PassengerPush {
    val sent = CopyOnWriteArrayList<Pair<String, PassengerNote>>()
    val forgotten = CopyOnWriteArrayList<String>()

    override fun send(token: String, note: PassengerNote) {
      sent += token to note
    }

    override fun forget(token: String) {
      forgotten += token
    }
  }

  private fun epoch(text: String) = LocalDateTime.parse(text).atZone(FakeWorld.ZONE).toInstant().toEpochMilli()

  private var now = epoch("2026-11-09T09:10:00")
  private var nextId = 0
  private val push = RecordingPush()
  private val outbox = OutboxTextLog(clock = { now })
  private val hub = PickupHub(clock = { now }, texts = outbox, linkBase = "https://way.example", newId = { "id${nextId++}" }, retentionMillis = 60_000, push = push)

  private val request =
    CreatePickupRequest(
      passengerName = "이서연",
      passengerCallName = "서연",
      placeName = "신촌 XX 빌라",
      pickupPoint = LatLngDto(37.5567, 126.942),
      pickupTitle = "신촌 XX 빌라 골목 입구 앞",
      pickupDetail = "신촌로 · 도로 북쪽(빌라 쪽) 인도",
      arrivalAtEpochMillis = epoch("2026-11-09T09:50:00"),
      vehicleDescription = "흰색 아반떼",
      plateNumber = "12가 3456",
      driverName = "김도윤",
      driverCallName = "도윤",
    )

  private val soon = NotificationRequest(NotificationType.ARRIVING_SOON, epoch("2026-11-09T09:55:00"))

  @Test
  fun arrivingSoonAndArrived_eachSendOnce() {
    val created = hub.create(request)
    val token = created.shareUrl.substringAfterLast("/p/")
    hub.notify(created.pickupId, soon)
    hub.notify(created.pickupId, soon)
    hub.arrival(created.pickupId, ArrivalRequest(arrivedAtEpochMillis = now, waitSeconds = 90))
    hub.arrival(created.pickupId, ArrivalRequest(arrivedAtEpochMillis = now, waitSeconds = 90))

    assertEquals(listOf(PassengerNote.Kind.ARRIVING_SOON, PassengerNote.Kind.ARRIVED), push.sent.map { it.second.kind })
    assertEquals(listOf(token, token), push.sent.map { it.first })
    assertEquals(PassengerNote.arrived(90, created.shareUrl), push.sent.last().second)
    assertEquals("1분 30초 안에 탑승해 주세요.", push.sent.last().second.body)
    // 알림엔 이름·차 번호를 넣지 않는다
    push.sent.forEach { (_, note) -> listOf("이서연", "김도윤", "12가 3456").forEach { assertEquals(false, note.title.contains(it) || note.body.contains(it)) } }
  }

  @Test
  fun arrivingSoon_fromManyThreadsAtOnce_sendsOneAlertAndOneTextCopy() {
    val created = hub.create(request)
    val start = CountDownLatch(1)
    val workers = List(16) { thread { start.await(); hub.notify(created.pickupId, soon) } }
    start.countDown()
    workers.forEach { it.join() }

    assertEquals(1, push.sent.size)
    assertEquals(2, outbox.messages.value.size) // 출발 + 곧 도착 1번
  }

  @Test
  fun etaChange_isSentWhileDriving_onlyWhenItIsNew() {
    val created = hub.create(request)
    val change = NotificationRequest(NotificationType.ETA_CHANGED, epoch("2026-11-09T09:55:00"), epoch("2026-11-09T09:50:00"))
    hub.notify(created.pickupId, change)
    hub.notify(created.pickupId, change)
    assertEquals(listOf(PassengerNote.etaChanged("09:50", "09:55", created.shareUrl)), push.sent.map { it.second })

    // 곧 도착 뒤의 변경은 '곧 도착해요' 알림을 덮지 않게 보내지 않는다(문자 사본은 그대로)
    hub.notify(created.pickupId, soon)
    hub.notify(created.pickupId, NotificationRequest(NotificationType.ETA_CHANGED, epoch("2026-11-09T09:57:00"), epoch("2026-11-09T09:55:00")))
    assertEquals(listOf(PassengerNote.Kind.ETA_CHANGED, PassengerNote.Kind.ARRIVING_SOON), push.sent.map { it.second.kind })
  }

  @Test
  fun afterBoarding_nothingIsSent_andSubscriptionsAreForgottenOnce() {
    val created = hub.create(request)
    val token = created.shareUrl.substringAfterLast("/p/")
    val done = CompletePickupRequest(boarded = true, boardedAtEpochMillis = now, waitedSeconds = 10, pickupLocationChanges = 0, boardingSource = "MANUAL")
    hub.complete(created.pickupId, done)
    hub.complete(created.pickupId, done)
    hub.notify(created.pickupId, soon)
    hub.arrival(created.pickupId, ArrivalRequest(arrivedAtEpochMillis = now, waitSeconds = 60))

    assertEquals(emptyList<Pair<String, PassengerNote>>(), push.sent.toList())
    assertEquals(listOf(token), push.forgotten.toList())
    assertEquals(true, runCatching { hub.requireOpenLink(token) }.exceptionOrNull() is PickupError.LinkExpired)
  }

  @Test
  fun oldPickupsDropped_forgetTheirSubscriptions() {
    val old = hub.create(request)
    hub.requireOpenLink(old.shareUrl.substringAfterLast("/p/"))
    now += 61_000
    hub.create(request)
    assertEquals(listOf(old.shareUrl.substringAfterLast("/p/")), push.forgotten.toList())
    assertEquals(true, runCatching { hub.requireOpenLink(old.shareUrl.substringAfterLast("/p/")) }.exceptionOrNull() is PickupError.NotFound)
  }
}
