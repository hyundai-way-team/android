package com.kscho.way.auto.car

import com.kscho.way.auto.pickup.WayFormat
import com.kscho.way.domain.model.passenger.LocationSharing
import com.kscho.way.domain.model.passenger.PassengerStatus
import com.kscho.way.domain.pickup.PickupPhase
import com.kscho.way.domain.pickup.PickupPolicy
import com.kscho.way.domain.pickup.PickupState

enum class PickupAction(val label: String) {
  ARRIVED("도착했어요"),
  BOARDED("탑승 완료"),
  CALL("전화하기"),
  CANCEL("픽업 취소"),
  TO_DESTINATION("목적지 안내"),
  FINISH("끝내기"),
}

data class PickupCard(
  val phase: PickupPhase,
  val title: String,
  val lines: List<Line>,
  val actions: List<PickupAction>,
  val stripAction: PickupAction?,
) {
  data class Line(val title: String, val text: String, val note: String? = null)

  val layout: Pair<String, List<String>>
    get() = title to lines.map { it.title }
}

object PickupCards {
  fun of(state: PickupState): PickupCard {
    val name = state.plan.passenger.callName
    val point = PickupCard.Line(state.plan.pickupPoint.description.title, "픽업 위치")
    val passenger = PickupCard.Line("$name 님", passengerLine(state.passenger))
    return when (state.phase) {
      PickupPhase.DRIVING ->
        PickupCard(
          phase = state.phase,
          title = "$name 님 픽업",
          lines = listOf(driving(state), passenger, point),
          actions = listOf(PickupAction.ARRIVED, PickupAction.BOARDED),
          stripAction = PickupAction.CANCEL,
        )
      PickupPhase.WAITING ->
        PickupCard(
          phase = state.phase,
          title = "$name 님 픽업",
          lines = listOf(waiting(state), passenger, point),
          actions = if (state.callOffered) listOf(PickupAction.CALL, PickupAction.BOARDED) else listOf(PickupAction.BOARDED),
          stripAction = PickupAction.CANCEL,
        )
      PickupPhase.BOARDED -> {
        val destination = state.plan.destination
        val boarded = "$name 님이 탑승했어요"
        PickupCard(
          phase = state.phase,
          title = "탑승 완료",
          lines =
            if (destination != null) {
              listOf(
                PickupCard.Line(boarded, if (state.nextCanceled) "안내를 마쳤어요" else "곧 목적지 안내로 이어 가요"),
                PickupCard.Line("목적지 · ${destination.name}", state.destinationArrivalAtMillis?.let { "${WayFormat.clock(it)} 도착 예정" } ?: destination.address),
              )
            } else {
              listOf(PickupCard.Line(boarded, "곧 픽업을 마쳐요"), PickupCard.Line("목적지 없음", "안내를 마쳤어요"))
            },
          actions = if (destination != null && !state.nextCanceled) listOf(PickupAction.TO_DESTINATION, PickupAction.FINISH) else listOf(PickupAction.FINISH),
          stripAction = null,
        )
      }
    }
  }

  fun passengerLine(status: PassengerStatus): String {
    val walk = status.walk
    val base =
      when {
        walk != null -> "걸어오는 중 · 도보 ${WayFormat.duration(walk.seconds)}"
        status.sharing == LocationSharing.SHARING -> "위치를 공유하고 있어요"
        status.sharing == LocationSharing.DECLINED -> "링크를 확인했어요 · 위치는 공유하지 않아요"
        status.sharing == LocationSharing.ENDED -> "위치 공유가 끝났어요"
        status.linkOpened -> "링크를 확인했어요"
        else -> "아직 링크를 열지 않았어요"
      }
    return if (status.late) "$base · 조금 늦는대요" else base
  }

  private fun driving(state: PickupState): PickupCard.Line {
    val seconds = state.remainingSeconds
    val eta = "${WayFormat.clock(state.arrivalAtMillis)} 도착 예정"
    val note = if (state.carLocation == null) "위치를 아직 받지 못했어요. 도착하면 '도착했어요'를 눌러 주세요" else null
    return PickupCard.Line("픽업 위치로 가는 중", if (seconds == null) eta else "${WayFormat.duration(seconds)} · $eta", note)
  }

  private fun waiting(state: PickupState): PickupCard.Line {
    val until = (state.arrivedAtMillis ?: state.arrivalAtMillis) + PickupPolicy.WAIT_SECONDS * 1000L
    return PickupCard.Line("픽업 위치에 도착했어요", "${WayFormat.clockWithSeconds(until)} 까지 기다려요")
  }
}

class RefreshPolicy(private val minIntervalMillis: Long = MIN_INTERVAL_MILLIS) {
  fun waitMillis(shown: PickupCard?, next: PickupCard, shownAtMillis: Long, nowMillis: Long): Long? =
    when {
      shown == null || next.phase != shown.phase -> 0L
      next == shown -> null
      else -> (shownAtMillis + minIntervalMillis - nowMillis).coerceAtLeast(0L)
    }

  companion object {
    const val MIN_INTERVAL_MILLIS = 10_000L
  }
}
