package com.kscho.way.auto.car

import android.content.Intent
import androidx.car.app.CarContext
import androidx.car.app.model.Action
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.PaneTemplate
import androidx.car.app.testing.ScreenController
import androidx.lifecycle.Lifecycle
import com.kscho.way.domain.model.passenger.PassengerStatus
import com.kscho.way.domain.pickup.PickupPhase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Suppress("DEPRECATION")
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class PickupScreenTest {
  private val rig = CarRig()
  private lateinit var home: HomeScreen
  private lateinit var screen: PickupScreen
  private lateinit var controller: ScreenController
  private var handedBefore = 0

  @Before
  fun setUp() {
    rig.startPickup()
    home = rig.pushHome()
    screen = PickupScreen(rig.car, rig.deps)
    controller = ScreenController(screen).moveToState(Lifecycle.State.RESUMED)
    rig.idle()
    handedBefore = rig.car.startCarAppIntents.size
  }

  @After
  fun tearDown() = rig.close()

  private fun template() = screen.onGetTemplate() as PaneTemplate

  private fun actions() = template().pane.actions

  private fun action(label: String): Action = (actions() + template().actionStrip?.actions.orEmpty()).first { it.label == label }

  private fun handed() = rig.car.startCarAppIntents.drop(handedBefore)

  private fun lines() = template().pane.rows.map { it.title.toString() }

  private fun texts() = template().pane.rows.map { it.texts.first().toString() }

  @Test
  fun driving_showsTheTrip_withArrivedAndBoarded_andCancelInTheStrip() {
    val t = template()

    assertEquals("서연 님 픽업", t.title.toString())
    assertEquals("픽업 위치로 가는 중", lines()[0])
    assertTrue(texts()[0], texts()[0].startsWith("약 "))
    assertEquals("서연 님", lines()[1])
    assertEquals(listOf("도착했어요", "탑승 완료"), actions().map { it.label })
    assertEquals(Action.FLAG_PRIMARY, actions()[0].flags and Action.FLAG_PRIMARY)
    assertEquals(listOf("픽업 취소"), t.actionStrip!!.actions.map { it.label })
  }

  @Test
  fun withoutAnyLocation_theTripRowSaysSo() {
    val blind = CarRig().apply { here = null }
    try {
      blind.startPickup()
      val pickup = PickupScreen(blind.car, blind.deps)
      ScreenController(pickup).moveToState(Lifecycle.State.RESUMED)
      blind.idle()

      val trip = (pickup.onGetTemplate() as PaneTemplate).pane.rows.first()
      assertEquals("위치를 아직 받지 못했어요. 도착하면 '도착했어요'를 눌러 주세요", trip.texts.last().toString())
      assertEquals(1, template().pane.rows.first().texts.size)
    } finally {
      blind.close()
    }
  }

  @Test
  fun arrived_switchesToWaitingAtOnce_andShowsWhenTheWaitEnds() {
    val before = controller.templatesReturned.size

    action("도착했어요").click()
    rig.idle()

    assertEquals(PickupPhase.WAITING, rig.coordinator.state.value?.phase)
    assertEquals(before + 1, controller.templatesReturned.size)
    assertEquals("픽업 위치에 도착했어요", lines()[0])
    assertEquals("09:01:00 까지 기다려요", texts()[0])
    assertEquals(listOf("탑승 완료"), actions().map { it.label })
  }

  @Test
  fun callOffer_addsCall_whichDialsThePassengerThroughTheCar() {
    action("도착했어요").click()
    rig.idle()

    rig.advance(46_000)
    assertEquals(listOf("전화하기", "탑승 완료"), actions().map { it.label })
    action("전화하기").click()

    val dial = handed().single()
    assertEquals(Intent.ACTION_DIAL, dial.action)
    assertEquals("tel:01000001234", dial.dataString)
  }

  @Test
  fun passengerChanges_redrawAtMostEveryTenSeconds() {
    val before = controller.templatesReturned.size

    rig.pickups.passenger.value = PassengerStatus(linkOpened = true)
    rig.idle()
    assertEquals(before, controller.templatesReturned.size)

    rig.advance(10_000)
    val shown = controller.templatesReturned.last() as PaneTemplate
    assertTrue(controller.templatesReturned.size > before)
    assertEquals("링크를 확인했어요", shown.pane.rows[1].texts.single().toString())
  }

  @Test
  fun boarded_offersDestinationGuidance_whichHandsOverAtOnce_andTheAutoConnectClosesThePickup() {
    action("탑승 완료").click()
    rig.idle()
    assertEquals(listOf("목적지 안내", "끝내기"), actions().map { it.label })
    assertNull(template().actionStrip)

    action("목적지 안내").click()
    rig.idle()

    val navigate = handed().single()
    assertEquals(CarContext.ACTION_NAVIGATE, navigate.action)
    assertTrue(navigate.dataString!!, navigate.dataString!!.startsWith("geo:37.56015,126.93685?q="))
    rig.advance(6_000)
    assertNull(rig.coordinator.state.value)
    assertEquals(1, handed().size)
    assertTrue(rig.screens.top === home)
  }

  @Test
  fun finishAfterBoarding_connectsToTheDestinationLikeThePleosApp_andReturnsHome() {
    action("탑승 완료").click()
    rig.idle()

    action("끝내기").click()
    rig.idle()

    assertNull(rig.coordinator.state.value)
    assertEquals(CarContext.ACTION_NAVIGATE, handed().single().action)
    assertTrue(rig.screens.top === home)
  }

  @Test
  fun cancel_asksFirst_thenClosesThePickupOnTheServer() {
    action("픽업 취소").click()
    val ask = rig.screens.top as CancelScreen
    val message = ask.onGetTemplate() as MessageTemplate
    assertEquals(listOf("취소하기", "계속 픽업"), message.actions.map { it.label })
    assertTrue(message.message.toString().startsWith("서연 님 픽업을 취소할까요?"))

    message.actions.first().click()
    rig.idle()

    assertNull(rig.coordinator.state.value)
    assertFalse(rig.pickups.completed.single().boarded)
    assertEquals("픽업을 취소했어요", rig.toasts.last().toString())
    assertTrue(rig.screens.top === home)
  }

  @Test
  fun keepPickingUp_onlyClosesTheQuestion() {
    action("픽업 취소").click()
    val message = (rig.screens.top as CancelScreen).onGetTemplate() as MessageTemplate

    message.actions.last().click()
    rig.idle()

    assertEquals(PickupPhase.DRIVING, rig.coordinator.state.value?.phase)
    assertTrue(rig.screens.top === screen)
  }
}
