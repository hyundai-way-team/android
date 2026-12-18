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
import com.kscho.way.domain.repository.vehicle.VehicleProfileRepository
import com.kscho.way.domain.usecase.pickup.CheckPickupPointUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async

class CarDependencies(
  val coordinator: PickupCoordinator,
  val history: PickupHistoryRepository,
  val prepared: PreparedPickupStore,
  private val checkPickupPoint: CheckPickupPointUseCase,
  private val vehicles: VehicleProfileRepository,
  val handoff: CarNavigationHandoff,
  val location: CarLocation,
  private val scope: CoroutineScope,
  val demo: PickupCandidate? = null,
  val needsLocation: () -> Boolean = { false },
  val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
  private val onPickupStarted: () -> Unit = {},
) {
  suspend fun check(candidate: PickupCandidate): Pair<PickupPointCheck, MyVehicle> =
    checkPickupPoint(candidate.point, candidate.place) to vehicles.myVehicle()

  suspend fun start(candidate: PickupCandidate, plan: PickupPlan): PickupState {
    val state = scope.async { coordinator.start(plan) }.await()
    if (candidate.source == PickupCandidate.Source.PREPARED) prepared.clear()
    onPickupStarted()
    return state
  }
}
