package com.kscho.way.data.tmap.route

import com.kscho.way.data.tmap.TmapTurn
import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.TurnInstruction
import com.kscho.way.domain.model.route.TurnKind
import kotlin.math.hypot
import kotlin.math.roundToInt

/** 경로선 위 차의 자리. [alongMeters] 는 경로 시작에서 차를 경로선에 내린 점까지의 길이, [offMeters] 는 차와 경로선 사이 거리다. */
data class RoutePosition(val alongMeters: Double, val offMeters: Double)

/** 꼭짓점마다 시작에서의 길이를 미리 재 둔 경로선. 차를 경로선에 내리고(투영) 남은 길이를 잰다. */
class RouteLine(val path: List<LatLng>) {
  private val cumulative = DoubleArray(path.size)

  init {
    require(path.isNotEmpty()) { "빈 경로" }
    for (i in 1 until path.size) cumulative[i] = cumulative[i - 1] + Geo.distanceMeters(path[i - 1], path[i])
  }

  val lengthMeters: Double
    get() = cumulative.last()

  /** 꼭짓점 [index] 까지의 길이. */
  fun alongAt(index: Int): Double = cumulative[index.coerceIn(0, cumulative.lastIndex)]

  fun remainingMeters(position: RoutePosition): Double = (lengthMeters - position.alongMeters).coerceAtLeast(0.0)

  /** 가장 가까운 구간에 내린 점. 거리가 같으면 앞 구간을 고른다. 구간 안에서는 평면으로 셈한다(수백 m 구간에서 오차는 무시할 만하다). */
  fun locate(here: LatLng): RoutePosition {
    if (path.size == 1) return RoutePosition(0.0, Geo.distanceMeters(here, path[0]))
    var best = RoutePosition(0.0, Double.POSITIVE_INFINITY)
    for (i in 0 until path.lastIndex) {
      val (bx, by) = Geo.offsetMeters(path[i], path[i + 1])
      val (px, py) = Geo.offsetMeters(path[i], here)
      val length2 = bx * bx + by * by
      val t = if (length2 == 0.0) 0.0 else ((px * bx + py * by) / length2).coerceIn(0.0, 1.0)
      val off = hypot(px - t * bx, py - t * by)
      if (off < best.offMeters) best = RoutePosition(cumulative[i] + t * (cumulative[i + 1] - cumulative[i]), off)
    }
    return best
  }
}

/** 차 앞에 있는 다음 안내점을 찾는다. 화면의 회전 안내 카드(TurnCard)에 그대로 들어간다. */
object TurnGuide {
  /** 안내점에 이만큼 다가오면 지난 것으로 보고 그다음 안내점을 보여 준다. */
  const val PASSED_METERS = 5.0

  /** 도착(목적지) turnType. */
  const val DESTINATION = 201

  /**
   * [position] 보다 앞에 있는 첫 안내점. 남은 안내점이 도착뿐이면 "직진"으로 바꾸고 도로 이름은 마지막으로 꺾어 들어간 길을 쓴다.
   * 도착까지 지났으면 null 이다.
   */
  fun next(line: RouteLine, turns: List<TmapTurn>, position: RoutePosition): TurnInstruction? {
    var road = ""
    for (turn in turns.sortedBy { it.pathIndex }) {
      val ahead = line.alongAt(turn.pathIndex) - position.alongMeters
      if (ahead > PASSED_METERS) {
        val meters = ahead.roundToInt()
        return if (turn.turnType == DESTINATION) TurnInstruction(TurnKind.STRAIGHT, meters, road) else TurnInstruction(turn.kind, meters, turn.road)
      }
      if (turn.road.isNotEmpty()) road = turn.road
    }
    return null
  }
}
