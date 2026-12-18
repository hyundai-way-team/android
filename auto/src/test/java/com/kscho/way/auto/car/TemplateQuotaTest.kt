package com.kscho.way.auto.car

import androidx.car.app.Screen
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.testing.ScreenController
import androidx.car.app.testing.TestAppManager
import androidx.lifecycle.Lifecycle
import com.kscho.way.auto.Fixtures
import com.kscho.way.auto.pickup.PickupCandidate
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.passenger.LocationSharing
import com.kscho.way.domain.model.passenger.PassengerStatus
import com.kscho.way.domain.pickup.PickupPhase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Suppress("DEPRECATION")
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class TemplateQuotaTest {
  private val rig = CarRig()

  private val point = Fixtures.VILLA.location
  private val far = LatLng(point.latitude, point.longitude + 0.045)

  @After
  fun tearDown() = rig.close()

  private fun sent(): List<Pair<Screen, Template>> = rig.car.getCarService(TestAppManager::class.java).templatesReturned.map { it.first to it.second }

  private fun quota() = HostQuota().replay(sent())

  private fun pane() = rig.screens.top.onGetTemplate() as PaneTemplate

  private fun tap(label: String) {
    val template = pane()
    (template.pane.actions + template.actionStrip?.actions.orEmpty()).first { it.label == label }.click()
    rig.idle()
  }

  private fun openHomeAndChooseThePreparedPickup() {
    rig.prepared.save(PickupCandidate.prepared(Fixtures.SEOYEON, Fixtures.VILLA, Fixtures.YONSEI))
    ScreenController(HomeScreen(rig.car, rig.deps)).moveToState(Lifecycle.State.RESUMED)
    rig.idle()
    val rows = (rig.screens.top.onGetTemplate() as ListTemplate).singleList!!.items.map { it as Row }
    rows.first().click()
    rig.idle()
    assertTrue(rig.screens.top is ConfirmScreen)
  }

  private fun drive(from: LatLng, to: LatLng, steps: Int, stepMillis: Long) {
    for (i in 1..steps) {
      val f = i.toDouble() / steps
      rig.here = LatLng(from.latitude + (to.latitude - from.latitude) * f, from.longitude + (to.longitude - from.longitude) * f)
      rig.advance(stepMillis)
    }
  }

  @Test
  fun aWholePickup_fromHomeToBoarding_staysWithinFiveTemplates_althoughTheMinutesKeepChanging() {
    rig.here = far
    openHomeAndChooseThePreparedPickup()
    tap("출발")
    assertTrue(rig.screens.top is PickupScreen)

    rig.pickups.passenger.value = PassengerStatus(linkOpened = true)
    drive(far, point, steps = 40, stepMillis = 15_000)
    rig.pickups.passenger.value = PassengerStatus(linkOpened = true, sharing = LocationSharing.SHARING)
    rig.advance(10_000)
    assertEquals(PickupPhase.WAITING, rig.coordinator.state.value?.phase)
    rig.advance(46_000)
    assertEquals(listOf("전화하기", "탑승 완료"), pane().pane.actions.map { it.label })
    tap("탑승 완료")
    tap("끝내기")
    assertNull(rig.coordinator.state.value)
    assertTrue(rig.screens.top is HomeScreen)

    val pickup = sent().filter { it.first is PickupScreen }.map { (it.second as PaneTemplate).pane.rows.first().let { row -> "${row.title} ${row.texts.first()}" } }
    assertTrue("남은 시간이 여러 번 바뀌어야 의미가 있다: $pickup", pickup.distinct().size >= 8)
    assertTrue("최대 ${quota().peak}개", quota().peak <= HostQuota.LIMIT)
  }

  @Test
  fun retryingABlockedPoint_manyTimes_staysWithinFiveTemplates() {
    rig.restrictions.zones = listOf(Fixtures.zoneAt(Fixtures.VILLA.location))
    openHomeAndChooseThePreparedPickup()

    repeat(6) { tap("다시 확인") }

    assertEquals(listOf("다시 확인"), pane().pane.actions.map { it.label })
    assertTrue("최대 ${quota().peak}개", quota().peak <= HostQuota.LIMIT)
  }

  @Test
  fun startsTheServerRefuses_manyTimes_staysWithinFiveTemplates() {
    rig.pickups.failCreate = true
    openHomeAndChooseThePreparedPickup()

    repeat(4) { tap("출발") }

    assertTrue(rig.screens.top is ConfirmScreen)
    assertTrue("최대 ${quota().peak}개", quota().peak <= HostQuota.LIMIT)
  }

  @Test
  fun askingToCancelTwice_whileWaiting_staysWithinFiveTemplates() {
    openHomeAndChooseThePreparedPickup()
    tap("출발")
    tap("도착했어요")

    tap("픽업 취소")
    (rig.screens.top.onGetTemplate() as MessageTemplate).actions.last().click()
    rig.idle()
    tap("픽업 취소")
    (rig.screens.top.onGetTemplate() as MessageTemplate).actions.first().click()
    rig.idle()

    assertNull(rig.coordinator.state.value)
    assertTrue(rig.screens.top is HomeScreen)
    assertTrue("최대 ${quota().peak}개", quota().peak <= HostQuota.LIMIT)
  }
}
