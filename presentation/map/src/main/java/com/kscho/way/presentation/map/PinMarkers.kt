package com.kscho.way.presentation.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** 지도 엔진이 핀 하나를 그림 한 장으로 올릴 때 쓰는 그림과 앵커. 앵커는 핀 자리가 그림의 어디인지를 너비·높이에 대한 비율(0..1)로 적는다. */
class PinMarker(val bitmap: Bitmap, val anchorX: Float, val anchorY: Float)

/**
 * [pin] 을 앱 안 지도와 같은 모양의 그림 한 장으로 그린다. 그림 한 장만 올릴 수 있는 엔진(TMAP 지도)이 쓴다.
 * 피그마 마커(픽업, 장소, 동승자)는 그림 가운데가 핀 자리다. 차와 지난 핀은 아이콘 옆에 이름(굵은 14, 흰 테두리)을 붙이고,
 * 점 아이콘은 가운데, 핀 아이콘은 아래 끝이 핀 자리다. [composeDensity] 는 Compose dp 하나의 px 이고, 아이콘과 이름은 앱 안 지도처럼
 * 기기 density 로 그린다.
 */
fun drawPinMarker(context: Context, pin: MapPin, composeDensity: Float): PinMarker {
  WayMarkers.lookOf(pin.kind)?.let { look ->
    val drawn = WayMarkers.draw(context, look, markerLabel(pin), composeDensity)
    val g = drawn.geometry
    return PinMarker(drawn.bitmap, g.anchorX / g.width, g.anchorY / g.height)
  }
  val density = context.resources.displayMetrics.density
  val icon = iconBitmap(pin.kind, density)
  val dot = pin.kind == PinKind.CAR || pin.kind == PinKind.PASSENGER
  val label = pin.label?.takeIf { it.isNotBlank() } ?: return PinMarker(icon, 0.5f, if (dot) 0.5f else 1f)

  val em = LABEL_TEXT_SIZE * density
  val halo = LABEL_HALO_WIDTH * density
  val fill =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      typeface = Typeface.DEFAULT_BOLD
      textSize = em
      color = pinColor(pin.kind).copy(alpha = 1f).toArgb()
    }
  val stroke =
    Paint(fill).apply {
      style = Paint.Style.STROKE
      strokeWidth = halo * 2
      strokeJoin = Paint.Join.ROUND
      color = android.graphics.Color.WHITE
    }
  val fm = fill.fontMetrics
  val layout =
    labelledIconLayout(
      iconWidth = icon.width.toFloat(),
      iconHeight = icon.height.toFloat(),
      iconAnchorX = icon.width / 2f,
      iconAnchorY = if (dot) icon.height / 2f else icon.height.toFloat(),
      textWidth = fill.measureText(label),
      ascent = fm.ascent,
      descent = fm.descent,
      textOffsetX = em * (if (dot) DOT_TEXT_OFFSET_X else PIN_TEXT_OFFSET_X),
      textCenterY = em * (if (dot) 0f else PIN_TEXT_OFFSET_Y),
      pad = halo,
    )
  val bitmap = Bitmap.createBitmap(layout.width, layout.height, Bitmap.Config.ARGB_8888)
  Canvas(bitmap).apply {
    drawBitmap(icon, layout.iconLeft, layout.iconTop, null)
    drawText(label, layout.textLeft, layout.baseline, stroke)
    drawText(label, layout.textLeft, layout.baseline, fill)
  }
  return PinMarker(bitmap, layout.anchorX / layout.width, layout.anchorY / layout.height)
}

/** 아이콘과 이름을 한 그림에 놓은 자리. 모두 그림 왼쪽 위에서 잰 px 이고 [anchorX]·[anchorY] 가 핀 자리다. */
internal data class LabelledIconLayout(
  val width: Int,
  val height: Int,
  val iconLeft: Float,
  val iconTop: Float,
  val textLeft: Float,
  val baseline: Float,
  val anchorX: Float,
  val anchorY: Float,
)

/**
 * 앱 안 지도의 글자 놓기(text-anchor left, text-offset)를 그림 한 장에서 따라 한다. 핀 자리를 원점으로 두고 아이콘은 앵커가 원점에,
 * 이름은 왼쪽 가운데가 ([textOffsetX], [textCenterY]) 에 오게 놓은 뒤 둘을 감싸는 크기로 그림을 잡는다. [pad] 는 글자 테두리 몫이다.
 */
internal fun labelledIconLayout(
  iconWidth: Float,
  iconHeight: Float,
  iconAnchorX: Float,
  iconAnchorY: Float,
  textWidth: Float,
  ascent: Float,
  descent: Float,
  textOffsetX: Float,
  textCenterY: Float,
  pad: Float,
): LabelledIconLayout {
  val iconLeft = -iconAnchorX
  val iconTop = -iconAnchorY
  val textHeight = descent - ascent
  val textTop = textCenterY - textHeight / 2
  val left = min(iconLeft, textOffsetX - pad)
  val top = min(iconTop, textTop - pad)
  val right = max(iconLeft + iconWidth, textOffsetX + textWidth + pad)
  val bottom = max(iconTop + iconHeight, textTop + textHeight + pad)
  return LabelledIconLayout(
    width = ceil(right - left).toInt(),
    height = ceil(bottom - top).toInt(),
    iconLeft = iconLeft - left,
    iconTop = iconTop - top,
    textLeft = textOffsetX - left,
    baseline = textTop - ascent - top,
    anchorX = -left,
    anchorY = -top,
  )
}

private const val LABEL_TEXT_SIZE = 14f
private const val LABEL_HALO_WIDTH = 2.5f
private const val PIN_TEXT_OFFSET_X = 1.4f
private const val PIN_TEXT_OFFSET_Y = -2.2f
private const val DOT_TEXT_OFFSET_X = 1.3f
