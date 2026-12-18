package com.kscho.way.auto.pickup

import com.kscho.way.auto.Fixtures
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PreparedPickupStoreTest {
  @get:Rule val folder = TemporaryFolder()

  private fun file() = File(folder.root, "prepared_pickup.json")

  @Test
  fun saved_pickup_survives_a_restart_withPassengerPlaceAndDestination() {
    PreparedPickupStore(file()).save(PickupCandidate.prepared(Fixtures.SEOYEON, Fixtures.VILLA, Fixtures.YONSEI))

    val again = PreparedPickupStore(file()).current.value

    assertEquals(PickupCandidate.Source.PREPARED, again?.source)
    assertEquals(Fixtures.SEOYEON, again?.passenger)
    assertEquals(Fixtures.VILLA, again?.place)
    assertEquals(Fixtures.VILLA.location, again?.point)
    assertEquals("신촌 XX 빌라", again?.pointTitle)
    assertEquals(Fixtures.YONSEI, again?.destination)
  }

  @Test
  fun clear_removesTheFile_andTheCurrentValue() {
    val store = PreparedPickupStore(file())
    store.save(PickupCandidate.prepared(Fixtures.SEOYEON, Fixtures.VILLA, null))

    store.clear()

    assertNull(store.current.value)
    assertFalse(file().exists())
    assertNull(PreparedPickupStore(file()).current.value)
  }

  @Test
  fun brokenFile_isTreatedAsNothingPrepared() {
    file().writeText("{ not json")

    assertNull(PreparedPickupStore(file()).current.value)
  }
}
