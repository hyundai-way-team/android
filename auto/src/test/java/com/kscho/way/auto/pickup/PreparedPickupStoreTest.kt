package com.kscho.way.auto.pickup

import com.kscho.way.auto.Fixtures
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.place.Place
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

  @Test
  fun aTmapPlace_isKeptForADay_thenDroppedWhenTheAppStarts() {
    val station = Place("tmap:1102539", "신촌역[2호선]", "서울 마포구 노고산동", LatLng(37.5552756, 126.9367251))
    val savedAt = Fixtures.AT_0900
    PreparedPickupStore(file(), clock = { savedAt }).save(PickupCandidate.prepared(Fixtures.SEOYEON, station, Fixtures.YONSEI))

    assertEquals(station, PreparedPickupStore(file(), clock = { savedAt + Place.TMAP_KEEP_MILLIS - 1 }).current.value?.place)

    assertNull(PreparedPickupStore(file(), clock = { savedAt + Place.TMAP_KEEP_MILLIS }).current.value)
    assertFalse(file().exists())
  }

  @Test
  fun aTmapDestination_isDroppedAfterADay_andThePickupStays() {
    val station = Place("tmap:1102539", "신촌역[2호선]", "서울 마포구 노고산동", LatLng(37.5552756, 126.9367251))
    val savedAt = Fixtures.AT_0900
    PreparedPickupStore(file(), clock = { savedAt }).save(PickupCandidate.prepared(Fixtures.SEOYEON, Fixtures.VILLA, station))

    val later = PreparedPickupStore(file(), clock = { savedAt + Place.TMAP_KEEP_MILLIS }).current.value
    assertEquals(Fixtures.VILLA, later?.place)
    assertNull(later?.destination)
    assertFalse(file().readText().contains("tmap:"))
  }

  @Test
  fun placesFromTheOfflineIndex_doNotExpire() {
    PreparedPickupStore(file(), clock = { Fixtures.AT_0900 }).save(PickupCandidate.prepared(Fixtures.SEOYEON, Fixtures.VILLA, Fixtures.YONSEI))

    val muchLater = PreparedPickupStore(file(), clock = { Fixtures.AT_0900 + 30 * Place.TMAP_KEEP_MILLIS }).current.value
    assertEquals(Fixtures.VILLA, muchLater?.place)
    assertEquals(Fixtures.YONSEI, muchLater?.destination)
  }
}
