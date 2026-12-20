package com.kscho.way.presentation.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.restriction.RestrictedZone
import com.kscho.way.presentation.component.theme.WayColors
import kotlin.math.cos
import kotlin.math.ln
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng as MapLatLng
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.geojson.Point

/**
 * 앱의 지도. 기본은 앱 안 오프라인 지도(MapLibre)이고, 앱이 [LocalWayMapEngine] 으로 TMAP 지도 엔진을 주면 그쪽이 같은 내용을 그린다.
 * 그 엔진이 이 실행에서 실패하면(인증 실패, 준비가 늦음) 앱 안 지도로 돌아간다. 가운데 핀, 설명, 확대·축소 단추, 범례, 출처는 엔진과
 * 상관없이 이 함수가 지도 위에 그린다. [attribution] 은 지도 위에 그린 데이터의 출처로, 오른쪽 아래 지도 출처 옆에 붙는다.
 * TMAP 경로, TMAP 장소, TMAP 주소로 지은 이름을 보이면 [tmapAttribution] 으로 고른 출처를 넘긴다.
 */
@Composable
fun WayMap(
  center: LatLng,
  metersPerDp: Float,
  modifier: Modifier = Modifier,
  zones: List<RestrictedZone> = emptyList(),
  lines: List<MapLine> = emptyList(),
  pins: List<MapPin> = emptyList(),
  caption: String? = null,
  showZoneLegend: Boolean = false,
  interactive: Boolean = false,
  followCamera: Boolean = true,
  centerPin: MapPin? = null,
  onCenterSettled: ((LatLng) -> Unit)? = null,
  showZoomButtons: Boolean = false,
  onVisibleAreaSettled: ((LatLng, Int) -> Unit)? = null,
  cameraPadding: PaddingValues = PaddingValues(),
  resumeFollowAfterMillis: Long? = null,
  attribution: String? = null,
) {
  if (LocalInspectionMode.current) {
    Box(modifier.background(WayColors.MapBg))
    return
  }
  val engine = rememberMapEngine()
  val control = remember { MapControl() }
  val scene = MapScene(center, metersPerDp, zones, lines, pins, interactive, followCamera, cameraPadding, resumeFollowAfterMillis)

  Box(modifier.clipToBounds().background(WayColors.MapBg)) {
    key(engine) { engine.Map(scene, control, onCenterSettled, onVisibleAreaSettled, Modifier.fillMaxSize()) }
    centerPin?.let { CenterPin(it, Modifier.align(Alignment.Center)) }
    if (caption != null) MapLabel(caption, Modifier.align(Alignment.TopStart).padding(20.dp))
    if (showZoomButtons) {
      Column(Modifier.align(Alignment.TopEnd).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ZoomButton("+") { control.zoomIn() }
        ZoomButton("−") { control.zoomOut() }
      }
    }
    Column(
      Modifier.align(Alignment.BottomEnd).padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 12.dp + engine.logoInset()),
      horizontalAlignment = Alignment.End,
    ) {
      if (showZoneLegend) {
        Row(
          Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White).padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(Modifier.size(width = 22.dp, height = 6.dp).clip(RoundedCornerShape(3.dp)).background(WayColors.Red))
          Spacer(Modifier.width(8.dp))
          Text("주정차 금지 구간", fontSize = 14.sp, color = WayColors.Ink)
        }
        Spacer(Modifier.size(6.dp))
      }
      val text = attributionText(attribution, base = engine.attribution)
      if (text.isNotEmpty()) {
        Text(text, fontSize = 10.sp, color = WayColors.Sub, modifier = Modifier.background(Color.White.copy(alpha = 0.7f)).padding(horizontal = 4.dp))
      }
    }
  }
}

/** 앱이 준 엔진이 있고 이 실행에서 실패하지 않았으면 그 엔진, 아니면 앱 안 지도. 실패로 바뀌면 다시 그려 앱 안 지도로 넘어간다. */
@Composable
private fun rememberMapEngine(): WayMapEngine {
  val chosen = LocalWayMapEngine.current ?: return MapLibreEngine
  val health = chosen.health ?: return chosen
  val state by health.state.collectAsState()
  return if (state is MapEngineHealth.State.Failed) MapLibreEngine else chosen
}

@Composable
internal fun rememberMapView(): MapView {
  val context = LocalContext.current
  val mapView = remember {
    MapLibre.getInstance(context)
    val options =
      MapLibreMapOptions.createFromAttributes(context)
        .textureMode(true)
        .logoEnabled(false)
        .attributionEnabled(false)
        .localIdeographFontFamily("sans-serif")
    MapView(context, options).also { it.onCreate(null) }
  }
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  DisposableEffect(lifecycle, mapView) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> mapView.onStart()
        Lifecycle.Event.ON_RESUME -> mapView.onResume()
        Lifecycle.Event.ON_PAUSE -> mapView.onPause()
        Lifecycle.Event.ON_STOP -> mapView.onStop()
        else -> Unit
      }
    }
    lifecycle.addObserver(observer)
    onDispose {
      lifecycle.removeObserver(observer)
      val state = lifecycle.currentState
      if (state.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
      if (state.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
      mapView.onDestroy()
    }
  }
  return mapView
}

internal fun zoomFor(metersPerDp: Float, latitude: Double, composeDensity: Float, androidDensity: Float): Double {
  val metersPerAndroidDp = metersPerDp * androidDensity / composeDensity
  val metersPerDpAtZoom0 = 40_075_016.686 * cos(Math.toRadians(latitude)) / 512.0
  return (ln(metersPerDpAtZoom0 / metersPerAndroidDp) / ln(2.0)).coerceIn(2.0, 20.0)
}

internal fun LatLng.toMap() = MapLatLng(latitude, longitude)

internal fun LatLng.point() = Point.fromLngLat(longitude, latitude)

internal fun metersToDp(meters: Double, zoom: Double): Float =
  (meters / (40_075_016.686 * cos(Math.toRadians(37.55)) / (512.0 * Math.pow(2.0, zoom)))).toFloat()
