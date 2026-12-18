package com.kscho.way.auto.pickup

import com.kscho.way.data.fake.FakeWorld
import com.kscho.way.domain.model.contact.Contact
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.pickup.PickupRecord
import com.kscho.way.domain.model.place.Place

data class PickupCandidate(
  val source: Source,
  val passenger: Contact,
  val place: Place?,
  val point: LatLng,
  val pointTitle: String,
  val destination: Place? = null,
) {
  enum class Source {
    PREPARED,
    RECENT,
    DEMO,
  }

  companion object {
    fun prepared(passenger: Contact, place: Place, destination: Place?) =
      PickupCandidate(Source.PREPARED, passenger, place, place.location, place.name, destination)

    fun recent(record: PickupRecord) =
      PickupCandidate(Source.RECENT, record.passenger, record.place, record.pickupPoint.location, record.pickupPoint.description.title)

    fun demo(): PickupCandidate {
      val villa = FakeWorld.places.first { it.id == "villa" }
      val yonsei = FakeWorld.places.first { it.id == "yonsei" }
      return PickupCandidate(
        Source.DEMO,
        Contact("c-seoyeon", "이서연", "01000001234"),
        Place(villa.id, villa.name, villa.address, villa.location),
        FakeWorld.VILLA_ALLEY_ENTRANCE,
        "신촌 XX 빌라 골목 입구 앞",
        Place(yonsei.id, yonsei.name, yonsei.address, yonsei.location),
      )
    }
  }
}
