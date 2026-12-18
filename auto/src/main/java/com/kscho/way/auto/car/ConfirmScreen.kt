package com.kscho.way.auto.car

import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import com.kscho.way.auto.pickup.PickupCandidate
import com.kscho.way.auto.pickup.WayFormat
import com.kscho.way.data.phone.vehicle.PhoneVehicleProfileRepository
import com.kscho.way.domain.model.pickup.PickupPlan
import com.kscho.way.domain.model.pickup.PickupPointCheck
import com.kscho.way.domain.model.restriction.StopRestriction
import com.kscho.way.domain.model.vehicle.MyVehicle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class ConfirmScreen(carContext: CarContext, private val deps: CarDependencies, private val candidate: PickupCandidate) : Screen(carContext) {
  private sealed interface Check {
    data class Ready(val check: PickupPointCheck, val vehicle: MyVehicle?) : Check

    data class Failed(val message: String) : Check
  }

  private enum class Busy {
    CHECKING,
    STARTING,
  }

  private var check: Check? = null
  private var busy: Busy? = null

  init {
    load()
  }

  private fun load() {
    busy = Busy.CHECKING
    lifecycleScope.launch {
      check =
        try {
          val (result, vehicle) = deps.check(candidate)
          Check.Ready(result, vehicle)
        } catch (e: Exception) {
          if (e is CancellationException) throw e
          Check.Failed(e.message ?: "잠시 뒤 다시 확인해 주세요")
        }
      busy = null
      invalidate()
    }
  }

  private fun retry() {
    if (busy != null) return
    load()
    invalidate()
  }

  @Suppress("DEPRECATION")
  override fun onGetTemplate(): Template = PaneTemplate.Builder(pane()).setTitle(TITLE).setHeaderAction(Action.BACK).build()

  private fun pane(): Pane {
    val shown = check ?: return Pane.Builder().setLoading(true).build()
    val ready = shown as? Check.Ready
    val passenger = candidate.passenger
    val pane = Pane.Builder()
    val noVehicle = ready != null && ready.vehicle == null
    pane.addRow(row("${passenger.callName} 님", passenger.displayMaskedPhone, *if (noVehicle) arrayOf(PhoneVehicleProfileRepository.MISSING) else emptyArray()))
    pane.addRow(row("픽업 위치", ready?.check?.point?.description?.title ?: candidate.pointTitle))
    pane.addRow(row("정차 규제", *verdict(shown)))
    val destination = candidate.destination?.let { "목적지 · ${it.name}" } ?: "목적지 없음"
    val eta = ready?.check?.let { "${WayFormat.duration(it.route.durationSeconds)} · ${WayFormat.clock(it.arrivalAtMillis)} 도착" } ?: "정차 규제를 확인한 뒤 알려 드려요"
    pane.addRow(row("도착 예정", eta, destination))
    when {
      busy != null -> Unit
      ready != null && ready.check.canConfirm && !noVehicle -> pane.addAction(action("출발") { start(ready) })
      else -> pane.addAction(action("다시 확인") { retry() })
    }
    return pane.build()
  }

  private fun verdict(shown: Check): Array<String> =
    when {
      busy == Busy.CHECKING -> arrayOf("다시 확인하는 중…")
      shown is Check.Failed -> arrayOf("확인하지 못했어요", shown.message)
      shown is Check.Ready ->
        when (val restriction = shown.check.restriction) {
          StopRestriction.NotFound -> arrayOf("정차 금지 구간이 아니에요", if (busy == Busy.STARTING) "출발하는 중…" else "도착 예정 시각 기준")
          is StopRestriction.NoStopping -> arrayOf("정차 금지 구간이라 출발할 수 없어요", "${restriction.zone.name} · ${restriction.zone.rule}")
        }
      else -> emptyArray()
    }

  private fun start(ready: Check.Ready) {
    val vehicle = ready.vehicle
    if (busy != null || vehicle == null) return
    busy = Busy.STARTING
    invalidate()
    val check = ready.check
    val plan = PickupPlan(candidate.passenger, candidate.place, check.point, check.restriction, check.route, vehicle, candidate.destination)
    lifecycleScope.launch {
      try {
        deps.start(candidate, plan)
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        busy = null
        toast("출발하지 못했어요. ${e.message ?: ""}".trim())
        invalidate()
        return@launch
      }
      screenManager.popToRoot()
      screenManager.push(PickupScreen(carContext, deps))
      toast("안전할 때 휴대폰 알림에서 링크 문자를 보내 주세요")
    }
  }

  private fun toast(text: String) = carContext.getCarService(AppManager::class.java).showToast(text, CarToast.LENGTH_LONG)

  private fun row(title: String, vararg texts: String): Row = Row.Builder().setTitle(title).apply { texts.forEach { addText(it) } }.build()

  private fun action(title: String, onClick: () -> Unit): Action = Action.Builder().setTitle(title).setOnClickListener(onClick).setFlags(Action.FLAG_PRIMARY).build()

  private companion object {
    const val TITLE = "출발 확인"
  }
}
