package com.kscho.way.auto.car

import android.os.SystemClock
import android.util.Log
import androidx.annotation.MainThread
import androidx.car.app.CarContext
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.CarHardwareLocation
import androidx.car.app.hardware.info.CarSensors
import androidx.core.content.ContextCompat
import com.kscho.way.data.phone.location.LocationPermission
import com.kscho.way.data.phone.location.PhoneLocationSource
import com.kscho.way.domain.model.geo.LatLng

class CarLocation(
  private val phone: PhoneLocationSource,
  private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
) : PhoneLocationSource {
  private class Fix(val at: LatLng, val elapsedMillis: Long)

  @Volatile private var fix: Fix? = null
  private var car: CarContext? = null
  private var listening: Pair<CarSensors, OnCarDataAvailableListener<CarHardwareLocation>>? = null

  override val last: LatLng?
    get() = fresh() ?: phone.last

  override suspend fun current(): LatLng? = fresh() ?: phone.current()

  fun onCarFix(at: LatLng) {
    fix = Fix(at, elapsedRealtime())
  }

  @MainThread
  fun attach(carContext: CarContext) {
    stop()
    car = carContext
    listen()
  }

  @MainThread
  fun detach(carContext: CarContext) {
    if (car !== carContext) return
    stop()
    car = null
  }

  @MainThread
  fun retry() {
    if (listening == null) listen()
  }

  private fun fresh(): LatLng? = fix?.takeIf { elapsedRealtime() - it.elapsedMillis <= MAX_AGE_MILLIS }?.at

  private fun listen() {
    val car = car ?: return
    if (!LocationPermission.precise(car)) return
    try {
      val sensors = car.getCarService(CarHardwareManager::class.java).carSensors
      val listener =
        OnCarDataAvailableListener<CarHardwareLocation> { data ->
          val value = data.location
          if (value.status == CarValue.STATUS_SUCCESS) value.value?.let { onCarFix(LatLng(it.latitude, it.longitude)) }
        }
      sensors.addCarHardwareLocationListener(CarSensors.UPDATE_RATE_NORMAL, ContextCompat.getMainExecutor(car), listener)
      listening = sensors to listener
    } catch (e: Exception) {
      Log.w(TAG, "차 위치를 받지 못함", e)
    }
  }

  private fun stop() {
    listening?.let { (sensors, listener) -> runCatching { sensors.removeCarHardwareLocationListener(listener) } }
    listening = null
  }

  private companion object {
    const val TAG = "WayLocation"

    const val MAX_AGE_MILLIS = 10_000L
  }
}
