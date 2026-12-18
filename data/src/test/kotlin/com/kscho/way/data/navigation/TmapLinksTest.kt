package com.kscho.way.data.navigation

import com.kscho.way.domain.model.geo.LatLng
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class TmapLinksTest {
  private val alley = LatLng(37.5567, 126.942)
  private val name = "신촌 XX 빌라 골목 입구 앞"
  private val encodedName = "%EC%8B%A0%EC%B4%8C%20XX%20%EB%B9%8C%EB%9D%BC%20%EA%B3%A8%EB%AA%A9%20%EC%9E%85%EA%B5%AC%20%EC%95%9E"

  @Test
  fun unofficialScheme_putsLongitudeFirst_withSixDecimals_andEncodesKorean() {
    assertEquals("tmap://?rGoName=$encodedName&rGoX=126.942000&rGoY=37.556700", TmapLinks.unofficialScheme(name, alley))
    assertEquals("tmapku://?rGoName=$encodedName&rGoX=126.942000&rGoY=37.556700", TmapLinks.unofficialScheme(name, alley, scheme = "tmapku"))
  }

  @Test
  fun appRoute_isTheOfficialHttpsLinkWithTheKey() {
    assertEquals(
      "https://apis.openapi.sk.com/tmap/app/routes?appKey=test-key&goalname=$encodedName&goalx=126.942000&goaly=37.556700",
      TmapLinks.appRoute("test-key", name, alley),
    )
  }

  @Test
  fun phoneRoute_usesTheOfficialLinkOnlyWithAKey() {
    assertEquals(TmapLinks.unofficialScheme(name, alley), TmapLinks.phoneRoute("", name, alley))
    assertEquals(TmapLinks.unofficialScheme(name, alley), TmapLinks.phoneRoute("  ", name, alley))
    assertEquals(TmapLinks.appRoute("test-key", name, alley), TmapLinks.phoneRoute(" test-key ", name, alley))
  }

  @Test
  fun reservedCharacters_areEncoded_soANameCannotAddParameters() {
    assertEquals("%EC%97%B0%EB%82%A8%EB%8F%99%2000%20%EC%8B%9D%EB%8B%B9%20%26%20%EC%B9%B4%ED%8E%98%3D1", TmapLinks.encode("연남동 00 식당 & 카페=1"))
    assertEquals("a-b.c_d~e%2Bf%2A", TmapLinks.encode("a-b.c_d~e+f*"))
  }

  @Test
  fun coordinates_ignoreTheDeviceLocale_andRound() {
    val before = Locale.getDefault()
    try {
      Locale.setDefault(Locale.GERMANY)
      assertEquals("126.942000", TmapLinks.coordinate(126.942))
      assertEquals("-33.123457", TmapLinks.coordinate(-33.1234567))
      assertEquals("126.000000", TmapLinks.coordinate(126.0000005))
      assertEquals("0.007812", TmapLinks.coordinate(0.0078125))
    } finally {
      Locale.setDefault(before)
    }
  }

  @Test
  fun stores_andPackages() {
    assertEquals("market://details?id=com.skt.tmap.ku", TmapLinks.PLAY_STORE)
    assertEquals("https://apps.apple.com/kr/app/id431589174", TmapLinks.APP_STORE)
    assertEquals(listOf("com.skt.tmap.ku", "com.skt.skaf.l001mtm091"), TmapLinks.PACKAGES)
  }
}
