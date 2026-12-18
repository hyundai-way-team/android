package com.kscho.way.auto.car

import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Template

class CancelScreen(carContext: CarContext, private val deps: CarDependencies) : Screen(carContext) {
  @Suppress("DEPRECATION")
  override fun onGetTemplate(): Template {
    val name = deps.coordinator.state.value?.plan?.passenger?.callName
    val message = (name?.let { "$it 님 픽업을 취소할까요?" } ?: "픽업을 취소할까요?") + "\n동승자에게 보낸 링크도 닫혀요."
    return MessageTemplate.Builder(message)
      .setTitle("픽업 취소")
      .setHeaderAction(Action.BACK)
      .addAction(Action.Builder().setTitle("취소하기").setBackgroundColor(CarColor.RED).setOnClickListener { cancel() }.build())
      .addAction(Action.Builder().setTitle("계속 픽업").setFlags(Action.FLAG_PRIMARY).setOnClickListener { screenManager.pop() }.build())
      .build()
  }

  private fun cancel() {
    deps.coordinator.cancel()
    screenManager.popToRoot()
    carContext.getCarService(AppManager::class.java).showToast("픽업을 취소했어요", CarToast.LENGTH_SHORT)
  }
}
