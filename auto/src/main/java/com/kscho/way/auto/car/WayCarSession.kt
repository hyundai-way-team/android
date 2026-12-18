package com.kscho.way.auto.car

import android.content.Intent
import androidx.car.app.Screen
import androidx.car.app.ScreenManager
import androidx.car.app.Session
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

class WayCarSession(private val deps: CarDependencies) : Session() {
  override fun onCreateScreen(intent: Intent): Screen {
    deps.handoff.attach(carContext)
    deps.location.attach(carContext)
    lifecycle.addObserver(
      object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) {
          deps.handoff.detach(carContext)
          deps.location.detach(carContext)
        }
      }
    )
    val home = HomeScreen(carContext, deps)
    if (deps.coordinator.state.value == null) return home
    carContext.getCarService(ScreenManager::class.java).push(home)
    return PickupScreen(carContext, deps)
  }
}
