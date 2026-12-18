package com.kscho.way.auto.car

import androidx.car.app.CarContext
import androidx.car.app.model.Action
import androidx.car.app.model.PaneTemplate
import androidx.car.app.testing.ScreenController
import androidx.lifecycle.Lifecycle
import com.kscho.way.auto.Fixtures
import com.kscho.way.auto.pickup.PickupCandidate
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ConfirmScreenTest {
  private val rig = CarRig()
  private val candidate = PickupCandidate.prepared(Fixtures.SEOYEON, Fixtures.VILLA, Fixtures.YONSEI)

  @After
  fun tearDown() = rig.close()

  private fun open(): Pair<ConfirmScreen, ScreenController> {
    val screen = ConfirmScreen(rig.car, rig.deps, candidate)
    val controller = ScreenController(screen).moveToState(Lifecycle.State.RESUMED)
    rig.idle()
    return screen to controller
  }

  private fun ConfirmScreen.pane() = (onGetTemplate() as PaneTemplate).pane

  @Test
  fun openPoint_showsPassengerPointVerdictAndEta_withStartAsTheOnlyPrimaryAction() {
    val (screen, _) = open()

    val rows = screen.pane().rows
    assertEquals(listOf("서연 님", "픽업 위치", "정차 규제", "도착 예정"), rows.map { it.title.toString() })
    assertEquals("신촌 XX 빌라 골목 입구 앞", rows[1].texts.single().toString())
    assertEquals(listOf("정차 금지 구간이 아니에요", "도착 예정 시각 기준"), rows[2].texts.map { it.toString() })
    val eta = rows[3].texts.map { it.toString() }
    assertTrue(eta[0], Regex("""약 \d+분 · \d\d:\d\d 도착""").matches(eta[0]))
    assertEquals("목적지 · 연세대학교 정문", eta[1])
    val start = screen.pane().actions.single()
    assertEquals("출발", start.label)
    assertEquals(Action.FLAG_PRIMARY, start.flags and Action.FLAG_PRIMARY)
  }

  @Test
  fun start_beginsThePickup_handsTheRouteToTheCarsNavigationApp_andShowsThePickupScreen() {
    rig.prepared.save(candidate)
    val (screen, _) = open()

    screen.pane().actions.single().click()
    rig.idle()

    val state = rig.coordinator.state.value
    assertNotNull(state)
    assertEquals(Fixtures.YONSEI, rig.pickups.created.single().destination)
    assertEquals(Fixtures.VEHICLE, rig.pickups.created.single().vehicle)
    val navigate = rig.car.startCarAppIntents.single()
    assertEquals(CarContext.ACTION_NAVIGATE, navigate.action)
    assertTrue(navigate.dataString!!, navigate.dataString!!.startsWith("geo:37.55706,126.942?q=37.55706,126.942(%EC%8B%A0%EC%B4%8C%20XX"))
    assertTrue(rig.screens.screensPushed.last() is PickupScreen)
    assertNull(rig.prepared.current.value)
    assertEquals(1, rig.started)
    assertEquals("안전할 때 휴대폰 알림에서 링크 문자를 보내 주세요", rig.toasts.last().toString())
    assertTrue(rig.texts.single().body.contains("https://way.test/p/1"))
  }

  @Test
  fun noStoppingZoneAtArrival_cannotStart_andSaysWhy() {
    rig.restrictions.zones = listOf(Fixtures.zoneAt(Fixtures.VILLA.location))

    val (screen, _) = open()

    val verdict = screen.pane().rows[2]
    assertEquals(listOf("정차 금지 구간이라 출발할 수 없어요", "신촌로 버스정류장 · 버스정류장 앞 10m 상시 정차 금지"), verdict.texts.map { it.toString() })
    assertEquals(listOf("다시 확인"), screen.pane().actions.map { it.label })
    assertTrue(rig.car.startCarAppIntents.isEmpty())
  }

  @Test
  fun failedCheck_offersARetry_thatCanThenStart() {
    rig.restrictions.fail = true
    val (screen, controller) = open()
    assertEquals(listOf("확인하지 못했어요", "정차 구간 서버 오류"), screen.pane().rows[2].texts.map { it.toString() })
    assertEquals(listOf("다시 확인"), screen.pane().actions.map { it.label })

    rig.restrictions.fail = false
    val answer = CompletableDeferred<Unit>()
    rig.restrictions.gate = answer
    screen.pane().actions.single().click()
    rig.idle()

    val checking = controller.templatesReturned.last() as PaneTemplate
    assertEquals(listOf("다시 확인하는 중…"), checking.pane.rows[2].texts.map { it.toString() })
    assertTrue(checking.pane.actions.isEmpty())
    answer.complete(Unit)
    rig.idle()

    assertEquals(listOf("출발"), screen.pane().actions.map { it.label })
    assertTrue(controller.templatesReturned.drop(1).none { (it as PaneTemplate).pane.isLoading })
  }

  @Test
  fun withoutMyCar_cannotStart_untilItIsSavedOnThePhone() {
    rig.vehicle.value = null
    val (screen, _) = open()

    assertEquals(listOf(Fixtures.SEOYEON.displayMaskedPhone, "차를 세운 뒤 휴대폰에서 내 차 정보를 저장해 주세요"), screen.pane().rows[0].texts.map { it.toString() })
    assertEquals(listOf("다시 확인"), screen.pane().actions.map { it.label })

    rig.vehicle.value = Fixtures.VEHICLE
    screen.pane().actions.single().click()
    rig.idle()

    assertEquals(1, screen.pane().rows[0].texts.size)
    assertEquals(listOf("출발"), screen.pane().actions.map { it.label })
  }

  @Test
  fun serverRefusal_keepsTheConfirmScreen_andTellsTheDriver() {
    rig.pickups.failCreate = true
    val (screen, _) = open()

    screen.pane().actions.single().click()
    rig.idle()

    assertNull(rig.coordinator.state.value)
    assertTrue(rig.car.startCarAppIntents.isEmpty())
    assertTrue(rig.screens.screensPushed.none { it is PickupScreen })
    assertTrue(rig.toasts.last().toString().startsWith("출발하지 못했어요"))
    assertEquals(listOf("출발"), screen.pane().actions.map { it.label })
  }
}
