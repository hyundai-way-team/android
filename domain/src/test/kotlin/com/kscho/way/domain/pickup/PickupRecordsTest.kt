package com.kscho.way.domain.pickup

import com.kscho.way.domain.model.contact.Contact
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.pickup.BoardingSource
import com.kscho.way.domain.model.pickup.PickupOutcome
import com.kscho.way.domain.model.pickup.PickupRecord
import com.kscho.way.domain.model.place.LocationDescription
import com.kscho.way.domain.model.place.Place
import org.junit.Assert.assertEquals
import org.junit.Test

class PickupRecordsTest {
  private val outcome = PickupOutcome(boarded = true, boardedAtMillis = 900L, waitedSeconds = 38, pickupLocationChanges = 0, boardingSource = BoardingSource.DOOR)

  private fun record(id: String, passenger: Contact = Fixtures.seoyeon, title: String = "신촌 XX 빌라 골목 입구 앞") =
    PickupRecords.of(Fixtures.state().copy(id = id), outcome, endedAtMillis = 1_000L).let {
      it.copy(passenger = passenger, pickupPoint = it.pickupPoint.copy(description = LocationDescription(title, "신촌로 · 도로 북쪽 인도")))
    }

  @Test
  fun of_keepsWhoAndWhereFromPlan() {
    val r = PickupRecords.of(Fixtures.state(), outcome, endedAtMillis = 1_000L)
    assertEquals("p1", r.id)
    assertEquals(Fixtures.seoyeon, r.passenger)
    assertEquals(Fixtures.plan().pickupPoint, r.pickupPoint)
    assertEquals(38, r.waitedSeconds)
    assertEquals(1_000L, r.endedAtMillis)
  }

  @Test
  fun add_samePersonSamePlace_keepsOnlyNewest() {
    val old = record("old")
    val other = record("other", passenger = Contact("c2", "김민준", "01000005678"))
    val elsewhere = record("elsewhere", title = "현대백화점 신촌점 정문 앞")
    val again = record("again", passenger = Fixtures.seoyeon.copy(phone = "010-0000-1234"))

    val result = PickupRecords.add(listOf(old, other, elsewhere), again)

    assertEquals(listOf("again", "other", "elsewhere"), result.map(PickupRecord::id))
  }

  @Test
  fun add_keepsAtMostMax() {
    val many = (1..5).map { record("r$it", title = "장소 $it") }
    assertEquals(listOf("new", "r1", "r2"), PickupRecords.add(many, record("new"), max = 3).map(PickupRecord::id))
  }

  @Test
  fun of_keepsOnlyTheOfflineWording_whenThePinWasDescribedWithTmap() {
    val offline = LocationDescription(LocationDescription.UNNAMED_TITLE, "큰길에서 떨어진 곳")
    val shown = LocationDescription("신촌역(2호선) 앞", "마포구 신촌로 지하 90", withoutTmap = offline)
    val state = Fixtures.state().let { it.copy(plan = it.plan.copy(pickupPoint = it.plan.pickupPoint.copy(description = shown))) }

    val r = PickupRecords.of(state, outcome, endedAtMillis = 1_000L)

    assertEquals(offline, r.pickupPoint.description)
    assertEquals(state.plan.pickupPoint.location, r.pickupPoint.location)
  }

  @Test
  fun withoutExpiredTmap_dropsTmapPlaces_aDayAfterThePickupEnded_only() {
    val tmapPlace = Place("tmap:1102539", "신촌역[2호선]", "서울 마포구 노고산동", LatLng(37.5552756, 126.9367251))
    val day = Place.TMAP_KEEP_MILLIS
    val fresh = record("fresh").copy(place = tmapPlace, endedAtMillis = 10 * day)
    val old = record("old").copy(place = tmapPlace, endedAtMillis = 9 * day)
    val offline = record("offline").copy(endedAtMillis = 0L)

    val kept = PickupRecords.withoutExpiredTmap(listOf(fresh, old, offline), nowMillis = 10 * day)

    assertEquals(listOf(fresh, old.copy(place = null), offline), kept)
    assertEquals(old.pickupPoint, kept[1].pickupPoint)
    assertEquals(listOf(fresh, old, offline), PickupRecords.withoutExpiredTmap(listOf(fresh, old, offline), nowMillis = 10 * day - 1))
  }
}
