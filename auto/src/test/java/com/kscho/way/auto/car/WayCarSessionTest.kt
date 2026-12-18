package com.kscho.way.auto.car

import android.Manifest
import android.content.Intent
import androidx.car.app.CarContext
import androidx.car.app.testing.SessionController
import androidx.lifecycle.Lifecycle
import com.kscho.way.auto.Fixtures
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class WayCarSessionTest {
  private val rig = CarRig(attachToCar = false)

  @After
  fun tearDown() = rig.close()

  @Test
  fun withoutAPickup_theCarOpensOnHome() {
    SessionController(WayCarSession(rig.deps), rig.car, Intent()).moveToState(Lifecycle.State.CREATED)

    assertTrue(rig.screens.top is HomeScreen)
  }

  @Test
  fun aPickupStartedOnThePhone_opensOnThePickupScreen_withHomeBehindIt() {
    rig.startPickup()

    SessionController(WayCarSession(rig.deps), rig.car, Intent()).moveToState(Lifecycle.State.CREATED)

    assertTrue(rig.screens.top is PickupScreen)
    assertTrue(rig.screens.screensPushed.first() is HomeScreen)
  }

  @Test
  fun withLocationPermission_aHostWithoutCarSensors_stillOpensHome() = runTest {
    shadowOf(rig.app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    SessionController(WayCarSession(rig.deps), rig.car, Intent()).moveToState(Lifecycle.State.CREATED)

    assertTrue(rig.screens.top is HomeScreen)
    assertEquals(Fixtures.CAR, rig.carLocation.current())
  }

  @Test
  fun whileConnected_navigationIsHandedToTheCar() {
    SessionController(WayCarSession(rig.deps), rig.car, Intent()).moveToState(Lifecycle.State.CREATED)

    rig.handoff.navigateTo(Fixtures.ALLEY, "신촌 XX 빌라 골목 입구 앞")

    assertEquals(CarContext.ACTION_NAVIGATE, rig.car.startCarAppIntents.single().action)
  }
}
