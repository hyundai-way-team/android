package com.kscho.way.presentation.map.tmap

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.restriction.RestrictedZone
import com.kscho.way.presentation.component.theme.WayColors
import com.kscho.way.presentation.map.MapLine
import com.kscho.way.presentation.map.MapPin
import com.kscho.way.presentation.map.PinMarker
import com.kscho.way.presentation.map.drawPinMarker
import com.skt.tmap.TMapPoint
import com.skt.tmap.TMapView
import com.skt.tmap.overlay.TMapMarkerItem
import com.skt.tmap.overlay.TMapPolyLine
import com.skt.tmap.overlay.TMapPolygon
import kotlin.math.roundToInt

/**
 * WayMap 의 구간, 선, 핀을 TMAP 지도 위에 앱 안 지도와 같은 모양으로 올린다. 종류마다 올린 id 를 기억해 두고, 바뀌면 그 종류만 지우고 다시 올린다.
 * 굵기는 앱 안 지도처럼 기기 dp([density] 배 한 px)로 준다. 화면 스레드에서만 부른다.
 */
internal class TmapOverlays(private val view: TMapView, private val context: Context, private val density: Float) {
  private val zoneAreaIds = mutableListOf<String>()
  private val zoneLineIds = mutableListOf<String>()
  private val lineIds = mutableListOf<String>()
  private val pinIds = mutableListOf<String>()
  private val markers = HashMap<MarkerKey, PinMarker>()
  private var serial = 0

  /** 정차 금지 구간. 앱 안 지도처럼 한 점 구간은 빨간 원, 길 구간은 옅은 띠와 진한 가운데 선이다. */
  fun setZones(zones: List<RestrictedZone>) {
    zoneAreaIds.forEach(view::removeTMapPolygon)
    zoneLineIds.forEach(view::removeTMapPolyLine)
    zoneAreaIds.clear()
    zoneLineIds.clear()
    zones.distinctBy { it.path to it.radiusMeters }.forEach { zone ->
      when {
        zone.path.size >= 2 -> {
          addPolygon(zoneAreaIds, zoneBand(zone.path, zone.radiusMeters), fill = RED, fillAlpha = 0.18f, line = RED, lineAlpha = 0f, lineWidth = 0f)
          addLine(zoneLineIds, zone.path, RED, alpha = 0.85f, widthDp = 7f, dashed = false)
        }
        zone.path.size == 1 ->
          addPolygon(zoneAreaIds, Geo.circle(zone.path.single(), zone.radiusMeters), fill = RED, fillAlpha = 0.45f, line = RED, lineAlpha = 0.9f, lineWidth = 2f)
      }
    }
  }

  /** 경로선, 남은 길, 동승자가 걸어올 길. 앱 안 지도처럼 색의 투명도는 쓰지 않는다. */
  fun setLines(lines: List<MapLine>) {
    lineIds.forEach(view::removeTMapPolyLine)
    lineIds.clear()
    lines.filter { it.path.size >= 2 }.forEach { line -> addLine(lineIds, line.path, line.color, alpha = 1f, line.widthDp, line.dashed) }
  }

  /** 핀. 같은 모양과 이름의 그림은 다시 그리지 않는다. */
  fun setPins(pins: List<MapPin>, composeDensity: Float) {
    pinIds.forEach(view::removeTMapMarkerItem)
    pinIds.clear()
    pins.forEach { pin ->
      val marker = markers.getOrPut(MarkerKey(pin.kind.name, pin.label, composeDensity)) { drawPinMarker(context, pin, composeDensity) }
      val id = nextId("pin")
      view.addTMapMarkerItem(
        TMapMarkerItem().apply {
          setId(id)
          setTMapPoint(pin.location.tmap())
          setIcon(marker.bitmap)
          setPosition(marker.anchorX, marker.anchorY)
          name = pin.label ?: pin.kind.name
          visible = true
        }
      )
      pinIds += id
    }
  }

  private fun addLine(ids: MutableList<String>, path: List<LatLng>, color: Color, alpha: Float, widthDp: Float, dashed: Boolean) {
    val id = nextId("line")
    val widthPx = widthDp * density
    val argb = color.copy(alpha = 1f).toArgb()
    view.addTMapPolyLine(
      TMapPolyLine(id, ArrayList(path.map { it.tmap() })).apply {
        setLineColor(argb)
        setLineAlpha(alpha.toAlpha())
        setLineWidth(widthPx)
        // SDK 는 선 밑에 테두리 선을 하나 더 그린다. 앱 안 지도처럼 테두리 없이 그리도록 감춘다
        setOutLineColor(argb)
        setOutLineAlpha(0)
        setOutLineWidth(widthPx)
        if (dashed) {
          val dash = (widthPx * 2).roundToInt().coerceAtLeast(1)
          setPathEffect(intArrayOf(dash, dash))
        }
      }
    )
    ids += id
  }

  private fun addPolygon(ids: MutableList<String>, ring: List<LatLng>, fill: Color, fillAlpha: Float, line: Color, lineAlpha: Float, lineWidth: Float) {
    val id = nextId("zone")
    view.addTMapPolygon(
      TMapPolygon(id, ArrayList(ring.map { it.tmap() })).apply {
        setAreaColor(fill.toArgb())
        setAreaAlpha(fillAlpha.toAlpha())
        setLineColor(line.toArgb())
        setLineAlpha(lineAlpha.toAlpha())
        setPolygonWidth(lineWidth * density)
      }
    )
    ids += id
  }

  private fun nextId(kind: String) = "way-$kind-${serial++}"

  private data class MarkerKey(val kind: String, val label: String?, val composeDensity: Float)
}

private val RED = WayColors.Red

internal fun LatLng.tmap() = TMapPoint(latitude, longitude)

private fun Float.toAlpha(): Int = (this * 255).roundToInt().coerceIn(0, 255)
