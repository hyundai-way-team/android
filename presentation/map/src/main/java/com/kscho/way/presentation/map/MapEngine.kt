package com.kscho.way.presentation.map

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.restriction.RestrictedZone

/**
 * [WayMap] 이 지도 엔진에 넘기는 그릴 거리. 앱 안 지도(MapLibre)와 TMAP 지도가 같은 것을 그린다.
 * [metersPerDp] 는 Compose dp 하나가 몇 m 인지, [cameraPadding] 은 카메라 가운데를 비켜 둘 안쪽 여백이다.
 */
@Immutable
data class MapScene(
  val center: LatLng,
  val metersPerDp: Float,
  val zones: List<RestrictedZone> = emptyList(),
  val lines: List<MapLine> = emptyList(),
  val pins: List<MapPin> = emptyList(),
  val interactive: Boolean = false,
  val followCamera: Boolean = true,
  val cameraPadding: PaddingValues = PaddingValues(),
  val resumeFollowAfterMillis: Long? = null,
)

/** [WayMap] 위 확대·축소 단추가 지금 그리는 엔진에 넘기는 조작. 엔진이 지도를 만들 때 채우고 치울 때 비운다. */
@Stable
class MapControl {
  var zoomIn: () -> Unit = {}
  var zoomOut: () -> Unit = {}
}

/**
 * [WayMap] 아래에서 지도를 그리는 엔진. 기본은 앱 안 지도(MapLibre)이고, 앱이 [LocalWayMapEngine] 으로 다른 엔진을 주면 그쪽이 그린다.
 * 그 엔진의 [health] 가 실패로 바뀌면 [WayMap] 이 이 실행 동안 앱 안 지도로 돌아간다.
 */
interface WayMapEngine {
  /** 로그에 적는 이름 */
  val name: String

  /** 지도 그림의 출처. 오른쪽 아래 데이터 출처 앞에 붙는다. null 이면 엔진이 지도 안에 스스로 로고를 그린다. */
  val attribution: String?

  /** 이 실행에서 엔진을 쓸 수 있는지. 앱 안 지도처럼 늘 쓸 수 있으면 null 이다. */
  val health: MapEngineHealth?

  /** 엔진이 지도 오른쪽 아래에 그리는 로고의 몫. [WayMap] 이 범례와 출처를 그 위에 둔다. */
  @Composable fun logoInset(): Dp

  /**
   * 지도를 그린다. [onCenterSettled] 는 지도가 멈춘 뒤의 가운데를, [onVisibleAreaSettled] 는 가운데와 보이는 범위의 반지름(m)을 받는다.
   * 확대·축소 단추가 쓰도록 [control] 을 채운다.
   */
  @Composable
  fun Map(
    scene: MapScene,
    control: MapControl,
    onCenterSettled: ((LatLng) -> Unit)?,
    onVisibleAreaSettled: ((LatLng, Int) -> Unit)?,
    modifier: Modifier,
  )
}

/** 앱이 고른 지도 엔진. null 이면 앱 안 지도(MapLibre)다. */
val LocalWayMapEngine = staticCompositionLocalOf<WayMapEngine?> { null }

/** 앱 키로 바깥 지도 엔진을 만든다. TMAP 지도 SDK 를 넣은 빌드에서만 :presentation:map-tmap 이 Hilt 로 준다. */
fun interface WayMapEngineFactory {
  fun create(appKey: String): WayMapEngine
}
