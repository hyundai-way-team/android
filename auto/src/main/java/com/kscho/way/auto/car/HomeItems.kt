package com.kscho.way.auto.car

import com.kscho.way.auto.pickup.PickupCandidate
import com.kscho.way.auto.pickup.WayFormat
import com.kscho.way.domain.model.pickup.PickupRecord
import com.kscho.way.domain.pickup.PickupPhase
import com.kscho.way.domain.pickup.PickupState

sealed interface HomeItem {
  val title: String
  val text: String

  data class Active(override val title: String, override val text: String) : HomeItem

  data class Start(val candidate: PickupCandidate, override val title: String, override val text: String) : HomeItem

  data object VehicleMissing : HomeItem {
    override val title = "내 차 정보가 필요해요"
    override val text = "차를 세운 뒤 휴대폰 WAY 앱의 '내 차'에 저장해 주세요"
  }

  data object LocationPermission : HomeItem {
    override val title = "정확한 위치 권한이 필요해요"
    override val text = "차를 세운 뒤 누르면 휴대폰에서 허용할 수 있어요"
  }
}

object HomeItems {
  const val MAX = 6

  fun of(
    active: PickupState?,
    prepared: PickupCandidate?,
    demo: PickupCandidate?,
    recent: List<PickupRecord>,
    needsLocation: Boolean,
    needsVehicle: Boolean = false,
  ): List<HomeItem> {
    val items = mutableListOf<HomeItem>()
    if (needsLocation) items += HomeItem.LocationPermission
    if (needsVehicle && active == null) items += HomeItem.VehicleMissing
    if (active != null) {
      items += HomeItem.Active("${active.plan.passenger.callName} 님 픽업 중", phase(active.phase))
      return items
    }
    prepared?.let { items += start(it, "휴대폰에서 준비한 픽업" + (it.destination?.let { d -> " · 목적지 ${d.name}" } ?: "")) }
    demo?.let { items += start(it, "시연용 픽업 · 모의 주행") }
    recent.forEach { items += start(PickupCandidate.recent(it), "지난 픽업 · ${WayFormat.day(it.endedAtMillis)}") }
    return items.take(MAX)
  }

  private fun start(candidate: PickupCandidate, text: String) = HomeItem.Start(candidate, "${candidate.passenger.callName} 님 · ${candidate.pointTitle}", text)

  private fun phase(phase: PickupPhase): String =
    when (phase) {
      PickupPhase.DRIVING -> "픽업 위치로 가는 중"
      PickupPhase.WAITING -> "픽업 위치에서 기다리는 중"
      PickupPhase.BOARDED -> "탑승 완료"
    }
}
