package com.kscho.way.auto.car

import android.Manifest
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.ParkedOnlyOnClickListener
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.kscho.way.domain.model.pickup.PickupRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class HomeScreen(carContext: CarContext, private val deps: CarDependencies) : Screen(carContext) {
  private var recent: List<PickupRecord>? = null

  init {
    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        val active = deps.coordinator.state.map { it?.id to it?.phase }.distinctUntilChanged()
        val vehicle = deps.vehicle.map { it != null }.distinctUntilChanged()
        combine(active, deps.prepared.current, vehicle) { _, _, _ -> }.collect {
          recent =
            try {
              deps.history.recent(HomeItems.MAX)
            } catch (e: Exception) {
              if (e is CancellationException) throw e
              emptyList()
            }
          invalidate()
        }
      }
    }
  }

  @Suppress("DEPRECATION")
  override fun onGetTemplate(): Template {
    val template = ListTemplate.Builder().setTitle("WAY 픽업").setHeaderAction(Action.APP_ICON)
    val recent = recent ?: return template.setLoading(true).build()
    val items = HomeItems.of(deps.coordinator.state.value, deps.prepared.current.value, deps.demo, recent, deps.needsLocation(), deps.vehicle.value == null)
    val list = ItemList.Builder().setNoItemsMessage("차를 세운 뒤 휴대폰의 WAY 앱에서 픽업을 준비해 주세요")
    items.forEach { list.addItem(row(it)) }
    return template.setSingleList(list.build()).build()
  }

  private fun row(item: HomeItem): Row {
    val row = Row.Builder().setTitle(item.title).addText(item.text)
    when (item) {
      is HomeItem.Active -> row.setOnClickListener { screenManager.push(PickupScreen(carContext, deps)) }
      is HomeItem.Start -> row.setOnClickListener { screenManager.push(ConfirmScreen(carContext, deps, item.candidate)) }
      HomeItem.LocationPermission -> row.setOnClickListener(ParkedOnlyOnClickListener.create { askLocation() })
      HomeItem.VehicleMissing -> Unit
    }
    return row.build()
  }

  private fun askLocation() {
    carContext.requestPermissions(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) { _, _ ->
      deps.location.retry()
      invalidate()
    }
  }
}
