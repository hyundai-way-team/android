package com.kscho.way.presentation.map

import com.kscho.way.presentation.map.MapEngineChoice.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MapEngineChoiceTest {
  @Test
  fun withoutTheSdk_usesTheAppMap_evenWithAKey() {
    assertEquals(Kind.MAPLIBRE, chooseMapEngine(sdkInBuild = false, engineBound = false, appKey = "test-key").kind)
  }

  @Test
  fun sdkWithoutAKey_usesTheAppMap() {
    assertEquals(Kind.MAPLIBRE, chooseMapEngine(sdkInBuild = true, engineBound = true, appKey = "").kind)
    assertEquals(Kind.MAPLIBRE, chooseMapEngine(sdkInBuild = true, engineBound = true, appKey = "   ").kind)
  }

  @Test
  fun sdkFlagWithoutTheEngineBound_usesTheAppMap() {
    assertEquals(Kind.MAPLIBRE, chooseMapEngine(sdkInBuild = true, engineBound = false, appKey = "test-key").kind)
  }

  @Test
  fun sdkAndKey_useTmap() {
    assertEquals(Kind.TMAP, chooseMapEngine(sdkInBuild = true, engineBound = true, appKey = "test-key").kind)
  }

  @Test
  fun reasonNeverContainsTheKey() {
    for (sdk in listOf(false, true)) for (bound in listOf(false, true)) {
      assertFalse(chooseMapEngine(sdk, bound, "secret-key-123").reason.contains("secret-key-123"))
    }
  }
}
