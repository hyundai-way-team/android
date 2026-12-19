package com.kscho.way.domain.model.route

import com.kscho.way.domain.model.geo.LatLng

/** 픽업 위치까지의 길. [fromTmap] 이면 거리, 시간, [path] 가 TMAP 경로라서 지도에 TMAP 출처를 적는다. */
data class RoutePreview(val distanceMeters: Int, val durationSeconds: Int, val path: List<LatLng> = emptyList(), val fromTmap: Boolean = false)

sealed interface NavEvent {
  data class Progress(val location: LatLng?, val remainingSeconds: Int, val remainingMeters: Int, val arrivalAtMillis: Long) : NavEvent

  data class Arrived(val atMillis: Long) : NavEvent

  data class Turn(val instruction: TurnInstruction) : NavEvent

  /**
   * 가는 길에 경로선이 바뀌었다(길을 벗어나 다시 찾았거나, 출발 뒤 처음 받은 경로). 화면은 이 [path] 를 남은 길로 그리고,
   * [fromTmap] 이면 지도에 TMAP 출처를 적는다.
   */
  data class Rerouted(val path: List<LatLng>, val fromTmap: Boolean = false) : NavEvent
}

data class TurnInstruction(val kind: TurnKind, val distanceMeters: Int, val road: String)

enum class TurnKind(val label: String) {
  STRAIGHT("직진"),
  RIGHT("우회전"),
  LEFT("좌회전"),
  KEEP_RIGHT("오른쪽 방향"),
  KEEP_LEFT("왼쪽 방향"),
  U_TURN("유턴"),
  OTHER("안내"),
}
