package com.kscho.way.auto.car

import androidx.car.app.CarContext
import androidx.car.app.model.Action
import androidx.car.app.model.PaneTemplate
import androidx.car.app.testing.ScreenController
import androidx.lifecycle.Lifecycle
import com.kscho.way.auto.Fixtures
import com.kscho.way.auto.pickup.PickupCandidate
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

    val rows = screen.pane().rows.map { it.title.toString() }
    assertEquals("서연 님", rows[0])
    assertEquals("신촌 XX 빌라 골목 입구 앞", rows[1])
    assertEquals("정차 금지 구간이 아니에요", rows[2])
    assertTrue(rows[3], Regex("""약 \d+분 · \d\d:\d\d 도착 예정""").matches(rows[3]))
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
    assertEquals("정차 금지 구간이라 출발할 수 없어요", verdict.title.toString())
    assertEquals("신촌로 버스정류장 · 버스정류장 앞 10m 상시 정차 금지", verdict.texts.single().toString())
    assertEquals(listOf("다시 확인"), screen.pane().actions.map { it.label })
    assertTrue(rig.car.startCarAppIntents.isEmpty())
  }

  @Test
  fun failedCheck_offersARetry_thatCanThenStart() {
    rig.restrictions.fail = true
    val (screen, _) = open()
    assertEquals("정차 규제를 확인하지 못했어요", screen.pane().rows.single().title.toString())

    rig.restrictions.fail = false
    screen.pane().actions.single().click()
    rig.idle()

    assertEquals(listOf("출발"), screen.pane().actions.map { it.label })
  }

  @Test
  fun serverRefusal_keepsTheConfirmScreen_andTellsTheDriver() {
    rig.pickups.failCreate = true
    val (screen, _) = open()

    screen.pane().actions.single().click()
    rig.idle()

    assertNull(rig.coordinator.state.value)
    assertTrue(rig.screens.screensPushed.none { it is PickupScreen })
    assertTrue(rig.toasts.last().toString().startsWith("출발하지 못했어요"))
    assertEquals(listOf("출발"), screen.pane().actions.map { it.label })
  }
}
