package com.kscho.way.domain.pickup

import com.kscho.way.domain.model.pickup.PickupOutcome
import com.kscho.way.domain.model.pickup.PickupRecord
import com.kscho.way.domain.model.place.Place

/**
 * 지난 픽업 기록. 디스크에 남으므로 TMAP 데이터를 오래 두지 않는다(TMAP 약관: 저장한 뒤 24시간 넘게 쓰지 못함).
 * 핀 자리 설명은 처음부터 앱 안 색인 문구만 남기고([of]), TMAP 장소는 픽업을 마친 지 [Place.TMAP_KEEP_MILLIS] 가 지나면 뺀다([withoutExpiredTmap]).
 */
object PickupRecords {
  const val MAX = 20

  fun of(state: PickupState, outcome: PickupOutcome, endedAtMillis: Long): PickupRecord =
    PickupRecord(
      id = state.id,
      passenger = state.plan.passenger,
      place = state.plan.place,
      pickupPoint = state.plan.pickupPoint.let { it.copy(description = it.description.durable) },
      boarded = outcome.boarded,
      pickupLocationChanges = outcome.pickupLocationChanges,
      waitedSeconds = outcome.waitedSeconds,
      endedAtMillis = endedAtMillis,
    )

  /** 픽업을 마친 지 [Place.TMAP_KEEP_MILLIS] 가 지난 기록에서 TMAP 장소를 뺀다. 핀 자리(운전자가 고른 좌표)와 동승자는 남는다. */
  fun withoutExpiredTmap(history: List<PickupRecord>, nowMillis: Long): List<PickupRecord> =
    history.map { record ->
      val expired = record.place?.fromTmap == true && nowMillis - record.endedAtMillis >= Place.TMAP_KEEP_MILLIS
      if (expired) record.copy(place = null) else record
    }

  fun add(history: List<PickupRecord>, record: PickupRecord, max: Int = MAX): List<PickupRecord> =
    (listOf(record) + history.filterNot { it.isSamePickupAs(record) }).take(max)

  private fun PickupRecord.isSamePickupAs(other: PickupRecord): Boolean =
    passenger.phone.filter(Char::isDigit) == other.passenger.phone.filter(Char::isDigit) &&
      pickupPoint.description.title == other.pickupPoint.description.title
}
