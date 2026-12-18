package com.kscho.way.data.phone.vehicle

import android.content.Context
import com.kscho.way.domain.model.vehicle.MyVehicle
import com.kscho.way.domain.repository.vehicle.VehicleProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PhoneVehicleProfileRepository(context: Context, private val fallback: MyVehicle? = null) : VehicleProfileRepository {
  private val prefs = context.applicationContext.getSharedPreferences("vehicle_profile", Context.MODE_PRIVATE)
  private val _current = MutableStateFlow(saved() ?: fallback)
  val current: StateFlow<MyVehicle?> = _current.asStateFlow()

  override suspend fun myVehicle(): MyVehicle = current.value ?: throw IllegalStateException(MISSING)

  fun save(vehicle: MyVehicle) {
    prefs.edit().putString(KEY_DESCRIPTION, vehicle.description).putString(KEY_PLATE, vehicle.plateNumber).putString(KEY_DRIVER, vehicle.driverName).apply()
    _current.value = vehicle
  }

  private fun saved(): MyVehicle? {
    val vehicle =
      MyVehicle(
        description = prefs.getString(KEY_DESCRIPTION, null) ?: return null,
        plateNumber = prefs.getString(KEY_PLATE, null) ?: return null,
        driverName = prefs.getString(KEY_DRIVER, null) ?: return null,
      )
    return vehicle.takeIf { it.isComplete }
  }

  companion object {
    private const val KEY_DESCRIPTION = "description"
    private const val KEY_PLATE = "plate"
    private const val KEY_DRIVER = "driver"

    const val MISSING = "차를 세운 뒤 휴대폰에서 내 차 정보를 저장해 주세요"

    val DEMO = MyVehicle(description = "흰색 아반떼", plateNumber = "12가 3456", driverName = "김도윤")

    val MyVehicle.isComplete: Boolean
      get() = description.isNotBlank() && plateNumber.isNotBlank() && driverName.isNotBlank()
  }
}
