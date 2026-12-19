package com.kscho.way.domain.model.place

import com.kscho.way.domain.model.geo.LatLng
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceTest {
  private val at = LatLng(37.5552756, 126.9367251)

  @Test
  fun fromTmap_isReadFromTheIdPrefix() {
    assertTrue(Place("tmap:1102539", "신촌역[2호선]", "서울 마포구 노고산동", at).fromTmap)
    assertFalse(Place("osm:42", "신촌역", "서울 마포구 노고산동", at).fromTmap)
    assertFalse(Place("p1", "tmap 카페", "서울 마포구", at).fromTmap)
  }
}
