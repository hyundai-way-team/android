package com.kscho.way.data.tmap.route

import com.kscho.way.data.tmap.TmapTurn
import com.kscho.way.data.tmap.turnKindOf
import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.TurnInstruction
import com.kscho.way.domain.model.route.TurnKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TurnGuideTest {
  // 북쪽 300m → 동쪽 200m → 북쪽 100m 로 가는 ㄱ자 길
  private val start = LatLng(37.5, 127.0)
  private val right = Geo.offset(start, east = 0.0, north = 300.0)
  private val left = Geo.offset(right, east = 200.0, north = 0.0)
  private val end = Geo.offset(left, east = 0.0, north = 100.0)
  private val line = RouteLine(listOf(start, right, left, end))
  private val turns =
    listOf(
      TmapTurn(right, 1, 13, turnKindOf(13), "우회전", "세종대로"),
      TmapTurn(left, 2, 12, turnKindOf(12), "좌회전", "을지로"),
      TmapTurn(end, 3, 201, turnKindOf(201), "도착", ""),
    )

  private fun at(alongMeters: Double) = RoutePosition(alongMeters, 0.0)

  @Test
  fun line_measuresItsLength_andEachVertex() {
    assertEquals(600.0, line.lengthMeters, 0.5)
    assertEquals(0.0, line.alongAt(0), 0.0)
    assertEquals(300.0, line.alongAt(1), 0.5)
    assertEquals(500.0, line.alongAt(2), 0.5)
    assertEquals(line.lengthMeters, line.alongAt(99), 0.0)
  }

  @Test
  fun locate_dropsTheCarOntoTheNearestSegment() {
    val beside = line.locate(Geo.offset(start, east = 10.0, north = 100.0))
    assertEquals(100.0, beside.alongMeters, 0.5)
    assertEquals(10.0, beside.offMeters, 0.5)

    val second = line.locate(Geo.offset(right, east = 50.0, north = -20.0))
    assertEquals(350.0, second.alongMeters, 0.5)
    assertEquals(20.0, second.offMeters, 0.5)
    assertEquals(250.0, line.remainingMeters(second), 0.5)
  }

  @Test
  fun locate_beyondEitherEnd_staysAtThatEnd() {
    val before = line.locate(Geo.offset(start, east = 0.0, north = -30.0))
    assertEquals(0.0, before.alongMeters, 0.01)
    assertEquals(30.0, before.offMeters, 0.5)

    val after = line.locate(Geo.offset(end, east = 0.0, north = 30.0))
    assertEquals(line.lengthMeters, after.alongMeters, 0.01)
    assertEquals(0.0, line.remainingMeters(after), 0.01)
  }

  @Test
  fun locate_onAOnePointLine_isTheDistanceToThatPoint() {
    val position = RouteLine(listOf(start)).locate(right)
    assertEquals(0.0, position.alongMeters, 0.0)
    assertEquals(300.0, position.offMeters, 0.5)
  }

  @Test
  fun next_isTheFirstTurnAhead_withItsDistanceAndRoad() {
    assertEquals(TurnInstruction(TurnKind.RIGHT, 300, "세종대로"), TurnGuide.next(line, turns, at(0.0)))
    assertEquals(TurnInstruction(TurnKind.RIGHT, 200, "세종대로"), TurnGuide.next(line, turns, at(100.0)))
    assertEquals(TurnInstruction(TurnKind.LEFT, 150, "을지로"), TurnGuide.next(line, turns, at(350.0)))
  }

  @Test
  fun next_withinFiveMetersOfATurn_movesOnToTheTurnAfterIt() {
    assertEquals(TurnKind.RIGHT, TurnGuide.next(line, turns, at(line.alongAt(1) - 6.0))?.kind)
    assertEquals(TurnInstruction(TurnKind.LEFT, 203, "을지로"), TurnGuide.next(line, turns, at(line.alongAt(1) - 3.0)))
  }

  @Test
  fun next_whenOnlyTheDestinationIsLeft_saysStraightOnTheLastRoad() {
    assertEquals(TurnInstruction(TurnKind.STRAIGHT, 50, "을지로"), TurnGuide.next(line, turns, at(550.0)))
    assertEquals(TurnInstruction(TurnKind.STRAIGHT, 600, ""), TurnGuide.next(line, listOf(turns.last()), at(0.0)))
  }

  @Test
  fun next_pastTheDestination_orWithoutTurns_isNothing() {
    assertNull(TurnGuide.next(line, turns, at(line.lengthMeters)))
    assertNull(TurnGuide.next(line, emptyList(), at(0.0)))
  }

  @Test
  fun next_sortsTurnsAlongThePath() {
    assertEquals(TurnKind.RIGHT, TurnGuide.next(line, turns.reversed(), at(0.0))?.kind)
  }
}
