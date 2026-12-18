package com.kscho.way.auto.car

import android.os.SystemClock
import com.kscho.way.auto.pickup.PickupCandidate
import com.kscho.way.auto.pickup.PreparedPickupStore
import com.kscho.way.domain.model.pickup.PickupPlan
import com.kscho.way.domain.model.pickup.PickupPointCheck
import com.kscho.way.domain.model.vehicle.MyVehicle
import com.kscho.way.domain.pickup.PickupCoordinator
import com.kscho.way.domain.pickup.PickupState
import com.kscho.way.domain.repository.history.PickupHistoryRepository
import com.kscho.way.domain.usecase.pickup.CheckPickupPointUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.StateFlow

class CarDependencies(
  val coordinator: PickupCoordinator,
  val history: PickupHistoryRepository,
  val prepared: PreparedPickupStore,
  private val checkPickupPoint: CheckPickupPointUseCase,
  val vehicle: StateFlow<MyVehicle?>,
  val handoff: CarNavigationHandoff,
  val location: CarLocation,
  private val scope: CoroutineScope,
  val demo: PickupCandidate? = null,
  val needsLocation: () -> Boolean = { false },
  val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
  private val handOffOnStart: Boolean = true,
  private val onPickupStarted: () -> Unit = {},
) {
  suspend fun check(candidate: PickupCandidate): Pair<PickupPointCheck, MyVehicle?> = checkPickupPoint(candidate.point, candidate.place) to vehicle.value

  suspend fun start(candidate: PickupCandidate, plan: PickupPlan): PickupState {
    val state = scope.async { coordinator.start(plan) }.await()
    if (candidate.source == PickupCandidate.Source.PREPARED) prepared.clear()
    if (handOffOnStart) handoff.navigateTo(plan.pickupPoint.location, plan.pickupPoint.description.title)
    onPickupStarted()
    return state
  }
}
