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
import com.kscho.way.domain.model.pickup.PickupPlan
import com.kscho.way.domain.model.pickup.PickupPointCheck
import com.kscho.way.domain.model.restriction.StopRestriction
import com.kscho.way.domain.model.vehicle.MyVehicle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class ConfirmScreen(carContext: CarContext, private val deps: CarDependencies, private val candidate: PickupCandidate) : Screen(carContext) {
  private sealed interface Check {
    data object Loading : Check

    data class Ready(val check: PickupPointCheck, val vehicle: MyVehicle) : Check

    data class Failed(val message: String) : Check
  }

  private var check: Check = Check.Loading
  private var starting = false

  init {
    load()
  }

  private fun load() {
    check = Check.Loading
    lifecycleScope.launch {
      check =
        try {
          val (result, vehicle) = deps.check(candidate)
          Check.Ready(result, vehicle)
        } catch (e: Exception) {
          if (e is CancellationException) throw e
          Check.Failed(e.message ?: "잠시 뒤 다시 확인해 주세요")
        }
      invalidate()
    }
  }

  private fun retry() {
    load()
    invalidate()
  }

  @Suppress("DEPRECATION")
  override fun onGetTemplate(): Template {
    val pane = Pane.Builder()
    when (val c = check) {
      Check.Loading -> pane.setLoading(true)
      is Check.Failed -> {
        pane.addRow(Row.Builder().setTitle("정차 규제를 확인하지 못했어요").addText(c.message).build())
        pane.addAction(action("다시 확인", primary = true) { retry() })
      }
      is Check.Ready -> if (starting) pane.setLoading(true) else ready(pane, c)
    }
    return PaneTemplate.Builder(pane.build()).setTitle(TITLE).setHeaderAction(Action.BACK).build()
  }

  private fun ready(pane: Pane.Builder, ready: Check.Ready) {
    val check = ready.check
    val passenger = candidate.passenger
    pane.addRow(Row.Builder().setTitle("${passenger.callName} 님").addText(passenger.displayMaskedPhone).build())
    pane.addRow(Row.Builder().setTitle(check.point.description.title).addText("픽업 위치").build())
    when (val restriction = check.restriction) {
      StopRestriction.NotFound -> pane.addRow(Row.Builder().setTitle("정차 금지 구간이 아니에요").addText("도착 예정 시각 기준").build())
      is StopRestriction.NoStopping ->
        pane.addRow(Row.Builder().setTitle("정차 금지 구간이라 출발할 수 없어요").addText("${restriction.zone.name} · ${restriction.zone.rule}").build())
    }
    val destination = candidate.destination?.let { "목적지 · ${it.name}" } ?: "목적지 없음"
    pane.addRow(Row.Builder().setTitle("${WayFormat.duration(check.route.durationSeconds)} · ${WayFormat.clock(check.arrivalAtMillis)} 도착 예정").addText(destination).build())
    if (check.canConfirm) {
      pane.addAction(action("출발", primary = true) { start(ready) })
    } else {
      pane.addAction(action("다시 확인", primary = true) { retry() })
    }
  }

  private fun start(ready: Check.Ready) {
    if (starting) return
    starting = true
    invalidate()
    val check = ready.check
    val plan = PickupPlan(candidate.passenger, candidate.place, check.point, check.restriction, check.route, ready.vehicle, candidate.destination)
    lifecycleScope.launch {
      try {
        deps.start(candidate, plan)
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        starting = false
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

  private fun action(title: String, primary: Boolean, onClick: () -> Unit): Action =
    Action.Builder().setTitle(title).setOnClickListener(onClick).apply { if (primary) setFlags(Action.FLAG_PRIMARY) }.build()

  private companion object {
    const val TITLE = "출발 확인"
  }
}
