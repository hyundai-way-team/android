package com.kscho.way.presentation.map

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource

/** 앱 안 오프라인 지도(MapLibre, way.pmtiles). 바깥 엔진이 없거나 실패했을 때 [WayMap] 이 쓴다. */
internal object MapLibreEngine : WayMapEngine {
  override val name = "MapLibre"
  override val attribution: String = ATTRIBUTION
  override val health: MapEngineHealth? = null

  @Composable override fun logoInset(): Dp = 0.dp

  @Composable
  override fun Map(
    scene: MapScene,
    control: MapControl,
    onCenterSettled: ((LatLng) -> Unit)?,
    onVisibleAreaSettled: ((LatLng, Int) -> Unit)?,
    modifier: Modifier,
  ) {
    val context = LocalContext.current
    val composeDensity = LocalDensity.current.density
    val layoutDirection = LocalLayoutDirection.current
    val cameraPadding = scene.cameraPadding
    val paddingPx =
      with(LocalDensity.current) {
        listOf(
          cameraPadding.calculateLeftPadding(layoutDirection).toPx().toDouble(),
          cameraPadding.calculateTopPadding().toPx().toDouble(),
          cameraPadding.calculateRightPadding(layoutDirection).toPx().toDouble(),
          cameraPadding.calculateBottomPadding().toPx().toDouble(),
        )
      }
    val mapView = rememberMapView()
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var cameraPlaced by remember { mutableStateOf(false) }
    val interactive = scene.interactive
    val resumeFollowAfterMillis = scene.resumeFollowAfterMillis

    DisposableEffect(mapView) {
      mapView.getMapAsync { m ->
        m.uiSettings.apply {
          isLogoEnabled = false
          isAttributionEnabled = false
          isCompassEnabled = false
          isRotateGesturesEnabled = false
          isTiltGesturesEnabled = false
        }
        m.setStyle(Style.Builder().fromUri(STYLE_URI)) { loaded ->
          addWayLayers(loaded, context)
          style = loaded
        }
        map = m
      }
      onDispose {}
    }

    DisposableEffect(map, control) {
      val m = map ?: return@DisposableEffect onDispose {}
      control.zoomIn = { m.animateCamera(CameraUpdateFactory.zoomIn()) }
      control.zoomOut = { m.animateCamera(CameraUpdateFactory.zoomOut()) }
      onDispose {
        control.zoomIn = {}
        control.zoomOut = {}
      }
    }

    LaunchedEffect(map, interactive) {
      map?.uiSettings?.apply {
        setAllGesturesEnabled(interactive)
        isRotateGesturesEnabled = false
        isTiltGesturesEnabled = false
      }
    }

    var touchedAt by remember { mutableLongStateOf(0L) }
    DisposableEffect(map, resumeFollowAfterMillis) {
      val m = map
      if (m == null || resumeFollowAfterMillis == null) return@DisposableEffect onDispose {}
      var gesture = false
      val started =
        MapLibreMap.OnCameraMoveStartedListener { reason ->
          if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
            gesture = true
            touchedAt = SystemClock.elapsedRealtime()
          }
        }
      val idle =
        MapLibreMap.OnCameraIdleListener {
          if (gesture) touchedAt = SystemClock.elapsedRealtime()
          gesture = false
        }
      m.addOnCameraMoveStartedListener(started)
      m.addOnCameraIdleListener(idle)
      onDispose {
        m.removeOnCameraMoveStartedListener(started)
        m.removeOnCameraIdleListener(idle)
      }
    }

    val center = scene.center
    val followCamera = scene.followCamera
    val zoom = zoomFor(scene.metersPerDp, center.latitude, composeDensity, context.resources.displayMetrics.density)
    LaunchedEffect(map, center, zoom, paddingPx, touchedAt) {
      val m = map ?: return@LaunchedEffect
      if (cameraPlaced && followCamera && touchedAt != 0L && resumeFollowAfterMillis != null) {
        val wait = touchedAt + resumeFollowAfterMillis - SystemClock.elapsedRealtime()
        if (wait > 0) delay(wait)
      }
      val update =
        CameraUpdateFactory.newCameraPosition(
          CameraPosition.Builder(m.cameraPosition).target(center.toMap()).zoom(zoom).padding(paddingPx.toDoubleArray()).build()
        )
      if (!cameraPlaced) {
        m.moveCamera(update)
        cameraPlaced = true
      } else if (followCamera) {
        m.easeCamera(update, 700)
      }
    }

    val zones = scene.zones
    val lines = scene.lines
    val pins = scene.pins
    LaunchedEffect(style, zones) { style?.getSourceAs<GeoJsonSource>(SRC_ZONES)?.setGeoJson(zonesGeoJson(zones)) }
    LaunchedEffect(style, lines) { style?.getSourceAs<GeoJsonSource>(SRC_LINES)?.setGeoJson(linesGeoJson(lines)) }
    LaunchedEffect(style, pins) {
      val s = style ?: return@LaunchedEffect
      pins.forEach { pin ->
        val look = WayMarkers.lookOf(pin.kind) ?: return@forEach
        val key = markerKey(look, markerLabel(pin))
        if (s.getImage(key) == null) s.addImage(key, WayMarkers.draw(context, look, markerLabel(pin), composeDensity).bitmap)
      }
      s.getSourceAs<GeoJsonSource>(SRC_PINS)?.setGeoJson(pinsGeoJson(pins))
    }

    val settled by rememberUpdatedState(onCenterSettled)
    val areaSettled by rememberUpdatedState(onVisibleAreaSettled)
    DisposableEffect(map) {
      val m = map ?: return@DisposableEffect onDispose {}
      val listener =
        MapLibreMap.OnCameraIdleListener {
          val target = m.cameraPosition.target ?: return@OnCameraIdleListener
          val here = LatLng(target.latitude, target.longitude)
          settled?.invoke(here)
          if (!cameraPlaced) return@OnCameraIdleListener
          areaSettled?.let { report ->
            val r = m.projection.visibleRegion
            val corners = listOf(r.farLeft, r.farRight, r.nearLeft, r.nearRight).mapNotNull { it }
            val radius = corners.maxOfOrNull { Geo.distanceMeters(here, LatLng(it.latitude, it.longitude)) } ?: return@let
            report(here, radius.roundToInt())
          }
        }
      m.addOnCameraIdleListener(listener)
      onDispose { m.removeOnCameraIdleListener(listener) }
    }

    AndroidView(factory = { mapView }, modifier = modifier)
  }
}
