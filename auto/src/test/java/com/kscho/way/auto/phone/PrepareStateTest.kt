package com.kscho.way.auto.phone

import com.kscho.way.auto.Fixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PrepareStateTest {
  private val chosen = PrepareState(passenger = Fixtures.SEOYEON, query = Fixtures.VILLA.name, place = Fixtures.VILLA, checkError = "서버 오류")

  @Test
  fun editingTheSearchAfterChoosing_dropsThePlaceAndItsVerdict() {
    val edited = chosen.typing("신촌 XX")

    assertEquals("신촌 XX", edited.query)
    assertNull(edited.place)
    assertNull(edited.checkError)
    assertFalse(edited.canSave)
  }

  @Test
  fun theSameTextAsTheChosenPlace_keepsIt() {
    assertEquals(Fixtures.VILLA, chosen.typing(Fixtures.VILLA.name).place)
  }

  @Test
  fun editingTheDestinationAfterChoosing_dropsIt() {
    val withDestination = chosen.copy(destinationQuery = Fixtures.YONSEI.name, destination = Fixtures.YONSEI)

    assertNull(withDestination.typingDestination("연세대").destination)
    assertEquals(Fixtures.YONSEI, withDestination.typingDestination(Fixtures.YONSEI.name).destination)
  }
}
