package com.kscho.way.presentation.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AttributionTest {
  @Test
  fun mapAttribution_aloneOrFollowedByTheDataSource() {
    assertEquals("© OpenMapTiles © OpenStreetMap contributors", attributionText(null))
    assertEquals("© OpenMapTiles © OpenStreetMap contributors", attributionText(" "))
    assertEquals("© OpenMapTiles © OpenStreetMap contributors · 경로·장소 TMAP", attributionText(TMAP_ATTRIBUTION))
  }

  @Test
  fun tmapMap_dropsTheOpenStreetMapAttribution_andKeepsTheDataSource() {
    assertEquals("경로·장소 TMAP", attributionText(TMAP_ATTRIBUTION, base = null))
    assertEquals("경로 TMAP", attributionText(TMAP_ROUTES_ATTRIBUTION, base = null))
    assertEquals("", attributionText(null, base = null))
  }

  @Test
  fun tmapAttribution_namesOnlyWhatIsShown() {
    assertEquals("경로·장소 TMAP", tmapAttribution(routes = true, places = true))
    assertEquals("경로 TMAP", tmapAttribution(routes = true, places = false))
    assertEquals("장소 TMAP", tmapAttribution(routes = false, places = true))
    assertNull(tmapAttribution(routes = false, places = false))
  }
}
