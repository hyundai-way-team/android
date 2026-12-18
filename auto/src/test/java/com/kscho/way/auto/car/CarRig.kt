package com.kscho.way.auto.car

import android.app.Application
import android.os.Looper
import androidx.car.app.OnDoneCallback
import androidx.car.app.ScreenManager
import androidx.car.app.model.Action
import androidx.car.app.model.Row
import androidx.car.app.testing.TestAppManager
import androidx.car.app.testing.TestCarContext
import androidx.car.app.testing.TestScreenManager
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.kscho.way.auto.FakeHistory
import com.kscho.way.auto.FakePickups
import com.kscho.way.auto.FakePlaces
import com.kscho.way.auto.FakeRestrictions
import com.kscho.way.auto.Fixtures
import com.kscho.way.auto.pickup.PickupCandidate
import com.kscho.way.auto.pickup.PreparedPickupStore
import com.kscho.way.data.phone.boarding.ManualBoardingSensor
import com.kscho.way.data.phone.location.PhoneLocationSource
import com.kscho.way.data.phone.messaging.PendingText
import com.kscho.way.data.phone.messaging.PhoneMessenger
import com.kscho.way.data.phone.messaging.TextNotifier
import com.kscho.way.data.phone.navigation.PhoneNavigator
import com.kscho.way.data.phone.navigation.StraightLineRouteEstimator
import com.kscho.way.domain.gateway.Clock
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.pickup.PickupPlan
import com.kscho.way.domain.model.vehicle.MyVehicle
import com.kscho.way.domain.pickup.PickupCoordinator
import com.kscho.way.domain.usecase.pickup.CheckPickupPointUseCase
import java.io.File
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.robolectric.Shadows.shadowOf

class CarRig(attachToCar: Boolean = true, demo: PickupCandidate? = null, needsLocation: Boolean = false) {
  val app: Application = ApplicationProvider.getApplicationContext()

  val car: TestCarContext = TestCarContext.createCarContext(app).also { it.lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
  var now = Fixtures.AT_0900
  val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

  val pickups = FakePickups()
  val history = FakeHistory()
  val restrictions = FakeRestrictions()
  val errors = mutableListOf<String>()
  val texts = mutableListOf<PendingText>()
  val vehicle = MutableStateFlow<MyVehicle?>(Fixtures.VEHICLE)
  var started = 0

  var here: LatLng? = Fixtures.CAR
  private val location =
    object : PhoneLocationSource {
      override val last: LatLng?
        get() = here

      override suspend fun current() = here
    }
  val handoff = CarNavigationHandoff(app).also { if (attachToCar) it.attach(car) }
  val carLocation = CarLocation(location) { now }
  private val navigator = PhoneNavigator(carLocation, StraightLineRouteEstimator(), handoff, scope) { now }
  val messenger =
    PhoneMessenger(
      object : TextNotifier {
        override fun show(text: PendingText) {
          texts += text
        }

        override fun clear() = Unit
      }
    )
  val coordinator = PickupCoordinator(pickups, history, navigator, ManualBoardingSensor(), messenger, scope, { now }, onError = { what, _ -> errors += what })
  val prepared = PreparedPickupStore(File(app.filesDir, "prepared_pickup.json")).also { it.clear() }

  val deps =
    CarDependencies(
      coordinator = coordinator,
      history = history,
      prepared = prepared,
      checkPickupPoint = CheckPickupPointUseCase(FakePlaces(), restrictions, navigator, Clock { now }),
      vehicle = vehicle,
      handoff = handoff,
      location = carLocation,
      scope = scope,
      demo = demo,
      needsLocation = { needsLocation },
      onPickupStarted = { started++ },
    )

  val screens: TestScreenManager
    get() = car.getCarService(TestScreenManager::class.java)

  val toasts: List<CharSequence>
    get() = car.getCarService(TestAppManager::class.java).toastsShown

  fun startPickup(plan: PickupPlan = Fixtures.plan()) {
    scope.launch { coordinator.start(plan) }
    idle()
  }

  fun pushHome(): HomeScreen = HomeScreen(car, deps).also { car.getCarService(ScreenManager::class.java).push(it) }

  fun idle() = shadowOf(Looper.getMainLooper()).idle()

  fun advance(millis: Long) {
    now += millis
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
  }

  fun close() {
    coordinator.finish()
    scope.cancel()
    idle()
  }
}

private val done = object : OnDoneCallback {}

fun Action.click() = onClickDelegate!!.sendClick(done)

fun Row.click() = onClickDelegate!!.sendClick(done)

val Action.label: String
  get() = title.toString()
