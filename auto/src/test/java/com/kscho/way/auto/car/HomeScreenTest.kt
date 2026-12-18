package com.kscho.way.auto.car

import android.Manifest
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.testing.ScreenController
import androidx.lifecycle.Lifecycle
import com.kscho.way.auto.Fixtures
import com.kscho.way.auto.Fixtures.AT_0900
import com.kscho.way.auto.pickup.PickupCandidate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class HomeScreenTest {
  private val day = 24 * 60 * 60 * 1000L
  private var rig = CarRig()

  @After
  fun tearDown() = rig.close()

  private fun show(): Pair<ScreenController, List<Row>> {
    val controller = ScreenController(HomeScreen(rig.car, rig.deps)).moveToState(Lifecycle.State.RESUMED)
    rig.idle()
    val template = controller.templatesReturned.last() as ListTemplate
    return controller to template.singleList!!.items.map { it as Row }
  }

  @Test
  fun listsThePreparedPickupFirst_thenRecentPickupsNewestFirst() {
    rig.prepared.save(PickupCandidate.prepared(Fixtures.MINJUN, Fixtures.VILLA, Fixtures.YONSEI))
    rig.history.records = listOf(Fixtures.record("old", Fixtures.MINJUN, AT_0900 - 5 * day), Fixtures.record("new", Fixtures.SEOYEON, AT_0900 - day))

    val (_, rows) = show()

    assertEquals(listOf("민준 님 · 신촌 XX 빌라", "서연 님 · 신촌 XX 빌라 골목 입구 앞", "민준 님 · 신촌 XX 빌라 골목 입구 앞"), rows.map { it.title.toString() })
    assertEquals("휴대폰에서 준비한 픽업 · 목적지 연세대학교 정문", rows[0].texts.single().toString())
  }

  @Test
  fun demoMode_offersTheDemoPickup() {
    rig.close()
    rig = CarRig(demo = PickupCandidate.demo())

    val (_, rows) = show()

    assertEquals("서연 님 · 신촌 XX 빌라 골목 입구 앞", rows.single().title.toString())
    assertEquals("시연용 픽업 · 모의 주행", rows.single().texts.single().toString())
  }

  @Test
  fun tappingAPickup_opensTheStartConfirmation() {
    rig.prepared.save(PickupCandidate.prepared(Fixtures.SEOYEON, Fixtures.VILLA, null))
    val (_, rows) = show()

    rows.first().click()

    val confirm = rig.screens.screensPushed.last()
    assertTrue(confirm is ConfirmScreen)
  }

  @Test
  fun whileAPickupRuns_itIsTheOnlyRow_andOpensThePickupScreen() {
    rig.prepared.save(PickupCandidate.prepared(Fixtures.MINJUN, Fixtures.VILLA, null))
    rig.startPickup()

    val (_, rows) = show()
    rows.single().click()

    assertEquals("서연 님 픽업 중", rows.single().title.toString())
    assertTrue(rig.screens.screensPushed.last() is PickupScreen)
  }

  @Test
  fun noPickups_showsHowToPrepareOne() {
    val controller = ScreenController(HomeScreen(rig.car, rig.deps)).moveToState(Lifecycle.State.RESUMED)
    rig.idle()

    val list = (controller.templatesReturned.last() as ListTemplate).singleList!!
    assertTrue(list.items.isEmpty())
    assertEquals("차를 세운 뒤 휴대폰의 WAY 앱에서 픽업을 준비해 주세요", list.noItemsMessage.toString())
  }

  @Test
  fun savingMyCarOnThePhone_removesTheReminderAtOnce() {
    rig.vehicle.value = null
    val (controller, rows) = show()
    assertEquals("내 차 정보가 필요해요", rows.first().title.toString())
    assertTrue(rows.first().onClickDelegate == null)

    rig.vehicle.value = Fixtures.VEHICLE
    rig.idle()

    val list = (controller.templatesReturned.last() as ListTemplate).singleList!!
    assertTrue(list.items.none { (it as Row).title.toString() == "내 차 정보가 필요해요" })
  }

  @Test
  fun missingLocationPermission_isAskedOnlyWhileParked() {
    rig.close()
    rig = CarRig(needsLocation = true)

    val (_, rows) = show()
    rows.first().click()

    assertTrue(rows.first().onClickDelegate!!.isParkedOnly)
    assertEquals(
      listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
      rig.car.lastPermissionRequestInfo!!.permissionsRequested,
    )
  }
}
