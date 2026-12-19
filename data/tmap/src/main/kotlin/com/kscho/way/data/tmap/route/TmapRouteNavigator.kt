package com.kscho.way.data.tmap.route

import com.kscho.way.data.tmap.RouteDetail
import com.kscho.way.data.tmap.TmapHttp
import com.kscho.way.data.tmap.TmapRoute
import com.kscho.way.data.tmap.TmapRoutes
import com.kscho.way.data.tmap.valueOrNull
import com.kscho.way.domain.gateway.Navigator
import com.kscho.way.domain.model.geo.Geo
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.route.NavEvent
import com.kscho.way.domain.model.route.RoutePreview
import com.kscho.way.domain.model.route.TurnInstruction
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 길을 TMAP 에서 먼저 받는 내비. [base](Pleos 내비)는 그대로 두고 경로선, 남은 거리와 시간, 회전 안내만 TMAP 경로로 바꾼다.
 * 픽업 구간에 Pleos 내비에 경로를 걸지(requestRoute) 않는 것은 그대로다. 목적지 안내(handOver)와 기본 내비 열기는 [base] 가 한다.
 *
 * - 미리 보기: 차 위치에서 픽업 위치까지 TMAP 자동차 경로(경로선과 안내점까지)를 묻는다. TMAP 이 답하지 못하면 [base] 의 답
 *   (Pleos requestTrip, 그것도 없으면 직선 어림)을 쓰고, [base] 가 실패하면 직선 어림을 쓴다. 기다림을 줄이려고 [base] 에도 함께 묻는다.
 * - 가는 길: 차 위치는 [base] 가 3초마다 내는 진행에서 받는다. TMAP 경로는 [REFRESH_MILLIS] 에 한 번까지 다시 묻고,
 *   차가 경로선에서 [OFF_ROUTE_METERS] 넘게 [OFF_ROUTE_MILLIS] 동안 떨어져 있으면 바로 다시 찾는다(픽업 한 번에 [MAX_REROUTES] 번까지).
 *   남은 거리와 시간은 차를 경로선에 내려 남은 길이의 비율로 줄이고, 다음 안내점을 [NavEvent.Turn] 으로, 바뀐 경로선을 [NavEvent.Rerouted] 로 낸다.
 *   TMAP 경로가 없으면 [base] 의 진행(Pleos requestTrip 을 15초마다 받아 줄인 값, 없으면 직선 어림)을 그대로 낸다.
 */
class TmapRouteNavigator(
  private val base: Navigator,
  private val routes: TmapRoutes,
  private val scope: CoroutineScope,
  private val clock: () -> Long = System::currentTimeMillis,
  private val timeoutMillis: Long = TIMEOUT_MILLIS,
) : Navigator {
  private class Previewed(val destination: LatLng, val route: TmapRoute, val atMillis: Long)

  private val _events = MutableSharedFlow<NavEvent>(extraBufferCapacity = 64)
  override val events: SharedFlow<NavEvent> = _events.asSharedFlow()

  @Volatile private var previewed: Previewed? = null
  @Volatile private var guidance: Guidance? = null

  init {
    scope.launch(start = CoroutineStart.UNDISPATCHED) { base.events.collect { forward(it) } }
  }

  override suspend fun currentLocation(): LatLng? = base.currentLocation()

  override suspend fun preview(destination: LatLng, name: String): RoutePreview = coroutineScope {
    val fallback = async { attempt { base.preview(destination, name) } }
    val from = attempt { base.currentLocation() }.getOrNull()
    val route = from?.let { ask(it, destination) }
    if (route != null) {
      fallback.cancel()
      previewed = Previewed(destination, route, clock())
      return@coroutineScope RoutePreview(route.meters, route.seconds, route.path, fromTmap = true)
    }
    previewed = null
    fallback.await().getOrElse { e -> from?.let { straightLine(it, destination) } ?: throw e }
  }

  override suspend fun startGuidance(destination: LatLng, name: String, address: String) {
    val now = clock()
    val fresh = previewed?.takeIf { Geo.distanceMeters(it.destination, destination) <= SAME_POINT_METERS && now - it.atMillis < REFRESH_MILLIS }
    stopTracking()
    val started = Guidance(destination, fresh?.route, fresh?.atMillis ?: now)
    guidance = started
    try {
      base.startGuidance(destination, name, address)
    } catch (e: Exception) {
      if (guidance === started) stopTracking()
      throw e
    }
  }

  override fun stopGuidance() {
    stopTracking()
    base.stopGuidance()
  }

  override suspend fun handOver(destination: LatLng, name: String, address: String) {
    stopTracking()
    base.handOver(destination, name, address)
  }

  override fun openNavi() {
    base.openNavi()
  }

  private fun stopTracking() {
    guidance?.stop()
    guidance = null
  }

  private suspend fun forward(event: NavEvent) {
    val tracking = guidance
    val here = (event as? NavEvent.Progress)?.location
    if (tracking != null && here != null) tracking.progress(event as NavEvent.Progress, here) else _events.emit(event)
  }

  /** TMAP 자동차 경로. 경로선이 없거나 [timeoutMillis] 안에 답하지 못하면 null. */
  private suspend fun ask(from: LatLng, to: LatLng): TmapRoute? =
    attempt { withTimeoutOrNull(timeoutMillis) { routes.carRoute(from, to, RouteDetail.FULL) } }.getOrNull()?.valueOrNull()?.takeIf { it.path.size >= 2 }

  private suspend fun <T> attempt(block: suspend () -> T): Result<T> =
    try {
      Result.success(block())
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }

  /** 픽업 한 번의 TMAP 경로 상태. 진행은 [base] 의 수집 코루틴에서, 다시 묻기는 [asks] 에서 오므로 상태는 잠그고 바꾼다. */
  private inner class Guidance(private val destination: LatLng, route: TmapRoute?, routeAtMillis: Long) {
    private val job = SupervisorJob(scope.coroutineContext[Job])
    private val asks = CoroutineScope(scope.coroutineContext + job)
    private var route: TmapRoute? = route
    private var line: RouteLine? = route?.let { RouteLine(it.path) }
    private var askedAt: Long? = if (route != null) routeAtMillis else null
    private var offSince: Long? = null
    private var reroutes = 0
    private var asking: Job? = null
    private var last: LatLng? = null

    fun stop() = job.cancel()

    suspend fun progress(reported: NavEvent.Progress, here: LatLng) {
      val now = clock()
      val (shown, turn, askNow) =
        synchronized(this) {
          last = here
          val on = onRoute(here, now)
          Triple(on?.first ?: reported, on?.second, decideAsk(now))
        }
      _events.emit(shown)
      turn?.let { _events.emit(NavEvent.Turn(it)) }
      if (askNow) asking = asks.launch { answer(here) }
    }

    /** 지금 경로로 본 진행과 다음 안내. 경로가 없으면 null. 경로선에서 떨어진 시간도 여기서 잰다. */
    private fun onRoute(here: LatLng, now: Long): Pair<NavEvent.Progress, TurnInstruction?>? {
      val r = route ?: return null
      val l = line ?: return null
      val position = l.locate(here)
      offSince = if (position.offMeters > OFF_ROUTE_METERS) offSince ?: now else null
      val ratio = if (l.lengthMeters > 0.0) (l.remainingMeters(position) / l.lengthMeters).coerceIn(0.0, 1.0) else 0.0
      val meters = (r.meters * ratio).roundToInt()
      val seconds = (r.seconds * ratio).roundToInt()
      return NavEvent.Progress(here, seconds, meters, now + seconds * 1000L) to TurnGuide.next(l, r.turns, position)
    }

    private fun decideAsk(now: Long): Boolean {
      if (asking?.isActive == true) return false
      val asked = askedAt
      val off = offSince
      val ask =
        when {
          asked == null -> true
          route != null && off != null && now - off >= OFF_ROUTE_MILLIS && reroutes < MAX_REROUTES -> {
            reroutes++
            offSince = now
            true
          }
          else -> now - asked >= REFRESH_MILLIS
        }
      if (ask) askedAt = now
      return ask
    }

    private suspend fun answer(from: LatLng) {
      val found = ask(from, destination) ?: return
      if (guidance !== this) return
      val update =
        synchronized(this) {
          route = found
          line = RouteLine(found.path)
          offSince = null
          last?.let { onRoute(it, clock()) }
        }
      _events.emit(NavEvent.Rerouted(found.path, fromTmap = true))
      update?.let { (shown, turn) ->
        _events.emit(shown)
        turn?.let { _events.emit(NavEvent.Turn(it)) }
      }
    }
  }

  companion object {
    /** TMAP 경로를 다시 묻는 가장 짧은 사이. 경로안내 무료량(하루 1,000건)을 기기들이 나눠 쓴다. */
    const val REFRESH_MILLIS = 120_000L

    const val TIMEOUT_MILLIS = TmapHttp.CALL_TIMEOUT_MILLIS

    /** 경로선에서 이만큼 넘게, [OFF_ROUTE_MILLIS] 동안 떨어져 있으면 길을 벗어난 것으로 본다. */
    const val OFF_ROUTE_METERS = 40.0
    const val OFF_ROUTE_MILLIS = 30_000L

    /** 픽업 한 번에 길을 벗어나 다시 찾는 횟수. */
    const val MAX_REROUTES = 5

    /** 미리 본 경로를 출발에 그대로 쓰는 도착지 차이. */
    private const val SAME_POINT_METERS = 1.0

    /** Pleos 내비와 서버가 답하지 못할 때 쓰는 직선 어림(직선 거리 × 1.3, 초속 7m). */
    private const val DETOUR = 1.3
    private const val METERS_PER_SECOND = 7.0

    private fun straightLine(from: LatLng, to: LatLng): RoutePreview {
      val meters = Geo.distanceMeters(from, to) * DETOUR
      return RoutePreview(meters.roundToInt(), (meters / METERS_PER_SECOND).roundToInt(), listOf(from, to))
    }

    /** [routes] 가 없으면(키가 비었으면) [base] 를 그대로 돌려준다. */
    fun wrap(base: Navigator, routes: TmapRoutes?, scope: CoroutineScope, clock: () -> Long = System::currentTimeMillis): Navigator =
      if (routes == null) base else TmapRouteNavigator(base, routes, scope, clock)
  }
}
