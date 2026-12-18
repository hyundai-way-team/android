package com.kscho.way.auto.car

import android.content.Intent
import android.net.Uri
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.HostException
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import com.kscho.way.domain.model.pickup.BoardingSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class PickupScreen(
  carContext: CarContext,
  private val deps: CarDependencies,
  private val policy: RefreshPolicy = RefreshPolicy(),
) : Screen(carContext) {
  private var shown: PickupCard? = deps.coordinator.state.value?.let(PickupCards::of)
  private var shownAt = deps.elapsedRealtime()

  init {
    lifecycleScope.launch {
      deps.coordinator.state.map { it?.let(PickupCards::of) }.distinctUntilChanged().collectLatest { card ->
        if (card == null) {
          screenManager.popToRoot()
          return@collectLatest
        }
        val wait = policy.waitMillis(shown, card, shownAt, deps.elapsedRealtime()) ?: return@collectLatest
        if (wait > 0) delay(wait)
        show(card)
      }
    }
  }

  private fun show(card: PickupCard) {
    shown = card
    shownAt = deps.elapsedRealtime()
    invalidate()
  }

  @Suppress("DEPRECATION")
  override fun onGetTemplate(): Template {
    val card = shown ?: return PaneTemplate.Builder(Pane.Builder().setLoading(true).build()).setTitle("픽업").setHeaderAction(Action.BACK).build()
    val pane = Pane.Builder()
    card.lines.forEach { line -> pane.addRow(Row.Builder().setTitle(line.title).addText(line.text).apply { line.note?.let(::addText) }.build()) }
    card.actions.forEachIndexed { i, it -> pane.addAction(action(it, primary = i == 0)) }
    val template = PaneTemplate.Builder(pane.build()).setTitle(card.title).setHeaderAction(Action.BACK)
    card.stripAction?.let { template.setActionStrip(ActionStrip.Builder().addAction(action(it, primary = false)).build()) }
    return template.build()
  }

  private fun action(action: PickupAction, primary: Boolean): Action =
    Action.Builder()
      .setTitle(action.label)
      .setOnClickListener { onAction(action) }
      .apply {
        if (primary) setFlags(Action.FLAG_PRIMARY)
        if (action == PickupAction.CALL) setBackgroundColor(CarColor.GREEN)
      }
      .build()

  private fun onAction(action: PickupAction) {
    val coordinator = deps.coordinator
    when (action) {
      PickupAction.ARRIVED -> coordinator.arriveNow()
      PickupAction.BOARDED -> coordinator.confirmBoarded(BoardingSource.MANUAL)
      PickupAction.CALL -> call()
      PickupAction.CANCEL -> screenManager.push(CancelScreen(carContext, deps))
      PickupAction.TO_DESTINATION -> coordinator.continueToDestination()
      PickupAction.FINISH -> coordinator.finish()
    }
  }

  private fun call() {
    val phone = deps.coordinator.state.value?.plan?.passenger?.phone ?: return
    try {
      carContext.startCarApp(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone.filter { it.isDigit() || it == '+' }, null)))
    } catch (e: HostException) {
      carContext.getCarService(AppManager::class.java).showToast("전화를 걸지 못했어요", CarToast.LENGTH_LONG)
    } catch (e: SecurityException) {
      carContext.getCarService(AppManager::class.java).showToast("전화를 걸지 못했어요", CarToast.LENGTH_LONG)
    }
  }
}
