package com.kscho.way.auto.car

import android.content.Intent
import com.kscho.way.auto.Fixtures
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CarNavigationHandoffTest {
  private val rig = CarRig(attachToCar = false)

  @After
  fun tearDown() = rig.close()

  @Test
  fun withoutADestination_whileOnTheCar_nothingOpensOnThePhone() {
    rig.handoff.attach(rig.car)

    assertFalse(rig.handoff.openMaps())

    assertNull(shadowOf(rig.app).nextStartedActivity)
    assertTrue(rig.car.startCarAppIntents.isEmpty())
  }

  @Test
  fun withoutTheCar_theDefaultMapAppOpensOnThePhone() {
    assertTrue(rig.handoff.openMaps())

    val opened = shadowOf(rig.app).nextStartedActivity
    assertEquals(Intent.ACTION_MAIN, opened.action)
    assertTrue(opened.selector!!.hasCategory(Intent.CATEGORY_APP_MAPS))
  }

  @Test
  fun aDestination_whileOnTheCar_goesToTheCarsNavigationApp() {
    rig.handoff.attach(rig.car)

    assertTrue(rig.handoff.navigateTo(Fixtures.YONSEI.location, Fixtures.YONSEI.name))

    assertNull(shadowOf(rig.app).nextStartedActivity)
    assertTrue(rig.car.startCarAppIntents.single().dataString!!.startsWith("geo:37.56015,126.93685"))
  }
}
