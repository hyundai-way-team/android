package com.kscho.way.auto

import com.kscho.way.domain.model.base.ApiState
import com.kscho.way.domain.model.base.FailState
import com.kscho.way.domain.model.contact.Contact
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.passenger.PassengerStatus
import com.kscho.way.domain.model.pickup.CreatedPickup
import com.kscho.way.domain.model.pickup.PickupOutcome
import com.kscho.way.domain.model.pickup.PickupPlan
import com.kscho.way.domain.model.pickup.PickupPoint
import com.kscho.way.domain.model.pickup.PickupRecord
import com.kscho.way.domain.model.place.LocationDescription
import com.kscho.way.domain.model.place.Place
import com.kscho.way.domain.model.restriction.RestrictedZone
import com.kscho.way.domain.model.restriction.StopRestriction
import com.kscho.way.domain.model.route.RoutePreview
import com.kscho.way.domain.model.vehicle.MyVehicle
import com.kscho.way.domain.repository.history.PickupHistoryRepository
import com.kscho.way.domain.repository.pickup.PickupRepository
import com.kscho.way.domain.repository.place.PlaceRepository
import com.kscho.way.domain.repository.restriction.StopRestrictionRepository
import com.kscho.way.domain.repository.vehicle.VehicleProfileRepository
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.yield
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

object Fixtures {
  val AT_0900: Long = ZonedDateTime.of(2026, 12, 18, 9, 0, 0, 0, ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli()

  val SEOYEON = Contact("c-seoyeon", "이서연", "01000001234")
  val MINJUN = Contact("c-minjun", "김민준", "01000005678")

  val ALLEY = LatLng(37.556700, 126.942000)
  val CAR = LatLng(37.557300, 126.951000)
  val VILLA = Place("villa", "신촌 XX 빌라", "서울 서대문구 신촌로 25길 12", LatLng(37.557060, 126.942000))
  val YONSEI = Place("yonsei", "연세대학교 정문", "서울 서대문구 연세로 50", LatLng(37.560150, 126.936850))
  val VEHICLE = MyVehicle("흰색 아반떼", "12가 3456", "김도윤")

  val POINT = PickupPoint(ALLEY, LocationDescription("신촌 XX 빌라 골목 입구 앞", "신촌로 · 도로 북쪽 인도"), 40)

  fun plan(destination: Place? = YONSEI) =
    PickupPlan(SEOYEON, VILLA, POINT, StopRestriction.NotFound, RoutePreview(2_100, 600), VEHICLE, destination)

  fun record(id: String, passenger: Contact, endedAtMillis: Long) =
    PickupRecord(id, passenger, VILLA, POINT, boarded = true, pickupLocationChanges = 0, waitedSeconds = 30, endedAtMillis = endedAtMillis)

  fun zoneAt(location: LatLng) = RestrictedZone("z1", "신촌로 버스정류장", "버스정류장 앞 10m 상시 정차 금지", listOf(location, LatLng(location.latitude, location.longitude + 0.0001)))
}

class FakePickups : PickupRepository {
  val passenger = MutableStateFlow(PassengerStatus())
  val created = mutableListOf<PickupPlan>()
  val completed = mutableListOf<PickupOutcome>()
  var failCreate = false

  override suspend fun create(plan: PickupPlan, arrivalAtMillis: Long): ApiState<CreatedPickup> {
    if (failCreate) return ApiState.Fail(FailState(503, "서버 점검 중"))
    created += plan
    return ApiState.Success(CreatedPickup("p-${created.size}", "https://way.test/p/${created.size}"))
  }

  override fun passengerStatus(pickupId: String): Flow<PassengerStatus> = passenger

  override suspend fun reportDriver(pickupId: String, location: LatLng?, remainingSeconds: Int, remainingMeters: Int, arrivalAtMillis: Long) = ApiState.Success(Unit)

  override suspend fun notifyEtaChanged(pickupId: String, previousArrivalAtMillis: Long, arrivalAtMillis: Long) = ApiState.Success(Unit)

  override suspend fun notifyArrivingSoon(pickupId: String, arrivalAtMillis: Long) = ApiState.Success(Unit)

  override suspend fun reportArrived(pickupId: String, arrivedAtMillis: Long, waitSeconds: Int) = ApiState.Success(Unit)

  override suspend fun complete(pickupId: String, outcome: PickupOutcome): ApiState<Unit> {
    completed += outcome
    return ApiState.Success(Unit)
  }
}

class FakeHistory(var records: List<PickupRecord> = emptyList()) : PickupHistoryRepository {
  val saved = mutableListOf<PickupRecord>()

  override suspend fun recent(limit: Int): List<PickupRecord> = records.sortedByDescending { it.endedAtMillis }.take(limit)

  override suspend fun save(record: PickupRecord) {
    saved += record
  }
}

class FakePlaces : PlaceRepository {
  override suspend fun search(query: String): List<Place> = listOf(Fixtures.VILLA, Fixtures.YONSEI).filter { it.name.contains(query) }

  override suspend fun describe(location: LatLng) = LocationDescription("신촌 XX 빌라 골목 입구 앞", "신촌로 · 도로 북쪽 인도")
}

class FakeRestrictions(var zones: List<RestrictedZone> = emptyList()) : StopRestrictionRepository {
  var fail = false

  var gate: CompletableDeferred<Unit>? = null

  override suspend fun zonesNear(location: LatLng, radiusMeters: Int): ApiState<List<RestrictedZone>> {
    yield()
    gate?.await()
    return if (fail) ApiState.Fail(FailState(500, "정차 구간 서버 오류")) else ApiState.Success(zones)
  }
}

class FakeVehicles : VehicleProfileRepository {
  override suspend fun myVehicle() = Fixtures.VEHICLE
}
