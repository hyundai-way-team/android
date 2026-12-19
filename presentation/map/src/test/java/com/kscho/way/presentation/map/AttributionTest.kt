package com.kscho.way.presentation.map

import org.junit.Assert.assertEquals
import org.junit.Test

class AttributionTest {
  @Test
  fun mapAttribution_aloneOrFollowedByTheDataSource() {
    assertEquals("© OpenMapTiles © OpenStreetMap contributors", attributionText(null))
    assertEquals("© OpenMapTiles © OpenStreetMap contributors", attributionText(" "))
    assertEquals("© OpenMapTiles © OpenStreetMap contributors · 경로·장소 TMAP", attributionText(TMAP_ATTRIBUTION))
  }
}
