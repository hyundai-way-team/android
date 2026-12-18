package com.kscho.way.auto.car

import com.kscho.way.auto.Fixtures
import com.kscho.way.data.phone.location.PhoneLocationSource
import com.kscho.way.domain.model.geo.LatLng
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class CarLocationTest {
  private var now = 0L
  private val phone =
    object : PhoneLocationSource {
      var here: LatLng? = Fixtures.CAR
      override val last: LatLng?
        get() = here

      override suspend fun current() = here
    }
  private val location = CarLocation(phone) { now }

  @Test
  fun withoutTheCar_itIsThePhone() = runTest {
    assertEquals(Fixtures.CAR, location.current())
    assertEquals(Fixtures.CAR, location.last)
  }

  @Test
  fun aRecentCarFix_winsOverThePhone() = runTest {
    location.onCarFix(Fixtures.ALLEY)
    now += 9_000

    assertEquals(Fixtures.ALLEY, location.current())
    assertEquals(Fixtures.ALLEY, location.last)
  }

  @Test
  fun anOldCarFix_fallsBackToThePhone() = runTest {
    location.onCarFix(Fixtures.ALLEY)
    now += 10_001

    assertEquals(Fixtures.CAR, location.current())
  }
}
