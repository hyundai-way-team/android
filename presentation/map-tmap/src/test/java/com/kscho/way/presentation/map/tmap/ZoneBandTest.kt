package com.kscho.way.presentation.map.tmap

import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoneBandTest {
  private val origin = LatLng(37.5555, 126.9390)

  @Test
  fun straightRoad_everyEdgePointIsRadiusAwayFromTheRoad() {
    val road = listOf(origin, Geo.offset(origin, east = 120.0, north = 0.0))
    val band = zoneBand(road, radiusMeters = 10.0)

    assertEquals("닫힌 둘레", band.first(), band.last())
    band.forEach { assertEquals(10.0, Geo.distanceToPathMeters(it, road), 0.05) }
    // 끝을 반원으로 둘러 길 끝보다 반지름만큼 더 나간다
    assertTrue(band.any { Geo.offsetMeters(origin, it).first > 129.9 })
    assertTrue(band.any { Geo.offsetMeters(origin, it).first < -9.9 })
  }

  @Test
  fun bentRoad_staysWithinTheMiterLimit() {
    val corner = Geo.offset(origin, east = 80.0, north = 0.0)
    val road = listOf(origin, corner, Geo.offset(corner, east = 0.0, north = 60.0))
    val band = zoneBand(road, radiusMeters = 8.0)

    band.forEach {
      val d = Geo.distanceToPathMeters(it, road)
      assertTrue("$d", d >= 8.0 - 0.05 && d <= 16.0 + 0.05)
    }
  }

  @Test
  fun repeatedPoints_areSkipped_andASinglePointBecomesACircle() {
    val road = listOf(origin, origin, Geo.offset(origin, east = 50.0, north = 0.0))
    zoneBand(road, radiusMeters = 5.0).forEach { assertEquals(5.0, Geo.distanceToPathMeters(it, road), 0.05) }

    val dot = zoneBand(listOf(origin, origin), radiusMeters = 5.0)
    dot.forEach { assertEquals(5.0, Geo.distanceMeters(origin, it), 0.05) }
  }
}
