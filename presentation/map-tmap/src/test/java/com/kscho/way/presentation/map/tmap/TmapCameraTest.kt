package com.kscho.way.presentation.map.tmap

import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class TmapCameraTest {
  private val seoul = LatLng(37.5555, 126.9390)

  @Test
  fun level_matchesTheAppMapZoom_roundedToAWholeLevel() {
    // 핀 맞추기: Compose dp 0.35m, Pleos 화면(기기 density 1, Compose density 약 1.31). 앱 안 지도 줌은 약 17.8
    assertEquals(18, TmapCamera.levelFor(0.35 / 1.3125, seoul.latitude))
    // 홈: 1.2m 면 약 16.1
    assertEquals(16, TmapCamera.levelFor(1.2 / 1.3125, seoul.latitude))
  }

  @Test
  fun metersPerPx_andLevel_roundTrip() {
    for (level in 6..19) {
      assertEquals(level, TmapCamera.levelFor(TmapCamera.metersPerPx(level, seoul.latitude), seoul.latitude))
    }
    assertEquals(TmapCamera.metersPerPx(17, seoul.latitude) / 2, TmapCamera.metersPerPx(18, seoul.latitude), 1e-9)
  }

  @Test
  fun level_staysInTheSdkRange() {
    assertEquals(19, TmapCamera.levelFor(0.0001, seoul.latitude))
    assertEquals(0, TmapCamera.levelFor(1e9, seoul.latitude))
    assertEquals(19, TmapCamera.levelFor(0.0, seoul.latitude))
    assertEquals(19, TmapCamera.levelFor(Double.NaN, seoul.latitude))
  }

  @Test
  fun leftPadding_movesTheMapCenterWest_soTheTargetShowsInTheFreeArea() {
    val mpp = 0.5
    val center = TmapCamera.paddedCenter(seoul, leftPx = 600.0, topPx = 0.0, rightPx = 0.0, bottomPx = 0.0, metersPerPx = mpp)
    val (east, north) = Geo.offsetMeters(seoul, center)
    assertEquals(-150.0, east, 0.5)
    assertEquals(0.0, north, 0.5)
  }

  @Test
  fun topPadding_movesTheMapCenterNorth() {
    val center = TmapCamera.paddedCenter(seoul, leftPx = 0.0, topPx = 200.0, rightPx = 0.0, bottomPx = 0.0, metersPerPx = 1.0)
    val (east, north) = Geo.offsetMeters(seoul, center)
    assertEquals(0.0, east, 0.5)
    assertEquals(100.0, north, 0.5)
  }

  @Test
  fun noPadding_keepsTheTarget() {
    assertSame(seoul, TmapCamera.paddedCenter(seoul, 0.0, 0.0, 0.0, 0.0, 1.0))
    assertSame(seoul, TmapCamera.paddedCenter(seoul, 40.0, 10.0, 40.0, 10.0, 1.0))
  }
}
