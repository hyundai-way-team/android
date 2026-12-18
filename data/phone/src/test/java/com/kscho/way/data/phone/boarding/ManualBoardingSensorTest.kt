package com.kscho.way.data.phone.boarding

import org.junit.Assert.assertEquals
import org.junit.Test

class ManualBoardingSensorTest {
  @Test
  fun phoneHasNoDoorSensor() {
    assertEquals(false, ManualBoardingSensor().available.value)
  }
}
