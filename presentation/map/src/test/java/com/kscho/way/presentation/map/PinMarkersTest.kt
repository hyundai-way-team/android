package com.kscho.way.presentation.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinMarkersTest {
  @Test
  fun pinIcon_tipIsTheAnchor_andTheLabelSitsUpRight() {
    // 앱 안 지도의 핀: 아이콘 아래 끝이 핀 자리, 이름은 왼쪽 가운데가 (1.4em, -2.2em)
    val l = labelledIconLayout(40f, 48f, 20f, 48f, textWidth = 100f, ascent = -13f, descent = 4f, textOffsetX = 19.6f, textCenterY = -30.8f, pad = 2.5f)

    assertEquals(l.anchorX, l.iconLeft + 20f, 0.01f)
    assertEquals(l.anchorY, l.iconTop + 48f, 0.01f)
    assertEquals(l.anchorX + 19.6f, l.textLeft, 0.01f)
    val textCenter = l.baseline + (-13f + 4f) / 2
    assertEquals(l.anchorY - 30.8f, textCenter, 0.01f)
    assertTrue("이름과 테두리가 그림 안에 들어감", l.textLeft + 100f + 2.5f <= l.width)
    assertTrue(l.baseline - 13f - 2.5f >= 0f)
  }

  @Test
  fun dotIcon_centerIsTheAnchor_andTheLabelIsLevelWithIt() {
    val l = labelledIconLayout(32f, 32f, 16f, 16f, textWidth = 60f, ascent = -13f, descent = 4f, textOffsetX = 18.2f, textCenterY = 0f, pad = 2.5f)

    assertEquals(l.anchorX, l.iconLeft + 16f, 0.01f)
    assertEquals(l.anchorY, l.iconTop + 16f, 0.01f)
    assertEquals(l.anchorY, l.baseline + (-13f + 4f) / 2, 0.01f)
    assertTrue(l.iconTop + 32f <= l.height)
  }
}
