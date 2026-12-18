package com.kscho.way.auto.car

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.HostException
import androidx.core.net.toUri
import com.kscho.way.data.phone.navigation.NavigationHandoff
import com.kscho.way.data.phone.navigation.NavigationUris
import com.kscho.way.domain.model.geo.LatLng

class CarNavigationHandoff(context: Context) : NavigationHandoff {
  private val appContext = context.applicationContext

  @Volatile private var car: CarContext? = null

  fun attach(carContext: CarContext) {
    car = carContext
  }

  fun detach(carContext: CarContext) {
    if (car === carContext) car = null
  }

  override fun navigateTo(destination: LatLng, name: String): Boolean {
    val uri = NavigationUris.geo(destination, name).toUri()
    val car = car ?: return openOnPhone(Intent(Intent.ACTION_VIEW, uri))
    return try {
      car.startCarApp(Intent(CarContext.ACTION_NAVIGATE, uri))
      true
    } catch (e: HostException) {
      failed(car, e)
    } catch (e: SecurityException) {
      failed(car, e)
    }
  }

  override fun openMaps(): Boolean {
    if (car != null) return false
    return openOnPhone(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS))
  }

  private fun failed(car: CarContext, e: Exception): Boolean {
    Log.w(TAG, "내비 앱에 넘기지 못함", e)
    runCatching { car.getCarService(AppManager::class.java).showToast("내비 앱을 열지 못했어요", CarToast.LENGTH_LONG) }
    return false
  }

  private fun openOnPhone(intent: Intent): Boolean =
    try {
      appContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      true
    } catch (e: ActivityNotFoundException) {
      Log.w(TAG, "지도 앱이 없음", e)
      false
    }

  private companion object {
    const val TAG = "WayNavi"
  }
}
