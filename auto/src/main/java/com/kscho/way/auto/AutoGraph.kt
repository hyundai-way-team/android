package com.kscho.way.auto

import android.app.Application
import android.util.Log
import com.kscho.way.auto.car.CarDependencies
import com.kscho.way.auto.car.CarLocation
import com.kscho.way.auto.car.CarNavigationHandoff
import com.kscho.way.auto.phone.TmapLauncher
import com.kscho.way.auto.pickup.PickupCandidate
import com.kscho.way.auto.pickup.PickupLocationService
import com.kscho.way.auto.pickup.PreparedPickupStore
import com.kscho.way.auto.voice.SpeechAnnouncer
import com.kscho.way.data.api.WayApi
import com.kscho.way.data.api.WayNetwork
import com.kscho.way.data.dataSource.local.history.PickupHistoryFileDataSource
import com.kscho.way.data.dataSource.local.place.PlaceIndexReader
import com.kscho.way.data.dataSource.remote.PassengerSocketDataSource
import com.kscho.way.data.dataSource.remote.PassengerSocketDataSourceImpl
import com.kscho.way.data.dataSource.remote.PickupRemoteDataSourceImpl
import com.kscho.way.data.dataSource.remote.StopZoneRemoteDataSourceImpl
import com.kscho.way.data.fake.FakeWayApi
import com.kscho.way.data.fake.FakeWorld
import com.kscho.way.data.fake.SimulatedNavigator
import com.kscho.way.data.phone.boarding.ManualBoardingSensor
import com.kscho.way.data.phone.location.LocationManagerSource
import com.kscho.way.data.phone.messaging.PhoneMessenger
import com.kscho.way.data.phone.messaging.TextNotification
import com.kscho.way.data.phone.navigation.PhoneNavigator
import com.kscho.way.data.phone.navigation.ServerRouteEstimator
import com.kscho.way.data.phone.navigation.TmapRouteEstimator
import com.kscho.way.data.phone.vehicle.PhoneVehicleProfileRepository
import com.kscho.way.data.repository.history.PickupHistoryRepositoryImpl
import com.kscho.way.data.repository.pickup.PickupRepositoryImpl
import com.kscho.way.data.repository.place.PlaceRepositoryImpl
import com.kscho.way.data.repository.restriction.StopRestrictionRepositoryImpl
import com.kscho.way.data.tmap.TmapClient
import com.kscho.way.data.tmap.TmapHttp
import com.kscho.way.data.tmap.place.TmapPlaceRepository
import com.kscho.way.domain.gateway.Clock
import com.kscho.way.domain.gateway.Navigator
import com.kscho.way.domain.pickup.PickupCoordinator
import com.kscho.way.domain.pickup.PickupEffect
import com.kscho.way.domain.repository.history.PickupHistoryRepository
import com.kscho.way.domain.usecase.pickup.CheckPickupPointUseCase
import com.kscho.way.domain.usecase.place.SearchPlacesUseCase
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** [tmapBaseUrl] 은 디버그 빌드에서만 찬다(로컬 스텁). 비어 있으면 TMAP 을 부른다. */
data class AutoConfig(val serverUrl: String, val demo: Boolean, val tmapAppKey: String = "", val tmapBaseUrl: String = "")

class AutoGraph(private val app: Application, val config: AutoConfig) {
  val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val clock: () -> Long = System::currentTimeMillis

  private val fake by lazy { FakeWayApi(scope, clock, log = { Log.i("WayFake", it) }) }
  private val client by lazy { WayNetwork.client() }
  private val api: WayApi by lazy { if (config.demo) fake else WayNetwork.api(config.serverUrl, client) }
  private val socket: PassengerSocketDataSource by lazy { if (config.demo) fake else PassengerSocketDataSourceImpl(config.serverUrl, client, WayNetwork.json) }

  private val phoneLocation = LocationManagerSource(app)
  val location = CarLocation(phoneLocation)
  val handoff = CarNavigationHandoff(app)

  /** TMAP REST. 키가 비었거나 시연 모드면 null 이고, 그때 장소 검색은 오프라인 색인만, 남은 시간은 서버와 직선 어림만 쓴다. */
  private val tmapClient: TmapClient? =
    if (config.demo) null else TmapClient.createOrNull(config.tmapAppKey, config.tmapBaseUrl, TmapHttp.client(client), log = { Log.w("WayTmap", it) })

  /** 남은 거리와 시간: TMAP(3.5초), 서버 /api/routes/car(8초), 직선 어림 순서. */
  private val navigator: Navigator =
    if (config.demo) SimulatedNavigator(scope, clock)
    else PhoneNavigator(location, TmapRouteEstimator.wrap(ServerRouteEstimator(api), tmapClient), handoff, scope, clock)
  val tmap = TmapLauncher(app, config.tmapAppKey)

  val messenger = PhoneMessenger(TextNotification(app), log = { Log.i("WayText", it) })
  val vehicles = PhoneVehicleProfileRepository(app, fallback = if (config.demo) PhoneVehicleProfileRepository.DEMO else null)
  val prepared = PreparedPickupStore(File(app.filesDir, PREPARED_FILE), clock)
  private val offlinePlaces = PlaceRepositoryImpl(open = { app.assets.open(PlaceIndexReader.ASSET_PATH) }, origin = { location.last })
  private val places = TmapPlaceRepository.wrap(offlinePlaces, tmapClient) { location.last }
  val history: PickupHistoryRepository =
    PickupHistoryRepositoryImpl(
      PickupHistoryFileDataSource(File(app.filesDir, HISTORY_FILE), seed = { if (config.demo) FakeWorld.demoHistory(clock()) else emptyList() }, clock = clock)
    )

  val coordinator =
    PickupCoordinator(
      PickupRepositoryImpl(PickupRemoteDataSourceImpl(api), socket),
      history,
      navigator,
      ManualBoardingSensor(),
      messenger,
      scope,
      clock,
      onError = { what, e -> Log.w("WayPickup", "$what 실패", e) },
    )

  val checkPickupPoint = CheckPickupPointUseCase(places, StopRestrictionRepositoryImpl(StopZoneRemoteDataSourceImpl(api)), navigator, Clock { clock() })
  val searchPlaces = SearchPlacesUseCase(places)

  val car =
    CarDependencies(
      coordinator = coordinator,
      history = history,
      prepared = prepared,
      checkPickupPoint = checkPickupPoint,
      vehicle = vehicles.current,
      handoff = handoff,
      location = location,
      scope = scope,
      demo = if (config.demo) PickupCandidate.demo() else null,
      needsLocation = { !config.demo && !phoneLocation.precise },
      handOffOnStart = !config.demo,
      onPickupStarted = {
        location.retry()
        PickupLocationService.start(app)
      },
    )

  private val announcer by lazy { SpeechAnnouncer(app) }

  fun start() {
    scope.launch(Dispatchers.Main) {
      coordinator.effects.collect { effect ->
        when (effect) {
          is PickupEffect.Announce -> announcer.say(effect.announcement.text)
          is PickupEffect.OfferCall -> announcer.say(effect.announcement.text)
          else -> Unit
        }
      }
    }
    scope.launch { coordinator.state.map { it == null }.distinctUntilChanged().collect { ended -> if (ended) messenger.clear() } }
    scope.launch { runCatching { offlinePlaces.warmUp() }.onFailure { Log.w("WayPlaces", "장소 색인을 읽지 못함", it) } }
  }

  private companion object {
    const val HISTORY_FILE = "pickup_history.json"
    const val PREPARED_FILE = "prepared_pickup.json"
  }
}
