package com.kscho.way.presentation.map.tmap

import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 정차 금지 구간의 띠: 길을 따라 양쪽으로 [radiusMeters] 만큼 넓힌 면의 둘레. 앱 안 지도는 선 굵기를 줌에 맞춰 미터로 그리지만
 * TMAP 지도의 선 굵기는 화면 px 라서 면으로 그린다. 길 왼쪽을 따라간 뒤 끝에서 반원을 돌아 오른쪽을 거꾸로 오고, 시작에서 반원으로 닫는다.
 * 꺾이는 곳은 앞뒤 변의 법선 평균으로 잇되 반지름의 2배까지만 내민다. 구간은 수백 m 라 시작점 둘레의 평면으로 셈한다.
 */
internal fun zoneBand(path: List<LatLng>, radiusMeters: Double, capSteps: Int = 8): List<LatLng> {
  require(path.isNotEmpty()) { "빈 경로" }
  val origin = path.first()
  val points = ArrayList<Pair<Double, Double>>(path.size)
  for (p in path) {
    val xy = Geo.offsetMeters(origin, p)
    val last = points.lastOrNull()
    if (last == null || hypot(xy.first - last.first, xy.second - last.second) > MIN_STEP_METERS) points += xy
  }
  if (points.size < 2) return Geo.circle(origin, radiusMeters)

  // 각 변의 왼쪽 단위 법선(진행 방향을 왼쪽으로 90도 돌린 것)
  val normals =
    points.zipWithNext { a, b ->
      val dx = b.first - a.first
      val dy = b.second - a.second
      val len = hypot(dx, dy)
      Pair(-dy / len, dx / len)
    }
  val left = ArrayList<Pair<Double, Double>>(points.size)
  val right = ArrayList<Pair<Double, Double>>(points.size)
  for (i in points.indices) {
    val (nx, ny, reach) =
      when (i) {
        0 -> Triple(normals.first().first, normals.first().second, radiusMeters)
        points.lastIndex -> Triple(normals.last().first, normals.last().second, radiusMeters)
        else -> miter(normals[i - 1], normals[i], radiusMeters)
      }
    val (x, y) = points[i]
    left += Pair(x + nx * reach, y + ny * reach)
    right += Pair(x - nx * reach, y - ny * reach)
  }

  val ring = ArrayList<Pair<Double, Double>>(points.size * 2 + capSteps * 2)
  ring += left
  ring += cap(points.last(), normals.last(), radiusMeters, capSteps)
  ring += right.asReversed()
  val firstNormal = normals.first()
  ring += cap(points.first(), Pair(-firstNormal.first, -firstNormal.second), radiusMeters, capSteps)
  ring += left.first()
  return ring.map { (x, y) -> Geo.offset(origin, east = x, north = y) }
}

/** 두 변의 법선 평균 방향과 그 방향으로 내밀 길이(양쪽 변에서 반지름만큼 떨어지게, 2배까지) */
private fun miter(a: Pair<Double, Double>, b: Pair<Double, Double>, radius: Double): Triple<Double, Double, Double> {
  val mx = a.first + b.first
  val my = a.second + b.second
  val len = hypot(mx, my)
  if (len < 1e-9) return Triple(a.first, a.second, radius)
  val ux = mx / len
  val uy = my / len
  val cosHalf = ux * a.first + uy * a.second
  val reach = if (cosHalf <= 0.5) radius * 2 else radius / cosHalf
  return Triple(ux, uy, reach)
}

/** [center] 둘레로 [startNormal] 쪽에서 시계 방향으로 반 바퀴 돈 점들(양 끝은 빼고) */
private fun cap(center: Pair<Double, Double>, startNormal: Pair<Double, Double>, radius: Double, steps: Int): List<Pair<Double, Double>> {
  val start = atan2(startNormal.second, startNormal.first)
  return (1 until steps).map { k ->
    val a = start - Math.PI * k / steps
    Pair(center.first + radius * cos(a), center.second + radius * sin(a))
  }
}

private const val MIN_STEP_METERS = 0.01
