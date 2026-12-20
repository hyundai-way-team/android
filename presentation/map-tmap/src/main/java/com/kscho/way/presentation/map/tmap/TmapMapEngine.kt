package com.kscho.way.presentation.map.tmap

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.Box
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.presentation.map.MapControl
import com.kscho.way.presentation.map.MapEngineHealth
import com.kscho.way.presentation.map.MapScene
import com.kscho.way.presentation.map.WayMapEngine
import com.skt.tmap.MapUtils
import com.skt.tmap.TMapView
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * TMAP 지도 SDK 로 [com.kscho.way.presentation.map.WayMap] 을 그리는 엔진. 화면마다 TMapView 를 하나 만들고, 그때마다 SDK 가 앱 키 인증을 한다.
 * 인증에 실패하거나 [MapEngineHealth.readyTimeoutMillis] 안에 지도가 준비되지 않으면 [health] 를 실패로 바꾸고, WayMap 은 이 실행 동안
 * 앱 안 지도로 돌아간다. 지도 출처는 SDK 가 오른쪽 아래에 그리는 TMAP 로고라 [attribution] 은 null 이다.
 */
class TmapMapEngine(private val appKey: String, override val health: MapEngineHealth = MapEngineHealth()) : WayMapEngine {
  override val name = "TMAP"
  override val attribution: String? = null

  /** SDK 로고는 기기 dp 로 높이 24, 아래 여백 5 다. 그 위로 4 를 더 띄워 Compose dp 로 바꾼다. */
  @Composable
  override fun logoInset(): Dp {
    val androidDensity = LocalContext.current.resources.displayMetrics.density
    return ((LOGO_HEIGHT_DP + LOGO_BOTTOM_MARGIN_DP + LOGO_GAP_DP) * androidDensity / LocalDensity.current.density).dp
  }

  @Composable
  override fun Map(
    scene: MapScene,
    control: MapControl,
    onCenterSettled: ((LatLng) -> Unit)?,
    onVisibleAreaSettled: ((LatLng, Int) -> Unit)?,
    modifier: Modifier,
  ) {
    TmapMap(appKey, health, scene, control, onCenterSettled, onVisibleAreaSettled, modifier)
  }

  private companion object {
    const val LOGO_HEIGHT_DP = 24
    const val LOGO_BOTTOM_MARGIN_DP = 5
    const val LOGO_GAP_DP = 4
  }
}

@Composable
private fun TmapMap(
  appKey: String,
  health: MapEngineHealth,
  scene: MapScene,
  control: MapControl,
  onCenterSettled: ((LatLng) -> Unit)?,
  onVisibleAreaSettled: ((LatLng, Int) -> Unit)?,
  modifier: Modifier,
) {
  val context = LocalContext.current
  // 이미 실패했으면 뷰를 만들지 않는다. WayMap 이 곧 앱 안 지도로 바꿔 그린다
  val attempt = remember { health.begin() } ?: return Box(modifier)
  val view = remember { createView(context, attempt) } ?: return Box(modifier)
  var mapReady by remember { mutableStateOf(false) }

  DisposableEffect(view, attempt) {
    val main = Handler(Looper.getMainLooper())
    view.setOnApiKeyListenerCallback(
      object : TMapView.OnApiKeyListenerCallback {
        // SDK 가 인증을 한 작업 스레드에서 부른다
        override fun onSKTMapApikeySucceed() {
          Log.i(TAG, "TMAP 지도 앱 키 인증 성공")
        }

        override fun onSKTMapApikeyFailed(message: String?) {
          val detail = if (appKey.isBlank()) message else message?.replace(appKey, "***")
          if (attempt.authFailed(detail)) Log.w(TAG, "TMAP 지도 앱 키 인증 실패, 앱 안 지도로 바꿉니다: $detail")
        }
      }
    )
    view.setOnMapReadyListener {
      main.post {
        attempt.ready()
        if (!health.failed) {
          Log.i(TAG, "TMAP 지도 준비됨")
          mapReady = true
        }
      }
    }
    view.setSKTMapApiKey(appKey)
    onDispose {
      attempt.cancel()
      main.removeCallbacksAndMessages(null)
    }
  }

  LaunchedEffect(attempt) {
    delay(health.readyTimeoutMillis)
    if (attempt.timedOut()) Log.w(TAG, "TMAP 지도가 ${health.readyTimeoutMillis}ms 안에 준비되지 않아 앱 안 지도로 바꿉니다")
  }

  val lifecycle = LocalLifecycleOwner.current.lifecycle
  DisposableEffect(view, lifecycle) {
    // 붙거나 떨어질 때는 TMapView 가 스스로 onResume·onPause 를 부른다. 붙어 있는 동안 화면이 가려지고 돌아올 때만 넘긴다
    val observer = LifecycleEventObserver { _, event ->
      if (!view.isAttachedToWindow) return@LifecycleEventObserver
      when (event) {
        Lifecycle.Event.ON_RESUME -> view.onResume()
        Lifecycle.Event.ON_PAUSE -> view.onPause()
        else -> Unit
      }
    }
    lifecycle.addObserver(observer)
    onDispose { lifecycle.removeObserver(observer) }
  }

  DisposableEffect(view, control) {
    control.zoomIn = { view.mapZoomIn() }
    control.zoomOut = { view.mapZoomOut() }
    onDispose {
      control.zoomIn = {}
      control.zoomOut = {}
    }
  }

  val interactive = scene.interactive
  LaunchedEffect(view, interactive) {
    view.interactive = interactive
    view.setUserScrollZoomEnable(interactive)
    view.setUserScrollMoveEnable(interactive)
    view.setRotateEnable(false)
    view.setTiltEnable(false)
  }

  // 손길과 지도 움직임. 핀 맞추기 화면이 멈춘 가운데를 읽고, 주행 화면이 따라가기를 잠시 멈춘다
  val moves = remember { Channel<Unit>(Channel.CONFLATED) }
  val resumeFollowAfterMillis = scene.resumeFollowAfterMillis
  var touchedAt by remember { mutableLongStateOf(0L) }
  var gesture by remember { mutableStateOf(false) }
  DisposableEffect(view, resumeFollowAfterMillis) {
    val track = resumeFollowAfterMillis != null
    view.onTouchChanged = { down ->
      if (down) gesture = true
      if (track) touchedAt = SystemClock.elapsedRealtime()
      if (!down) moves.trySend(Unit)
    }
    view.setOnPanChangedListener {
      if (track && gesture) touchedAt = SystemClock.elapsedRealtime()
      moves.trySend(Unit)
    }
    view.setOnZoomChangedListener {
      if (track && gesture) touchedAt = SystemClock.elapsedRealtime()
      moves.trySend(Unit)
    }
    onDispose {
      view.onTouchChanged = null
      // SDK 는 화면 스레드에 올려 둔 알림을 부를 때 null 을 보지 않아, 비우지 않고 아무것도 안 하는 것으로 바꾼다
      view.setOnPanChangedListener {}
      view.setOnZoomChangedListener {}
    }
  }

  // 카메라. 앱 안 지도와 같이 처음엔 바로 옮기고, 그 뒤로는 followCamera 일 때만 따라간다
  val composeDensity = LocalDensity.current.density
  val layoutDirection = LocalLayoutDirection.current
  val padding = scene.cameraPadding
  val paddingPx =
    with(LocalDensity.current) {
      listOf(
        padding.calculateLeftPadding(layoutDirection).toPx().toDouble(),
        padding.calculateTopPadding().toPx().toDouble(),
        padding.calculateRightPadding(layoutDirection).toPx().toDouble(),
        padding.calculateBottomPadding().toPx().toDouble(),
      )
    }
  val center = scene.center
  val followCamera = scene.followCamera
  val level = TmapCamera.levelFor(scene.metersPerDp.toDouble() / composeDensity, center.latitude)
  var cameraPlaced by remember { mutableStateOf(false) }
  LaunchedEffect(view, mapReady, center, level, paddingPx, touchedAt) {
    if (!mapReady) return@LaunchedEffect
    if (cameraPlaced && followCamera && touchedAt != 0L && resumeFollowAfterMillis != null) {
      val wait = touchedAt + resumeFollowAfterMillis - SystemClock.elapsedRealtime()
      if (wait > 0) delay(wait)
    }
    if (cameraPlaced && !followCamera) return@LaunchedEffect
    val (l, t, r, b) = paddingPx
    val target = TmapCamera.paddedCenter(center, l, t, r, b, TmapCamera.metersPerPx(level, center.latitude))
    if (view.zoomLevel != level) view.zoomLevel = level
    view.setCenterPoint(target.latitude, target.longitude, cameraPlaced)
    cameraPlaced = true
    moves.trySend(Unit)
  }

  val overlays = remember(view) { TmapOverlays(view, context, context.resources.displayMetrics.density) }
  LaunchedEffect(overlays, mapReady, scene.zones) { if (mapReady) overlays.setZones(scene.zones) }
  LaunchedEffect(overlays, mapReady, scene.lines) { if (mapReady) overlays.setLines(scene.lines) }
  LaunchedEffect(overlays, mapReady, scene.pins, composeDensity) { if (mapReady) overlays.setPins(scene.pins, composeDensity) }

  // 손을 뗀 채로 지도가 잠시 멈추면 가운데(와 보이는 범위)를 알린다
  val settled by rememberUpdatedState(onCenterSettled)
  val areaSettled by rememberUpdatedState(onVisibleAreaSettled)
  LaunchedEffect(view, mapReady) {
    if (!mapReady) return@LaunchedEffect
    var last: LatLng? = null
    moves.receiveAsFlow().collectLatest {
      delay(SETTLE_MILLIS)
      if (view.touching || !cameraPlaced) return@collectLatest
      gesture = false
      val point = view.centerPoint
      val here = LatLng(point.latitude, point.longitude)
      if (here == last) return@collectLatest
      last = here
      settled?.invoke(here)
      areaSettled?.let { report ->
        val corners = listOf(view.leftTopPoint, view.rightBottomPoint).map { LatLng(it.latitude, it.longitude) }
        report(here, corners.maxOf { Geo.distanceMeters(here, it) }.roundToInt())
      }
    }
  }

  AndroidView(factory = { view }, modifier = modifier, onRelease = { it.onDestroy() })
}

/** TMapView 를 만든다. 네이티브 라이브러리를 읽지 못하는 등 SDK 가 실패하면 실패로 알리고 null 을 준다. */
private fun createView(context: Context, attempt: MapEngineHealth.Attempt): WayTmapView? =
  try {
    // SDK 는 처음 받은 Context 를 프로세스 내내 쥐고 있다. 화면(Activity)이 아니라 앱 Context 를 먼저 쥐여 준다
    MapUtils.getInstance(context.applicationContext)
    WayTmapView(context).apply {
      setVisibleLogo(true)
      setTMapLogoPosition(TMapView.TMapLogoPosition.POSITION_BOTTOM_RIGHT)
    }
  } catch (e: Exception) {
    failed(attempt, e)
  } catch (e: LinkageError) {
    failed(attempt, e)
  }

private fun failed(attempt: MapEngineHealth.Attempt, e: Throwable): WayTmapView? {
  val detail = e.javaClass.simpleName
  if (attempt.error(detail)) Log.w(TAG, "TMAP 지도 뷰를 만들지 못해 앱 안 지도로 바꿉니다: $detail", e)
  return null
}

private const val TAG = "WayMap"

/** 손을 뗀 뒤 이만큼 움직임이 없으면 지도가 멈췄다고 본다 */
private const val SETTLE_MILLIS = 300L
