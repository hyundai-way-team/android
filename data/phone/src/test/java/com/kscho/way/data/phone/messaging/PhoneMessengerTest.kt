package com.kscho.way.data.phone.messaging

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.kscho.way.domain.model.contact.Contact
import com.kscho.way.domain.model.message.PassengerText
import com.kscho.way.domain.model.vehicle.MyVehicle
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PhoneMessengerTest {
  private val seoyeon = Contact("c1", "이서연", "010-0000-1234")
  private val at0912 = ZonedDateTime.of(2026, 12, 18, 9, 12, 0, 0, ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli()
  private val departure = PassengerText.Departure("https://way.mock/p/1", "김도윤", MyVehicle("흰색 아반떼", "12가 3456", "김도윤"), "신촌 XX 빌라 골목 입구 앞", at0912)

  private class FakeNotifier : TextNotifier {
    val shown = mutableListOf<PendingText>()
    var cleared = 0

    override fun show(text: PendingText) {
      shown += text
    }

    override fun clear() {
      cleared++
    }
  }

  private val notifier = FakeNotifier()
  private val logged = mutableListOf<String>()
  private val messenger = PhoneMessenger(notifier, log = { logged += it })

  @Test
  fun departure_preparesTheExactTextForTheDriverToSend() = runTest {
    messenger.send(seoyeon, departure)

    val body =
      "[WAY] 김도윤 님이 데리러 가고 있어요.\n" +
        "차량: 흰색 아반떼 12가 3456\n" +
        "픽업 위치: 신촌 XX 빌라 골목 입구 앞\n" +
        "도착 예정: 09:12\n" +
        "실시간 위치 보기 https://way.mock/p/1"
    assertEquals(PendingText(seoyeon, body), messenger.pending.value)
    assertEquals(listOf(PendingText(seoyeon, body)), notifier.shown)
  }

  @Test
  fun composeIntent_opensTheSmsAppFilledWithTheBody() = runTest {
    messenger.send(seoyeon, departure)
    val pending = messenger.pending.value!!

    val intent = PhoneMessenger.composeIntent(pending)
    assertEquals(Intent.ACTION_SENDTO, intent.action)
    assertEquals("smsto:01000001234", intent.data.toString())
    assertEquals(pending.body, intent.getStringExtra("sms_body"))
    assertEquals(pending.body, intent.getStringExtra(Intent.EXTRA_TEXT))
  }

  @Test
  fun etaChangedAndArrivingSoon_openNothingWhileDriving() = runTest {
    messenger.send(seoyeon, PassengerText.EtaChanged("https://way.mock/p/1", at0912, at0912 + 4 * 60_000L))
    messenger.send(seoyeon, PassengerText.ArrivingSoon("https://way.mock/p/1"))

    assertNull(messenger.pending.value)
    assertTrue(notifier.shown.isEmpty())
    assertEquals(2, logged.size)
    assertTrue(logged[0].contains("[WAY] 도착 시간이 09:12 → 09:16로 바뀌었어요."))
  }

  @Test
  fun clear_dropsThePendingTextAndItsNotification() = runTest {
    messenger.send(seoyeon, departure)
    messenger.clear()
    assertNull(messenger.pending.value)
    assertEquals(1, notifier.cleared)
  }

  @Test
  fun notification_opensTheComposer_onlyWithPermission() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val manager = app.getSystemService(NotificationManager::class.java)
    val pending = PendingText(seoyeon, "[WAY] 본문")

    TextNotification(app).show(pending)
    assertTrue(shadowOf(manager).allNotifications.isEmpty())

    shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    TextNotification(app).show(pending)
    val posted = shadowOf(manager).allNotifications.single()
    assertEquals("서연 님에게 링크 문자 보내기", shadowOf(posted).contentTitle)
    val opened = shadowOf(posted.contentIntent).savedIntent
    assertEquals(Intent.ACTION_SENDTO, opened.action)
    assertEquals("[WAY] 본문", opened.getStringExtra("sms_body"))

    TextNotification(app).clear()
    assertTrue(shadowOf(manager).allNotifications.isEmpty())
  }
}
