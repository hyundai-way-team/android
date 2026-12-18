package com.kscho.way.data.phone.navigation

import com.kscho.way.domain.model.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationUrisTest {
  @Test
  fun geo_pinsTheCoordinateAndLabelsIt() {
    assertEquals(
      "geo:37.5567,126.942?q=37.5567,126.942(%EC%8B%A0%EC%B4%8C%20XX%20%EB%B9%8C%EB%9D%BC%20%EA%B3%A8%EB%AA%A9%20%EC%9E%85%EA%B5%AC%20%EC%95%9E)",
      NavigationUris.geo(LatLng(37.5567, 126.942), "신촌 XX 빌라 골목 입구 앞"),
    )
  }

  @Test
  fun geo_escapesBracketsInTheName() {
    assertEquals(
      "geo:37.55,126.93?q=37.55,126.93(%EC%8A%A4%ED%83%80%EB%B2%85%EC%8A%A4%28%EC%8B%A0%EC%B4%8C%EC%A0%90%29)",
      NavigationUris.geo(LatLng(37.55, 126.93), "스타벅스(신촌점)"),
    )
  }
}
